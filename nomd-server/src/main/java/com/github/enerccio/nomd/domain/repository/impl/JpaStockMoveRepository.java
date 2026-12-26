package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.repository.StockMoveRepository;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.StockItem;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JpaStockMoveRepository extends JpaExtendableRepository<StockMove> implements StockMoveRepository {

    @Override
    protected Class<StockMove> getEntityClass() {
        return StockMove.class;
    }

    /** SQLite takes a limited number of values in one statement. */
    private static final int CHUNK = 500;

    /** The moves that count: not those of an entry in the trash, or of a cooking taken back. */
    private static final String COUNTED = " FROM StockMove m LEFT JOIN m.entry d LEFT JOIN m.cooking c"
            + " WHERE m.deleted = false AND (d.id IS NULL OR d.deleted = false) AND (c.id IS NULL OR c.deleted = false)";

    @Override
    public Map<Long, Double> sums(Collection<Long> items) throws Exception {
        Map<Long, Double> sums = new HashMap<>();
        List<Long> ids = new ArrayList<>(items);
        for (int i = 0; i < ids.size(); i += CHUNK) {
            for (Object[] row : entityManager.createQuery("SELECT m.item.id, SUM(m.amount)" + COUNTED
                            + " AND m.item.id IN (:items) GROUP BY m.item.id", Object[].class)
                    .setParameter("items", ids.subList(i, Math.min(ids.size(), i + CHUNK)))
                    .getResultList()) {
                sums.put((Long) row[0], ((Number) row[1]).doubleValue());
            }
        }
        return sums;
    }

    @Override
    public List<StockMove> findByItem(StockItem item) throws Exception {
        return hydrated(entityManager.createQuery("SELECT m" + COUNTED + " AND m.item.id = :item ORDER BY m.id",
                        StockMove.class)
                .setParameter("item", item.getId())
                .getResultList());
    }

    @Override
    public List<StockMove> findByEntry(DiaryEntry entry) throws Exception {
        return hydrated(entityManager.createQuery("SELECT m FROM StockMove m WHERE m.deleted = false"
                        + " AND m.entry.id = :entry ORDER BY m.id", StockMove.class)
                .setParameter("entry", entry.getId())
                .getResultList());
    }

    @Override
    public List<StockMove> findByCooking(Cooking cooking) throws Exception {
        return hydrated(entityManager.createQuery("SELECT m FROM StockMove m WHERE m.deleted = false"
                        + " AND m.cooking.id = :cooking ORDER BY m.id", StockMove.class)
                .setParameter("cooking", cooking.getId())
                .getResultList());
    }

    @Override
    public List<StockMove> findTaken(Collection<Long> entries) throws Exception {
        List<StockMove> moves = new ArrayList<>();
        List<Long> ids = new ArrayList<>(entries);
        for (int i = 0; i < ids.size(); i += CHUNK) {
            moves.addAll(hydrated(entityManager.createQuery("SELECT m FROM StockMove m WHERE m.deleted = false"
                            + " AND m.kind = :kind AND m.item.deleted = false AND m.entry.id IN (:entries) ORDER BY m.id",
                            StockMove.class)
                    .setParameter("kind", StockMoveKind.EATEN)
                    .setParameter("entries", ids.subList(i, Math.min(ids.size(), i + CHUNK)))
                    .getResultList()));
        }
        return moves;
    }

    @Override
    public StockMove findByKey(User user, String key) throws Exception {
        List<StockMove> moves = hydrated(entityManager.createQuery("SELECT m FROM StockMove m WHERE m.deleted = false"
                        + " AND m.owner.id = :owner AND m.clientKey = :key", StockMove.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList());
        return moves.isEmpty() ? null : moves.getFirst();
    }

    @Override
    public List<StockMove> findByKind(User user, StockMoveKind kind, LocalDate from, LocalDate to) throws Exception {
        return hydrated(entityManager.createQuery("SELECT m" + COUNTED + " AND m.item.deleted = false"
                        + " AND m.owner.id = :owner AND m.kind = :kind AND m.day >= :from AND m.day <= :to ORDER BY m.day, m.id",
                        StockMove.class)
                .setParameter("owner", user.getId())
                .setParameter("kind", kind)
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList());
    }

    private List<StockMove> hydrated(List<StockMove> rows) throws Exception {
        for (StockMove row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
