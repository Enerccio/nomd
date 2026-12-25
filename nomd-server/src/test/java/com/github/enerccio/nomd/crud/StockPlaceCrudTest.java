package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class StockPlaceCrudTest extends ExtendableCrudContract<StockPlace> {

    @Autowired
    private StockPlaceService service;

    @Override
    protected OwnedService<StockPlace, ?> service() {
        return service;
    }

    @Override
    protected StockPlace newEntity() throws Exception {
        StockPlace place = new StockPlace();
        place.setName("Cellar");
        place.setKind(StoragePlace.ROOM);
        place.setPosition(4);
        return place;
    }

    @Override
    protected void assertCreated(StockPlace loaded) {
        assertThat(loaded.getName()).isEqualTo("Cellar");
        assertThat(loaded.getKind()).isEqualTo(StoragePlace.ROOM);
        assertThat(loaded.isWaiting()).isFalse();
    }

    @Override
    protected void modify(StockPlace entity) {
        entity.setKind(StoragePlace.FRIDGE);
    }

    @Override
    protected void assertModified(StockPlace loaded) {
        assertThat(loaded.getKind()).isEqualTo(StoragePlace.FRIDGE);
    }
}
