package com.github.enerccio.nomd.ui.workspace.foods;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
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

    @Autowired
    private com.github.enerccio.nomd.domain.service.BatchService batchService;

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
    void theMassChangeMarksTheRecipesFoundEatenUpAndBack() throws Exception {
        login();
        String tag = uniqueName("tag").replaceAll("[^A-Za-z0-9]", "");
        Food never = food("Soup " + tag, FoodKind.RECIPE, null, 50);
        Food stored = food("Stew " + tag, FoodKind.RECIPE, null, 120);
        Food eaten = food("Pie " + tag, FoodKind.RECIPE, null, 300);
        Food other = food("Cake " + uniqueName("other"), FoodKind.RECIPE, null, 400);
        batchService.store(stored, null);
        batchService.store(other, null);
        batchService.close(batchService.store(eaten, null), BatchStatus.FINISHED, null);

        AtomicInteger changed = new AtomicInteger();
        FoodSearchDialog dialog = FoodSearchDialog.massEatenUp(changed::incrementAndGet);
        dialog.open();
        dialog.searchForTest(tag, null, null, null, null, null, null, false, false, true);
        // the preview: whether each is eaten up, a recipe never stored has no storage
        assertThat(dialog.resultsForTest()).containsExactlyInAnyOrder(never, stored, eaten);
        assertThat(dialog.eatenUpForTest(never)).isNull();
        assertThat(dialog.eatenUpForTest(stored)).isFalse();
        assertThat(dialog.eatenUpForTest(eaten)).isTrue();

        dialog.changeForTest(true);
        assertThat(changed.get()).isEqualTo(1);
        assertThat(notifications()).anyMatch(text -> text.contains("2 recipes changed"));
        for (Food recipe : List.of(never, stored, eaten)) {
            assertThat(dialog.eatenUpForTest(recipe)).isTrue();
            assertThat(batchService.storage(recipe)).isNull();
        }
        // a recipe the search did not find is left
        assertThat(batchService.storage(other)).isNotNull();

        dialog.changeForTest(false);
        // the one that was only marked is not stored again
        assertThat(dialog.eatenUpForTest(never)).isNull();
        assertThat(batchService.storage(never)).isNull();
        for (Food recipe : List.of(stored, eaten)) {
            assertThat(dialog.eatenUpForTest(recipe)).isFalse();
            assertThat(batchService.storage(recipe)).isNotNull();
        }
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
