package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.html.Div;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The macronutrients of an amount of a food, as two rings side by side: the share of energy of carbohydrates, fat,
 * protein (and alcohol) with their grams, the amount in the middle; and the amount's energy as a part of the user's
 * daily limit. The food's page shows it for 100 g or a portion, the diary's Add food for the amount entered.
 */
@Configurable(preConstruction = true)
public class MacroRings extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private EnergyProfileService energyProfileService;

    private final RingChart macroRing = new RingChart();
    private final RingChart limitRing = new RingChart();
    private final Double dailyLimit;

    public MacroRings() {
        Double limit;
        try {
            limit = energyProfileService.profile().limit();
        } catch (Exception e) {
            limit = null;
        }
        dailyLimit = limit;
        add(macroRing, limitRing);
        addClassName(NomdCssStyles.FOOD_ITEM_RINGS);
    }

    /**
     * Shows an amount.
     *
     * @param values  the food's values per 100 g (per unit of a supplement)
     * @param factor  the amount as a multiple of them
     * @param amount  the amount in the middle of the macronutrients' ring ("100 g")
     * @param caption under it (the portion's name), or {@code null}
     */
    public void show(Map<Nutrient, Double> values, double factor, String amount, String caption) {
        drawMacros(values, factor, amount, caption);
        drawLimit(values, factor);
    }

    private void drawMacros(Map<Nutrient, Double> values, double factor, String amount, String caption) {
        double carbs = value(values, Nutrient.CARBS) * 4 * factor;
        double fat = value(values, Nutrient.FAT) * 9 * factor;
        double protein = value(values, Nutrient.PROTEIN) * 4 * factor;
        double alcohol = value(values, Nutrient.ALCOHOL) * 7 * factor;
        double total = carbs + fat + protein + alcohol;
        List<RingChart.Slice> slices = new ArrayList<>();
        List<String> legend = new ArrayList<>();
        slice(slices, legend, values, NM_L.LABEL_CARBS_SHORT, Nutrient.CARBS, carbs, total, factor,
                RingChart.Color.SERIES_1);
        slice(slices, legend, values, NM_L.LABEL_FAT_SHORT, Nutrient.FAT, fat, total, factor, RingChart.Color.SERIES_2);
        slice(slices, legend, values, NM_L.LABEL_PROTEIN_SHORT, Nutrient.PROTEIN, protein, total, factor,
                RingChart.Color.SERIES_3);
        if (values.get(Nutrient.ALCOHOL) != null && alcohol > 0) {
            slice(slices, legend, values, NM_L.LABEL_ALCOHOL_SHORT, Nutrient.ALCOHOL, alcohol, total, factor,
                    RingChart.Color.SERIES_4);
        }
        macroRing.show(slices, amount, caption, legend);
    }

    private void slice(List<RingChart.Slice> slices, List<String> legend, Map<Nutrient, Double> values, NM_L name,
                       Nutrient nutrient, double kcal, double total, double factor, RingChart.Color color) {
        Locale locale = loc.getLocale();
        slices.add(new RingChart.Slice(loc.getValue(name), kcal, color, true));
        Double grams = values.get(nutrient);
        String share = total > 0 ? Math.round(kcal * 100 / total) + " %" : "–";
        legend.add(loc.getValue(name) + " " + NutrientFormat.format(grams == null ? null : grams * factor, "g", locale)
                + " · " + share);
    }

    private void drawLimit(Map<Nutrient, Double> values, double factor) {
        Locale locale = loc.getLocale();
        Double energy = values.get(Nutrient.ENERGY);
        double kcal = energy == null ? 0 : energy * factor;
        String center = energy == null ? "–" : Math.round(kcal) + " kcal";
        List<RingChart.Slice> slices = new ArrayList<>();
        List<String> legend = new ArrayList<>();
        if (dailyLimit == null || dailyLimit <= 0) {
            limitRing.show(slices, center, loc.getValue(NM_L.MSG_NO_DAILY_LIMIT), legend);
            return;
        }
        double share = kcal / dailyLimit;
        String limitText = Math.round(dailyLimit) + " kcal";
        if (share > 1) {
            slices.add(new RingChart.Slice(loc.getValue(NM_L.LABEL_OF_DAILY_LIMIT), 1, RingChart.Color.CRITICAL, true));
        } else {
            slices.add(new RingChart.Slice(loc.getValue(NM_L.LABEL_OF_DAILY_LIMIT), kcal, RingChart.Color.SERIES_1, true));
            slices.add(new RingChart.Slice(loc.getValue(NM_L.LABEL_REST_OF_DAILY_LIMIT), Math.max(0, dailyLimit - kcal),
                    RingChart.Color.TRACK, false));
        }
        legend.add(String.format(locale, loc.getValue(NM_L.MSG_SHARE_OF_DAILY_LIMIT),
                NutrientFormat.format(share * 100, locale), limitText));
        limitRing.show(slices, center, String.format(locale, "%s %%", NutrientFormat.format(share * 100, locale)), legend);
    }

    private static double value(Map<Nutrient, Double> values, Nutrient nutrient) {
        Double value = values.get(nutrient);
        return value == null ? 0 : value;
    }
}
