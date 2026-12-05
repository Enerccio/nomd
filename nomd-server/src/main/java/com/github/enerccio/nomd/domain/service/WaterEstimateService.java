package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.util.List;
import java.util.Map;

/**
 * The water of foods that have no water value (most branded products: a label does not print it). Two estimates, both
 * shown as such:
 * <ul>
 *     <li><b>By difference</b> ({@link #byDifference}): 100 g minus protein, fat, carbohydrates (total, with fiber),
 *     alcohol and ash (salt where ash is unknown). Never stored: the diary's water bar adds what the stored values lack,
 *     down the recipes to their foods, with a recipe's cooking water (final weight against raw) on top.</li>
 *     <li><b>By the language model</b> ({@code DiaryAssistantService.estimateWater}), confirmed by the user and stored
 *     as the food's water with the value source {@link #AI_VALUE_SOURCE} ({@link #save}); the recipes using the food
 *     are computed again.</li>
 * </ul>
 */
public interface WaterEstimateService {

    /** The value source of a water value the language model estimated and the user confirmed. */
    String AI_VALUE_SOURCE = "ai-estimate";

    /**
     * A food without a water value, reached from the diary or a recipe.
     *
     * @param food         the food (never a recipe or a supplement)
     * @param byDifference its water per 100 g by difference, {@code null} when protein, fat or carbohydrates are unknown
     * @param writable     whether the user may store its water (their own food; a shared one for an administrator)
     */
    record Candidate(Food food, Double byDifference, boolean writable) {
    }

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

    /** The foods without water the entries reach (down the recipes), each once, by name. */
    List<Candidate> candidates(List<DiaryEntry> entries) throws Exception;

    /** The foods without water the food is or reaches (a recipe's ingredients, down to their foods). */
    List<Candidate> candidates(Food food) throws Exception;

    /** The foods without water of everything the user ever logged (down the recipes). */
    List<Candidate> diaryCandidates() throws Exception;

    /** Whether the food is the source of its water value {@link #AI_VALUE_SOURCE}. */
    boolean isEstimated(Food food) throws Exception;

    /**
     * Stores the confirmed water values (grams per 100 g) as estimated by the language model, then the recipes using
     * the foods are computed again. Returns how many recipes were computed.
     */
    int save(Map<Food, Double> water) throws Exception;
}
