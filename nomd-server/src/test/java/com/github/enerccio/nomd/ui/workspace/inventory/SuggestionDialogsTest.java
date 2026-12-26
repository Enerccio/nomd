package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.mvysny.kaributesting.v10.LocatorJ;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/** "What should I eat?" and "What can I cook?" as the web shows them. */
class SuggestionDialogsTest extends PlatformUITestBase {

    @Autowired
    private StockService stockService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        return food;
    }

    private static void await(BooleanSupplier working) throws Exception {
        for (int i = 0; i < 1000 && working.getAsBoolean(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        assertThat(working.getAsBoolean()).isFalse();
    }

    private static void open(Dialog dialog) {
        dialog.open();
        MockVaadin.clientRoundtrip();
    }

    @Test
    void aSuggestionGoesIntoTheDiaryPlanned() throws Exception {
        login();
        createAI();
        EatDialog unused = new EatDialog(null, () -> { });
        open(unused);
        assertThat(unused.statusForTest()).startsWith("You don't keep an inventory yet");
        unused.close();

        Food cheese = food("cheese", 350);
        stockService.add(NewLot.of(cheese, StockUnit.PACKAGE, 2.0, 100.0));
        llm.enqueue(MockLLMResponse.toolCall("suggest_meals", """
                {"meals": [{"title": "Cheese plate", "meal": "Snacks", "foods": [{"food": "%s", "packages": 0.5}]}]}"""
                .formatted(cheese.getId())), MockLLMResponse.text("Cheese."));
        List<String> logged = new ArrayList<>();
        EatDialog dialog = new EatDialog(null, () -> logged.add("yes"));
        open(dialog);
        dialog.askForTest("quick");
        await(dialog::isWorking);
        assertThat(dialog.statusForTest()).isEqualTo("Cheese.");
        LocatorJ._click(LocatorJ._get(dialog.ideasForTest(), Button.class, spec -> spec.withText("Plan it")));
        assertThat(logged).hasSize(1);
        List<DiaryEntry> entries = diaryService.findDay(stockService.today());
        assertThat(entries).singleElement().satisfies(entry -> {
            assertThat(entry.isPlanned()).isTrue();
            assertThat(entry.getMealGroup()).isEqualTo("Snacks");
            assertThat(entry.getGrams()).isEqualTo(50);
        });
    }

    @Test
    void theRecipesAreListedAndOpened() throws Exception {
        login();
        createAI();
        Food cheese = food("cheese", 350);
        Food bread = food("bread", 250);
        Food toast = new Food();
        toast.setName(uniqueName("toast"));
        toast.setKind(FoodKind.RECIPE);
        List<RecipeIngredient> parts = new ArrayList<>();
        for (Food food : List.of(cheese, bread)) {
            RecipeIngredient part = new RecipeIngredient();
            part.setFood(food);
            part.setAmount(50.0);
            parts.add(part);
        }
        toast = foodEditService.saveRecipe(toast, parts).food();
        stockService.add(NewLot.of(cheese, StockUnit.PACKAGE, 2.0, 100.0));
        List<Food> opened = new ArrayList<>();
        CookDialog dialog = new CookDialog(opened::add);
        open(dialog);
        assertThat(llm.getCompletionRequests()).isEmpty();
        String name = toast.getName();
        LocatorJ._assertOne(dialog.listsForTest().get(1), com.vaadin.flow.component.html.Span.class,
                spec -> spec.withText("Missing: " + bread.getName()));
        LocatorJ._click(LocatorJ._get(dialog.listsForTest().get(1), Button.class, spec -> spec.withText(name)));
        assertThat(opened).singleElement().satisfies(food -> assertThat(food.getName()).isEqualTo(name));
    }
}
