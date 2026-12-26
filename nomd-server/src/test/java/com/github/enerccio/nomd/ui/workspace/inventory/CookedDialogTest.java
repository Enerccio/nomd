package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.ui.workspace.foods.FoodItemView;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** A recipe's page says what of it is at home, and the Cooked dialog takes it, corrected by the user. */
class CookedDialogTest extends PlatformUITestBase {

    @Autowired
    private StockService stockService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private BatchService batchService;
    @Autowired
    private CookingService cookingService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    private Food recipe(Object... of) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName("dish"));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setPortions(List.of(new Portion("bowl", "1 bowl", null, 4.0)));
        List<RecipeIngredient> parts = new ArrayList<>();
        for (int i = 0; i < of.length; i += 2) {
            RecipeIngredient part = new RecipeIngredient();
            part.setFood((Food) of[i]);
            part.setAmount(((Number) of[i + 1]).doubleValue());
            parts.add(part);
        }
        return foodEditService.saveRecipe(recipe, parts).food();
    }

    private double grams(Food food) throws Exception {
        return stockService.ofFood(food).stream().mapToDouble(Lot::measure).sum();
    }

    private Lot named(String name) throws Exception {
        return stockService.add(new NewLot(null, name, null, StockUnit.STAPLE, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null));
    }

    @Test
    void thePageSaysWhatIsAtHomeAndTheDialogTakesIt() throws Exception {
        login();
        Food rice = food("rice");
        Food butter = food("butter");
        Food margarine = food("margarine");
        Food oil = food("Oil, olive");
        Food dish = recipe(rice, 200, butter, 50, oil, 10);
        FoodItemView view = new FoodItemView(dish, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        RecipeAtHome atHome = view.atHomeForTest();
        assertThat(atHome.isVisible()).as("no inventory is kept").isFalse();

        stockService.add(NewLot.of(rice, StockUnit.PACKAGE, 1.0, 150.0));
        Lot spread = stockService.add(NewLot.of(margarine, StockUnit.PACKAGE, 1.0, 250.0));
        Lot olive = named("Olive oil");
        atHome.reload(dish);
        assertThat(atHome.isVisible()).isTrue();
        assertThat(atHome.linesForTest().getFirst()).contains("150 g of 200 g at home").contains("Missing")
                .contains("Is it your “Olive oil”?");
        atHome.itIsForTest(oil, olive);
        atHome.shareForTest(2.0, "bowl");
        assertThat(atHome.linesForTest().getFirst()).contains("100 g").doesNotContain("Is it your");

        CookedDialog dialog = new CookedDialog(dish, 2.0, "bowl", view::saveForTest);
        dialog.open();
        MockVaadin.clientRoundtrip();
        assertThat(dialog.amountsForTest()).containsExactly(100.0);
        assertThat(dialog.textForTest()).contains("always at home");
        dialog.shareForTest(1.0, null);
        assertThat(dialog.amountsForTest()).containsExactly(150.0);
        assertThat(dialog.textForTest()).contains("the last there is");
        dialog.pickForTest(butter, spread, true);
        assertThat(dialog.amountsForTest()).containsExactly(150.0, 50.0);
        dialog.amountForTest(0, 120.0);
        dialog.storeForTest(true);
        dialog.cookForTest();
        assertThat(dialog.isOpened()).isFalse();
        // pressed twice it is cooked once
        dialog.cookForTest();
        assertThat(grams(rice)).isEqualTo(30, within(0.01));
        assertThat(grams(margarine)).isEqualTo(200, within(0.01));
        assertThat(batchService.remaining(batchService.storage(dish))).isEqualTo(260);
        assertThat(linkService.standInLinks()).hasSize(1);

        atHome.reload(dish);
        assertThat(atHome.linesForTest().get(1)).contains("Cooked on").contains(rice.getName() + " 120 g");
        assertThat(atHome.linesForTest().getFirst()).contains(margarine.getName() + " stands for " + butter.getName());
        // stored the last time, so it is offered again
        ReceiptsDialog remembered = new ReceiptsDialog(() -> { });
        assertThat(remembered.standInsForTest()).contains(margarine.getName() + " stands for " + butter.getName());
        atHome.undoForTest();
        assertThat(grams(rice)).isEqualTo(150, within(0.01));
        assertThat(batchService.storage(dish)).isNull();
        assertThat(cookingService.latest(dish, 1)).isEmpty();
    }

    @Test
    void spoiledFoodIsTakenOnlyByHand() throws Exception {
        login();
        Food milk = food("milk");
        Food dish = recipe(milk, 100);
        stockService.add(NewLot.of(milk, StockUnit.PACKAGE, 1.0, 500.0)
                .until(stockService.today().minusDays(2), StockDateKind.USE_BY));
        CookedDialog dialog = new CookedDialog(dish, 1.0, null, () -> { });
        dialog.open();
        MockVaadin.clientRoundtrip();
        assertThat(dialog.amountsForTest()).containsExactly((Double) null);
        assertThat(dialog.textForTest()).contains("Missing").contains("nothing is taken");
        dialog.amountForTest(0, 100.0);
        dialog.cookForTest();
        assertThat(grams(milk)).isEqualTo(400, within(0.01));
    }
}
