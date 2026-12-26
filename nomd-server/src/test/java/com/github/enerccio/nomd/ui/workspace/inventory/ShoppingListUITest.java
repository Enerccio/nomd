package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Row;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockScanService;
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

/** A recipe planned on its page, the shopping list it fills, and what is ticked, changed, copied and printed of it. */
class ShoppingListUITest extends PlatformUITestBase {

    @Autowired
    private com.github.enerccio.llm.commons.loc.Localization loc;
    @Autowired
    private StockService stockService;
    @Autowired
    private RecipePlanService planService;
    @Autowired
    private ShoppingListService listService;
    @Autowired
    private ShoppingTripService tripService;
    @Autowired
    private StockScanService scanService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private CookingService cookingService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(new Portion("package", "1 package (200 g)", 200.0)));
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

    @Test
    void aRecipeIsPlannedOnItsPageMovedAndCooked() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe(rice, 300);
        stockService.add(NewLot.of(rice, StockUnit.PACKAGE, 1.0, 200.0));
        FoodItemView view = new FoodItemView(dish, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        RecipeAtHome atHome = view.atHomeForTest();
        assertThat(atHome.plansForTest()).isEmpty();

        PlanDialog dialog = new PlanDialog(dish, 1.0, null, () -> atHome.reload(dish));
        dialog.open();
        dialog.saveForTest(2.0, "bowl", stockService.today().plusDays(1), true);
        assertThat(dialog.isOpened()).isFalse();
        // pressed twice it is planned once
        dialog.saveForTest(2.0, "bowl", stockService.today().plusDays(1), true);
        PlannedRecipe planned = planService.open().getFirst();
        assertThat(planService.open()).hasSize(1);
        assertThat(planService.share(planned)).isEqualTo(0.5);
        assertThat(atHome.plansForTest()).contains("2 × 1 bowl").doesNotContain("Missing");

        new PlanDialog(planned, () -> atHome.reload(dish)).saveForTest(1.0, null, null, true);
        assertThat(atHome.plansForTest()).contains("some day").contains("Missing: " + rice.getName() + " 100 g");
        planService.cooked(planned, null, null);
        atHome.reload(dish);
        assertThat(atHome.plansForTest()).isEmpty();
        cookingService.undo(cookingService.latest(dish, 1).getFirst());
        atHome.reload(dish);
        assertThat(atHome.plansForTest()).contains("some day");
    }

    @Test
    void theListIsFilledTickedChangedAndPrinted() throws Exception {
        login();
        Food rice = food("rice & beans");
        Food oil = food("oil");
        Food brand = food("oil of a brand");
        Food tea = food("tea");
        stockService.ranOut(stockService.add(NewLot.of(tea, StockUnit.PACKAGE, 1.0, 100.0)).item());
        planService.plan(recipe(rice, 300), new RecipePlanService.Wish(1.0, null, stockService.today(), true), null);

        ShoppingListDialog dialog = new ShoppingListDialog(null, () -> { });
        dialog.open();
        MockVaadin.clientRoundtrip();
        dialog.addForTest(oil, null, 1.0, StockUnit.PACKAGE);
        dialog.addForTest(null, "Candles", null, StockUnit.PACKAGE);
        assertThat(dialog.rowsForTest()).extracting(row -> row.item().getText())
                .containsExactlyInAnyOrder(rice.getName(), oil.getName(), "Candles");
        assertThat(dialog.textForTest()).contains("2 × 200 g").contains("for dish")
                .contains("Ran out or runs low").contains("To cook");
        dialog.offerForTest(tea.getName());
        assertThat(dialog.rowsForTest()).hasSize(4);
        assertThat(dialog.textForTest()).doesNotContain("Ran out or runs low" + tea.getName());

        dialog.tickForTest(rice.getName(), true);
        assertThat(dialog.textForTest()).contains("In the basket");
        assertThat(stockService.ofTrip(tripService.current())).singleElement()
                .satisfies(lot -> assertThat(lot.left()).isEqualTo(2));
        assertThat(dialog.printedForTest()).contains("Candles").doesNotContain("rice");
        dialog.tickForTest(rice.getName(), false);
        assertThat(stockService.ofTrip(tripService.current())).isEmpty();
        assertThat(dialog.printedForTest()).contains("rice &amp; beans").contains("<b>2 × 200 g");
        assertThat(StockTexts.shoppingText(loc, dialog.rowsForTest())).contains("- Candles\n")
                .contains("- " + rice.getName() + ", 2 × 200 g");

        // another brand of it was scanned
        Lot scanned = scanService.addLoose(null, brand, null, "s1").lot();
        Row row = dialog.rowsForTest().stream().filter(one -> one.item().getText().equals(oil.getName())).findFirst()
                .orElseThrow();
        new ShoppingItemDialog(row, () -> { }).saveForTest(3.0, StockUnit.PACKAGE, 500.0, scanned);
        Row ticked = listService.row(row.item().getUuid());
        assertThat(ticked.isTicked()).isTrue();
        assertThat(ticked.item().getAmount()).isEqualTo(3);
        assertThat(ticked.lot().item().getUuid()).isEqualTo(scanned.item().getUuid());
        assertThat(linkService.standInLinks()).hasSize(1);
    }

    @Test
    void whatTheModelProposesForTheListAndToCookIsConfirmed() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe(rice, 300);
        ProposedChanges changes = new ProposedChanges();
        changes.propose(List.of(StockProposal.buy(null, "Candles", null, null, null),
                StockProposal.buy(rice, null, StockUnit.PACKAGE, 2.0, 200.0),
                StockProposal.planned(dish, 0.5, stockService.today().plusDays(1), true, null)));
        assertThat(changes.linesForTest()).hasSize(3);
        assertThat(changes.linesForTest().get(0)).isEqualTo("Shopping list: Candles");
        assertThat(changes.linesForTest().get(1)).contains("2 × 200 g");
        assertThat(changes.linesForTest().get(2)).startsWith("Plan to cook: " + dish.getName())
                .contains("What is missing goes on the shopping list");
        assertThat(listService.rows()).isEmpty();
        changes.confirmForTest();
        assertThat(listService.rows()).hasSize(2);
        assertThat(planService.open()).hasSize(1);
    }
}
