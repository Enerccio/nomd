package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The foods' advanced search and the language model's search from a description: they find, a click opens. */
class FoodSearchUITest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    private Food food(String name, FoodKind kind, String notes, double kcal) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setKind(kind);
        food.setNotes(notes);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        return food;
    }

    @Test
    void theAdvancedSearchFindsByTheNotesAndOpensAFood() throws Exception {
        login();
        String tag = uniqueName("tag").replaceAll("[^A-Za-z0-9]", "");
        Food stew = food("Stew " + tag, FoodKind.RECIPE, "Christmas, from grandma", 120);
        food("Pie " + tag, FoodKind.RECIPE, null, 300);
        Food tea = food("Tea " + tag, FoodKind.FOOD, "Christmas blend", 1);

        AtomicReference<Food> opened = new AtomicReference<>();
        FoodSearchDialog recipes = new FoodSearchDialog(FoodSection.RECIPES, opened::set);
        recipes.open();
        recipes.searchForTest(tag + " christmas", null, null, null, null, null, null, false, false, false);
        // the recipes only
        assertThat(recipes.resultsForTest()).containsExactly(stew);
        recipes.searchForTest(tag, null, null, null, null, Nutrient.ENERGY, 200.0, false, false, true);
        assertThat(recipes.resultsForTest()).extracting(Food::getName).containsExactly("Pie " + tag);
        recipes.searchForTest(tag, null, null, null, null, null, null, true, false, false);
        assertThat(recipes.resultsForTest()).containsExactly(stew);
        recipes.openForTest(stew);
        assertThat(opened.get()).isEqualTo(stew);

        FoodSearchDialog custom = new FoodSearchDialog(FoodSection.CUSTOM_FOODS, opened::set);
        custom.open();
        custom.searchForTest(tag, FoodKind.FOOD, null, null, null, null, null, false, false, false);
        assertThat(custom.resultsForTest()).containsExactly(tea);
    }

    @Test
    void theModelFindsAFoodFromADescriptionAndShowsIt() throws Exception {
        login();
        createAI();
        String tag = uniqueName("tag").replaceAll("[^A-Za-z0-9]", "");
        Food stew = food("Stew " + tag, FoodKind.RECIPE, "Christmas, from grandma", 120);

        AtomicReference<Food> opened = new AtomicReference<>();
        FoodFinderDialog dialog = new FoodFinderDialog(FoodSection.RECIPES, opened::set);
        dialog.open();
        llm.enqueue(MockLLMResponse.toolCall("search_my_foods", "{\"words\": \"" + tag + " grandma\"}"),
                MockLLMResponse.toolCall("show_foods", "{\"ids\": \"" + stew.getId() + "\"}"),
                MockLLMResponse.text("Grandma's **stew**."));
        dialog.ask("the stew grandma made");
        llm.awaitCompletionRequests(3, Duration.ofSeconds(20));
        for (int i = 0; i < 1000 && dialog.workingForTest(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        assertThat(dialog.messagesForTest()).containsExactly("the stew grandma made", "Grandma's **stew**.");
        assertThat(dialog.resultsForTest()).containsExactly(stew);
        // the model saw the stew's notes
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).contains("grandma");
        dialog.openForTest(stew);
        assertThat(opened.get()).isEqualTo(stew);
    }
}
