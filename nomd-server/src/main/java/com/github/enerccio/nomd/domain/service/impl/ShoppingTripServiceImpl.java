package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.TripStatus;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.repository.ShoppingTripRepository;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class ShoppingTripServiceImpl extends ExtendableServiceImpl<ShoppingTrip, ShoppingTripRepository>
        implements ShoppingTripService {

    private static final int MAX_SHOP = 100;

    @Autowired
    private StockService stockService;

    @Autowired
    private ShoppingListService listService;

    @Override
    @CommonTxReadOnly
    public ShoppingTrip current() throws Exception {
        return getRepository().findOpen(currentUser);
    }

    @Override
    @CommonTx
    public ShoppingTrip begin() throws Exception {
        ShoppingTrip open = getRepository().findOpen(currentUser);
        if (open != null) {
            return open;
        }
        ShoppingTrip trip = new ShoppingTrip();
        trip.setStatus(TripStatus.OPEN);
        trip.setDay(stockService.today());
        return save(trip);
    }

    @Override
    @CommonTxReadOnly
    public List<ShoppingTrip> latest(int limit) throws Exception {
        return getRepository().findLatest(currentUser, limit);
    }

    @Override
    @CommonTxReadOnly
    public ShoppingTrip trip(String uuid) throws Exception {
        ShoppingTrip trip = uuid == null ? null : findForUser(uuid);
        if (trip == null || trip.isDeleted()) {
            throw new IllegalArgumentException("No shopping trip " + uuid);
        }
        return trip;
    }

    @Override
    @CommonTx
    public ShoppingTrip setShop(ShoppingTrip trip, String shop) throws Exception {
        ShoppingTrip current = trip(trip.getUuid());
        String name = shop == null || shop.isBlank() ? null : shop.strip();
        current.setShop(name != null && name.length() > MAX_SHOP ? name.substring(0, MAX_SHOP) : name);
        return save(current);
    }

    @Override
    @CommonTx
    public ShoppingTrip finish(ShoppingTrip trip) throws Exception {
        ShoppingTrip current = trip(trip.getUuid());
        if (!current.isOpen()) {
            return current;
        }
        // what was scanned and taken back again leaves no trace
        Set<Long> kept = stockService.ofTrip(current).stream().map(lot -> lot.item().getId()).collect(Collectors.toSet());
        for (StockItem item : stockService.itemsOf(current)) {
            if (!kept.contains(item.getId())) {
                stockService.delete(item, false);
            }
        }
        listService.done(current);
        current.setStatus(TripStatus.DONE);
        current.setDoneAt(System.currentTimeMillis());
        current = save(current);
        return kept.isEmpty() ? delete(current, false) : current;
    }

    @Override
    @CommonTx
    public void drop(ShoppingTrip trip) throws Exception {
        ShoppingTrip current = trip(trip.getUuid());
        if (!current.isOpen()) {
            throw new IllegalArgumentException("The trip is done: its food is in the inventory");
        }
        for (StockItem item : stockService.itemsOf(current)) {
            stockService.delete(item, false);
        }
        listService.dropped(current);
        // not open any more, should it come back from the trash
        current.setStatus(TripStatus.DONE);
        delete(save(current), false);
    }
}
