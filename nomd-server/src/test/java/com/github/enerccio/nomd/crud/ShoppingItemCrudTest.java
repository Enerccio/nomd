package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ShoppingItemCrudTest extends ExtendableCrudContract<ShoppingItem> {

    @Autowired
    private ShoppingListService service;

    @Override
    protected OwnedService<ShoppingItem, ?> service() {
        return service;
    }

    @Override
    protected ShoppingItem newEntity() {
        ShoppingItem item = new ShoppingItem();
        item.setText("Rice");
        item.setOrigin(ShoppingItemOrigin.PLAN);
        item.setUnit(StockUnit.PACKAGE);
        item.setAmount(2.0);
        item.setSize(500.0);
        item.setPlans(List.of("a-plan"));
        return item;
    }

    @Override
    protected void assertCreated(ShoppingItem loaded) {
        assertThat(loaded.getText()).isEqualTo("Rice");
        assertThat(loaded.getStatus()).isEqualTo(ShoppingItemStatus.OPEN);
        assertThat(loaded.getOrigin()).isEqualTo(ShoppingItemOrigin.PLAN);
        assertThat(loaded.getUnit()).isEqualTo(StockUnit.PACKAGE);
        assertThat(loaded.getAmount()).isEqualTo(2);
        assertThat(loaded.getSize()).isEqualTo(500);
        assertThat(loaded.getPlans()).containsExactly("a-plan");
    }

    @Override
    protected void modify(ShoppingItem entity) {
        entity.setOwn(true);
        entity.addKey("k");
    }

    @Override
    protected void assertModified(ShoppingItem loaded) {
        assertThat(loaded.followsPlans()).isFalse();
        assertThat(loaded.hasKey("k")).isTrue();
    }
}
