package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

public class FoodEditServiceImpl implements FoodEditService {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private StockService stockService;

    @Autowired
    private DiaryEntryRepository diaryEntryRepository;

    @Autowired
    private User currentUser;

    @Autowired
    private ReferenceStore referenceStore;

    @Autowired
    private SupplementStackService supplementStackService;

    @Override
    @CommonTxReadOnly
    public DiaryUse diaryUse(Food food) throws Exception {
        if (food == null || food.getId() == null) {
            return new DiaryUse(0, Map.of());
        }
        List<DiaryEntry> entries = diaryEntryRepository.findByFood(currentUser, food);
        Map<String, Integer> byPortion = new HashMap<>();
        for (DiaryEntry entry : entries) {
            if (entry.getPortion() != null) {
                byPortion.merge(entry.getPortion(), 1, Integer::sum);
            }
        }
        return new DiaryUse(entries.size(), byPortion);
    }

    @Override
    @CommonTxReadOnly
    public Set<String> changedPortions(Food edited) throws Exception {
        if (edited == null || edited.getId() == null) {
            return Set.of();
        }
        Food stored = foodService.find(edited.getId());
        return stored == null ? Set.of() : changedPortions(stored.getPortions(), edited);
    }

    static Set<String> changedPortions(List<Portion> before, Food edited) {
        Set<String> changed = new LinkedHashSet<>();
        for (Portion old : before) {
            Portion now = edited.getPortion(old.key());
            if (now == null || !Objects.equals(old.grams(), now.grams()) || !Objects.equals(old.units(), now.units())) {
                changed.add(old.key());
            }
        }
        return changed;
    }

    @Override
    @CommonTx
    public Saved save(Food food, Map<Nutrient, Double> values) throws Exception {
        Food stored = food.getId() == null ? null : foodService.find(food.getId());
        if (stored != null && !ownedByUser(stored)) {
            throw new SecurityException("Not a food of the user");
        }
        Set<String> changed = stored == null ? Set.of() : changedPortions(stored.getPortions(), food);
        if (values != null && food.isCarbsWithoutFiber()) {
            // carbohydrates without fiber get the fiber once it is known
            values = new EnumMap<>(values);
            food.setCarbsWithoutFiber(Carbs.fiberKnown(values, true));
        }
        boolean valuesChanged = values != null && (stored == null || !values.equals(foodService.getNutrients(stored)));
        Food saved = foodService.save(food);
        if (valuesChanged) {
            foodService.setNutrients(saved, values, null);
        }
        int entries = followEntries(saved, changed, false);
        int[] recipes = {0, 0};
        if (valuesChanged || !changed.isEmpty()) {
            recomputeUsing(saved, changed, false, recipes);
        }
        return new Saved(foodService.find(saved.getId()), entries + recipes[1], recipes[0]);
    }

    @Override
    @CommonTx
    public Saved saveRecipe(Food recipe, List<RecipeIngredient> ingredients) throws Exception {
        Food stored = recipe.getId() == null ? null : foodService.find(recipe.getId());
        if (stored != null && !ownedByUser(stored)) {
            throw new SecurityException("Not a food of the user");
        }
        List<Portion> before = stored == null ? List.of() : stored.getPortions();
        recipe.setKind(FoodKind.RECIPE);
        if (recipe.getSource() == null || FoodSources.CUSTOM.equals(recipe.getSource())) {
            recipe.setSource(FoodSources.RECIPE);
        }
        Food saved = foodService.setIngredients(recipe, ingredients);
        Set<String> changed = changedPortions(before, saved);
        int entries = followEntries(saved, changed, false);
        int[] recipes = {0, 0};
        recomputeUsing(saved, changed, false, recipes);
        return new Saved(foodService.find(saved.getId()), entries + recipes[1], recipes[0]);
    }

    /** The diary entries (the user's, or everyone's) logged in a changed portion of the food follow it; how many. */
    private int followEntries(Food food, Set<String> changed, boolean everyone) throws Exception {
        if (changed.isEmpty()) {
            return 0;
        }
        int count = 0;
        List<DiaryEntry> entries = everyone ? diaryEntryRepository.findAllByFood(food)
                : diaryEntryRepository.findByFood(currentUser, food);
        for (DiaryEntry entry : entries) {
            if (entry.getPortion() != null && changed.contains(entry.getPortion())) {
                follow(entry, food);
                if (everyone) {
                    diaryEntryRepository.save(entry);
                } else {
                    diaryEntryService.save(entry);
                }
                count++;
            }
        }
        return count;
    }

