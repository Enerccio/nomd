package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;

import java.util.Collection;
import java.util.List;

public class JpaStockItemRepository extends JpaExtendableRepository<StockItem> implements StockItemRepository {

    @Override
    protected Class<StockItem> getEntityClass() {
        return StockItem.class;
    }

    private static final String MINE = "SELECT e FROM StockItem e WHERE e.deleted = false AND e.owner.id = :owner";

    @Override
    public List<StockItem> findOpen(User user) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.status = :status ORDER BY e.id", StockItem.class)
                .setParameter("owner", user.getId())
                .setParameter("status", StockStatus.OPEN)
                .getResultList());
    }

    @Override
    public List<StockItem> findByFoods(User user, Collection<Long> foods) throws Exception {
        return foods.isEmpty() ? List.of() : hydrated(entityManager.createQuery(MINE
                        + " AND e.food.id IN (:foods) ORDER BY e.id DESC", StockItem.class)
                .setParameter("owner", user.getId())
                .setParameter("foods", foods)
                .getResultList());
    }

    @Override
    public List<StockItem> findByBarcode(User user, String barcode) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.barcode = :barcode ORDER BY e.id DESC", StockItem.class)
                .setParameter("owner", user.getId())
                .setParameter("barcode", barcode)
                .getResultList());
    }

    @Override
    public List<StockItem> findByTrip(ShoppingTrip trip) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM StockItem e WHERE e.deleted = false"
                        + " AND e.trip.id = :trip ORDER BY e.id", StockItem.class)
                .setParameter("trip", trip.getId())
                .getResultList());
    }

    @Override
    public List<StockItem> findLatest(User user, int limit) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " ORDER BY e.id DESC", StockItem.class)
                .setParameter("owner", user.getId())
                .setMaxResults(limit)
                .getResultList());
    }

    @Override
    public List<StockItem> findUnknown(User user) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.status = :status AND e.food IS NULL ORDER BY e.id",
                        StockItem.class)
                .setParameter("owner", user.getId())
                .setParameter("status", StockStatus.OPEN)
                .getResultList());
    }

    @Override
    public boolean isTaken(String uuid) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e) FROM StockItem e WHERE e.uuid = :uuid", Long.class)
                .setParameter("uuid", uuid)
                .getSingleResult() > 0;
    }

    private List<StockItem> hydrated(List<StockItem> rows) throws Exception {
        for (StockItem row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
