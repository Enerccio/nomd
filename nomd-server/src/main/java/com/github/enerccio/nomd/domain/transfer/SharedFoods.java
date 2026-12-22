package com.github.enerccio.nomd.domain.transfer;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodState;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a user offers another one, as it was then: the foods (a recipe with every food down its ingredients), and the
 * lines of a meal. Kept as JSON with the offer, on this server only, so foods are known by their uuid.
 *
 * @param root  the uuid of the food offered, {@code null} for a meal
 * @param foods every food used, a recipe's ingredients included
 * @param lines a meal's foods with their amounts, {@code null} for a food
 */
public record SharedFoods(String root, List<Item> foods, List<Line> lines) {

    private static final Gson GSON = new Gson();

    /** A photo: the owner's resource and its content's hash, by which one the recipient has already is known. */
    public record Photo(String uuid, String hash) {
    }

    /**
     * A food of a recipe or a meal.
     *
     * @param base   grams, or units of a supplement: what the amount is whatever the portion
     * @param bundle a meal's group of foods, {@code null} for none
     */
    public record Line(String food, Double amount, String portion, String portionName, double base, String note,
                       boolean frying, String bundle, String bundleName) {
    }

    /**
     * A food.
     *
     * @param database     a food every user of the server sees (it is used as it is, not copied)
     * @param sharedFrom   the food it was itself copied from when another user shared it
     * @param given        a recipe whose values were entered, not computed from its ingredients
     * @param valueSource  where a given recipe's values came from
     * @param valueSources where a food's values came from, by nutrient, unless from the food's own source
     */
    public record Item(String uuid, boolean database, String sharedFrom, String basedOn, String name, FoodKind kind,
                       String brand, String category, String notes, String description, List<String> aliases,
                       List<String> barcodes, String source, String sourceId, String sourceUrl, FoodState state,
                       Provenance provenance, boolean carbsWithoutFiber, Double density, String unitName,
                       Double unitGrams, List<Portion> portions, String defaultPortion, List<Photo> photos,
                       Map<String, Double> nutrients, Map<String, String> valueSources, boolean given,
                       String valueSource, Double cookedWeight, Double servings, Double fryingBefore,
                       Double fryingAfter, Double fryingCrumbs, Double fryingLoss, String fryingNote,
                       List<Line> ingredients) {

        public boolean recipe() {
            return kind == FoodKind.RECIPE;
        }

        public boolean perUnit() {
            return kind == FoodKind.SUPPLEMENT;
        }

        /** The values per 100 g (per unit). */
        public Map<Nutrient, Double> values() {
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            for (Nutrient nutrient : Nutrient.values()) {
                Double value = nutrients.get(nutrient.getCode());
                if (value != null) {
                    values.put(nutrient, value);
                }
            }
            return values;
        }

        /**
         * Writes the food's fields (not its values, ingredients and photos). A food the recipient has already keeps
         * their category, their other names and their unit when it still has it.
         */
        public void write(Food food) {
            boolean stored = food.getId() != null;
            food.setName(name);
            food.setKind(kind);
            food.setBrand(brand);
            if (!stored || food.getCategory() == null || food.getCategory().isBlank()) {
                food.setCategory(category);
            }
            food.setNotes(notes);
            Set<String> names = new LinkedHashSet<>(food.getAliases());
            names.addAll(aliases);
            food.setAliases(new ArrayList<>(names));
            food.setBarcodes(barcodes);
            food.setSource(source);
            food.setSourceId(sourceId);
            food.setSourceUrl(sourceUrl);
            food.setState(state);
            food.setProvenance(provenance);
            food.setCarbsWithoutFiber(carbsWithoutFiber);
            food.setDensity(density);
            food.setUnitName(unitName);
            food.setUnitGrams(unitGrams);
            food.setPortions(portions);
            String unit = food.getDefaultPortion();
            if (!stored || unit != null && !Food.GRAMS.equals(unit) && food.getPortion(unit) == null) {
                food.setDefaultPortion(defaultPortion);
            }
            food.setCookedWeight(cookedWeight);
            food.setServings(servings);
            food.setFryingBefore(fryingBefore);
            food.setFryingAfter(fryingAfter);
            food.setFryingCrumbs(fryingCrumbs);
            food.setFryingLoss(fryingLoss);
            food.setFryingNote(fryingNote);
        }
    }

    public Item food(String uuid) {
        return foods.stream().filter(f -> f.uuid().equals(uuid)).findFirst().orElse(null);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static SharedFoods fromJson(String json) {
        return GSON.fromJson(json, SharedFoods.class);
    }
}