    @Override
    @CommonTx
    public int setValues(Food food, Map<Nutrient, Double> amounts, String valueSource) throws Exception {
        Food stored = food == null || food.getId() == null ? null : foodService.find(food.getId());
        if (stored == null || stored.isRecipe()) {
            throw new IllegalArgumentException("Not a stored food");
        }
        if (!stored.isShared() && !ownedByUser(stored)) {
            throw new SecurityException("Not a food of the user");
        }
        for (Map.Entry<Nutrient, Double> amount : amounts.entrySet()) {
            foodService.setNutrient(stored, amount.getKey(), amount.getValue(), valueSource);
        }
        completeCarbs(stored);
        int[] counts = {0, 0};
        recomputeUsing(stored, Set.of(), stored.isShared(), counts);
        return counts[0];
    }

    @Override
    @CommonTx
    public int setValue(Food food, Nutrient nutrient, Double amount, String valueSource) throws Exception {
        Food stored = food == null || food.getId() == null ? null : foodService.find(food.getId());
        if (stored == null || stored.isRecipe()) {
            throw new IllegalArgumentException("Not a stored food");
        }
        if (!stored.isShared() && !ownedByUser(stored)) {
            throw new SecurityException("Not a food of the user");
        }
        // a shared food is checked by the food service: administrators only
        foodService.setNutrient(stored, nutrient, amount, valueSource);
        completeCarbs(stored);
        int[] counts = {0, 0};
        recomputeUsing(stored, Set.of(), stored.isShared(), counts);
        return counts[0];
    }

    /** A food whose carbohydrates are without fiber gets the fiber once it is known (their value source stays). */
    private void completeCarbs(Food food) throws Exception {
        if (!food.isCarbsWithoutFiber()) {
            return;
        }
        Map<Nutrient, Double> values = new EnumMap<>(foodService.getNutrients(food));
        Double carbs = values.get(Nutrient.CARBS);
        boolean still = Carbs.fiberKnown(values, true);
        if (still) {
            return;
        }
        if (carbs != null) {
            foodService.setNutrient(food, Nutrient.CARBS, values.get(Nutrient.CARBS),
                    foodService.getValueSource(food, Nutrient.CARBS));
        }
        food.setCarbsWithoutFiber(false);
        if (food.isShared()) {
            foodService.saveShared(food);
        } else {
            foodService.save(food);
        }
    }

    /**
     * Computes again the recipes (the user's, or everyone's) using the food that changed, and those using them: each once,
     * after the recipes it uses. A recipe's portions by count follow its new weight, and so do the diary entries logged in
     * them.
     *
     * @param counts recipes computed, diary entries updated (added to)
     */
    private void recomputeUsing(Food food, Set<String> changed, boolean everyone, int[] counts) throws Exception {
        LinkedList<Long> recipes = new LinkedList<>();
        collectUsing(food, food.getId(), everyone, new HashSet<>(), recipes);
        // the changed portions of the food and of the recipes computed so far
        Map<Long, Set<String>> portions = new HashMap<>();
        portions.put(food.getId(), changed);
        for (Long id : recipes) {
            Food recipe = foodService.find(id);
            List<Portion> before = recipe.getPortions();
            List<RecipeIngredient> ingredients = foodService.getIngredients(recipe);
            boolean follows = false;
            for (RecipeIngredient ingredient : ingredients) {
                Set<String> gone = portions.getOrDefault(ingredient.getFood().getId(), Set.of());
                if (!gone.isEmpty()) {
                    follows = true;
                    followIngredient(ingredient, foodService.find(ingredient.getFood().getId()), gone);
                }
            }
            Food computed = follows ? foodService.setIngredients(recipe, ingredients) : foodService.computeRecipe(recipe);
            counts[0]++;
            Set<String> recipeChanged = changedPortions(before, computed);
            portions.put(id, recipeChanged);
            counts[1] += followEntries(computed, recipeChanged, everyone);
        }
    }

    /** Puts the recipes using the food, and those using them, before the ones already in the list: users come after the used. */
    private void collectUsing(Food food, Long changed, boolean everyone, Set<Long> seen, LinkedList<Long> recipes)
            throws Exception {
        for (Long id : foodService.findRecipeIdsUsing(food)) {
            if (id.equals(changed) || !seen.add(id)) {
                continue;
            }
            Food recipe = foodService.find(id);
            if (recipe == null || recipe.isDeleted() || (!everyone && !ownedByUser(recipe))) {
                continue;
            }
            collectUsing(recipe, changed, everyone, seen, recipes);
            recipes.addFirst(id);
        }
    }

