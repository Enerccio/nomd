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
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class NutrientEstimateServiceImpl implements NutrientEstimateService {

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
    public Set<Nutrient> estimated(Food food) throws Exception {
        Set<Nutrient> estimated = EnumSet.noneOf(Nutrient.class);
        if (food == null || food.getId() == null || food.isRecipe()) {
            return estimated;
        }
        for (Nutrient nutrient : ESTIMABLE) {
            if (AI_VALUE_SOURCE.equals(foodService.getValueSource(food, nutrient))) {
                estimated.add(nutrient);
            }
        }
        return estimated;
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> estimatedPer100g(Food food, Map<Long, Map<Nutrient, Double>> cache) throws Exception {
        return per100g(food, cache, new HashSet<>());
    }

    private Map<Nutrient, Double> per100g(Food food, Map<Long, Map<Nutrient, Double>> cache, Set<Long> path)
            throws Exception {
        if (food == null || food.getId() == null || food.isPerUnit()) {
            return Map.of();
        }
        Map<Nutrient, Double> known = cache.get(food.getId());
        if (known != null) {
            return known;
        }
        Map<Nutrient, Double> result = new EnumMap<>(Nutrient.class);
        if (food.isRecipe()) {
            List<RecipeIngredient> ingredients = foodService.getIngredients(food);
            if (!ingredients.isEmpty() && path.add(food.getId())) {
                double raw = 0;
                for (RecipeIngredient ingredient : ingredients) {
                    Food part = ingredient.getFood();
                    if (part == null || part.isPerUnit()) {
                        continue;
                    }
                    double grams = grams(part, ingredient);
                    raw += grams;
                    per100g(part, cache, path).forEach((nutrient, amount) ->
                            result.merge(nutrient, amount * grams / 100.0, Double::sum));
                }
                path.remove(food.getId());
                Double cooked = food.getCookedWeight();
                double weight = cooked != null && cooked > 0 ? cooked : raw;
                if (weight > 0) {
                    // never more than the recipe has (cooking takes water away)
                    Map<Nutrient, Double> own = foodService.getNutrients(food);
                    result.replaceAll((nutrient, grams) -> Math.min(grams * 100.0 / weight,
                            own.getOrDefault(nutrient, Double.MAX_VALUE)));
                } else {
                    result.clear();
                }
            }
        } else {
            Set<Nutrient> estimated = estimated(food);
            if (!estimated.isEmpty()) {
                Map<Nutrient, Double> values = foodService.getNutrients(food);
                for (Nutrient nutrient : estimated) {
                    Double amount = values.get(nutrient);
                    if (amount != null && amount > 0) {
                        result.put(nutrient, amount);
                    }
                }
            }
        }
        cache.put(food.getId(), result);
        return result;
    }

    @Override
    @NoTx
    public int save(Map<Food, Map<Nutrient, Double>> values) throws Exception {
        int recipes = 0;
        for (Map.Entry<Food, Map<Nutrient, Double>> food : values.entrySet()) {
            Map<Nutrient, Double> stored = foodService.getNutrients(food.getKey());
            Set<Nutrient> estimatedBefore = estimated(food.getKey());
            Map<Nutrient, Double> checked = new EnumMap<>(Nutrient.class);
            for (Map.Entry<Nutrient, Double> value : food.getValue().entrySet()) {
                Nutrient nutrient = value.getKey();
                if (stored.containsKey(nutrient) && !estimatedBefore.contains(nutrient)) {
                    throw new IllegalArgumentException("The food has its own " + nutrient.getCode() + " value");
                }
                String problem = NutrientEstimateService.check(nutrient, value.getValue(), stored);
                if (problem != null) {
                    throw new IllegalArgumentException(problem);
                }
                checked.put(nutrient, value.getValue());
            }
            if (!checked.isEmpty()) {
                recipes += foodEditService.setValues(food.getKey(), checked, AI_VALUE_SOURCE);
            }
        }
        return recipes;
    }

    /** The foods lacking an estimable value the foods are or reach, each once, by name. */
    private List<Candidate> collect(List<Food> foods) throws Exception {
        Map<Long, Food> found = new LinkedHashMap<>();
        Map<Long, Map<Nutrient, Double>> values = new HashMap<>();
        Set<Long> seen = new HashSet<>();
        for (Food food : foods) {
            leaves(food, seen, found, values);
        }
        List<Candidate> candidates = new ArrayList<>();
        boolean admin = adminGuard.isAdmin();
        for (Food food : found.values()) {
            boolean own = food.getOwner() != null && food.getOwner().getId().equals(currentUser.getId());
            Map<Nutrient, Double> own100g = values.get(food.getId());
            candidates.add(new Candidate(food, missing(own100g), own100g, own || (food.isShared() && admin)));
        }
        Collator collator = Collator.getInstance();
        candidates.sort(Comparator.comparing(candidate -> candidate.food().getName() == null ? ""
                : candidate.food().getName(), collator));
        return candidates;
    }

    private static List<Nutrient> missing(Map<Nutrient, Double> values) {
        return ESTIMABLE.stream().filter(nutrient -> !values.containsKey(nutrient)).toList();
    }

    /** Adds the foods lacking an estimable value the food is or reaches. */
    private void leaves(Food food, Set<Long> seen, Map<Long, Food> found, Map<Long, Map<Nutrient, Double>> values)
            throws Exception {
        if (food == null || food.getId() == null || !seen.add(food.getId()) || food.isPerUnit()) {
            return;
        }
        if (food.isRecipe()) {
            for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                leaves(ingredient.getFood(), seen, found, values);
            }
            return;
        }
        Map<Nutrient, Double> own = foodService.getNutrients(food);
        if (!missing(own).isEmpty()) {
            found.put(food.getId(), food);
            values.put(food.getId(), own);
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
