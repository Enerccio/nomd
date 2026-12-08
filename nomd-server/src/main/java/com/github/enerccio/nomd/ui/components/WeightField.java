package com.github.enerccio.nomd.ui.components;

import com.github.enerccio.nomd.domain.collections.WeightUnit;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.customfield.CustomField;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A weight with its unit picked at the end of the field. The value is always in kilograms; switching the unit converts
 * the number shown.
 */
public class WeightField extends CustomField<Double> {

    private final FormulaField number = new FormulaField();
    private final Select<WeightUnit> unit = new Select<>();
    private Consumer<WeightUnit> unitListener = u -> { };

    public WeightField(String label, Function<WeightUnit, String> unitLabel) {
        setLabel(label);
        addClassName(NomdCssStyles.UNIT_FIELD);
        number.setMin(0);
        number.addClassName(NomdCssStyles.UNIT_FIELD_NUMBER);
        unit.setItems(WeightUnit.values());
        unit.setItemLabelGenerator(unitLabel::apply);
        unit.setValue(WeightUnit.KG);
        unit.addClassName(NomdCssStyles.UNIT_FIELD_UNIT);
        unit.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getOldValue() != null && e.getValue() != null && number.getValue() != null) {
                number.setValue(round(e.getValue().fromKilograms(e.getOldValue().toKilograms(number.getValue()))));
            }
            unitListener.accept(e.getValue());
        });
        add(number, unit);
    }

    /** The unit shown, never {@code null}. */
    public WeightUnit getUnit() {
        return unit.getValue() == null ? WeightUnit.KG : unit.getValue();
    }

    /** Shows the unit, converting the number shown. */
    public void setUnit(WeightUnit value) {
        Double kg = getValue();
        unit.setValue(value == null ? WeightUnit.KG : value);
        setPresentationValue(kg);
    }

    /** Called when the unit changes (after the number is converted). */
    public void setUnitListener(Consumer<WeightUnit> listener) {
        this.unitListener = listener;
    }

    @Override
    protected Double generateModelValue() {
        return number.getValue() == null ? null : getUnit().toKilograms(number.getValue());
    }

    @Override
    protected void setPresentationValue(Double kg) {
        number.setValue(kg == null ? null : round(getUnit().fromKilograms(kg)));
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
