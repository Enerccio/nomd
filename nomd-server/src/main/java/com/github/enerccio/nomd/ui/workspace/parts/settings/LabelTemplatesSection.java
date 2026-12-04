package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelRow;
import com.github.enerccio.nomd.domain.label.LabelStyle;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.domain.label.LabelTemplates;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.components.food.NutritionLabel;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The nutrition labels the foods are shown and entered by (Settings → Nutrition labels): the built-in USA and Europe
 * ones, which the user may change and reset, and the user's own. A label is its lines in order, each a nutrient (or
 * salt) and how deep it is indented, and how it is drawn; a preview shows it.
 */
@Configurable
@Extendable
public class LabelTemplatesSection {

    @Autowired
    private Localization loc;

    private final List<LabelTemplate> templates = new ArrayList<>();
    private Select<String> templateSelect;
    private Button deleteButton;
    private Button resetButton;
    private TextField nameField;
    private Select<LabelStyle> styleSelect;
    private Div rowsLayout;
    private NutritionLabel preview;
    private Runnable onChange = () -> { };
    private boolean loading;

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "newButton", type = Button.class),
                    @APILocals(name = "top", type = Div.class),
                    @APILocals(name = "properties", type = Div.class),
                    @APILocals(name = "addRow", type = Button.class),
                    @APILocals(name = "editor", type = Div.class),
                    @APILocals(name = "body", type = Div.class),
                    @APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() {
        templateSelect = new Select<>();
        templateSelect.setLabel(loc.getValue(NM_L.LABEL_NUTRITION_LABEL));
        templateSelect.setItemLabelGenerator(key -> {
            LabelTemplate template = find(key);
            return template == null ? "" : NutrientFormat.templateName(loc, template);
        });
        templateSelect.addValueChangeListener(e -> showSelected());
        Button newButton = new Button(loc.getValue(NM_L.LABEL_NEW_NUTRITION_LABEL), VaadinIcon.PLUS.create(),
                e -> addTemplate());
        deleteButton = new Button(loc.getValue(L.LABEL_DELETE), VaadinIcon.TRASH.create(), e -> deleteTemplate());
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        resetButton = new Button(loc.getValue(L.LABEL_RESET_TO_DEFAULT), VaadinIcon.REFRESH.create(),
                e -> resetTemplate());
        Div top = new Div(templateSelect, newButton, deleteButton, resetButton);
        top.addClassName(NomdCssStyles.LABEL_TEMPLATES_TOP);

        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setValueChangeMode(ValueChangeMode.LAZY);
        nameField.addValueChangeListener(e -> {
            if (!loading && e.isFromClient()) {
                update(selected().withName(e.getValue().trim()));
                // the select shows the new name
                String key = templateSelect.getValue();
                loading = true;
                try {
                    templateSelect.setItems(keys());
                    templateSelect.setValue(key);
                } finally {
                    loading = false;
                }
            }
        });
        styleSelect = new Select<>();
        styleSelect.setLabel(loc.getValue(NM_L.LABEL_LABEL_STYLE));
        styleSelect.setItems(LabelStyle.values());
        styleSelect.setItemLabelGenerator(style -> loc.getValue(style.getLabel()));
        styleSelect.addValueChangeListener(e -> {
            if (!loading && e.isFromClient() && e.getValue() != null) {
                update(selected().withStyle(e.getValue()));
            }
        });
        Div properties = new Div(nameField, styleSelect);
        properties.addClassName(NomdCssStyles.LABEL_TEMPLATES_PROPERTIES);

        rowsLayout = new Div();
        rowsLayout.addClassName(NomdCssStyles.LABEL_TEMPLATES_ROWS);
        Button addRow = new Button(loc.getValue(NM_L.LABEL_ADD_LINE), VaadinIcon.PLUS.create(), e -> addRow());
        addRow.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Div editor = new Div(properties, rowsLayout, addRow);
        editor.addClassName(NomdCssStyles.LABEL_TEMPLATES_EDITOR);
        preview = new NutritionLabel();
        Div body = new Div(editor, preview);
        body.addClassName(NomdCssStyles.LABEL_TEMPLATES_BODY);

        Span hint = new Span(loc.getValue(NM_L.MSG_LABEL_TEMPLATES_HINT));
        hint.addClassName(NomdCssStyles.PROFILE_HINT);
        Div layout = new Div(hint, top, body);
        layout.addClassName(NomdCssStyles.LABEL_TEMPLATES);
        return layout;
    }

    /** Called after the user changed a label. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "key", type = String.class)})
    public void load(UserSetting setting) {
        String key = templateSelect.getValue();
        templates.clear();
        templates.addAll(setting.getLabelTemplates());
        loading = true;
        try {
            templateSelect.setItems(keys());
            templateSelect.setValue(find(key) != null ? key : setting.getLabelTemplate().key());
        } finally {
            loading = false;
        }
        showSelected();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)})
    public void apply(UserSetting setting) {
        setting.setLabelTemplates(templates);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "template", type = LabelTemplate.class)})
    private void showSelected() {
        LabelTemplate template = selected();
        if (template == null) {
            return;
        }
        boolean before = loading;
        loading = true;
        try {
            nameField.setValue(template.name() == null ? NutrientFormat.templateName(loc, template) : template.name());
            nameField.setReadOnly(template.isBuiltIn());
            styleSelect.setValue(template.style());
            styleSelect.setReadOnly(template.isBuiltIn());
            deleteButton.setEnabled(!template.isBuiltIn());
            resetButton.setEnabled(template.isBuiltIn() && !template.equals(LabelTemplates.defaultOf(template.key())));
        } finally {
            loading = before;
        }
        showRows();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "template", type = LabelTemplate.class)})
    private void showRows() {
        LabelTemplate template = selected();
        rowsLayout.removeAll();
        for (int i = 0; i < template.rows().size(); i++) {
            rowsLayout.add(rowLine(template, i));
        }
        preview.show(template, Map.of(), 1, loc.getValue(NM_L.LABEL_PER_100_G));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "template", type = LabelTemplate.class),
                    @APIParameter(name = "index", type = int.class)},
            locals = {@APILocals(name = "row", type = LabelRow.class),
                    @APILocals(name = "item", type = ComboBox.class),
                    @APILocals(name = "outdent", type = Button.class),
                    @APILocals(name = "indent", type = Button.class),
                    @APILocals(name = "up", type = Button.class),
                    @APILocals(name = "down", type = Button.class),
                    @APILocals(name = "remove", type = Button.class),
                    @APILocals(name = "line", type = Div.class)})
    private Component rowLine(LabelTemplate template, int index) {
        LabelRow row = template.rows().get(index);
        ComboBox<String> item = new ComboBox<>();
        item.setItems(LabelItems.all());
        item.setItemLabelGenerator(code -> NutrientFormat.itemName(loc, code));
        item.setValue(row.item());
        item.addClassName(NomdCssStyles.LABEL_TEMPLATES_ITEM);
        item.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                setRow(index, new LabelRow(e.getValue(), row.indent()));
            }
        });
        Button outdent = small(VaadinIcon.ANGLE_LEFT, NM_L.LABEL_OUTDENT, () -> setRow(index,
                new LabelRow(row.item(), row.indent() - 1)));
        outdent.setEnabled(row.indent() > 0);
        Button indent = small(VaadinIcon.ANGLE_RIGHT, NM_L.LABEL_INDENT, () -> setRow(index,
                new LabelRow(row.item(), row.indent() + 1)));
        indent.setEnabled(row.indent() < LabelRow.MAX_INDENT);
        Button up = small(VaadinIcon.ARROW_UP, null, () -> move(index, -1));
        up.setTooltipText(loc.getValue(L.LABEL_MOVE_UP));
        up.setEnabled(index > 0);
        Button down = small(VaadinIcon.ARROW_DOWN, null, () -> move(index, 1));
        down.setTooltipText(loc.getValue(L.LABEL_MOVE_DOWN));
        down.setEnabled(index < template.rows().size() - 1);
        Button remove = small(VaadinIcon.TRASH, null, () -> removeRow(index));
        remove.setTooltipText(loc.getValue(L.LABEL_DELETE));
        remove.addThemeVariants(ButtonVariant.LUMO_ERROR);
        Div line = new Div(item, outdent, indent, up, down, remove);
        line.addClassNames(NomdCssStyles.LABEL_TEMPLATES_ROW, NomdCssStyles.NUTRITION_LABEL_INDENT + row.indent());
        return line;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "icon", type = VaadinIcon.class),
                    @APIParameter(name = "tooltip", type = NM_L.class),
                    @APIParameter(name = "action", type = Runnable.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button small(VaadinIcon icon, NM_L tooltip, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        if (tooltip != null) {
            button.setTooltipText(loc.getValue(tooltip));
        }
        return button;
    }

    // --- changes ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "index", type = int.class),
                    @APIParameter(name = "row", type = LabelRow.class)},
            locals = {@APILocals(name = "rows", type = List.class)})
    private void setRow(int index, LabelRow row) {
        List<LabelRow> rows = new ArrayList<>(selected().rows());
        rows.set(index, row);
        update(selected().withRows(rows));
        showSelected();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "index", type = int.class),
                    @APIParameter(name = "by", type = int.class)},
            locals = {@APILocals(name = "rows", type = List.class)})
    private void move(int index, int by) {
        List<LabelRow> rows = new ArrayList<>(selected().rows());
        rows.add(index + by, rows.remove(index));
        update(selected().withRows(rows));
        showSelected();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "index", type = int.class)},
            locals = {@APILocals(name = "rows", type = List.class)})
    private void removeRow(int index) {
        List<LabelRow> rows = new ArrayList<>(selected().rows());
        rows.remove(index);
        update(selected().withRows(rows));
        showSelected();
    }

    /** A new line at the end: the first nutrient the label does not have yet. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "rows", type = List.class),
                    @APILocals(name = "item", type = String.class)})
    private void addRow() {
        List<LabelRow> rows = new ArrayList<>(selected().rows());
        String item = LabelItems.all().stream()
                .filter(code -> rows.stream().noneMatch(r -> r.item().equals(code)))
                .findFirst().orElse(LabelItems.all().getFirst());
        rows.add(new LabelRow(item, 0));
        update(selected().withRows(rows));
        showSelected();
    }

    /** A new label of the user's, a copy of the one shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "base", type = LabelTemplate.class),
                    @APILocals(name = "template", type = LabelTemplate.class)})
    private void addTemplate() {
        LabelTemplate base = selected();
        LabelTemplate template = new LabelTemplate("custom-" + UUID.randomUUID(),
                loc.getValue(NM_L.LABEL_NEW_NUTRITION_LABEL), base.style(), base.rows());
        templates.add(template);
        loading = true;
        try {
            templateSelect.setItems(keys());
            templateSelect.setValue(template.key());
        } finally {
            loading = false;
        }
        showSelected();
        onChange.run();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "template", type = LabelTemplate.class)})
    private void deleteTemplate() {
        LabelTemplate template = selected();
        if (template == null || template.isBuiltIn()) {
            return;
        }
        templates.remove(template);
        loading = true;
        try {
            templateSelect.setItems(keys());
            templateSelect.setValue(templates.getFirst().key());
        } finally {
            loading = false;
        }
        showSelected();
        onChange.run();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "template", type = LabelTemplate.class)})
    private void resetTemplate() {
        LabelTemplate template = selected();
        if (template != null && template.isBuiltIn()) {
            update(LabelTemplates.defaultOf(template.key()));
            showSelected();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "template", type = LabelTemplate.class)})
    private void update(LabelTemplate template) {
        for (int i = 0; i < templates.size(); i++) {
            if (templates.get(i).key().equals(template.key())) {
                templates.set(i, template);
            }
        }
        onChange.run();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LabelTemplate.class))
    private LabelTemplate selected() {
        return find(templateSelect.getValue());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LabelTemplate.class),
            parameters = {@APIParameter(name = "key", type = String.class)},
            locals = {@APILocals(name = "template", type = LabelTemplate.class)})
    private LabelTemplate find(String key) {
        for (LabelTemplate template : templates) {
            if (Objects.equals(template.key(), key)) {
                return template;
            }
        }
        return null;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "keys", type = List.class),
                    @APILocals(name = "template", type = LabelTemplate.class)})
    private List<String> keys() {
        List<String> keys = new ArrayList<>();
        for (LabelTemplate template : templates) {
            keys.add(template.key());
        }
        return keys;
    }
}
