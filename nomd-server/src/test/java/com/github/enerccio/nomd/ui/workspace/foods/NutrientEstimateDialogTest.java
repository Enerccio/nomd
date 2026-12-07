package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The list of foods lacking water, fiber or sugars: the model fills in the numbers, the user saves the checked ones. */
class NutrientEstimateDialogTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private NutrientEstimateService estimateService;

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
    void theModelFillsInTheMissingValuesOfARecipesIngredientsAndTheCheckedOnesAreSaved() throws Exception {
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

        NutrientEstimateDialog dialog = new NutrientEstimateDialog(estimateService.candidates(sauce), () -> { });
        dialog.open();
        assertThat(dialog.foodsForTest()).extracting(Food::getId).containsExactlyInAnyOrder(tomatoes.getId(), onion.getId());

        llm.enqueue(MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"water\", \"grams\": 92.4, \"reason\": \"canned tomatoes\"}"),
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"fiber\", \"grams\": 1.3, \"reason\": \"canned tomatoes\"}"),
                MockLLMResponse.text("Done; the onion I can't tell."));
        // the user says what the onion is: the model is told, taking it over the name
        dialog.setNoteForTest(onion, "dried onion flakes");
        dialog.askForTest();
        waitFor(dialog::isWorking);
        assertThat(llm.lastCompletionRequest().getMessages("user").getFirst())
                .contains("The user now describes it: dried onion flakes");
        // every row asked; describing one anew lets it be asked again
        assertThat(dialog.canAskForTest()).isFalse();
        dialog.setNoteForTest(onion, "dried onion flakes, salted");
        assertThat(dialog.canAskForTest()).isTrue();

        assertThat(dialog.valueForTest(tomatoes, Nutrient.WATER)).isEqualTo(92.4);
        assertThat(dialog.valueForTest(tomatoes, Nutrient.FIBER)).isEqualTo(1.3);
        assertThat(dialog.valueForTest(tomatoes, Nutrient.SUGARS)).isNull();
        assertThat(dialog.valueForTest(onion, Nutrient.WATER)).isNull();
        // more sugars than the 6 g of carbohydrates: refused, and the status says how much fits
        dialog.setValueForTest(tomatoes, Nutrient.SUGARS, 7.0);
        dialog.saveForTest();
        assertThat(estimateService.estimated(tomatoes)).isEmpty();
        assertThat(dialog.statusForTest()).contains(tomatoes.getName()).contains("6 g");
        // the user fills in the sugars of the tomatoes themselves
        dialog.setValueForTest(tomatoes, Nutrient.SUGARS, 3.5);
        dialog.saveForTest();

        Map<Nutrient, Double> saved = foodService.getNutrients(foodService.find(tomatoes.getId()));
        assertThat(saved).containsEntry(Nutrient.WATER, 92.4).containsEntry(Nutrient.FIBER, 1.3)
                .containsEntry(Nutrient.SUGARS, 3.5);
        assertThat(estimateService.estimated(tomatoes)).containsExactlyInAnyOrder(Nutrient.WATER, Nutrient.FIBER,
                Nutrient.SUGARS);
        assertThat(foodService.getNutrients(foodService.find(onion.getId()))).doesNotContainKey(Nutrient.WATER);
        // the recipe follows: 400 g of its 500 g at 92.4 %
        assertThat(foodService.getNutrients(foodService.find(sauce.getId())).get(Nutrient.WATER))
                .isCloseTo(73.92, org.assertj.core.api.Assertions.within(1e-9));
    }
}
