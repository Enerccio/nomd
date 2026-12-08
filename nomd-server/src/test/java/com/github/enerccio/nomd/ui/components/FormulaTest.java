package com.github.enerccio.nomd.ui.components;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Numbers typed as calculations. */
class FormulaTest {

    @Test
    void calculationsAreComputedInTheirOrder() {
        assertThat(Formula.evaluate("144/30")).isCloseTo(4.8, within(1e-9));
        assertThat(Formula.evaluate("3*60")).isEqualTo(180.0);
        assertThat(Formula.evaluate(" 2 + 3 * 4 ")).isEqualTo(14.0);
        assertThat(Formula.evaluate("(250-12)/2")).isEqualTo(119.0);
        assertThat(Formula.evaluate("-5+10")).isEqualTo(5.0);
        assertThat(Formula.evaluate("2,5*4")).isEqualTo(10.0);
        assertThat(Formula.evaluate("1.5×2")).isEqualTo(3.0);
        assertThat(Formula.evaluate("9÷3")).isEqualTo(3.0);
        assertThat(Formula.evaluate("42")).isEqualTo(42.0);
        assertThat(Formula.evaluate(".5")).isEqualTo(0.5);
    }

    @Test
    void whatIsNoCalculationIsNoValue() {
        assertThat(Formula.evaluate("")).isNull();
        assertThat(Formula.evaluate("144/")).isNull();
        assertThat(Formula.evaluate("1/0")).isNull();
        assertThat(Formula.evaluate("(1+2")).isNull();
        assertThat(Formula.evaluate("abc")).isNull();
        assertThat(Formula.evaluate("1.2.3")).isNull();
    }

    @Test
    void aCalculationIsToldFromANumberAndShownAsOne() {
        assertThat(Formula.isCalculation("144/30")).isTrue();
        assertThat(Formula.isCalculation("12,5")).isFalse();
        assertThat(Formula.isCalculation("-3")).isFalse();
        assertThat(FormulaField.format(4.8)).isEqualTo("4.8");
        assertThat(FormulaField.format(180.0)).isEqualTo("180");
        assertThat(FormulaField.format(1.0 / 3)).isEqualTo("0.3333");
        assertThat(FormulaField.format(1e7)).isEqualTo("10000000");
    }

    @Test
    void theFieldTakesACalculationAsItsValue() {
        FormulaField field = new FormulaField();
        field.typeForTest("144/30");
        assertThat(field.getValue()).isCloseTo(4.8, within(1e-9));
        assertThat(field.isInvalid()).isFalse();
        field.typeForTest("144/");
        assertThat(field.getValue()).isNull();
        assertThat(field.isInvalid()).isTrue();
        field.setMax(100);
        field.typeForTest("50*3");
        assertThat(field.getValue()).isEqualTo(150.0);
        assertThat(field.isInvalid()).isTrue();
        field.setValue(25.5);
        assertThat(field.isInvalid()).isFalse();
    }
}
