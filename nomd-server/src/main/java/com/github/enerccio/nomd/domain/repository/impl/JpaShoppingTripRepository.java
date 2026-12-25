package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.repository.ShoppingTripRepository;
import com.github.enerccio.nomd.domain.collections.TripStatus;

import java.util.List;

public class JpaShoppingTripRepository extends JpaExtendableRepository<ShoppingTrip> implements ShoppingTripRepository {

    @Override
    protected Class<ShoppingTrip> getEntityClass() {
        return ShoppingTrip.class;
    }

    @Override
    public ShoppingTrip findOpen(User user) throws Exception {
        List<ShoppingTrip> trips = hydrated(entityManager.createQuery("SELECT e FROM ShoppingTrip e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.status = :status ORDER BY e.id DESC", ShoppingTrip.class)
                .setParameter("owner", user.getId())
                .setParameter("status", TripStatus.OPEN)
                .setMaxResults(1)
                .getResultList());
        return trips.isEmpty() ? null : trips.getFirst();
    }

    @Override
    public List<ShoppingTrip> findLatest(User user, int limit) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM ShoppingTrip e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.id DESC", ShoppingTrip.class)
                .setParameter("owner", user.getId())
                .setMaxResults(limit)
                .getResultList());
    }

    private List<ShoppingTrip> hydrated(List<ShoppingTrip> rows) throws Exception {
        for (ShoppingTrip row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
