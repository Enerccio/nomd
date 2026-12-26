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
                       List<TargetEntry> targets, Inventory inventory) {
    }

    /**
     * What is at home: the places and the lots of food; the confirmed receipts, the foods remembered for the texts
     * shops print on them and for the foods recipes name, and what was cooked.
     */
    public record Inventory(List<PlaceEntry> places, List<StockEntry> items, List<ReceiptEntry> receipts,
                            List<ReceiptTextEntry> receiptTexts, List<StandInEntry> standIns,
                            List<CookingEntry> cookings, List<PlannedEntry> planned, List<ShoppingEntry> shopping) {
    }

    /**
     * A recipe to be cooked: so many ({@code amount}) of the portion, or of the whole recipe; without a {@code day}: some day.
     * {@code shopping}: what it lacks is on the shopping list. A cooked one has the id of its {@code cooking}.
     */
    public record PlannedEntry(String id, FoodRef recipe, String day, Double share, Double amount, String portion,
                               Boolean shopping, String cooking) {
    }

    /**
     * Something to buy: a food or words; {@code origin}: hand, ran_out or plan. {@code own}: the user changed what planned
     * recipes had put there; {@code dismissed}: they took it off for these {@code plans} (ids in {@code planned}). What is in
     * a basket is written with the food at home, not here.
     */
    public record ShoppingEntry(String id, FoodRef food, String text, String unit, Double amount, Double size,
                                String origin, Boolean own, Boolean notFood, Boolean dismissed, List<String> plans,
                                FoodRef need) {
    }

    /** The food at home that stands for the food recipes name. */
    public record StandInEntry(FoodRef food, FoodRef atHome) {
    }

    /**
     * A recipe cooked: so many ({@code amount}) of the portion, or of the whole recipe ({@code share} of it in all), and what
     * it took from the lots. Without the storages of cooked food, which are not in the file.
     */
    public record CookingEntry(String id, FoodRef recipe, String name, String day, Double share, Double amount,
                               String portion, List<StockTaken> taken) {
    }

    /** A confirmed receipt, without its photos; {@code day} as printed, {@code time} "HH:mm". */
    public record ReceiptEntry(String id, String shop, String day, String time, Double total, Double discount,
                               String currency, List<ReceiptLineEntry> lines) {
    }

    /** {@code price}: of the whole line, after its {@code discount}; {@code out}: it was left out. */
    public record ReceiptLineEntry(String text, String name, String kind, FoodRef food, String unit, Double amount,
                                   Double size, Double price, Double discount, Boolean out) {
    }

    /** The food a shop means by the text on its receipts, and the grams of its package. */
    public record ReceiptTextEntry(String shop, String text, FoodRef food, Double size) {
    }

    /** {@code waiting}: the place where bought food waits to be put away (every user has one, without a name). */
    public record PlaceEntry(String id, String name, String kind, Boolean waiting) {
    }

    /**
     * A lot; what is left is the sum of the amounts of its moves and of what diary entries and cookings took ({@link StockTaken}).
     * Without a food it is a product nobody knew: a name or a barcode.
     */
    public record StockEntry(String id, FoodRef food, String name, String barcode, String place, String unit, Double size,
                             String level, String until, String dateKind, String openedOn, Integer openDays,
                             String boughtOn, String frozenOn, Integer estimatedDays, String estimatedFrom,
                             String estimateNote, Double price, String currency, String note, Boolean thrownAway,
                             List<StockMoveEntry> moves, String receipt, Integer receiptLine) {
    }

    /** A move that is no diary entry's, below zero what left. */
    public record StockMoveEntry(String kind, Double amount, String day, Double grams) {
    }

    /** What a diary entry or a cooking took from a lot (its id in the file), in the lot's unit, and in grams. */
    public record StockTaken(String item, Double amount, Double grams) {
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
     * foods in the meal (the items of a day with the same key are one group), {@code bundleName} its name; {@code
     * stock}: what it took from the inventory; {@code notFromStock}: the user said that it is not from there.
     */
    public record DiaryItem(FoodRef food, Double amount, String portion, Double grams, String unitLabel, String time,
                            String meal, String phrase, Origin origin, Boolean planned, String bundle,
                            String bundleName, List<StockTaken> stock, Boolean notFromStock) {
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
