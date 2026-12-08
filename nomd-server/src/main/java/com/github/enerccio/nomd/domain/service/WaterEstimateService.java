package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;

import java.util.List;
import java.util.Map;

/**
 * The water of foods that have no water value (most branded products: a label does not print it). Two estimates, both
 * shown as such:
 * <ul>
 *     <li><b>By difference</b> ({@link #byDifference}): 100 g minus protein, fat, carbohydrates (total, with fiber),
 *     alcohol and ash (salt where ash is unknown). Never stored: the diary's water bar adds what the stored values lack,
 *     down the recipes to their foods, with a recipe's cooking water (final weight against raw) on top.</li>
 *     <li><b>By the language model</b>, with the other estimable values ({@link NutrientEstimateService}), confirmed by
 *     the user and stored as the food's water.</li>
 * </ul>
 */
public interface WaterEstimateService {

    /**
     * Water per 100 g by difference: 100 − protein − fat − carbohydrates − alcohol − ash (the salt, sodium × 2.5,
     * where ash is unknown), within 0 and 100; {@code null} when protein, fat or carbohydrates are unknown.
     */
    static Double byDifference(Map<Nutrient, Double> values) {
        Double protein = values.get(Nutrient.PROTEIN);
        Double fat = values.get(Nutrient.FAT);
        Double carbs = values.get(Nutrient.CARBS);
        if (protein == null || fat == null || carbs == null) {
            return null;
        }
        Double ash = values.get(Nutrient.ASH);
        if (ash == null) {
            Double sodium = values.get(Nutrient.SODIUM);
            ash = sodium == null ? 0 : sodium * 2.5 / 1000;
        }
        double water = 100 - protein - fat - carbs - values.getOrDefault(Nutrient.ALCOHOL, 0.0) - ash;
        return Math.max(0, Math.min(100, water));
    }

    /**
     * The grams of water the entries' stored values lack: each food without a water value by difference, a recipe from
     * its ingredients (down to their foods) with its cooking water, against the water the recipe has stored.
     */
    double missingWater(List<DiaryEntry> entries) throws Exception;

    /** As {@link #missingWater}, for the entries of several days: day → grams (days with none missing are left out). */
    Map<java.time.LocalDate, Double> missingWaterByDay(List<DiaryEntry> entries) throws Exception;

    /**
     * The water a day's food brings, ml (a gram of water is about a millilitre): {@code food} from the values of the
     * day's totals, {@code estimated} what foods without a water value bring by difference ({@link #missingWater}). With
     * the water drunk it is the whole the diary's water bar shows.
     */
    record InFood(double food, double estimated) {

        /** Both together. */
        public double total() {
            return food + estimated;
        }
    }

    /** The water in the current user's food of the day. */
    InFood inFood(java.time.LocalDate day) throws Exception;
}
