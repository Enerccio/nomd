package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.repository.ShoppingTripRepository;

import java.util.List;

/**
 * The user's shopping trips. One at a time goes on, on whatever device: what is scanned lies in its basket, which is not
 * in the stock yet; when it is done, it waits to be put away. What is scanned: {@link StockScanService}.
 */
public interface ShoppingTripService extends ExtendableService<ShoppingTrip, ShoppingTripRepository> {

    /** The trip that goes on, {@code null} for none. */
    ShoppingTrip current() throws Exception;

    /** The trip that goes on, begun now when there is none. */
    ShoppingTrip begin() throws Exception;

    /** The user's latest trips, the latest first. */
    List<ShoppingTrip> latest(int limit) throws Exception;

    /** The user's trip of the uuid. @throws IllegalArgumentException when it is not theirs or gone */
    ShoppingTrip trip(String uuid) throws Exception;

    /** Says which shop it is ({@code null} or blank: none). */
    ShoppingTrip setShop(ShoppingTrip trip, String shop) throws Exception;

    /** The shopping is done: its food is in the stock and waits to be put away. A trip without anything is removed. */
    ShoppingTrip finish(ShoppingTrip trip) throws Exception;

    /** Drops the trip that goes on with all that is in its basket (into the trash). */
    void drop(ShoppingTrip trip) throws Exception;
}
