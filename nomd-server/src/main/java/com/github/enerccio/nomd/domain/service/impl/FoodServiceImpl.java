package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.FoodNutrientRepository;
import com.github.enerccio.nomd.domain.repository.FoodRepository;
import com.github.enerccio.nomd.domain.repository.FoodTextQuery;
import com.github.enerccio.nomd.domain.repository.RecipeIngredientRepository;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class FoodServiceImpl extends ExtendableServiceImpl<Food, FoodRepository> implements FoodService {

    /** The source of a recipe's derived values. */
    static final String RECIPE_VALUE_SOURCE = "recipe";

    @Autowired
    private AdminGuard adminGuard;

    private FoodNutrientRepository nutrientRepository;

    private RecipeIngredientRepository ingredientRepository;

    public void setNutrientRepository(FoodNutrientRepository nutrientRepository) {
        this.nutrientRepository = nutrientRepository;
    }

    public void setIngredientRepository(RecipeIngredientRepository ingredientRepository) {
        this.ingredientRepository = ingredientRepository;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> search(String text, int limit) throws Exception {
        String query = FoodTextQuery.of(text, FoodTextQuery.Mode.ALL);
        if (query == null) {
            // blank, or only punctuation: everything, or what contains it
            return getRepository().findVisible(currentUser, text, limit);
        }
        return getRepository().findRanked(currentUser, query, false, limit);
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findSharedCandidates(String name, int limit) throws Exception {
        return getRepository().findRanked(currentUser, FoodTextQuery.of(name, FoodTextQuery.Mode.ANY), true, limit);
    }

    @Override
    @CommonTxReadOnly
    public List<Food> searchShared(String text, int limit) throws Exception {
        String query = FoodTextQuery.of(text, FoodTextQuery.Mode.ALL);
        return query == null ? List.of() : getRepository().findRanked(currentUser, query, true, limit);
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findByBarcode(String barcode) throws Exception {
        return getRepository().findByBarcode(currentUser, barcode);
    }

    @Override
    @CommonTxReadOnly
    public Food findBySource(String source, String sourceId) throws Exception {
        return getRepository().findBySource(currentUser, source, sourceId);
    }

    @Override
    @CommonTxReadOnly
    public Food findSharedBySource(String source, String sourceId) throws Exception {
        return getRepository().findShared(source, sourceId);
    }

    @Override
    @CommonTxReadOnly
    public Map<String, Long> countSharedBySource() throws Exception {
        return getRepository().countSharedBySource();
    }

    @Override
    @CommonTxReadOnly
    public Food findVisible(String uuid) throws Exception {
        Long id = uuid == null ? null : find(uuid);
        if (id == null) {
            return null;
        }
        Food food = find(id);
        if (food == null || food.isDeleted()) {
            return null;
        }
        return food.isShared() || food.getOwner().getId().equals(currentUser.getId()) ? food : null;
    }

    @Override
    @CommonTx
    public Food save(Food food) throws Exception {
        checkSharedWrite(food);
        if (food.getSource() == null || (food.isRecipe() && FoodSources.CUSTOM.equals(food.getSource()))) {
            food.setSource(food.isRecipe() ? FoodSources.RECIPE : FoodSources.CUSTOM);
        }
        return super.save(food);
    }

    @Override
    @CommonTx
    public Food delete(Food food, boolean hard) throws Exception {
        checkSharedWrite(food);
        if (!hard) {
            // the ingredients go to the trash with their recipe; the values stay, old diary entries still count them
            for (RecipeIngredient ingredient : ingredientRepository.findByRecipe(food)) {
                ingredientRepository.delete(ingredient, false);
            }
        }
        return super.delete(food, hard);
    }

    @Override
    @CommonTx
    public Food saveShared(Food food) throws Exception {
        if (sessionUserId() != null && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
        food.setOwner(null);
        if (food.getSource() == null) {
            food.setSource(FoodSources.CUSTOM);
        }
        return getRepository().save(food);
    }

    @Override
    @CommonTxReadOnly
    public String getValueSource(Food food) throws Exception {
        String source = null;
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getValueSource() == null || (source != null && !source.equals(row.getValueSource()))) {
                return null;
            }
            source = row.getValueSource();
        }
        return source;
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> getNutrients(Food food) throws Exception {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getNutrient() != null) {
                values.put(row.getNutrient(), row.getAmount());
            }
        }
        return values;
    }

    @Override
    @CommonTx
    public void setNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception {
        Food current = find(food);
        checkSharedWrite(current);
        checkOwner(current);
        writeNutrients(current, values, valueSource);
    }

    private void writeNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception {
        Map<Nutrient, FoodNutrient> existing = new EnumMap<>(Nutrient.class);
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getNutrient() == null || existing.containsKey(row.getNutrient())
                    || !values.containsKey(row.getNutrient()) || values.get(row.getNutrient()) == null) {
                // unknown codes, duplicates and values no longer given go; nobody restores a single value
                nutrientRepository.delete(row, true);
            } else {
                existing.put(row.getNutrient(), row);
            }
        }
        for (Map.Entry<Nutrient, Double> value : values.entrySet()) {
            if (value.getKey() == null || value.getValue() == null) {
                continue;
            }
            FoodNutrient row = existing.get(value.getKey());
            if (row == null) {
                row = new FoodNutrient();
                row.setFood(food);
                row.setOwner(food.getOwner());
                row.setNutrient(value.getKey());
            }
            row.setAmount(value.getValue());
            row.setValueSource(valueSource);
            nutrientRepository.save(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<RecipeIngredient> getIngredients(Food recipe) throws Exception {
        return ingredientRepository.findByRecipe(recipe);
    }

    @Override
    @CommonTx
    public Food setIngredients(Food recipe, List<RecipeIngredient> ingredients) throws Exception {
        if (!recipe.isRecipe()) {
            throw new IllegalArgumentException("Not a recipe: " + recipe.getName());
        }
        Food saved = save(recipe);
        for (RecipeIngredient old : ingredientRepository.findByRecipe(saved)) {
            ingredientRepository.delete(old, true);
        }
        int position = 0;
        for (RecipeIngredient ingredient : ingredients) {
            Food food = find(ingredient.getFood());
            if (food == null) {
                throw new IllegalArgumentException("An ingredient has no food");
            }
            if (food.getId().equals(saved.getId())) {
                throw new IllegalArgumentException("A recipe can't contain itself");
            }
            double amount = ingredient.getAmount() == null ? 0 : ingredient.getAmount();
            Amounts.Resolved resolved = Amounts.resolve(food, amount, ingredient.getPortion());
            RecipeIngredient row = new RecipeIngredient();
            row.setRecipe(saved);
            row.setFood(food);
            row.setOwner(saved.getOwner());
            row.setAmount(amount);
            row.setPortion(ingredient.getPortion());
            row.setGrams(food.isPerUnit() ? resolved.factor() : resolved.grams());
            row.setPosition(position++);
            row.setNote(ingredient.getNote());
            ingredientRepository.save(row);
        }
        return computeRecipe(saved);
    }

    @Override
    @CommonTx
    public void setIngredientsAsGiven(Food recipe, List<RecipeIngredient> ingredients) throws Exception {
        Food current = find(recipe);
        if (current == null || !current.isRecipe()) {
            throw new IllegalArgumentException("Not a recipe");
        }
        checkSharedWrite(current);
        checkOwner(current);
        for (RecipeIngredient old : ingredientRepository.findByRecipe(current)) {
            ingredientRepository.delete(old, true);
        }
        int position = 0;
        for (RecipeIngredient ingredient : ingredients) {
            Food food = find(ingredient.getFood());
            if (food == null) {
                throw new IllegalArgumentException("An ingredient has no food");
            }
            RecipeIngredient row = new RecipeIngredient();
            row.setRecipe(current);
            row.setFood(food);
            row.setOwner(current.getOwner());
            row.setAmount(ingredient.getAmount());
            row.setPortion(ingredient.getPortion());
            row.setGrams(ingredient.getGrams());
            row.setPosition(position++);
            row.setNote(ingredient.getNote());
            ingredientRepository.save(row);
        }
    }

    @Override
    @CommonTx
    public Food computeRecipe(Food recipe) throws Exception {
        Food current = find(recipe);
        if (current == null || current.getKind() != FoodKind.RECIPE) {
            throw new IllegalArgumentException("Not a recipe");
        }
        checkSharedWrite(current);
        checkOwner(current);
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        double raw = 0;
        for (RecipeIngredient ingredient : ingredientRepository.findByRecipe(current)) {
            Food food = ingredient.getFood();
            double amount = ingredient.getGrams() == null ? 0 : ingredient.getGrams();
            // per unit for a supplement (the "grams" hold units), per 100 g for the rest
            double factor = food.isPerUnit() ? amount : amount / 100.0;
            if (!food.isPerUnit()) {
                raw += amount;
            }
            for (Map.Entry<Nutrient, Double> value : getNutrients(food).entrySet()) {
                totals.merge(value.getKey(), value.getValue() * factor, Double::sum);
            }
        }
        current.setRawWeight(raw);
        Food saved = getRepository().save(current);
        Double weight = saved.getFinalWeight();
        Map<Nutrient, Double> per100 = new EnumMap<>(Nutrient.class);
        if (weight != null && weight > 0) {
            for (Map.Entry<Nutrient, Double> total : totals.entrySet()) {
                per100.put(total.getKey(), total.getValue() * 100.0 / weight);
            }
        }
        writeNutrients(saved, per100, RECIPE_VALUE_SOURCE);
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Long> findRecipeIdsUsing(Food food) throws Exception {
        return new ArrayList<>(ingredientRepository.findRecipeIdsUsing(food));
    }

    /** A shared food (no owner in the database) is changed by administrators and the application's own work only. */
    private void checkSharedWrite(Food food) throws Exception {
        if (food == null || food.getId() == null || sessionUserId() == null) {
            return;
        }
        List<Long> stored = getRepository().findStoredOwnerId(food.getId());
        boolean shared = !stored.isEmpty() && stored.getFirst() == null;
        if (shared && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
    }

    private Long sessionUserId() {
        try {
            return currentUser.getId();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
