package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The list of foods without water: the model fills in the numbers, the user saves the checked ones. */
class WaterEstimateDialogTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 30.0, Nutrient.PROTEIN, 1.0, Nutrient.FAT, 0.5,
                Nutrient.CARBS, 6.0), null);
        return food;
    }

    private void waitFor(java.util.function.BooleanSupplier working) throws Exception {
        for (int i = 0; i < 2000 && working.getAsBoolean(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();
    }

    @Test
    void theModelFillsInTheWaterOfARecipesIngredientsAndTheCheckedOnesAreSaved() throws Exception {
        login();
        createAI();
        Food tomatoes = food("canned tomatoes");
        Food onion = food("onion");
        RecipeIngredient first = new RecipeIngredient();
        first.setFood(tomatoes);
        first.setAmount(400.0);
        RecipeIngredient second = new RecipeIngredient();
        second.setFood(onion);
        second.setAmount(100.0);
        Food sauce = new Food();
        sauce.setName(uniqueName("sauce"));
        sauce.setKind(FoodKind.RECIPE);
        sauce = foodEditService.saveRecipe(sauce, List.of(first, second)).food();

        WaterEstimateDialog dialog = new WaterEstimateDialog(waterEstimateService.candidates(sauce), () -> { });
        dialog.open();
        assertThat(dialog.foodsForTest()).extracting(Food::getId).containsExactlyInAnyOrder(tomatoes.getId(), onion.getId());

        llm.enqueue(MockLLMResponse.toolCall("propose_water", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"grams\": 92.4, \"reason\": \"canned tomatoes\"}"),
                MockLLMResponse.text("Done; the onion I can't tell."));
        dialog.askForTest();
        waitFor(dialog::isWorking);

        assertThat(dialog.waterForTest(tomatoes)).isEqualTo(92.4);
        assertThat(dialog.waterForTest(onion)).isNull();
        dialog.saveForTest();

        assertThat(foodService.getNutrients(foodService.find(tomatoes.getId())).get(Nutrient.WATER)).isEqualTo(92.4);
        assertThat(waterEstimateService.isEstimated(tomatoes)).isTrue();
        assertThat(foodService.getNutrients(foodService.find(onion.getId()))).doesNotContainKey(Nutrient.WATER);
        // the recipe follows: 400 g of its 500 g at 92.4 %
        assertThat(foodService.getNutrients(foodService.find(sauce.getId())).get(Nutrient.WATER))
                .isCloseTo(73.92, org.assertj.core.api.Assertions.within(1e-9));
    }
}
