package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;

import java.util.Collection;
import java.util.List;

public interface StockItemRepository extends ExtendableRepository<StockItem> {

    /** The user's lots not closed, the empty ones too, oldest first. */
    List<StockItem> findOpen(User user) throws Exception;

    /** The user's lots of the foods, open or closed, the latest first. */
    List<StockItem> findByFoods(User user, Collection<Long> foods) throws Exception;

    /** The user's lots with the barcode, open or closed, the latest first. */
    List<StockItem> findByBarcode(User user, String barcode) throws Exception;

    /** The lots of a shopping trip, oldest first. */
    List<StockItem> findByTrip(ShoppingTrip trip) throws Exception;

    /** The user's latest lots, open or closed. */
    List<StockItem> findLatest(User user, int limit) throws Exception;

    /** The user's lots whose photos wait for the language model or were being read when the server stopped. */
    List<StockItem> findUnknown(User user) throws Exception;

    /** Whether a lot of any user has the uuid, one in the trash too. */
    boolean isTaken(String uuid) throws Exception;

}
