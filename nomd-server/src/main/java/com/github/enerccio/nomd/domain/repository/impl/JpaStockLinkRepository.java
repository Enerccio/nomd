package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.StockLinkKind;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.repository.StockLinkRepository;

import java.util.List;

public class JpaStockLinkRepository extends JpaExtendableRepository<StockLink> implements StockLinkRepository {

    /** With the food, and not of a deleted one. */
    private static final String MINE = "SELECT e FROM StockLink e JOIN FETCH e.food f WHERE e.deleted = false"
            + " AND f.deleted = false AND e.owner.id = :owner";

    @Override
    protected Class<StockLink> getEntityClass() {
        return StockLink.class;
    }

    @Override
    public List<StockLink> findByShop(User user, StockLinkKind kind, String shop) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.kind = :kind AND e.shop = :shop"
                        + " ORDER BY e.modification DESC, e.id DESC", StockLink.class)
                .setParameter("owner", user.getId())
                .setParameter("kind", kind)
                .setParameter("shop", shop)
                .getResultList());
    }

    @Override
    public List<StockLink> findByKind(User user, StockLinkKind kind) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.kind = :kind ORDER BY e.shop, e.text", StockLink.class)
                .setParameter("owner", user.getId())
                .setParameter("kind", kind)
                .getResultList());
    }

    @Override
    public List<StockLink> findByFood(User user, Food food) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM StockLink e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.food.id = :food", StockLink.class)
                .setParameter("owner", user.getId())
                .setParameter("food", food.getId())
                .getResultList());
    }

    private List<StockLink> hydrated(List<StockLink> rows) throws Exception {
        for (StockLink row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
