package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Saving a food as the food view does, and what follows in the diary and recipes; copying foods. */
class FoodEditTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 4);

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food bread() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("bread"));
        food.setPortions(List.of(new Portion("slice", "1 slice", 100.0), new Portion("roll", "1 roll", 60.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 250.0), null);
        return food;
    }

    @Test
    void entriesInAChangedPortionKeepTheirPortionsAndGetTheNewGrams() throws Exception {
        login();
        Food bread = bread();
        DiaryEntry inSlices = diaryService.log(DAY, bread, 2, "slice", null);
        DiaryEntry inRolls = diaryService.log(DAY, bread, 1, "roll", null);
        DiaryEntry inGrams = diaryService.log(DAY, bread, 80, null, null);

        FoodEditService.DiaryUse use = foodEditService.diaryUse(bread);
        assertThat(use.entries()).isEqualTo(3);
        assertThat(use.inPortions(Set.of("slice"))).isEqualTo(1);

        Food edited = foodService.find(bread.getId());
        // the slice weighs half, the roll is gone
        edited.setPortions(List.of(new Portion("slice", "1 slice", 50.0)));
        assertThat(foodEditService.changedPortions(edited)).containsExactlyInAnyOrder("slice", "roll");
        FoodEditService.Saved saved = foodEditService.save(edited, null);
        assertThat(saved.entriesUpdated()).isEqualTo(2);

        DiaryEntry slices = diaryService.find(inSlices.getId());
        assertThat(slices.getAmount()).isEqualTo(2.0);
        assertThat(slices.getGrams()).isEqualTo(100.0);
        assertThat(slices.getFactor()).isCloseTo(1.0, within(1e-9));
        DiaryEntry rolls = diaryService.find(inRolls.getId());
        assertThat(rolls.getPortion()).isNull();
        assertThat(rolls.getGrams()).isEqualTo(60.0);
        assertThat(rolls.getAmount()).isEqualTo(60.0);
        DiaryEntry grams = diaryService.find(inGrams.getId());
        assertThat(grams.getGrams()).isEqualTo(80.0);
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.ENERGY)).isCloseTo(250 * (1.0 + 0.6 + 0.8), within(1e-9));
    }

    @Test
    void newValuesChangeTheDiaryAndTheRecipesUsingTheFood() throws Exception {
        login();
        Food bread = bread();
        diaryService.log(DAY.plusDays(1), bread, 100, null, null);
        Food recipe = new Food();
        recipe.setName(uniqueName("toast"));
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.save(recipe);
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(bread);
        ingredient.setAmount(1.0);
        ingredient.setPortion("slice");
        recipe = foodService.setIngredients(recipe, List.of(ingredient));
        assertThat(foodService.getNutrients(recipe).get(Nutrient.ENERGY)).isCloseTo(250, within(1e-9));

        Food edited = foodService.find(bread.getId());
        edited.setName(edited.getName() + " (wholemeal)");
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.ENERGY, 230.0);
        values.put(Nutrient.FIBER, 7.0);
        FoodEditService.Saved saved = foodEditService.save(edited, values);

        assertThat(saved.food().getName()).endsWith("(wholemeal)");
        assertThat(saved.recipesUpdated()).isEqualTo(1);
        assertThat(foodService.getNutrients(bread)).containsEntry(Nutrient.FIBER, 7.0);
        assertThat(diaryService.totals(DAY.plusDays(1), DAY.plusDays(1)).get(Nutrient.ENERGY)).isCloseTo(230, within(1e-9));
        assertThat(foodService.getNutrients(foodService.find(recipe.getId())).get(Nutrient.ENERGY)).isCloseTo(230, within(1e-9));
    }

    /** A recipe that has the food and another recipe with it is computed once, after that recipe. */
    @Test
    void aRecipeIsComputedAfterTheRecipesItUses() throws Exception {
        login();
        Food bread = bread();
        Food crumbs = recipeOf("crumbs", bread);
        Food coating = recipeOf("coating", crumbs);
        Food dish = recipeOf("dish", bread, crumbs, coating);

        Food edited = foodService.find(bread.getId());
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.ENERGY, 310.0);
        FoodEditService.Saved saved = foodEditService.save(edited, values);

        assertThat(saved.recipesUpdated()).isEqualTo(3);
        for (Food recipe : List.of(crumbs, coating, dish)) {
            assertThat(foodService.getNutrients(foodService.find(recipe.getId())).get(Nutrient.ENERGY))
                    .isCloseTo(310, within(1e-9));
        }
    }

    private Food recipeOf(String name, Food... foods) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        List<RecipeIngredient> ingredients = new java.util.ArrayList<>();
        for (Food food : foods) {
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(food);
            ingredient.setAmount(100.0);
            ingredients.add(ingredient);
        }
        return foodService.setIngredients(foodService.save(recipe), ingredients);
    }

    @Test
    void aDatabaseFoodIsCopiedIntoTheUsersFoods() throws Exception {
        loginAdmin();
        Food shared = new Food();
        shared.setName(uniqueName("shared oats"));
        shared.setSource("usda-test");
        shared.setSourceId(UUID.randomUUID().toString());
        shared.setCategory("Cereals");
        shared.setBrand("Test Mill");
        shared.setPortions(List.of(new Portion("cup", "1 cup", 81.0)));
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.ENERGY, 379.0, Nutrient.PROTEIN, 13.2), null);

        login();
        Food database = shared;
        // the database's food is not the user's to change
        assertThatThrownBy(() -> foodEditService.save(database, null)).isInstanceOf(SecurityException.class);

        Food copy = foodEditService.duplicate(shared, shared.getName() + " [copy]");
        assertThat(copy.isShared()).isFalse();
        assertThat(copy.getSource()).isEqualTo(FoodSources.CUSTOM);
        assertThat(copy.getCategory()).isEqualTo("Cereals");
        assertThat(copy.getPortions()).containsExactly(new Portion("cup", "1 cup", 81.0));
        assertThat(foodService.getNutrients(copy)).containsEntry(Nutrient.ENERGY, 379.0).containsEntry(Nutrient.PROTEIN, 13.2);
        // the values still say where they came from
        assertThat(foodService.getValueSource(copy)).isEqualTo("usda-test");
        assertThat(foodEditService.categories()).contains("Cereals");
        assertThat(copy.getBrand()).isEqualTo("Test Mill");
        assertThat(foodEditService.brands()).contains("Test Mill");
    }

    @Test
    void theOfferedPortionFollowsTheFoodThenTheSetting() throws Exception {
        Food food = new Food();
        food.setPortions(List.of(new Portion("a", "1 piece", 30.0), new Portion("b", "1 box", 300.0)));
        assertThat(food.offeredPortion(false)).isNull();
        assertThat(food.offeredPortion(true)).isEqualTo("a");
        food.setDefaultPortion("b");
        assertThat(food.offeredPortion(false)).isEqualTo("b");
        food.setDefaultPortion(Food.GRAMS);
        assertThat(food.offeredPortion(true)).isNull();
        food.setDefaultPortion("gone");
        assertThat(food.offeredPortion(true)).isEqualTo("a");
        assertThat(new Food().offeredPortion(true)).isNull();
    }
}
