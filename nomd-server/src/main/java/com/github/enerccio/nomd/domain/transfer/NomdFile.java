package com.github.enerccio.nomd.domain.transfer;

import java.util.List;
import java.util.Map;

/**
 * nomd's data file ({@code NomdFile.schema.json} in nomd-protocol, the source of truth): what export writes and import
 * reads. Every section is optional. Enum values are lower case ({@code "recipe"}, {@code "as_sold"}), nutrients by their
 * code.
 */
public final class NomdFile {

    public static final String FORMAT = "nomd";
    public static final int VERSION = 1;

    private NomdFile() {
    }

    public record File(String format, Integer version, String exportedAt, String generator, List<FoodEntry> foods,
                       List<DayEntry> diary, List<BiometricEntry> biometrics, List<ExerciseEntry> exercise,
                       List<TargetEntry> targets) {
    }

    public record FoodEntry(String id, String name, String kind, String brand, String category, String notes,
                            List<String> aliases, List<String> barcodes, String source, String sourceId,
                            String sourceUrl, String state, String provenance, Double density, String unitName,
                            List<PortionEntry> portions, String defaultPortion, Map<String, Double> nutrients,
                            String valueSource, RecipeEntry recipe, String aiDescription, Double unitGrams) {
    }

    public record PortionEntry(String key, String name, Double grams, Double servings, Double units) {

        public PortionEntry(String key, String name, Double grams) {
            this(key, name, grams, null, null);
        }
    }

    public record RecipeEntry(List<IngredientEntry> ingredients, Double cookedWeight, Double servings, String cookedOn,
                              Boolean valuesAsGiven, FryingEntry frying) {
    }

    /** A deep-fried recipe's oil weights; its oil is the ingredient marked {@code frying}. */
    public record FryingEntry(Double before, Double after, Double crumbs, Double loss, String note) {
    }

    public record IngredientEntry(FoodRef food, Double amount, String portion, Double grams, String note, Boolean frying) {
    }

    /** A food of the same file ({@code ref}) or one on the server ({@code source} and {@code sourceId}). */
    public record FoodRef(String ref, String source, String sourceId) {
    }

    public record DayEntry(String day, Boolean completed, String note, List<DiaryItem> entries) {
    }

    /**
     * {@code planned}: logged ahead, not eaten yet ({@code null}: eaten); {@code bundle}: the key of the user's group of
     * foods in the meal (the items of a day with the same key are one group), {@code bundleName} its name.
     */
    public record DiaryItem(FoodRef food, Double amount, String portion, Double grams, String unitLabel, String time,
                            String meal, String phrase, Origin origin, Boolean planned, String bundle,
                            String bundleName) {
    }

    /** What an entry was in the program it came from. */
    public record Origin(String name, String id) {
    }

    public record BiometricEntry(String metric, String at, Double value, String unit, String origin) {
    }

    public record ExerciseEntry(String day, String name, Double minutes, Double energy, String origin) {
    }

    public record TargetEntry(String nutrient, Double minimum, Double maximum, Double upperLimit) {
    }
}
