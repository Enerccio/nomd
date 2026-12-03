package com.github.enerccio.nomd.domain.transfer;

import java.util.List;
import java.util.Map;

/**
 * nomd's file of foods and recipes ({@code FoodsFile.schema.json} in nomd-protocol, the source of truth): what export
 * writes and import reads. Enum values are lower case ({@code "recipe"}, {@code "as_sold"}), nutrients by their code.
 */
public final class FoodsFile {

    public static final String FORMAT = "nomd-foods";
    public static final int VERSION = 1;

    private FoodsFile() {
    }

    public record File(String format, Integer version, String exportedAt, String generator, List<FoodEntry> foods) {
    }

    public record FoodEntry(String id, String name, String kind, String brand, String category, String notes,
                            List<String> aliases, List<String> barcodes, String source, String sourceId,
                            String sourceUrl, String state, String provenance, Double density, String unitName,
                            List<PortionEntry> portions, String defaultPortion, Map<String, Double> nutrients,
                            String valueSource, RecipeEntry recipe) {
    }

    public record PortionEntry(String key, String name, Double grams) {
    }

    public record RecipeEntry(List<IngredientEntry> ingredients, Double cookedWeight, Double servings, String cookedOn,
                              Boolean valuesAsGiven) {
    }

    public record IngredientEntry(FoodRef food, Double amount, String portion, Double grams, String note) {
    }

    /** A food of the same file ({@code ref}) or one on the server ({@code source} and {@code sourceId}). */
    public record FoodRef(String ref, String source, String sourceId) {
    }
}
