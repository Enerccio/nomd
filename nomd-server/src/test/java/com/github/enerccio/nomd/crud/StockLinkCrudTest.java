package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class StockLinkCrudTest extends ExtendableCrudContract<StockLink> {

    @Autowired
    private StockLinkService service;
    @Autowired
    private FoodService foodService;

    @Override
    protected OwnedService<StockLink, ?> service() {
        return service;
    }

    @Override
    protected StockLink newEntity() throws Exception {
        Food food = new Food();
        food.setName("Udon");
        StockLink link = new StockLink();
        link.setFood(foodService.save(food));
        link.setShop("CORNER SHOP");
        link.setText("UDON 200G");
        link.setPrinted("Udon 200g");
        link.setSize(200.0);
        return link;
    }

    @Override
    protected void assertCreated(StockLink loaded) {
        assertThat(loaded.getText()).isEqualTo("UDON 200G");
        assertThat(loaded.getSize()).isEqualTo(200.0);
    }

    @Override
    protected void modify(StockLink entity) {
        entity.setSize(250.0);
    }

    @Override
    protected void assertModified(StockLink loaded) {
        assertThat(loaded.getSize()).isEqualTo(250.0);
    }
}
