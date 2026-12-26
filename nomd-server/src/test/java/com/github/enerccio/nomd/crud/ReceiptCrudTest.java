package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReceiptCrudTest extends ExtendableCrudContract<Receipt> {

    @Autowired
    private ReceiptService service;

    @Override
    protected OwnedService<Receipt, ?> service() {
        return service;
    }

    @Override
    protected Receipt newEntity() throws Exception {
        Receipt receipt = new Receipt();
        receipt.setStatus(ReceiptStatus.DRAFT);
        receipt.setShop("Corner shop");
        receipt.setDay(LocalDate.of(2026, 2, 1));
        receipt.setTime(LocalTime.of(17, 42));
        receipt.setTotal(99.5);
        receipt.setLines(List.of(ReceiptLine.read(1, "UDON 200G", "Udon", ReceiptLineKind.FOOD, StockUnit.PACKAGE, 2.0,
                200.0, 99.5, null)));
        return receipt;
    }

    @Override
    protected void assertCreated(Receipt loaded) {
        assertThat(loaded.getShop()).isEqualTo("Corner shop");
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(loaded.getTime()).isEqualTo(LocalTime.of(17, 42));
        assertThat(loaded.getLines()).singleElement().satisfies(line -> {
            assertThat(line.text()).isEqualTo("UDON 200G");
            assertThat(line.amount()).isEqualTo(2);
            assertThat(line.out()).isFalse();
        });
    }

    @Override
    protected void modify(Receipt entity) {
        entity.setStatus(ReceiptStatus.DONE);
    }

    @Override
    protected void assertModified(Receipt loaded) {
        assertThat(loaded.isDone()).isTrue();
    }
}
