package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.Set;

/**
 * The nutrients a label does not show, collapsible: collapsed it lists those the food has a value of, expanded all of
 * them (in catalog order, parts indented under their whole), then the user's own nutrients. Editable, each is a field;
 * the values are kept per 100 g (per unit) in the maps given. A value is shown and typed in the unit the user picked for
 * its nutrient ({@link InputUnit}: mg or µg, IU), switched by the unit beside it and remembered.
 */
@Configurable
@Extendable
public class NutrientDetails extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private SettingService settingService;

    private final boolean editable;
    private final Map<Nutrient, Double> values;
    private final Map<String, Double> ownValues;
    private List<OwnNutrient> own = List.of();
    private UserSetting setting;
    private final Button toggle = new Button();
    private final Span basisSpan = new Span();
    private final Div items = new Div();
    private boolean expanded;
    private Set<Nutrient> excluded = Set.of();
    private double factor = 1;
    private Runnable onChange = () -> { };
    private Consumer<Nutrient> onOpen;

    /** @param values the food's values per 100 g (per unit); changed as the user types when editable */
    public NutrientDetails(boolean editable, Map<Nutrient, Double> values) {
        this(editable, values, new HashMap<>());
    }

    /**
     * @param values    the food's values per 100 g (per unit); changed as the user types when editable
     * @param ownValues its values of the user's own nutrients by their codes, the same way
     */
    public NutrientDetails(boolean editable, Map<Nutrient, Double> values, Map<String, Double> ownValues) {
        this.editable = editable;
        this.values = values;
        this.ownValues = ownValues;
        addClassName(NomdCssStyles.NUTRIENT_DETAILS);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = NutrientDetails.class),
            locals = {@APILocals(name = "header", type = Div.class)})
    public NutrientDetails create() {
        toggle.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        toggle.addClassName(NomdCssStyles.NUTRIENT_DETAILS_TOGGLE);
        toggle.addClickListener(e -> {
            expanded = !expanded;
            render();
        });
        basisSpan.addClassName(NomdCssStyles.NUTRIENT_DETAILS_BASIS);
        Div header = new Div(toggle, basisSpan);
        header.addClassName(NomdCssStyles.NUTRIENT_DETAILS_HEADER);
        items.addClassName(NomdCssStyles.NUTRIENT_DETAILS_ITEMS);
        add(header, items);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /**
     * What a double click on a catalog nutrient's line does (not editable): the diary shows where the nutrient comes
     * from. {@code null} for nothing.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpen", type = Consumer.class)})
    public void setOnOpen(Consumer<Nutrient> onOpen) {
        this.onOpen = onOpen;
    }

    /**
     * Shows the nutrients.
     *
     * @param excluded those the label shows
     * @param factor   what the values are multiplied by for the basis
     * @param basis    what they are per ("per 100 g")
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "excluded", type = Set.class),
                    @APIParameter(name = "factor", type = double.class),
                    @APIParameter(name = "basis", type = String.class)})
    public void show(Set<Nutrient> excluded, double factor, String basis) {
        this.excluded = excluded;
        this.factor = factor;
        basisSpan.setText(basis);
        render();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "nutrient", type = OwnNutrient.class),
                    @APILocals(name = "none", type = Span.class)})
    private void render() {
        items.removeAll();
        int defined = 0;
        // the user's own nutrients and the units picked, before any line is drawn in them
        loadOwn();
        for (Nutrient nutrient : Nutrient.values()) {
            if (excluded.contains(nutrient)) {
                continue;
            }
            boolean known = values.get(nutrient) != null;
            if (known) {
                defined++;
            }
            if (expanded || known) {
                items.add(editable ? field(nutrient) : line(nutrient));
            }
        }
        for (OwnNutrient nutrient : own) {
            boolean known = ownValues.get(nutrient.getCode()) != null;
            if (known) {
                defined++;
            }
            if (expanded || known) {
                items.add(ownItem(nutrient));
            }
        }
        toggle.setIcon((expanded ? VaadinIcon.CHEVRON_DOWN : VaadinIcon.CHEVRON_RIGHT).create());
        toggle.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OTHER_NUTRIENTS), defined));
        if (items.getComponentCount() == 0) {
            Span none = new Span(loc.getValue(NM_L.MSG_NO_OTHER_NUTRIENTS));
            none.addClassName(NomdCssStyles.NUTRIENT_DETAILS_NONE);
            items.add(none);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "line", type = Div.class)})
    private Div line(Nutrient nutrient) {
        Div line = item(nutrient.getCode(), loc.getValue(nutrient.getLabel()), nutrient.getUnit(), depth(nutrient),
                () -> values.get(nutrient), null);
        if (onOpen != null) {
            line.addClassName(NomdCssStyles.NUTRIENT_DETAILS_OPENS);
            line.getElement().setAttribute("title", loc.getValue(NM_L.MSG_NUTRIENT_SOURCES_HINT));
            line.addClickListener(e -> {
                if (e.getClickCount() == 2) {
                    onOpen.accept(nutrient);
                }
            });
        }
        return line;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)})
    private Div field(Nutrient nutrient) {
        return item(nutrient.getCode(), loc.getValue(nutrient.getLabel()), nutrient.getUnit(), depth(nutrient),
                () -> values.get(nutrient), value -> {
                    if (value == null) {
                        values.remove(nutrient);
                    } else {
                        values.put(nutrient, value);
                    }
                });
    }

    /** An own nutrient's line or field (a field on an editable food). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "nutrient", type = OwnNutrient.class)},
            locals = {@APILocals(name = "code", type = String.class)})
    private Div ownItem(OwnNutrient nutrient) {
        String code = nutrient.getCode();
        return item(code, nutrient.getName(), nutrient.getUnit(), 0, () -> ownValues.get(code), !editable ? null
                : value -> {
                    if (value == null) {
                        ownValues.remove(code);
                    } else {
                        ownValues.put(code, value);
                    }
                });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void loadOwn() {
        try {
            own = ownNutrientService.findOwn();
            setting = settingService.getOrCreate(UserSetting.class);
        } catch (Exception e) {
            own = List.of();
        }
    }

    /**
     * A nutrient's line: its name and its value in the unit picked for it, a field when {@code set} is given (it gets
     * the value per 100 g, per unit, in the stored unit; {@code null} for none).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "code", type = String.class),
                    @APIParameter(name = "label", type = String.class),
                    @APIParameter(name = "stored", type = NutrientUnit.class),
                    @APIParameter(name = "depth", type = int.class),
                    @APIParameter(name = "get", type = Supplier.class),
                    @APIParameter(name = "set", type = Consumer.class)},
            locals = {@APILocals(name = "key", type = String.class),
                    @APILocals(name = "units", type = List.class),
                    @APILocals(name = "unit", type = InputUnit.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "line", type = Div.class),
                    @APILocals(name = "value", type = Span.class),
                    @APILocals(name = "field", type = FormulaField.class)})
    private Div item(String code, String label, NutrientUnit stored, int depth, Supplier<Double> get,
                     Consumer<Double> set) {
        String key = setting == null ? null : setting.getInputUnit(code);
        // a value only shown is never in vitamin A's IU (InputUnit.shownIn); a field takes every unit
        List<InputUnit> units = set == null ? InputUnit.shownIn(code, stored) : InputUnit.of(code, stored);
        InputUnit unit = set == null ? InputUnit.findShown(code, stored, key) : InputUnit.find(code, stored, key);
        Span name = new Span(label);
        name.addClassName(NomdCssStyles.NUTRITION_LABEL_NAME);
        Double amount = get.get();
        Div line;
        if (set == null) {
            Span value = new Span(NutrientFormat.format(amount == null ? null : unit.fromStored(amount * factor),
                    unit.symbol(), loc.getLocale()));
            value.addClassName(NomdCssStyles.NUTRITION_LABEL_VALUE);
            line = new Div(name, value);
            if (units.size() > 1) {
                line.add(unitSwitch(code, units, unit));
            }
        } else {
            FormulaField field = new FormulaField();
            field.addThemeName("small");
            field.setMin(0);
            field.setSuffixComponent(units.size() > 1 ? unitSwitch(code, units, unit)
                    : new Span(unit.symbol()));
            field.setValueChangeMode(ValueChangeMode.LAZY);
            field.addClassName(NomdCssStyles.NUTRIENT_DETAILS_FIELD);
            field.setValue(amount == null ? null : NutrientFormat.round(unit.fromStored(amount * factor)));
            field.addValueChangeListener(e -> {
                if (!e.isFromClient()) {
                    return;
                }
                set.accept(e.getValue() == null ? null : unit.toStored(e.getValue()) / factor);
                onChange.run();
            });
            line = new Div(name, field);
        }
        line.addClassNames(NomdCssStyles.NUTRIENT_DETAILS_LINE, NomdCssStyles.NUTRITION_LABEL_INDENT + depth);
        return line;
    }

    /**
     * The unit as a button that opens the nutrient's units to pick one: the pick is remembered for the user, for every
     * food and the diary (a click alone changes nothing).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "code", type = String.class),
                    @APIParameter(name = "units", type = List.class),
                    @APIParameter(name = "current", type = InputUnit.class)},
            locals = {@APILocals(name = "button", type = Button.class),
                    @APILocals(name = "menu", type = ContextMenu.class),
                    @APILocals(name = "choice", type = InputUnit.class),
                    @APILocals(name = "item", type = MenuItem.class)})
    private Button unitSwitch(String code, List<InputUnit> units, InputUnit current) {
        Button button = new Button(current.symbol(), VaadinIcon.CHEVRON_DOWN_SMALL.create());
        button.setIconAfterText(true);
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
        button.addClassName(NomdCssStyles.NUTRIENT_UNIT_SWITCH);
        button.setTooltipText(loc.getValue(NM_L.MSG_UNIT_SWITCH_HINT));
        ContextMenu menu = new ContextMenu(button);
        menu.setOpenOnClick(true);
        for (InputUnit choice : units) {
            MenuItem item = menu.addItem(choice.symbol(), e -> pickUnit(code, units, choice));
            item.setCheckable(true);
            item.setChecked(choice.key().equals(current.key()));
        }
        return button;
    }

    /** Remembers the unit picked for the nutrient (none for the stored one) and shows the values in it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "code", type = String.class),
                    @APIParameter(name = "units", type = List.class),
                    @APIParameter(name = "choice", type = InputUnit.class)},
            locals = {@APILocals(name = "fresh", type = UserSetting.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void pickUnit(String code, List<InputUnit> units, InputUnit choice) {
        try {
            UserSetting fresh = settingService.getOrCreate(UserSetting.class);
            fresh.setInputUnit(code, choice.key().equals(units.getFirst().key()) ? null : choice.key());
            setting = (UserSetting) settingService.save(fresh);
        } catch (Exception e) {
            return;
        }
        render();
    }

    private static int depth(Nutrient nutrient) {
        int depth = 0;
        for (Nutrient p = nutrient.getParent(); p != null && depth < 2; p = p.getParent()) {
            depth++;
        }
        return depth;
    }
}
