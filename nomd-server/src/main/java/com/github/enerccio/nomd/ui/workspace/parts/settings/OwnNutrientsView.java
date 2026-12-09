package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/**
 * The nutrients the user tracks for themselves (Settings → Nutrient targets, above the catalog's targets): name, unit
 * and targets, made and changed in a dialog and saved at once. Their values are filled in on the user's foods.
 */
@Configurable
public class OwnNutrientsView {

    @Autowired
    private Localization loc;

    @Autowired
    private OwnNutrientService ownNutrientService;

    private final Grid<OwnNutrient> grid = new Grid<>();

    public Component create() {
        H4 title = new H4(loc.getValue(NM_L.LABEL_OWN_NUTRIENTS));
        Span hint = new Span(loc.getValue(NM_L.MSG_OWN_NUTRIENTS_HINT));
        hint.addClassName(NomdCssStyles.PROFILE_HINT);
        grid.addColumn(OwnNutrient::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        grid.addColumn(n -> n.getUnit().getSymbol()).setHeader(loc.getValue(NM_L.LABEL_UNIT_NAME)).setWidth("5em").setFlexGrow(0);
        grid.addColumn(n -> amount(n.getMinimum())).setHeader(loc.getValue(NM_L.LABEL_MINIMUM)).setWidth("7em").setFlexGrow(0);
        grid.addColumn(n -> amount(n.getMaximum())).setHeader(loc.getValue(NM_L.LABEL_MAXIMUM)).setWidth("7em").setFlexGrow(0);
        grid.addColumn(n -> amount(n.getUpperLimit())).setHeader(loc.getValue(NM_L.LABEL_UPPER_LIMIT)).setWidth("7em")
                .setFlexGrow(0);
        grid.addComponentColumn(this::actions).setWidth("6em").setFlexGrow(0);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
        grid.addClassName(NomdCssStyles.OWN_NUTRIENTS_GRID);
        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_OWN_NUTRIENT), VaadinIcon.PLUS.create(),
                e -> edit(new OwnNutrient()));
        Div layout = new Div(title, hint, grid, add);
        layout.addClassName(NomdCssStyles.OWN_NUTRIENTS);
        load();
        return layout;
    }

    private String amount(Double value) {
        return value == null ? "" : NutrientFormat.format(value, loc.getLocale());
    }

    private Component actions(OwnNutrient nutrient) {
        Button edit = new Button(VaadinIcon.EDIT.create(), e -> edit(nutrient));
        edit.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        edit.setTooltipText(loc.getValue(L.LABEL_EDIT));
        Button remove = new Button(VaadinIcon.TRASH.create(), e -> ConfirmDialog.show(String.format(loc.getLocale(),
                loc.getValue(NM_L.MSG_OWN_NUTRIENT_REMOVE_CONFIRM), nutrient.getName()), () -> remove(nutrient), () -> { }));
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        return new Div(edit, remove);
    }

    private void load() {
        try {
            grid.setItems(ownNutrientService.findOwn());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void remove(OwnNutrient nutrient) {
        try {
            ownNutrientService.remove(nutrient);
            load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The dialog that makes or changes one. */
    private void edit(OwnNutrient nutrient) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(loc.getValue(nutrient.getId() == null ? NM_L.LABEL_ADD_OWN_NUTRIENT : L.LABEL_EDIT));
        TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setValue(nutrient.getName() == null ? "" : nutrient.getName());
        name.setWidthFull();
        name.setMaxLength(80);
        Select<NutrientUnit> unit = new Select<>();
        unit.setLabel(loc.getValue(NM_L.LABEL_UNIT_NAME));
        unit.setItems(List.of(NutrientUnit.G, NutrientUnit.MG, NutrientUnit.UG, NutrientUnit.IU));
        unit.setItemLabelGenerator(NutrientUnit::getSymbol);
        unit.setValue(nutrient.getUnit());
        // the unit of stored values stays: changing it would change what they mean
        unit.setReadOnly(nutrient.getId() != null);
        FormulaField minimum = new FormulaField(loc.getValue(NM_L.LABEL_MINIMUM));
        FormulaField maximum = new FormulaField(loc.getValue(NM_L.LABEL_MAXIMUM));
        FormulaField upper = new FormulaField(loc.getValue(NM_L.LABEL_UPPER_LIMIT));
        minimum.setValue(nutrient.getMinimum());
        maximum.setValue(nutrient.getMaximum());
        upper.setValue(nutrient.getUpperLimit());
        for (FormulaField field : List.of(minimum, maximum, upper)) {
            field.setMin(0);
            field.setClearButtonVisible(true);
        }
        Div targets = new Div(minimum, maximum, upper);
        targets.addClassName(NomdCssStyles.OWN_NUTRIENT_TARGETS);
        Div content = new Div(name, unit, targets);
        content.addClassName(NomdCssStyles.OWN_NUTRIENT_FORM);
        dialog.add(content);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> {
            if (name.getValue().isBlank()) {
                name.setInvalid(true);
                name.setErrorMessage(loc.getValue(NM_L.ERROR_OWN_NUTRIENT_NAME));
                return;
            }
            try {
                nutrient.setName(name.getValue());
                nutrient.setUnit(unit.getValue());
                nutrient.setMinimum(minimum.getValue());
                nutrient.setMaximum(maximum.getValue());
                nutrient.setUpperLimit(upper.getValue());
                ownNutrientService.saveOwn(nutrient);
                dialog.close();
                load();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close());
        dialog.getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        dialog.open();
        name.focus();
    }
}
