package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelRow;
import com.github.enerccio.nomd.domain.label.LabelStyle;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Entering a food's values by the lines of a label (kJ and kcal for a European one), per 100 g or per the selected
 * portion. The values are kept per 100 g (per unit) in the map given, which the fields change; switching the basis or
 * the portion shows them again.
 */
@Configurable
@Extendable
public class LabelEntry extends Div {

    @Autowired
    private Localization loc;

    private final Map<Nutrient, Double> values;
    private final RadioButtonGroup<Boolean> basis = new RadioButtonGroup<>();
    private final Div fields = new Div();
    private final List<Runnable> refreshers = new ArrayList<>();
    private LabelTemplate template;
    private Portion portion;
    private boolean perUnit;
    private Runnable onChange = () -> { };
    private Consumer<Boolean> onBasisChange = perPortion -> { };
    private boolean showing;
    private boolean carbsWithoutFiber;

    /** @param values the food's values per 100 g (per unit), changed as the user types */
    public LabelEntry(Map<Nutrient, Double> values) {
        this.values = values;
        addClassName(NomdCssStyles.LABEL_ENTRY);
        basis.addThemeVariants(RadioGroupVariant.LUMO_HELPER_ABOVE_FIELD);
        basis.setItems(false, true);
        basis.setValue(false);
        basis.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onBasisChange.accept(Boolean.TRUE.equals(e.getValue()));
            }
            showValues();
        });
        fields.addClassName(NomdCssStyles.LABEL_ENTRY_FIELDS);
        add(basis, fields);
        // Enter goes down the label, the energy's kJ to the fat: kcal follows the kJ
        fields.addAttachListener(e -> JavascriptLibrary.enterMovesToNextRow(fields.getElement(),
                "." + NomdCssStyles.LABEL_ENTRY_LINE, "." + NomdCssStyles.LABEL_ENTRY_FIELD));
    }

    /** Whether the food's carbohydrates are without fiber (a European label's, the fiber unknown): see {@link Carbs}. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isCarbsWithoutFiber() {
        return carbsWithoutFiber;
    }

    /** The food's mark, as saved; the entry changes it as the carbohydrates and the fiber are typed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "carbsWithoutFiber", type = boolean.class)})
    public void setCarbsWithoutFiber(boolean carbsWithoutFiber) {
        this.carbsWithoutFiber = carbsWithoutFiber;
    }

    /** Called after the user changed a value. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Called when the user picks the basis (true: per portion), to remember it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onBasisChange", type = Consumer.class)})
    public void setOnBasisChange(Consumer<Boolean> onBasisChange) {
        this.onBasisChange = onBasisChange;
    }

    /** Whether the values are entered per the portion. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isPerPortion() {
        return Boolean.TRUE.equals(basis.getValue()) && portionUsable();
    }

    /** What the shown values are multiplied by to get the stored ones' basis. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = double.class))
    public double getFactor() {
        return !isPerPortion() ? 1 : perUnit ? portion.unitCount() : portion.grams() / 100.0;
    }

    /**
     * Shows the label's lines.
     *
     * @param perPortion the basis the user prefers
     * @param portion    the selected portion, {@code null} for none
     * @param perUnit    the values are per unit (a supplement): portions of so many units
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "template", type = LabelTemplate.class),
                    @APIParameter(name = "perPortion", type = boolean.class),
                    @APIParameter(name = "portion", type = Portion.class),
                    @APIParameter(name = "perUnit", type = boolean.class)},
            locals = {@APILocals(name = "row", type = LabelRow.class)})
    public void show(LabelTemplate template, boolean perPortion, Portion portion, boolean perUnit) {
        this.template = template;
        this.perUnit = perUnit;
        fields.removeAll();
        refreshers.clear();
        for (LabelRow row : template.rows()) {
            if (Nutrient.ENERGY.getCode().equals(row.item())) {
                energyFields(template.style() == LabelStyle.EUROPE);
            } else {
                itemField(row);
            }
        }
        basis.setValue(perPortion);
        setPortion(portion);
    }

    /** The selected portion changed (or its weight): the fields show their values per it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)})
    public void setPortion(Portion portion) {
        this.portion = portion;
        basis.setItemLabelGenerator(perPortion -> perPortion
                ? (portionUsable() ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_PER_PORTION), portion.name())
                : loc.getValue(NM_L.LABEL_PER_PORTION))
                : loc.getValue(perUnit ? NM_L.LABEL_PER_UNIT : NM_L.LABEL_PER_100_G));
        basis.setItemEnabledProvider(perPortion -> !perPortion || portionUsable());
        basis.setLabel(loc.getValue(NM_L.LABEL_ENTER_VALUES));
        showValues();
    }

    /** Shows the values again (after they changed elsewhere). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "refresher", type = Runnable.class)})
    public void showValues() {
        showing = true;
        try {
            for (Runnable refresher : refreshers) {
                refresher.run();
            }
        } finally {
            showing = false;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    private boolean portionUsable() {
        if (perUnit) {
            // a supplement's portion of units: so many units' values
            return portion != null && portion.isOfUnits();
        }
        return portion != null && portion.grams() != null && portion.grams() > 0;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = LabelRow.class)},
            locals = {@APILocals(name = "item", type = String.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "field", type = FormulaField.class)})
    private void itemField(LabelRow row) {
        String item = row.item();
        Nutrient nutrient = LabelItems.nutrientOf(item);
        // a European label's carbohydrates are without fiber; nomd's are the total (Carbs)
        boolean european = template.style() == LabelStyle.EUROPE;
        FormulaField field = numberField(LabelItems.unitOf(item));
        field.addValueChangeListener(e -> {
            if (showing || !e.isFromClient()) {
                return;
            }
            Double stored = e.getValue() == null ? null : LabelItems.stored(item, e.getValue(), getFactor());
            boolean before = carbsWithoutFiber;
            if (european && nutrient == Nutrient.CARBS) {
                carbsWithoutFiber = Carbs.storeAvailable(values, stored);
            } else if (european && nutrient == Nutrient.FIBER) {
                // the label's carbohydrates stay as shown: the total follows the fiber
                Double available = Carbs.available(values);
                put(nutrient, stored);
                if (available != null) {
                    carbsWithoutFiber = Carbs.storeAvailable(values, available);
                }
            } else {
                put(nutrient, stored);
                if (nutrient == Nutrient.CARBS) {
                    carbsWithoutFiber = false;
                } else if (nutrient == Nutrient.FIBER) {
                    carbsWithoutFiber = Carbs.fiberKnown(values, carbsWithoutFiber);
                    if (before != carbsWithoutFiber) {
                        showValues();
                    }
                }
            }
            changed();
        });
        refreshers.add(() -> field.setValue(shown(european && nutrient == Nutrient.CARBS
                ? scaled(Carbs.available(values)) : LabelItems.value(item, values, getFactor()))));
        fields.add(line(NutrientFormat.itemName(loc, item), row.indent(), field));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class),
                    @APIParameter(name = "value", type = Double.class)})
    private void put(Nutrient nutrient, Double value) {
        if (value == null) {
            values.remove(nutrient);
        } else {
            values.put(nutrient, value);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            parameters = {@APIParameter(name = "value", type = Double.class)})
    private Double scaled(Double value) {
        return value == null ? null : value * getFactor();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "withKj", type = boolean.class)},
            locals = {@APILocals(name = "kcal", type = FormulaField.class),
                    @APILocals(name = "kj", type = FormulaField.class)})
    private void energyFields(boolean withKj) {
        FormulaField kcal = numberField("kcal");
        FormulaField kj = withKj ? numberField("kJ") : null;
        kcal.addValueChangeListener(e -> {
            if (showing || !e.isFromClient()) {
                return;
            }
            setEnergy(e.getValue() == null ? null : e.getValue() / getFactor());
            if (kj != null) {
                kj.setValue(e.getValue() == null ? null : Math.round(e.getValue() * LabelItems.KJ_PER_KCAL) * 1.0);
            }
            changed();
        });
        if (kj != null) {
            kj.addValueChangeListener(e -> {
                if (showing || !e.isFromClient()) {
                    return;
                }
                Double shownKcal = e.getValue() == null ? null : e.getValue() / LabelItems.KJ_PER_KCAL;
                setEnergy(shownKcal == null ? null : shownKcal / getFactor());
                kcal.setValue(shownKcal == null ? null : NutrientFormat.round(shownKcal));
                changed();
            });
        }
        fields.add(kj == null ? line(loc.getValue(NM_L.LABEL_ENERGY), 0, kcal)
                : line(loc.getValue(NM_L.LABEL_ENERGY), 0, kj, kcal));
        refreshers.add(() -> {
            Double value = LabelItems.value(Nutrient.ENERGY.getCode(), values, getFactor());
            kcal.setValue(shown(value));
            if (kj != null) {
                kj.setValue(value == null ? null : Math.round(value * LabelItems.KJ_PER_KCAL) * 1.0);
            }
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "kcal", type = Double.class)})
    private void setEnergy(Double kcal) {
        if (kcal == null) {
            values.remove(Nutrient.ENERGY);
        } else {
            values.put(Nutrient.ENERGY, kcal);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void changed() {
        onChange.run();
    }

    private static Double shown(Double value) {
        return value == null ? null : NutrientFormat.round(value);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = FormulaField.class),
            parameters = {@APIParameter(name = "unit", type = String.class)},
            locals = {@APILocals(name = "field", type = FormulaField.class)})
    private FormulaField numberField(String unit) {
        FormulaField field = new FormulaField();
        field.setMin(0);
        field.setSuffixComponent(new Span(unit));
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.addThemeName("small");
        field.addClassName(NomdCssStyles.LABEL_ENTRY_FIELD);
        return field;
    }

    /** A line of the entry: the name, then its fields. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "indent", type = int.class),
                    @APIParameter(name = "lineFields", type = FormulaField[].class)},
            locals = {@APILocals(name = "nameSpan", type = Span.class),
                    @APILocals(name = "inputs", type = Div.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div line(String name, int indent, FormulaField... lineFields) {
        Span nameSpan = new Span(name);
        nameSpan.addClassName(NomdCssStyles.NUTRITION_LABEL_NAME);
        Div inputs = new Div(lineFields);
        inputs.addClassName(NomdCssStyles.LABEL_ENTRY_INPUTS);
        Div line = new Div(nameSpan, inputs);
        line.addClassNames(NomdCssStyles.LABEL_ENTRY_LINE, NomdCssStyles.NUTRITION_LABEL_INDENT + indent);
        return line;
    }
}
