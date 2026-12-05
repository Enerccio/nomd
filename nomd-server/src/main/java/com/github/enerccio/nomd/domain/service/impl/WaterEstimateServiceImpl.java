package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.time.LocalDate;

public class WaterEstimateServiceImpl implements WaterEstimateService {

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryRepository diaryEntryRepository;

    @Autowired
    private User currentUser;

    @Autowired
    private AdminGuard adminGuard;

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

    @Override
    @CommonTxReadOnly
    public List<Candidate> candidates(List<DiaryEntry> entries) throws Exception {
        List<Food> foods = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            if (entry.getFood() != null) {
                foods.add(entry.getFood());
            }
        }
        return collect(foods);
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> candidates(Food food) throws Exception {
        return food == null || food.getId() == null ? List.of() : collect(List.of(food));
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> diaryCandidates() throws Exception {
        List<Food> foods = new ArrayList<>();
        for (Long id : diaryEntryRepository.findLoggedFoodIds(currentUser, trackingStart.start())) {
            Food food = foodService.find(id);
            if (food != null && !food.isDeleted()) {
                foods.add(food);
            }
        }
        return collect(foods);
    }

    @Override
    @CommonTxReadOnly
    public boolean isEstimated(Food food) throws Exception {
        return AI_VALUE_SOURCE.equals(foodService.getValueSource(food, Nutrient.WATER));
    }

    @Override
    @NoTx
    public int save(Map<Food, Double> water) throws Exception {
        int recipes = 0;
        for (Map.Entry<Food, Double> value : water.entrySet()) {
            if (value.getValue() == null || value.getValue() < 0 || value.getValue() > 100) {
                throw new IllegalArgumentException("Water is between 0 and 100 g per 100 g");
            }
            recipes += foodEditService.setValue(value.getKey(), Nutrient.WATER, value.getValue(), AI_VALUE_SOURCE);
        }
        return recipes;
    }

    /** The foods without water the foods are or reach, each once, by name. */
    private List<Candidate> collect(List<Food> foods) throws Exception {
        Walk walk = new Walk();
        Map<Long, Food> found = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (Food food : foods) {
            walk.leaves(food, seen, found);
        }
        List<Candidate> candidates = new ArrayList<>();
        boolean admin = adminGuard.isAdmin();
        for (Food food : found.values()) {
            boolean own = food.getOwner() != null && food.getOwner().getId().equals(currentUser.getId());
            candidates.add(new Candidate(food, WaterEstimateService.byDifference(walk.values(food)),
                    own || (food.isShared() && admin)));
        }
        Collator collator = Collator.getInstance();
        candidates.sort(Comparator.comparing(candidate -> candidate.food().getName() == null ? ""
                : candidate.food().getName(), collator));
        return candidates;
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

        /** Adds the foods without water the food is or reaches. */
        void leaves(Food food, Set<Long> seen, Map<Long, Food> found) throws Exception {
            if (food == null || food.getId() == null || !seen.add(food.getId()) || food.isPerUnit()) {
                return;
            }
            if (isComposed(food)) {
                for (RecipeIngredient ingredient : ingredients(food)) {
                    leaves(ingredient.getFood(), seen, found);
                }
            } else if (!food.isRecipe() && !values(food).containsKey(Nutrient.WATER)) {
                found.put(food.getId(), food);
            }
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
