package com.github.enerccio.nomd.ui.components;

import com.github.enerccio.nomd.domain.collections.HeightUnit;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.customfield.CustomField;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.github.enerccio.nomd.ui.components.FormulaField;

import java.util.function.Function;

/**
 * A height with its unit picked at the end of the field: centimetres, or feet and inches. The value is always in
 * centimetres; switching the unit converts what is shown.
 */
public class HeightField extends CustomField<Double> {

    private final FormulaField cm = new FormulaField();
    private final IntegerField feet = new IntegerField();
    private final FormulaField inches = new FormulaField();
    private final Select<HeightUnit> unit = new Select<>();

    public HeightField(String label, Function<HeightUnit, String> unitLabel, String feetSuffix, String inchesSuffix) {
        setLabel(label);
        addClassName(NomdCssStyles.UNIT_FIELD);
        cm.setMin(0);
        cm.addClassName(NomdCssStyles.UNIT_FIELD_NUMBER);
        feet.setMin(0);
        feet.setSuffixComponent(new Span(feetSuffix));
        feet.addClassName(NomdCssStyles.UNIT_FIELD_NUMBER);
        inches.setMin(0);
        inches.setMax(11.9);
        inches.setSuffixComponent(new Span(inchesSuffix));
        inches.addClassName(NomdCssStyles.UNIT_FIELD_NUMBER);
        unit.setItems(HeightUnit.values());
        unit.setItemLabelGenerator(unitLabel::apply);
        unit.setValue(HeightUnit.CM);
        unit.addClassName(NomdCssStyles.UNIT_FIELD_UNIT);
        unit.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getOldValue() != null) {
                // the fields of the old unit still hold the height
                Double value = e.getOldValue() == HeightUnit.FEET ? fromFeet() : cm.getValue();
                show(value);
            }
            showUnit();
        });
        add(cm, feet, inches, unit);
        showUnit();
    }

    /** The unit shown, never {@code null}. */
    public HeightUnit getUnit() {
        return unit.getValue() == null ? HeightUnit.CM : unit.getValue();
    }

    /** Shows the unit, converting what is shown. */
    public void setUnit(HeightUnit value) {
        Double height = getValue();
        unit.setValue(value == null ? HeightUnit.CM : value);
        showUnit();
        setPresentationValue(height);
    }

    private void showUnit() {
        boolean inFeet = getUnit() == HeightUnit.FEET;
        cm.setVisible(!inFeet);
        feet.setVisible(inFeet);
        inches.setVisible(inFeet);
    }

    @Override
    protected Double generateModelValue() {
        return getUnit() == HeightUnit.FEET ? fromFeet() : cm.getValue();
    }

    @Override
    protected void setPresentationValue(Double value) {
        show(value);
    }

    private void show(Double value) {
        if (value == null) {
            cm.setValue(null);
            feet.setValue(null);
            inches.setValue(null);
            return;
        }
        cm.setValue(Math.round(value * 10) / 10.0);
        double totalInches = value / HeightUnit.CM_PER_INCH;
        int wholeFeet = (int) Math.floor(totalInches / 12);
        double rest = Math.round((totalInches - wholeFeet * 12) * 10) / 10.0;
        if (rest >= 12) {
            wholeFeet++;
            rest = 0;
        }
        feet.setValue(wholeFeet);
        inches.setValue(rest);
    }

    private Double fromFeet() {
        if (feet.getValue() == null) {
            return null;
        }
        return (feet.getValue() * 12 + (inches.getValue() == null ? 0 : inches.getValue())) * HeightUnit.CM_PER_INCH;
    }
}
