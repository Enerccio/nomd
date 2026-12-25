package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.StockService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class StockItemCrudTest extends ExtendableCrudContract<StockItem> {

    @Autowired
    private StockService service;

    @Override
    protected OwnedService<StockItem, ?> service() {
        return service;
    }

    @Override
    protected StockItem newEntity() throws Exception {
        StockItem item = new StockItem();
        item.setName("Udon");
        item.setUnit(StockUnit.PACKAGE);
        item.setSize(200.0);
        item.setUntilDay(LocalDate.of(2026, 3, 3));
        item.setDateKind(StockDateKind.BEST_BEFORE);
        return item;
    }

    @Override
    protected void assertCreated(StockItem loaded) {
        assertThat(loaded.getLabel()).isEqualTo("Udon");
        assertThat(loaded.getSize()).isEqualTo(200.0);
        assertThat(loaded.getUntil()).isEqualTo(LocalDate.of(2026, 3, 3));
    }

    @Override
    protected void modify(StockItem entity) {
        entity.setOpenedOn(LocalDate.of(2026, 2, 10));
        entity.setOpenDays(3);
    }

    @Override
    protected void assertModified(StockItem loaded) {
        assertThat(loaded.getUntil()).isEqualTo(LocalDate.of(2026, 2, 13));
    }
}
