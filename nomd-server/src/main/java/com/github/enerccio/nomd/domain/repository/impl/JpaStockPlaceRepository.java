package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.repository.StockPlaceRepository;

import java.util.List;

public class JpaStockPlaceRepository extends JpaExtendableRepository<StockPlace> implements StockPlaceRepository {

    @Override
    protected Class<StockPlace> getEntityClass() {
        return StockPlace.class;
    }

    @Override
    public List<StockPlace> findPlaces(User user) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM StockPlace e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.waiting DESC, e.position, e.id", StockPlace.class)
                .setParameter("owner", user.getId())
                .getResultList());
    }

    private List<StockPlace> hydrated(List<StockPlace> rows) throws Exception {
        for (StockPlace row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
