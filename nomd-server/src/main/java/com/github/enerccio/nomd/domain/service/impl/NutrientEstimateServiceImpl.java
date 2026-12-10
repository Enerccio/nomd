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
import java.util.Collection;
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
        return collect(foods, false);
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> candidates(Food food) throws Exception {
        return food == null || food.getId() == null ? List.of() : collect(List.of(food), false);
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> diaryCandidates() throws Exception {
        return collect(loggedFoods(), false);
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> microCandidates(List<DiaryEntry> entries) throws Exception {
        List<Food> foods = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            if (entry.getFood() != null) {
                foods.add(entry.getFood());
            }
        }
        return collect(foods, true);
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> microCandidates(Food food) throws Exception {
        if (food == null || food.getId() == null || food.isPerUnit()) {
            return List.of();
        }
        if (food.isRecipe()) {
            return collect(List.of(food), true);
        }
        List<Nutrient> missing = microMissing(food);
        return missing.isEmpty() ? List.of() : List.of(new Candidate(food, missing, foodService.getNutrients(food),
                writable(food)));
    }

    @Override
    @CommonTxReadOnly
    public List<Candidate> microDiaryCandidates() throws Exception {
        return collect(loggedFoods(), true);
    }

    @Override
    @CommonTxReadOnly
    public List<Nutrient> microMissing(Food food) throws Exception {
        if (food == null || food.getId() == null || food.isRecipe() || food.isPerUnit()) {
            return List.of();
        }
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        Map<Nutrient, String> sources = foodService.getValueSources(food);
        return MICRO.stream().filter(nutrient -> !values.containsKey(nutrient)
                || NutrientEstimateService.isReference(sources.get(nutrient))).toList();
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> referenceValues(Food food, List<ReferencePart> parts, Collection<Nutrient> skip)
            throws Exception {
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("no reference foods given");
        }
        double sum = 0;
        List<Map<Nutrient, Double>> values = new ArrayList<>();
        for (ReferencePart part : parts) {
            Food reference = part.food();
            // a reference database's food not used yet is transient: no id, its values read from the database
            if (reference == null || (reference.getId() == null && !reference.isTransient())) {
                throw new IllegalArgumentException("a reference food was not found");
            }
            if (!reference.isShared() || reference.isRecipe() || reference.isPerUnit()) {
                throw new IllegalArgumentException(reference.getName() + " is not a measured food of the databases"
                        + " (only those are references, not the user's foods, recipes or supplements)");
            }
            if (food != null && reference.getId() != null && reference.getId().equals(food.getId())) {
                throw new IllegalArgumentException("a food can't be its own reference");
            }
            if (Double.isNaN(part.share()) || part.share() <= 0) {
                throw new IllegalArgumentException("every share must be above 0 %");
            }
            sum += part.share();
            values.add(foodService.getNutrients(reference));
        }
        if (Math.abs(sum - 100) > 0.5) {
            throw new IllegalArgumentException("the shares sum to " + Math.round(sum * 10) / 10.0
                    + " %, they must sum to 100 %");
        }
        Map<Nutrient, Double> result = new EnumMap<>(Nutrient.class);
        for (Nutrient nutrient : microMissing(food)) {
            if (skip != null && skip.contains(nutrient)) {
                continue;
            }
            double total = 0;
            boolean known = true;
            for (int i = 0; i < parts.size(); i++) {
                Double amount = values.get(i).get(nutrient);
                if (amount == null) {
                    // unknown is not zero
                    known = false;
                    break;
                }
                total += amount * parts.get(i).share() / 100.0;
            }
            if (known) {
                result.put(nutrient, Math.round(total * 1000) / 1000.0);
            }
        }
        return result;
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, String> referenced(Food food) throws Exception {
        Map<Nutrient, String> referenced = new EnumMap<>(Nutrient.class);
        if (food == null || food.getId() == null || food.isRecipe()) {
            return referenced;
        }
        foodService.getValueSources(food).forEach((nutrient, source) -> {
            if (MICRO.contains(nutrient) && NutrientEstimateService.isReference(source)) {
                referenced.put(nutrient, NutrientEstimateService.referencesOf(source));
            }
        });
        return referenced;
    }

    @Override
    @NoTx
    public int saveReferenced(Food food, Map<Nutrient, Double> values, List<ReferencePart> parts) throws Exception {
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("Values are copied only from reference foods");
        }
        List<Nutrient> allowed = microMissing(food);
        Map<Nutrient, Double> checked = new EnumMap<>(Nutrient.class);
        for (Map.Entry<Nutrient, Double> value : values.entrySet()) {
            Nutrient nutrient = value.getKey();
            if (!MICRO.contains(nutrient)) {
                throw new IllegalArgumentException("Only vitamins and minerals are copied, not " + nutrient.getCode());
            }
            if (!allowed.contains(nutrient)) {
                throw new IllegalArgumentException("The food has its own " + nutrient.getCode() + " value");
            }
            Double amount = value.getValue();
            if (amount == null || amount.isNaN() || amount < 0) {
                throw new IllegalArgumentException("The value of " + nutrient.getCode() + " must be 0 or more");
            }
            checked.put(nutrient, amount);
        }
        if (checked.isEmpty()) {
            return 0;
        }
        return foodEditService.setValues(food, checked,
                REFERENCE_VALUE_SOURCE + ": " + NutrientEstimateService.describe(parts));
    }

    /** The foods the user ever logged, not deleted. */
    private List<Food> loggedFoods() throws Exception {
        List<Food> foods = new ArrayList<>();
        for (Long id : diaryEntryRepository.findLoggedFoodIds(currentUser, trackingStart.start())) {
            Food food = foodService.find(id);
            if (food != null && !food.isDeleted()) {
                foods.add(food);
            }
        }
        return foods;
    }

    /** Whether the user may store the food's values: their own food, a shared one for an administrator. */
    private boolean writable(Food food) throws Exception {
        boolean own = food.getOwner() != null && food.getOwner().getId().equals(currentUser.getId());
        return own || (food.isShared() && adminGuard.isAdmin());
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
            estimated.addAll(referenced(food).keySet());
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

    /**
     * The foods lacking an estimable value (micro: lacking most vitamins and minerals) the foods are or reach, each
     * once, by name.
     */
    private List<Candidate> collect(List<Food> foods, boolean micro) throws Exception {
        Map<Long, Food> found = new LinkedHashMap<>();
        Map<Long, Map<Nutrient, Double>> values = new HashMap<>();
        Map<Long, List<Nutrient>> missing = new HashMap<>();
        Set<Long> seen = new HashSet<>();
        for (Food food : foods) {
            leaves(food, seen, found, values, missing, micro);
        }
        List<Candidate> candidates = new ArrayList<>();
        for (Food food : found.values()) {
            candidates.add(new Candidate(food, missing.get(food.getId()), values.get(food.getId()), writable(food)));
        }
        Collator collator = Collator.getInstance();
        candidates.sort(Comparator.comparing(candidate -> candidate.food().getName() == null ? ""
                : candidate.food().getName(), collator));
        return candidates;
    }

    private static List<Nutrient> missing(Map<Nutrient, Double> values) {
        return ESTIMABLE.stream().filter(nutrient -> !values.containsKey(nutrient)).toList();
    }

    /** Adds the foods lacking an estimable value (micro: most vitamins and minerals) the food is or reaches. */
    private void leaves(Food food, Set<Long> seen, Map<Long, Food> found, Map<Long, Map<Nutrient, Double>> values,
                        Map<Long, List<Nutrient>> missing, boolean micro) throws Exception {
        if (food == null || food.getId() == null || !seen.add(food.getId()) || food.isPerUnit()) {
            return;
        }
        if (food.isRecipe()) {
            for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                leaves(ingredient.getFood(), seen, found, values, missing, micro);
            }
            return;
        }
        Map<Nutrient, Double> own = foodService.getNutrients(food);
        List<Nutrient> lacking = micro ? microMissing(food) : missing(own);
        // a food copied once is not asked about again from the lists (its page still offers it)
        boolean candidate = micro
                ? MICRO.stream().filter(nutrient -> !own.containsKey(nutrient)).count() * 2 > MICRO.size()
                : !lacking.isEmpty();
        if (candidate) {
            found.put(food.getId(), food);
            values.put(food.getId(), own);
            missing.put(food.getId(), lacking);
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
