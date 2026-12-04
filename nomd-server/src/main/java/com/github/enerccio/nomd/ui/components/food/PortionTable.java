package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A food's portions in a small table: the one selected is what "per portion" means around it. Editable, a portion's
 * name and grams are typed in the table, + adds one and the bin removes one. Used by foods and recipes.
 */
@Configurable
@Extendable
public class PortionTable extends Div {

    @Autowired
    private Localization loc;

    private final boolean editable;
    // rows are the portions' keys, so a portion edited (a new record) stays the same row
    private final Grid<String> grid = new Grid<>();
    private List<Portion> portions = new ArrayList<>();
    private Runnable onChange = () -> { };
    private Consumer<Portion> onSelect = portion -> { };

    public PortionTable(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.PORTION_TABLE);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = PortionTable.class),
            locals = {@APILocals(name = "title", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "add", type = Button.class)})
    public PortionTable create() {
        Span title = new Span(loc.getValue(NM_L.LABEL_PORTIONS));
        title.addClassName(NomdCssStyles.PORTION_TABLE_TITLE);
        Div header = new Div(title);
        header.addClassName(NomdCssStyles.PORTION_TABLE_HEADER);
        if (editable) {
            Button add = new Button(VaadinIcon.PLUS.create(), e -> addPortion());
            add.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            add.setTooltipText(loc.getValue(NM_L.LABEL_ADD_PORTION));
            header.add(add);
        }
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
        grid.addClassName(NomdCssStyles.PORTION_TABLE_GRID);
        if (editable) {
            grid.addComponentColumn(key -> nameField(current(key))).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(3);
            grid.addComponentColumn(key -> gramsField(current(key))).setHeader(loc.getValue(NM_L.LABEL_GRAMS)).setFlexGrow(0)
                    .setWidth("7.5em");
            grid.addComponentColumn(key -> removeButton(current(key))).setFlexGrow(0).setWidth("3em");
        } else {
            grid.addColumn(key -> current(key).name()).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(3);
            grid.addColumn(key -> {
                        Portion p = current(key);
                        return p.grams() == null ? "" : NutrientFormat.format(p.grams(), "g", loc.getLocale());
                    })
                    .setHeader(loc.getValue(NM_L.LABEL_GRAMS)).setFlexGrow(0).setWidth("6em");
        }
        grid.addSelectionListener(e -> onSelect.accept(e.getFirstSelectedItem().map(this::current).orElse(null)));
        add(header, grid);
        return this;
    }

    /** Called after the user changed the portions (the selected one may weigh differently now). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Called with the selected portion, {@code null} for none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onSelect", type = Consumer.class)})
    public void setOnSelect(Consumer<Portion> onSelect) {
        this.onSelect = onSelect;
    }

    /** Shows the portions and selects the one of the key (none for {@code null}). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "list", type = List.class),
                    @APIParameter(name = "selectedKey", type = String.class)})
    public void setPortions(List<Portion> list, String selectedKey) {
        portions = new ArrayList<>(list);
        showRows();
        if (find(selectedKey) != null) {
            grid.select(selectedKey);
        } else {
            grid.deselectAll();
        }
    }

    /** The portions as edited. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Portion> getPortions() {
        return new ArrayList<>(portions);
    }

    /** The selected portion as edited, {@code null} for none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Portion.class))
    public Portion getSelected() {
        return grid.getSelectedItems().stream().findFirst().map(this::current).orElse(null);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Portion.class),
            parameters = {@APIParameter(name = "key", type = String.class)},
            locals = {@APILocals(name = "portion", type = Portion.class)})
    private Portion find(String key) {
        for (Portion portion : portions) {
            if (Objects.equals(portion.key(), key)) {
                return portion;
            }
        }
        return null;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "portion", type = Portion.class)})
    private void addPortion() {
        Portion portion = new Portion("p-" + UUID.randomUUID().toString().substring(0, 8),
                loc.getValue(NM_L.LABEL_NEW_PORTION), null);
        portions.add(portion);
        showRows();
        grid.select(portion.key());
        onChange.run();
    }

    /** Replaces the portion (records do not change), keeping it selected if it was. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "old", type = Portion.class),
                    @APIParameter(name = "now", type = Portion.class)})
    private void replace(Portion old, Portion now) {
        int index = indexOf(old.key());
        if (index < 0) {
            return;
        }
        // the row (and the field being typed in) stays: it is the key
        portions.set(index, now);
        boolean selected = getSelected() != null && Objects.equals(getSelected().key(), now.key());
        if (selected) {
            onSelect.accept(now);
        }
        onChange.run();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "keys", type = List.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "selected", type = String.class)})
    private void showRows() {
        List<String> keys = new ArrayList<>();
        for (Portion portion : portions) {
            keys.add(portion.key());
        }
        String selected = grid.getSelectedItems().stream().findFirst().orElse(null);
        grid.setItems(keys);
        if (selected != null && keys.contains(selected)) {
            grid.select(selected);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = int.class),
            parameters = {@APIParameter(name = "key", type = String.class)})
    private int indexOf(String key) {
        for (int i = 0; i < portions.size(); i++) {
            if (Objects.equals(portions.get(i).key(), key)) {
                return i;
            }
        }
        return -1;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = TextField.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)},
            locals = {@APILocals(name = "field", type = TextField.class)})
    private TextField nameField(Portion portion) {
        TextField field = new TextField();
        field.setValue(portion.name() == null ? "" : portion.name());
        field.setWidthFull();
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.addValueChangeListener(e -> {
            Portion current = current(portion.key());
            if (current != null) {
                replace(current, new Portion(current.key(), e.getValue(), current.grams()));
            }
        });
        return field;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = NumberField.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)},
            locals = {@APILocals(name = "field", type = NumberField.class)})
    private NumberField gramsField(Portion portion) {
        NumberField field = new NumberField();
        field.setValue(portion.grams());
        field.setMin(0);
        field.setWidthFull();
        field.setSuffixComponent(new Span("g"));
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.addValueChangeListener(e -> {
            Portion current = current(portion.key());
            if (current != null) {
                replace(current, new Portion(current.key(), current.name(), e.getValue()));
            }
        });
        return field;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button removeButton(Portion portion) {
        Button button = new Button(VaadinIcon.TRASH.create(), e -> {
            int index = indexOf(portion.key());
            if (index >= 0) {
                portions.remove(index);
                showRows();
                if (getSelected() == null) {
                    onSelect.accept(null);
                }
                onChange.run();
            }
        });
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        button.setTooltipText(loc.getValue(L.LABEL_DELETE));
        return button;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Portion.class),
            parameters = {@APIParameter(name = "key", type = String.class)})
    private Portion current(String key) {
        int index = indexOf(key);
        return index < 0 ? null : portions.get(index);
    }
}
