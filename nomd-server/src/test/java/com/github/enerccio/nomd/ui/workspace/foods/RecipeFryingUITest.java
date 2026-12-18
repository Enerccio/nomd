package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.ui.components.food.RecipeFrying;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A deep-fried recipe on the web: the oil weighed before and after frying counts what the food took in as an
 * ingredient, and the language model estimates the crumbs left in the oil and the oil lost otherwise.
 */
class RecipeFryingUITest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    private Food food(String name, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        return foodService.find(food.getId());
    }

    private void waitFor(java.util.function.BooleanSupplier working) throws Exception {
        for (int i = 0; i < 2000 && working.getAsBoolean(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();
    }

    @Test
    void theOilTheFoodTookInIsCountedAndTheModelEstimatesTheCrumbs() throws Exception {
        login();
        Food oil = food("frying oil", 900);
        Food potatoes = food("potatoes", 80);
        Food recipe = new Food();
        recipe.setName(uniqueName("fries"));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(400.0);
        RecipeIngredient part = new RecipeIngredient();
        part.setFood(potatoes);
        part.setAmount(500.0);
        recipe = foodEditService.saveRecipe(recipe, List.of(part)).food();

        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        RecipeFrying frying = view.fryingForTest();
        frying.setForTest(oil, 1000.0, 940.0, null, null);
        assertThat(frying.uptakeForTest()).contains("60 g").contains("540 kcal");
        assertThat(view.isDirty()).isTrue();
        view.saveForTest();

        List<RecipeIngredient> saved = foodService.getIngredients(foodService.find(recipe.getId()));
        assertThat(saved).hasSize(2);
        assertThat(saved.getLast().isFrying()).isTrue();
        assertThat(saved.getLast().getGrams()).isEqualTo(60.0);
        assertThat(foodService.getNutrients(foodService.find(recipe.getId())).get(Nutrient.ENERGY))
                .isCloseTo((400 + 540) / 4.0, within(0.01));

        // the model: 5 g of crumbs, 3 g spattered
        createAI();
        llm.enqueue(MockLLMResponse.toolCall("set_frying_estimate",
                        "{\"crumbs\": 5, \"loss\": 3, \"reason\": \"Some batter on the bottom.\"}"),
                MockLLMResponse.text("5 g of crumbs and 3 g spattered: 62 g taken in."));
        FryingEstimateDialog dialog = frying.estimateForTest();
        dialog.askForTest("battered, 6 minutes");
        waitFor(dialog::isWorking);
        assertThat(frying.crumbsForTest()).isEqualTo(5.0);
        assertThat(frying.uptakeForTest()).contains("62 g");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("Oil before frying: 1000 g").contains("Oil after frying: 940 g").contains(potatoes.getName());
        view.saveForTest();
        Food fried = foodService.find(recipe.getId());
        assertThat(fried.getFryingNote()).isEqualTo("Some batter on the bottom.");
        assertThat(fried.fryingUptake()).isEqualTo(62.0);

        // opened again, the frying is shown; switched off, the oil goes
        FoodItemView again = new FoodItemView(fried, () -> { }, f -> { });
        UI.getCurrent().add(again.create());
        assertThat(again.fryingForTest().uptakeForTest()).contains("62 g");
        assertThat(again.isDirty()).isFalse();
        again.fryingForTest().setForTest(null, null, null, null, null);
        again.saveForTest();
        assertThat(foodService.getIngredients(foodService.find(recipe.getId()))).hasSize(1);
        assertThat(foodService.find(recipe.getId()).getFryingBefore()).isNull();
    }
}
