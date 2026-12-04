package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.test.NomdTestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Recipes as the recipe view edits them: the final weight as water, portions by count, recipes in recipes. */
class RecipeEditTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 1);

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, double energy, double water) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.WATER, water), null);
        return food;
    }

    private static RecipeIngredient ingredient(Food food, double amount, String portion) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(amount);
        ingredient.setPortion(portion);
        return ingredient;
    }

    private static Food recipe(String name, Double cookedWeight, Portion... portions) {
        Food recipe = new Food();
        recipe.setName(name);
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(cookedWeight);
        recipe.setPortions(List.of(portions));
        return recipe;
    }

    @Test
    void theWeightGainedOrLostInCookingIsWater() throws Exception {
        login();
        Food pasta = food("dry pasta", 350, 10);
        // 200 g of dry pasta (20 g water) cooked to 500 g: 300 g of water taken in
        FoodService.RecipeValues cooked = foodService.computeValues(List.of(ingredient(pasta, 200, null)), 500.0);
        assertThat(cooked.rawWeight()).isEqualTo(200.0);
        assertThat(cooked.finalWeight()).isEqualTo(500.0);
        assertThat(cooked.totals().get(Nutrient.WATER)).isCloseTo(320.0, within(1e-9));
        assertThat(cooked.per100().get(Nutrient.WATER)).isCloseTo(64.0, within(1e-9));
        assertThat(cooked.per100().get(Nutrient.ENERGY)).isCloseTo(140.0, within(1e-9));

        Food broth = food("broth", 20, 95);
        // 1000 g of broth (950 g water) boiled down to 600 g: 400 g of water gone
        FoodService.RecipeValues reduced = foodService.computeValues(List.of(ingredient(broth, 1000, null)), 600.0);
        assertThat(reduced.totals().get(Nutrient.WATER)).isCloseTo(550.0, within(1e-9));
        // never below zero
        FoodService.RecipeValues dried = foodService.computeValues(List.of(ingredient(pasta, 200, null)), 100.0);
        assertThat(dried.totals().get(Nutrient.WATER)).isZero();
        // not weighed: the raw weight, the water as it is
        FoodService.RecipeValues raw = foodService.computeValues(List.of(ingredient(pasta, 200, null)), null);
        assertThat(raw.finalWeight()).isEqualTo(200.0);
        assertThat(raw.per100().get(Nutrient.WATER)).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void portionsByCountFollowTheFinalWeightAndTheDiaryFollowsThem() throws Exception {
        login();
        Food potatoes = food("potatoes", 80, 79);
        Food recipe = recipe(uniqueName("soup"), 1200.0,
                new Portion("cup", "large cup", null, 6.0), new Portion("bowl", "bowl", 300.0));
        FoodEditService.Saved saved = foodEditService.saveRecipe(recipe, List.of(ingredient(potatoes, 1000, null)));
        recipe = saved.food();
        assertThat(recipe.getPortion("cup").grams()).isEqualTo(200.0);
        assertThat(recipe.getPortion("cup").servings()).isEqualTo(6.0);
        assertThat(recipe.getPortion("bowl").grams()).isEqualTo(300.0);
        assertThat(recipe.getPortion("bowl").isByCount()).isFalse();

        DiaryEntry inCups = diaryService.log(DAY, recipe, 1, "cup", null);
        DiaryEntry inBowls = diaryService.log(DAY, recipe, 1, "bowl", null);
        assertThat(inCups.getGrams()).isEqualTo(200.0);

        // weighed again: a sixth of 1500 g
        recipe.setCookedWeight(1500.0);
        saved = foodEditService.saveRecipe(recipe, foodService.getIngredients(recipe).stream()
                .map(i -> ingredient(i.getFood(), i.getAmount(), i.getPortion())).toList());
        assertThat(saved.food().getPortion("cup").grams()).isEqualTo(250.0);
        assertThat(saved.entriesUpdated()).isEqualTo(1);
        assertThat(diaryService.find(inCups.getId()).getGrams()).isEqualTo(250.0);
        assertThat(diaryService.find(inBowls.getId()).getGrams()).isEqualTo(300.0);
    }

    @Test
    void aRecipeInARecipeFollowsItAndCantContainItself() throws Exception {
        login();
        Food cabbage = food("cabbage", 25, 92);
        Food fried = foodEditService.saveRecipe(recipe(uniqueName("fried cabbage"), null,
                new Portion("half", "half", null, 2.0)), List.of(ingredient(cabbage, 400, null))).food();
        assertThat(fried.getPortion("half").grams()).isEqualTo(200.0);
        Food dinner = foodEditService.saveRecipe(recipe(uniqueName("dinner"), null),
                List.of(ingredient(fried, 1, "half"))).food();
        assertThat(foodService.getIngredients(dinner).getFirst().getGrams()).isEqualTo(200.0);
        assertThat(foodService.getNutrients(dinner).get(Nutrient.ENERGY)).isCloseTo(25.0, within(1e-9));

        // the fried cabbage gets more cabbage: half of it is heavier, and the dinner follows
        FoodEditService.Saved saved = foodEditService.saveRecipe(fried, List.of(ingredient(cabbage, 600, null)));
        assertThat(saved.recipesUpdated()).isEqualTo(1);
        assertThat(foodService.getIngredients(dinner).getFirst().getGrams()).isEqualTo(300.0);

        // the dinner in the fried cabbage would contain the fried cabbage
        Food friedAgain = foodService.find(fried.getId());
        assertThatThrownBy(() -> foodEditService.saveRecipe(friedAgain,
                List.of(ingredient(cabbage, 600, null), ingredient(dinner, 100, null))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("itself");
    }
}
