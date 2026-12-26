package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Inventory section: what waits and what is at home, the diary's dialog over the stock, the dashboard's card. */
class InventoryUITest extends PlatformUITestBase {

    @Autowired
    private StockService stockService;
    @Autowired
    private StockPlaceService placeService;
    @Autowired
    private StockScanService scanService;
    @Autowired
    private ShoppingTripService tripService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private BatchService batchService;
    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, FoodKind kind) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setKind(kind);
        return foodService.save(food);
    }

    @Test
    void foodIsPutAwayListedByPlaceAndDateAndSearched() throws Exception {
        login();
        LocalDate today = LocalDate.now();
        List<StockPlace> places = placeService.places();
        StockPlace fridge = places.get(1);
        Food yogurt = food("Plain yogurt", FoodKind.FOOD);
        Lot waiting = stockService.add(NewLot.of(yogurt, null, 3.0, 150.0));
        stockService.setLevel(stockService.add(NewLot.of(food("Table salt", FoodKind.FOOD), StockUnit.STAPLE, null, null)
                .at(places.get(3))).item(), StapleLevel.LOW);
        stockService.add(NewLot.of(food("Rolled oats", FoodKind.FOOD), null, 1.0, 500.0).at(places.get(3))
                .until(today.plusDays(200), StockDateKind.BEST_BEFORE));
        batchService.store(food("Bean stew", FoodKind.RECIPE), today);

        InventoryPart part = new InventoryPart(null);
        UI.getCurrent().add(part.create());
        assertThat(part.waitingForTest()).contains("Plain yogurt", "3 × 150 g");
        assertThat(part.listForTest()).contains("Fridge (1)", "Bean stew", "Pantry (2)", "Rolled oats", "Table salt",
                "Running low").doesNotContain("Plain yogurt");

        part.putAwayForTest(waiting, fridge, today.plusDays(1), 2.0);
        assertThat(part.waitingForTest()).contains("Plain yogurt", "1 × 150 g");
        assertThat(part.listForTest()).contains("Fridge (2)", "2 × 150 g");
        part.showForTest(true, InventoryPart.Filter.ALL, "");
        assertThat(part.listForTest()).contains("In the next 3 days (1)", "Later (1)", "Without a date (2)");
        part.showForTest(true, InventoryPart.Filter.EXPIRING, "");
        assertThat(part.listForTest()).contains("Plain yogurt").doesNotContain("Rolled oats");
        part.showForTest(false, InventoryPart.Filter.STAPLES, "");
        assertThat(part.listForTest()).contains("Table salt").doesNotContain("Rolled oats");
        part.showForTest(false, InventoryPart.Filter.ALL, "oats");
        assertThat(part.listForTest()).contains("Rolled oats").doesNotContain("Table salt", "Bean stew");
        part.showForTest(false, InventoryPart.Filter.ALL, "nothing like it");
        assertThat(part.listForTest()).contains("Nothing matches.");

        // used up it is out of the list, and found again
        Lot oats = stockService.stock().stream().filter(lot -> "Rolled oats".equals(lot.item().getLabel())).findFirst()
                .orElseThrow();
        stockService.ranOut(oats.item());
        part.showForTest(false, InventoryPart.Filter.ALL, "");
        assertThat(part.listForTest()).doesNotContain("Rolled oats");
        part.showForTest(false, InventoryPart.Filter.USED_UP, "");
        assertThat(part.listForTest()).contains("Used up (1)", "Rolled oats").doesNotContain("Table salt");
        part.showForTest(false, InventoryPart.Filter.ALL, "");

        // a trip that goes on is not at home
        scanService.addLoose(tripService.begin(), null, "Lemons", "k1");
        part.refresh();
        assertThat(part.waitingForTest()).doesNotContain("Lemons");
        tripService.finish(tripService.current());
        part.refresh();
        assertThat(part.waitingForTest()).contains("Lemons");
    }

    @Test
    void theEntryDialogOffersThePackagesAndTheSwitch() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food cheese = food("Hard cheese", FoodKind.FOOD);
        Lot lot = stockService.add(NewLot.of(cheese, null, 2.0, 200.0).at(placeService.places().get(1)));

        DiaryEntryDialog dialog = new DiaryEntryDialog(today, null, null, false, () -> { });
        dialog.withFood(cheese);
        assertThat(dialog.stockLineForTest()).isEqualTo("At home: 2 × 200 g");
        assertThat(dialog.portionsForTest()).extracting(button -> button.getText())
                .containsExactly("½ package (100 g)", "1 package (200 g)");
        dialog.portionsForTest().getFirst().click();
        dialog.saveForTest();
        DiaryEntry entry = diaryService.findDay(today).getFirst();
        assertThat(entry.getGrams()).isEqualTo(100.0);
        assertThat(stockService.ofFood(cheese)).hasSize(2);

        // the entry says what it took; unticked it is put back
        dialog = new DiaryEntryDialog(today, null, entry, false, () -> { });
        assertThat(dialog.stockLineForTest()).isEqualTo("From the inventory: 100 g (Fridge)");
        dialog.fromStockForTest(false);
        dialog.saveForTest();
        assertThat(stockService.lot(lot.item().getUuid()).left()).isEqualTo(2);
        assertThat(diaryService.findDay(today).getFirst().isNotFromStock()).isTrue();

        dialog = new DiaryEntryDialog(today, null, null, false, () -> { });
        dialog.withFood(cheese);
        dialog.fromStockForTest(false);
        dialog.saveForTest();
        assertThat(stockService.lot(lot.item().getUuid()).left()).isEqualTo(2);
    }
}
