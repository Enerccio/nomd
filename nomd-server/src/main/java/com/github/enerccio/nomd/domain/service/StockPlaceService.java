package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.repository.StockPlaceRepository;

import java.util.List;

/**
 * The places the user keeps food at: their own shelves, fridges and freezers, and the one every user has, where bought
 * food waits to be put away. The first look makes the waiting place and a fridge, a freezer and a pantry to start with.
 */
public interface StockPlaceService extends ExtendableService<StockPlace, StockPlaceRepository> {

    /** The user's places, the waiting one first, then in their order. */
    List<StockPlace> places() throws Exception;

    /** Where bought food waits to be put away. */
    StockPlace waiting() throws Exception;

    /** The user's place of the uuid. @throws IllegalArgumentException when it is not theirs or gone */
    StockPlace place(String uuid) throws Exception;

    /** Adds a place at the end. */
    StockPlace add(String name, StoragePlace kind) throws Exception;

    /** Renames a place or says what it is; the waiting place is not changed. */
    StockPlace change(StockPlace place, String name, StoragePlace kind) throws Exception;

    /** Puts the user's places into this order (the waiting one stays first; those left out follow). */
    List<StockPlace> arrange(List<StockPlace> order) throws Exception;

    /** Removes a place: what is there waits to be put away again. The waiting place is never removed. */
    void remove(StockPlace place) throws Exception;
}
