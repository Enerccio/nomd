package com.github.enerccio.nomd.ui.components;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.loc.NM_L;
import com.vaadin.flow.component.AbstractCompositeField;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.HasAriaLabel;
import com.vaadin.flow.component.HasHelper;
import com.vaadin.flow.component.HasLabel;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.HasTheme;
import com.vaadin.flow.component.HasValidation;
import com.vaadin.flow.component.shared.HasPrefix;
import com.vaadin.flow.component.shared.HasSuffix;
import com.vaadin.flow.component.shared.HasTooltip;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A number field that also takes a calculation ({@link Formula}): {@code 144/30} or {@code 3*60} is its value once the
 * field is left, and then shows as the number. In place of Vaadin's {@code NumberField} (whose browser input takes only
 * a number): the same calls for label, helper, prefix and suffix, theme variants, minimum and maximum (outside them the
 * field is invalid) and the value change mode. A text that is no number nor calculation makes the value empty and the
 * field invalid.
 */
@Configurable
public class FormulaField extends AbstractCompositeField<TextField, FormulaField, Double>
        implements HasSize, HasStyle, HasLabel, HasHelper, HasValidation, HasPrefix, HasSuffix, HasTooltip,
        HasAriaLabel, HasTheme, Focusable<FormulaField> {

    /** The decimals a computed value shows with. */
    private static final int SHOWN_DECIMALS = 4;

    @Autowired
    private Localization loc;

    private Double min;
    private Double max;
    private boolean writing;
    private boolean unparsable;

    public FormulaField() {
        super(null);
        TextField input = getContent();
        input.addValueChangeListener(event -> {
            if (!writing) {
                read(event.getValue(), event.isFromClient());
            }
        });
        // a calculation shows as its result once the field is left
        input.addBlurListener(event -> {
            if (!unparsable && Formula.isCalculation(input.getValue()) && getValue() != null) {
                show(getValue());
            }
        });
    }

    public FormulaField(String label) {
        this();
        setLabel(label);
    }

    @Override
    protected TextField initContent() {
        return new TextField();
    }

    private void read(String text, boolean fromClient) {
        Double value = Formula.evaluate(text);
        unparsable = value == null && text != null && !text.isBlank();
        setModelValue(value, fromClient);
        validate();
    }

    @Override
    protected void setPresentationValue(Double value) {
        unparsable = false;
        show(value);
        validate();
    }

    private void show(Double value) {
        writing = true;
        try {
            getContent().setValue(value == null ? "" : format(value));
        } finally {
            writing = false;
        }
    }

    /** A number as the field shows it: no exponent, no trailing zeros, at most {@value #SHOWN_DECIMALS} decimals. */
    static String format(double value) {
        BigDecimal number = BigDecimal.valueOf(value);
        if (number.scale() > SHOWN_DECIMALS) {
            number = number.setScale(SHOWN_DECIMALS, RoundingMode.HALF_UP);
        }
        number = number.stripTrailingZeros();
        return number.scale() < 0 ? number.setScale(0).toPlainString() : number.toPlainString();
    }

    private void validate() {
        Double value = getValue();
        boolean outside = value != null && (min != null && value < min || max != null && value > max);
        getContent().setInvalid(unparsable || outside);
        if (unparsable && loc != null) {
            getContent().setErrorMessage(loc.getValue(NM_L.ERROR_NOT_A_NUMBER));
        }
    }

    /** The typed text that is neither a number nor a calculation. */
    public boolean isUnparsable() {
        return unparsable;
    }

    public void setMin(double min) {
        this.min = min;
        validate();
    }

    public void setMax(double max) {
        this.max = max;
        validate();
    }

    /** Kept for the calls of a number field; a calculation needs no step. */
    public void setStep(double step) {
    }

    /** Kept for the calls of a number field: the field has no step buttons. */
    public void setStepButtonsVisible(boolean visible) {
    }

    public void setPlaceholder(String placeholder) {
        getContent().setPlaceholder(placeholder);
    }

    public void setValueChangeMode(ValueChangeMode mode) {
        getContent().setValueChangeMode(mode);
    }

    public void setValueChangeTimeout(int timeout) {
        getContent().setValueChangeTimeout(timeout);
    }

    public void setAutoselect(boolean autoselect) {
        getContent().setAutoselect(autoselect);
    }

    public void setClearButtonVisible(boolean visible) {
        getContent().setClearButtonVisible(visible);
    }

    public void addThemeVariants(TextFieldVariant... variants) {
        getContent().addThemeVariants(variants);
    }

    public void removeThemeVariants(TextFieldVariant... variants) {
        getContent().removeThemeVariants(variants);
    }

    @Override
    public void setErrorMessage(String errorMessage) {
        getContent().setErrorMessage(errorMessage);
    }

    @Override
    public String getErrorMessage() {
        return getContent().getErrorMessage();
    }

    @Override
    public void setInvalid(boolean invalid) {
        getContent().setInvalid(invalid || unparsable);
    }

    @Override
    public boolean isInvalid() {
        return getContent().isInvalid();
    }

    @Override
    public void setReadOnly(boolean readOnly) {
        super.setReadOnly(readOnly);
        getContent().setReadOnly(readOnly);
    }

    @Override
    public void setRequiredIndicatorVisible(boolean visible) {
        super.setRequiredIndicatorVisible(visible);
        getContent().setRequiredIndicatorVisible(visible);
    }

    /** Sets the text as if the user typed it (tests). */
    void typeForTest(String text) {
        getContent().setValue(text);
        read(text, true);
    }
}