    /** The entry after its portion changed: the same number of portions in the new weight, or grams when it is gone. */
    static void follow(DiaryEntry entry, Food food) {
        Portion portion = food.getPortion(entry.getPortion());
        if (portion == null || (portion.grams() == null && !food.isPerUnit())) {
            entry.setPortion(null);
            entry.setUnitLabel(null);
            if (entry.getGrams() != null && !food.isPerUnit()) {
                entry.setAmount(entry.getGrams());
            }
            return;
        }
        double amount = entry.getAmount() == null ? 1 : entry.getAmount();
        Amounts.Resolved resolved = Amounts.resolve(food, amount, portion.key());
        entry.setGrams(resolved.grams());
        entry.setFactor(resolved.factor());
    }

    /** An ingredient logged in a portion that is gone stays in grams; in one that changed it follows when it is saved. */
    private static void followIngredient(RecipeIngredient ingredient, Food food, Set<String> changed) {
        if (ingredient.getPortion() != null && changed.contains(ingredient.getPortion())) {
            Portion portion = food.getPortion(ingredient.getPortion());
            if (portion == null || portion.grams() == null) {
                ingredient.setPortion(null);
                ingredient.setAmount(ingredient.getGrams());
            }
        }
    }

    @Override
    @CommonTx
    public Food duplicate(Food food, String name) throws Exception {
        Food source = food.getId() == null ? foodService.cache(food) : foodService.findVisible(food.getUuid());
        if (source == null) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        Food copy = new Food();
        copy.setName(name);
        copy.setKind(source.getKind());
        copy.setSource(source.isRecipe() ? FoodSources.RECIPE : FoodSources.CUSTOM);
        copy.setBarcodes(source.getBarcodes());
        copy.setBrand(source.getBrand());
        copy.setCategory(source.getCategory());
        copy.setSourceUrl(source.getSourceUrl());
        copy.setDensity(source.getDensity());
        copy.setState(source.getState());
        copy.setProvenance(source.getProvenance());
        copy.setCarbsWithoutFiber(source.isCarbsWithoutFiber());
        copy.setNotes(source.getNotes());
        copy.setPortions(source.getPortions());
        copy.setDefaultPortion(source.getDefaultPortion());
        copy.setUnitName(source.getUnitName());
        copy.setRawWeight(source.getRawWeight());
        copy.setCookedWeight(source.getCookedWeight());
        copy.setServings(source.getServings());
        copy.setCookedOn(source.getCookedOn());
        copy.setFryingBefore(source.getFryingBefore());
        copy.setFryingAfter(source.getFryingAfter());
        copy.setFryingCrumbs(source.getFryingCrumbs());
        copy.setFryingLoss(source.getFryingLoss());
        copy.setFryingNote(source.getFryingNote());
        if (source.isRecipe()) {
            copy.setCopiedFrom(source.getUuid());
        }
        Food saved = foodService.save(copy);
        // the values keep where they came from: the source's value source, else the source itself
        String valueSource = foodService.getValueSource(source);
        if (valueSource == null && !FoodSources.CUSTOM.equals(source.getSource())
                && !FoodSources.RECIPE.equals(source.getSource())) {
            valueSource = source.getSource();
        }
        foodService.setNutrients(saved, foodService.getNutrients(source), valueSource);
        // the values of the user's own nutrients go with it
        Map<String, Double> own = foodService.getOwnValues(source);
        if (!own.isEmpty() && !saved.isShared()) {
            foodService.setOwnValues(saved, own);
        }
        if (source.isRecipe()) {
            List<RecipeIngredient> ingredients = new ArrayList<>();
            for (RecipeIngredient old : foodService.getIngredients(source)) {
                RecipeIngredient ingredient = new RecipeIngredient();
                ingredient.setFood(old.getFood());
                ingredient.setAmount(old.getAmount());
                ingredient.setPortion(old.getPortion());
                ingredient.setGrams(old.getGrams());
                ingredient.setNote(old.getNote());
                ingredient.setFrying(old.isFrying());
                ingredients.add(ingredient);
            }
            foodService.setIngredientsAsGiven(saved, ingredients);
        }
        // the user's description of the food goes with the copy
        String description = foodDescriptionService.describe(source);
        if (description != null) {
            foodDescriptionService.setDescription(saved, description);
        }
        return foodService.find(saved.getId());
    }

    @Override
    @CommonTx
    public Food personalize(Food food) throws Exception {
        Food original = food == null ? null : food.getId() == null ? foodService.cache(food)
                : foodService.findVisible(food.getUuid());
        if (original == null || !original.isShared()) {
            throw new IllegalArgumentException("Not a shared food");
        }
        Food existing = foodService.versionOf(original);
        if (existing != null) {
            return existing;
        }
        Food version = duplicate(original, original.getName());
        version.setBasedOn(original.getUuid());
        // found by the same names as the original
        version.setAliases(original.getAliases());
        version.setTranslatedNames(original.getTranslatedNames());
        version = foodService.save(version);
        moveEntries(original, version);
        foodService.moveIngredients(original, version);
        return foodService.find(version.getId());
    }

