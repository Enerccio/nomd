package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class FoodServiceTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    private Food food(String name, Map<Nutrient, Double> values, Portion... portions) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setPortions(List.of(portions));
        food = foodService.save(food);
        foodService.setNutrients(food, values, null);
        return food;
    }

    private static RecipeIngredient ingredient(Food food, double amount, String portion) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(amount);
        ingredient.setPortion(portion);
        return ingredient;
    }

    @Test
    void nutrientsAreReplaced() throws Exception {
        login();
        Food food = food(uniqueName("oats"), Map.of(Nutrient.ENERGY, 370.0, Nutrient.FIBER, 10.0));

        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 380.0, Nutrient.MAGNESIUM, 130.0), "label");

        assertThat(foodService.getNutrients(food)).containsExactly(
                Map.entry(Nutrient.ENERGY, 380.0), Map.entry(Nutrient.MAGNESIUM, 130.0));
    }

    @Test
    void recipeIsPerCookedWeight() throws Exception {
        login();
        Food rice = food(uniqueName("rice"), Map.of(Nutrient.ENERGY, 350.0, Nutrient.PROTEIN, 7.0));
        Food butter = food(uniqueName("butter"), Map.of(Nutrient.ENERGY, 720.0, Nutrient.FAT, 80.0),
                new Portion("tbsp", "1 tablespoon", 15.0));
        Food recipe = new Food();
        recipe.setName(uniqueName("rice pot"));
        recipe.setKind(FoodKind.RECIPE);

        recipe = foodService.setIngredients(recipe, List.of(ingredient(rice, 200, null), ingredient(butter, 2, "tbsp")));

        // raw 230 g, not weighed: per 100 g of the raw weight
        assertThat(recipe.getRawWeight()).isEqualTo(230.0);
        double energy = 350 * 2 + 720 * 0.3;
        assertThat(foodService.getNutrients(recipe).get(Nutrient.ENERGY)).isCloseTo(energy * 100 / 230, within(1e-9));

        // weighed after cooking: the rice took up water
        recipe.setCookedWeight(600.0);
        recipe = foodService.save(recipe);
        recipe = foodService.computeRecipe(recipe);
        Map<Nutrient, Double> values = foodService.getNutrients(recipe);
        assertThat(values.get(Nutrient.ENERGY)).isCloseTo(energy * 100 / 600, within(1e-9));
        assertThat(values.get(Nutrient.FAT)).isCloseTo(80 * 0.3 * 100 / 600, within(1e-9));
        assertThat(foodService.getIngredients(recipe)).extracting(RecipeIngredient::getGrams).containsExactly(200.0, 30.0);
        assertThat(foodService.findRecipeIdsUsing(butter)).containsExactly(recipe.getId());
    }

    @Test
    void sharedFoodsAreSeenByAllAndChangedByAdministrators() throws Exception {
        loginAdmin();
        Food shared = new Food();
        shared.setName(uniqueName("shared banana"));
        shared.setSource("usda");
        shared.setSourceId("12345");
        shared.setBarcodes(List.of("4000000000001"));
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.ENERGY, 89.0), null);
        assertThat(shared.isShared()).isTrue();

        login();
        Food own = food(shared.getName() + ", own", Map.of());
        assertThat(foodService.search(shared.getName(), 10)).extracting(Food::getId)
                .containsExactly(own.getId(), shared.getId());
        assertThat(foodService.findByBarcode("4000000000001")).extracting(Food::getId).containsExactly(shared.getId());
        assertThat(foodService.findBySource("usda", "12345").getId()).isEqualTo(shared.getId());
        assertThat(foodService.findVisible(shared.getUuid())).isNotNull();

        Food mine = shared;
        mine.setName("renamed");
        assertThatThrownBy(() -> foodService.save(mine)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> foodService.setNutrients(mine, Map.of(), null)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> foodService.saveShared(new Food())).isInstanceOf(SecurityException.class);
    }

    @Test
    void otherUsersFoodsStayHidden() throws Exception {
        login();
        Food food = food(uniqueName("private food"), Map.of());
        login();
        assertThat(foodService.findVisible(food.getUuid())).isNull();
        assertThat(foodService.search(food.getName(), 10)).isEmpty();
    }

    @Test
    void deletingARecipeTrashesItsIngredients() throws Exception {
        login();
        Food flour = food(uniqueName("flour"), Map.of(Nutrient.ENERGY, 350.0));
        Food recipe = new Food();
        recipe.setName(uniqueName("bread"));
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.setIngredients(recipe, List.of(ingredient(flour, 500, null)));

        foodService.delete(recipe, false);

        assertThat(foodService.getIngredients(recipe)).isEmpty();
        assertThat(foodService.getNutrients(recipe)).isNotEmpty();
    }
}
