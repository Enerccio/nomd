package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ReceiptService.Head;
import com.github.enerccio.nomd.domain.service.ReceiptService.NewFile;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.ui.workspace.parts.InventoryPart;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The dialogs of the receipts: the list with the remembered texts, the draft to correct and confirm. */
class ReceiptDialogsTest extends PlatformUITestBase {

    private static final byte[] PDF = "%PDF-1.4".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    @Autowired
    private Localization loc;
    @Autowired
    private ReceiptService receiptService;
    @Autowired
    private StockService stockService;
    @Autowired
    private FoodService foodService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(name);
        return foodService.save(food);
    }

    private Receipt draft(LocalDate day, Double total, ReceiptLine... lines) throws Exception {
        Receipt receipt = receiptService.add(List.of(new NewFile("receipt.pdf", PDF)), null);
        return receiptService.keep(receipt, new Head("Corner shop", day, LocalTime.of(17, 42), total, null, "CZK"),
                List.of(lines), "One line was torn.");
    }

    private static ReceiptLine line(int number, String text, ReceiptLineKind kind, double amount, Double price, Food food) {
        ReceiptLine line = ReceiptLine.read(number, text, null, kind, StockUnit.PACKAGE, amount, 200.0, price, null);
        return food == null ? line : line.withFood(food.getUuid(), ReceiptMatch.PROPOSED, 200.0);
    }

    @Test
    void aDraftIsCorrectedAndConfirmed() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food udon = food("Udon noodles");
        Food tea = food("Green tea");
        stockService.add(NewLot.of(tea, StockUnit.PACKAGE, 1.0, 200.0));
        Receipt receipt = draft(today, 200.0, line(1, "UDON 200G", ReceiptLineKind.FOOD, 2, 59.8, udon),
                line(2, "CAJ ZEL", ReceiptLineKind.FOOD, 1, 40.0, tea), line(3, "TASKA", ReceiptLineKind.NOT_FOOD, 1, 5.0, null),
                line(4, "NECO", ReceiptLineKind.FOOD, 1, 30.0, null));
        InventoryPart part = new InventoryPart(null);
        UI.getCurrent().add(part.create());
        assertThat(UI.getCurrent().getElement().getTextRecursively()).contains("A receipt waits to be checked", "Corner shop");

        int[] changes = {0};
        ReceiptDialog dialog = new ReceiptDialog(receipt, () -> changes[0]++);
        dialog.open();
        assertThat(dialog.textForTest()).contains("Udon noodles", "2 × 200 g", "59.80 CZK", "UDON 200G", "Will be added",
                "As scanned", "Green tea", "Left out", "TASKA", "Not food", "134.80 CZK", "One line was torn.", "receipt.pdf");

        ReceiptService.Planned fourth = receiptService.plan(receipt).lines().get(3);
        new ReceiptLineDialog(fourth, "CZK", change -> {
            try {
                receiptService.changeLine(receipt, 4, change);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).saveForTest(null, "Mystery sauce", 2);
        dialog = new ReceiptDialog(receiptService.receipt(receipt.getUuid()), () -> changes[0]++);
        assertThat(dialog.textForTest()).contains("Mystery sauce");
        dialog.confirmForTest();
        assertThat(changes[0]).isPositive();
        assertThat(receiptService.receipt(receipt.getUuid()).isDone()).isTrue();
        assertThat(stockService.stock()).hasSize(3);
        assertThat(StockTexts.price(loc,
                stockService.ofFood(udon).getFirst().item())).isEqualTo("29.90 CZK a package");

        ReceiptsDialog list = new ReceiptsDialog(() -> {
        });
        assertThat(list.receiptsForTest()).contains("Corner shop", "200 CZK").doesNotContain("waits");
        assertThat(list.textsForTest()).contains("UDON 200G", "Udon noodles", "200 g", "Corner shop", "Forget");

        // the same receipt again is said, and added only when the button says so
        Receipt again = draft(today, 200.0, line(1, "UDON 200G", ReceiptLineKind.FOOD, 2, 59.8, udon));
        dialog = new ReceiptDialog(again, () -> {
        });
        assertThat(dialog.textForTest()).contains("You have added this receipt before");
        dialog.confirmForTest();
        assertThat(stockService.ofFood(udon)).hasSize(2);
    }
}