    @Override
    @CommonTx
    public Food revert(Food version) throws Exception {
        Food stored = version == null || version.getId() == null ? null : foodService.find(version.getId());
        if (stored == null || stored.isDeleted() || !ownedByUser(stored)) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        Food original = foodService.original(stored);
        if (original == null) {
            throw new IllegalArgumentException("Not a version of a shared food");
        }
        stockService.replaceFood(stored, original);
        moveEntries(stored, original);
        foodService.moveIngredients(stored, original);
        foodService.delete(stored, false);
        int[] counts = {0, 0};
        recomputeUsing(original, Set.of(), false, counts);
        return original;
    }

    @Override
    @CommonTx
    public Food merge(Food food, Food into) throws Exception {
        Food from = food == null || food.getId() == null ? null : foodService.find(food.getId());
        if (from == null || from.isDeleted() || !ownedByUser(from) || from.isRecipe()) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        Food target = into == null ? null : into.getId() == null ? foodService.cache(into)
                : foodService.findVisible(into.getUuid());
        Food version = foodService.versionOf(target);
        if (version != null) {
            target = version;
        }
        if (target == null || target.isRecipe() || target.getId().equals(from.getId())
                || target.isPerUnit() != from.isPerUnit()) {
            throw new IllegalArgumentException("Not a food to merge into");
        }
        stockService.replaceFood(from, target);
        moveEntries(from, target);
        foodService.moveIngredients(from, target);
        supplementStackService.replaceFood(from, target);
        if (!target.isShared() && !from.getBarcodes().isEmpty()) {
            Set<String> barcodes = new LinkedHashSet<>(target.getBarcodes());
            if (barcodes.addAll(from.getBarcodes())) {
                target.setBarcodes(new ArrayList<>(barcodes));
                target = foodService.save(target);
            }
        }
        foodService.delete(from, false);
        int[] counts = {0, 0};
        recomputeUsing(target, Set.of(), false, counts);
        return foodService.find(target.getId());
    }

    /** The user's diary entries of one food become entries of the other; the values an entry kept stay its own. */
    private void moveEntries(Food from, Food to) throws Exception {
        for (DiaryEntry entry : diaryEntryRepository.findByFood(currentUser, from)) {
            if (from.getId().equals(entry.getKeptFood())) {
                entry.setKeptCodes(to.getId(), entry.getKeptCodes());
            }
            entry.setFood(to);
            if (entry.getPortion() != null && to.getPortion(entry.getPortion()) == null) {
                follow(entry, to);
            }
            diaryEntryRepository.save(entry);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<String> brands() throws Exception {
        Set<String> brands = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Food food : foodService.findAllForUser()) {
            if (!food.isDeleted() && food.getBrand() != null && !food.getBrand().isBlank()) {
                brands.add(food.getBrand().trim());
            }
        }
        return new ArrayList<>(brands);
    }

    @Override
    @CommonTxReadOnly
    public List<String> categories() throws Exception {
        Set<String> categories = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Food food : foodService.findAllForUser()) {
            if (!food.isDeleted() && food.getCategory() != null && !food.getCategory().isBlank()) {
                categories.add(food.getCategory().trim());
            }
        }
        return new ArrayList<>(categories);
    }

    @Override
    @CommonTx
    public Refreshed refreshCached(String source) throws Exception {
        int foods = 0;
        int entries = 0;
        int recipes = 0;
        for (Food cached : foodService.findCached(source)) {
            ImportedFood item = referenceStore.find(source, cached.getSourceId());
            if (item == null) {
                continue;
            }
            List<Portion> before = cached.getPortions();
            Map<Nutrient, Double> valuesBefore = foodService.getNutrients(cached);
            Food saved = foodService.updateCached(cached, item);
            foods++;
            Set<String> changed = changedPortions(before, saved);
            boolean valuesChanged = !valuesBefore.equals(foodService.getNutrients(saved));
            entries += followEntries(saved, changed, true);
            if (valuesChanged || !changed.isEmpty()) {
                int[] counts = {0, 0};
                recomputeUsing(saved, changed, true, counts);
                recipes += counts[0];
                entries += counts[1];
            }
        }
        return new Refreshed(foods, entries, recipes);
    }

    private boolean ownedByUser(Food food) {
        return food.getOwner() != null && food.getOwner().getId().equals(currentUser.getId());
    }
}
