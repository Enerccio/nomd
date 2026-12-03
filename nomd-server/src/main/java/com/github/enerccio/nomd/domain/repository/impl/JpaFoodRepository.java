package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.FoodRepository;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class JpaFoodRepository extends JpaExtendableRepository<Food> implements FoodRepository {

    @Override
    protected Class<Food> getEntityClass() {
        return Food.class;
    }

    private static final String VISIBLE = "e.deleted = false AND (e.owner.id = :owner OR e.owner IS NULL)";
    private static final String OWN_FIRST = " ORDER BY CASE WHEN e.owner IS NULL THEN 1 ELSE 0 END, LOWER(e.name), e.id";

    @Override
    public List<Food> findVisible(User user, String text, int limit) throws Exception {
        String q = "SELECT e FROM Food e WHERE " + VISIBLE;
        boolean filter = text != null && !text.isBlank();
        if (filter) {
            // SQLite's LIKE ignores the case of ASCII letters (not of accented ones)
            q += " AND (e.name LIKE :text OR e._fulltext LIKE :text)";
        }
        TypedQuery<Food> query = entityManager.createQuery(q + OWN_FIRST, Food.class)
                .setParameter("owner", user.getId());
        if (filter) {
            query.setParameter("text", "%" + text.trim() + "%");
        }
        if (limit > 0) {
            query.setMaxResults(limit);
        }
        return hydrateAll(query.getResultList());
    }

    @Override
    public List<Food> findByBarcode(User user, String barcode) throws Exception {
        String code = Food.normalizeBarcode(barcode);
        if (code == null) {
            return List.of();
        }
        return hydrateAll(entityManager.createQuery("SELECT e FROM Food e WHERE " + VISIBLE
                        + " AND e.barcodes LIKE :code" + OWN_FIRST, Food.class)
                .setParameter("owner", user.getId())
                .setParameter("code", "% " + code + " %")
                .getResultList());
    }

    @Override
    public Food findBySource(User user, String source, String sourceId) throws Exception {
        List<Food> foods = entityManager.createQuery("SELECT e FROM Food e WHERE " + VISIBLE
                        + " AND e.source = :source AND e.sourceId = :sourceId" + OWN_FIRST, Food.class)
                .setParameter("owner", user.getId())
                .setParameter("source", source)
                .setParameter("sourceId", sourceId)
                .setMaxResults(1)
                .getResultList();
        return foods.isEmpty() ? null : hydrate(foods.getFirst());
    }

    @Override
    public Food findShared(String source, String sourceId) throws Exception {
        List<Food> foods = entityManager.createQuery("SELECT e FROM Food e WHERE e.owner IS NULL"
                        + " AND e.source = :source AND e.sourceId = :sourceId ORDER BY e.deleted, e.id", Food.class)
                .setParameter("source", source)
                .setParameter("sourceId", sourceId)
                .setMaxResults(1)
                .getResultList();
        return foods.isEmpty() ? null : hydrate(foods.getFirst());
    }

    @Override
    public Map<String, Long> countSharedBySource() throws Exception {
        Map<String, Long> counts = new TreeMap<>();
        for (Object[] row : entityManager.createQuery("SELECT e.source, COUNT(e) FROM Food e WHERE e.owner IS NULL"
                + " AND e.deleted = false GROUP BY e.source", Object[].class).getResultList()) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<Food> hydrateAll(List<Food> rows) throws Exception {
        for (Food row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
