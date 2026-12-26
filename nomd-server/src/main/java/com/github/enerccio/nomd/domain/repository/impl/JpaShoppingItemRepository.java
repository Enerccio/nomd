package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.repository.ShoppingItemRepository;

import java.util.Collection;
import java.util.List;

public class JpaShoppingItemRepository extends JpaExtendableRepository<ShoppingItem> implements ShoppingItemRepository {

    private static final String MINE = "SELECT e FROM ShoppingItem e WHERE e.deleted = false AND e.owner.id = :owner";

    @Override
    protected Class<ShoppingItem> getEntityClass() {
        return ShoppingItem.class;
    }

    @Override
    public List<ShoppingItem> findByStatus(User user, Collection<ShoppingItemStatus> statuses) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.status IN :statuses ORDER BY e.id", ShoppingItem.class)
                .setParameter("owner", user.getId())
                .setParameter("statuses", statuses)
                .getResultList());
    }

    @Override
    public List<ShoppingItem> findByFood(User user, Food food) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.food.id = :food ORDER BY e.id", ShoppingItem.class)
                .setParameter("owner", user.getId())
                .setParameter("food", food.getId())
                .getResultList());
    }

    @Override
    public ShoppingItem findByKey(User user, String key) throws Exception {
        List<ShoppingItem> found = hydrated(entityManager.createQuery("SELECT e FROM ShoppingItem e"
                        + " WHERE e.owner.id = :owner AND e.clientKey = :key", ShoppingItem.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList());
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public boolean isTaken(String uuid) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e) FROM ShoppingItem e WHERE e.uuid = :uuid", Long.class)
                .setParameter("uuid", uuid)
                .getSingleResult() > 0;
    }

    private List<ShoppingItem> hydrated(List<ShoppingItem> rows) throws Exception {
        for (ShoppingItem row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
