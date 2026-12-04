package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.llm.commons.loc.Localization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Numbers of nutrients as a label shows them: fewer decimals the bigger they are. */
public final class NutrientFormat {

    private NutrientFormat() {
    }

    /** The value rounded for showing: whole above 100, one decimal above 10, else two. */
    public static double round(double value) {
        double abs = Math.abs(value);
        int scale = abs >= 100 ? 0 : abs >= 10 ? 1 : 2;
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    /** The value rounded and in the user's format, without trailing zeros. */
    public static String format(double value, Locale locale) {
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(2);
        format.setGroupingUsed(true);
        return format.format(round(value));
    }

    /** "12.5 g", or the dash of an unknown value. */
    public static String format(Double value, String unit, Locale locale) {
        return value == null ? "–" : format(value, locale) + " " + unit;
    }

    /** The name of a label template: the user's, or the localized one of a built-in label. */
    public static String templateName(Localization loc, LabelTemplate template) {
        if (template.name() != null && !template.name().isBlank()) {
            return template.name();
        }
        return loc.getValue(template.style().getLabel());
    }

    /** The name of a label's item: the nutrient's, or salt. */
    public static String itemName(Localization loc, String item) {
        if (LabelItems.SALT.equals(item)) {
            return loc.getValue(NM_L.LABEL_SALT);
        }
        Nutrient nutrient = Nutrient.ofCode(item);
        return nutrient == null ? item : loc.getValue(nutrient.getLabel());
    }
}
