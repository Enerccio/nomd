package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.time.LocalDate;

public class WaterEstimateServiceImpl implements WaterEstimateService {

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Override
    @CommonTxReadOnly
    public InFood inFood(LocalDate day) throws Exception {
        double food = diaryEntryService.totals(day, day).getOrDefault(Nutrient.WATER, 0.0);
        return new InFood(Math.max(0, food), Math.max(0, missingWater(diaryEntryService.findDay(day))));
    }

    @Override
    @CommonTxReadOnly
    public double missingWater(List<DiaryEntry> entries) throws Exception {
        Walk walk = new Walk();
        double missing = 0;
        for (DiaryEntry entry : entries) {
            missing += missing(walk, entry);
        }
        return missing;
    }

    @Override
    @CommonTxReadOnly
    public Map<LocalDate, Double> missingWaterByDay(List<DiaryEntry> entries) throws Exception {
        Walk walk = new Walk();
        Map<LocalDate, Double> byDay = new TreeMap<>();
        for (DiaryEntry entry : entries) {
            double missing = missing(walk, entry);
            if (missing > 0) {
                byDay.merge(entry.getDay(), missing, Double::sum);
            }
        }
        return byDay;
    }

    /** The grams of water the entry's stored values lack. */
    private static double missing(Walk walk, DiaryEntry entry) throws Exception {
        Food food = entry.getFood();
        if (food == null || food.isPerUnit()) {
            return 0;
        }
        Double estimated = walk.water(food, new HashSet<>());
        Double stored = walk.values(food).get(Nutrient.WATER);
        double gap = (estimated == null ? 0 : estimated) - (stored == null ? 0 : stored);
        return gap > 0 ? gap * entry.getFactor() : 0;
    }

    /** One walk down the recipes: the values and ingredients read once. */
    private final class Walk {

        private final Map<Long, Map<Nutrient, Double>> values = new HashMap<>();
        private final Map<Long, List<RecipeIngredient>> ingredients = new HashMap<>();
        private final Map<Long, Double> water = new HashMap<>();

        Map<Nutrient, Double> values(Food food) throws Exception {
            Map<Nutrient, Double> known = food.getId() == null ? null : values.get(food.getId());
            if (known == null) {
                known = foodService.getNutrients(food);
                if (food.getId() != null) {
                    values.put(food.getId(), known);
                }
            }
            return known;
        }

        List<RecipeIngredient> ingredients(Food recipe) throws Exception {
            List<RecipeIngredient> list = ingredients.get(recipe.getId());
            if (list == null) {
                list = foodService.getIngredients(recipe);
                ingredients.put(recipe.getId(), list);
            }
            return list;
        }

        /** Whether the walk goes into the food's ingredients. */
        boolean isComposed(Food food) throws Exception {
            return food.isRecipe() && food.getId() != null && !ingredients(food).isEmpty();
        }

        /**
         * The food's water per 100 g with the estimates: its own value, else by difference; a recipe's from its
         * ingredients' as the recipe is computed (what cooking added or took away is water); {@code null} unknown.
         */
        Double water(Food food, Set<Long> path) throws Exception {
            if (food.getId() != null && water.containsKey(food.getId())) {
                return water.get(food.getId());
            }
            Double result;
            if (isComposed(food) && path.add(food.getId())) {
                double total = 0;
                double raw = 0;
                for (RecipeIngredient ingredient : ingredients(food)) {
                    Food part = ingredient.getFood();
                    if (part == null || part.isPerUnit()) {
                        // a supplement brings no water
                        continue;
                    }
                    double grams = grams(part, ingredient);
                    raw += grams;
                    Double partWater = water(part, path);
                    total += (partWater == null ? 0 : partWater) * grams / 100.0;
                }
                path.remove(food.getId());
                Double cooked = food.getCookedWeight();
                boolean weighed = cooked != null && cooked > 0;
                if (weighed && raw > 0) {
                    total = Math.max(0, total + cooked - raw);
                }
                double weight = weighed ? cooked : raw;
                result = weight > 0 ? total * 100.0 / weight : null;
            } else {
                Map<Nutrient, Double> own = values(food);
                result = own.containsKey(Nutrient.WATER) ? own.get(Nutrient.WATER)
                        : food.isPerUnit() ? null : WaterEstimateService.byDifference(own);
            }
            if (food.getId() != null) {
                water.put(food.getId(), result);
            }
            return result;
        }
    }

    /** The ingredient's grams: as resolved, else from its amount and portion. */
    private static double grams(Food food, RecipeIngredient ingredient) {
        if (ingredient.getGrams() != null) {
            return ingredient.getGrams();
        }
        double amount = ingredient.getAmount() == null ? 0 : ingredient.getAmount();
        try {
            Double grams = Amounts.resolve(food, amount, ingredient.getPortion()).grams();
            return grams == null ? 0 : grams;
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }
}
