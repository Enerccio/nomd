package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.TripStatus;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ShoppingTripCrudTest extends ExtendableCrudContract<ShoppingTrip> {

    @Autowired
    private ShoppingTripService service;

    @Override
    protected OwnedService<ShoppingTrip, ?> service() {
        return service;
    }

    @Override
    protected ShoppingTrip newEntity() throws Exception {
        ShoppingTrip trip = new ShoppingTrip();
        trip.setStatus(TripStatus.OPEN);
        trip.setShop("Corner shop");
        trip.setDay(LocalDate.of(2026, 2, 1));
        return trip;
    }

    @Override
    protected void assertCreated(ShoppingTrip loaded) {
        assertThat(loaded.getShop()).isEqualTo("Corner shop");
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 2, 1));
    }

    @Override
    protected void modify(ShoppingTrip entity) {
        entity.setStatus(TripStatus.DONE);
    }

    @Override
    protected void assertModified(ShoppingTrip loaded) {
        assertThat(loaded.isOpen()).isFalse();
    }
}
