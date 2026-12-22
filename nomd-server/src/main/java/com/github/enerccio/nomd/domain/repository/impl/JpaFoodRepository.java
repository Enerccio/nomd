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
    public List<Food> findVersions(User user) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Food e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.basedOn IS NOT NULL ORDER BY e.id", Food.class)
                .setParameter("owner", user.getId())
                .getResultList());
    }

    @Override
    public List<Food> findSame(User user, java.util.Collection<String> uuids) throws Exception {
        if (uuids.isEmpty()) {
            return List.of();
        }
        return hydrateAll(entityManager.createQuery("SELECT e FROM Food e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND (e.uuid IN :uuids OR e.sharedFrom IN :uuids)"
                        + " ORDER BY e.id DESC", Food.class)
                .setParameter("owner", user.getId())
                .setParameter("uuids", uuids)
                .getResultList());
    }

    @Override
    public Food findDetached(long id) throws Exception {
        entityManager.flush();
        Food food = find(id);
        if (food != null) {
            entityManager.detach(food);
        }
        return food;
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

    @Override
    public List<Food> findRanked(User user, String textQuery, boolean sharedOnly, int limit) throws Exception {
        if (textQuery == null || textQuery.isBlank()) {
            return List.of();
        }
        // the name weighs more than the rest of the fulltext (brand, aliases); bm25 is lower for better matches
        String sql = "SELECT f.id FROM foods_fts JOIN foods f ON f.id = foods_fts.rowid WHERE foods_fts MATCH :query"
                + " AND f.is_deleted = 0 AND " + (sharedOnly ? "f.userId IS NULL" : "(f.userId IS NULL OR f.userId = :owner)")
                + " ORDER BY " + (sharedOnly ? "" : "CASE WHEN f.userId IS NULL THEN 1 ELSE 0 END, ")
                + "bm25(foods_fts, 10.0, 1.0), f.id" + (limit > 0 ? " LIMIT " + limit : "");
        jakarta.persistence.Query query = entityManager.createNativeQuery(sql).setParameter("query", textQuery);
        if (!sharedOnly) {
            query.setParameter("owner", user.getId());
        }
        List<Long> ids = new java.util.ArrayList<>();
        for (Object id : query.getResultList()) {
            ids.add(((Number) id).longValue());
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Food> byId = new java.util.HashMap<>();
        for (Food food : entityManager.createQuery("SELECT e FROM Food e WHERE e.id IN :ids", Food.class)
                .setParameter("ids", ids).getResultList()) {
            byId.put(food.getId(), food);
        }
        List<Food> ranked = new java.util.ArrayList<>();
        for (Long id : ids) {
            Food food = byId.get(id);
            if (food != null) {
                ranked.add(food);
            }
        }
        return hydrateAll(ranked);
    }

    @Override
    public Map<String, Integer> findTerms(String prefix, int limit) throws Exception {
        Map<String, Integer> terms = new java.util.HashMap<>();
        if (prefix == null || prefix.isEmpty()) {
            return terms;
        }
        // the index's own word list, in the connection's temporary schema
        entityManager.createNativeQuery("CREATE VIRTUAL TABLE IF NOT EXISTS temp.foods_vocab USING fts5vocab(main, foods_fts,"
                + " 'row')").executeUpdate();
        List<?> rows = entityManager.createNativeQuery("SELECT term, doc FROM temp.foods_vocab WHERE term >= :from"
                        + " AND term < :to" + (limit > 0 ? " LIMIT " + limit : ""))
                .setParameter("from", prefix).setParameter("to", prefix + Character.MAX_VALUE).getResultList();
        for (Object row : rows) {
            Object[] values = (Object[]) row;
            terms.merge((String) values[0], ((Number) values[1]).intValue(), Integer::sum);
        }
        return terms;
    }

    @Override
    public List<Food> findAllShared(String source) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Food e WHERE e.owner IS NULL AND e.deleted = false"
                        + " AND e.source = :source ORDER BY e.id", Food.class)
                .setParameter("source", source)
                .getResultList());
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<Food> hydrateAll(List<Food> rows) throws Exception {
        for (Food row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
