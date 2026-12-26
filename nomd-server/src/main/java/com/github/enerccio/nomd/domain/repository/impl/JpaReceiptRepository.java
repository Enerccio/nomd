package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.repository.ReceiptRepository;

import java.time.LocalDate;
import java.util.List;

public class JpaReceiptRepository extends JpaExtendableRepository<Receipt> implements ReceiptRepository {

    private static final String MINE = "SELECT e FROM Receipt e WHERE e.deleted = false AND e.owner.id = :owner";

    @Override
    protected Class<Receipt> getEntityClass() {
        return Receipt.class;
    }

    @Override
    public List<Receipt> findLatest(User user, int limit) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " ORDER BY e.id DESC", Receipt.class)
                .setParameter("owner", user.getId())
                .setMaxResults(limit)
                .getResultList());
    }

    @Override
    public List<Receipt> findOpen(User user) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.status <> :done ORDER BY e.id", Receipt.class)
                .setParameter("owner", user.getId())
                .setParameter("done", ReceiptStatus.DONE)
                .getResultList());
    }

    @Override
    public List<Receipt> findByDay(User user, LocalDate day) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.day = :day ORDER BY e.id", Receipt.class)
                .setParameter("owner", user.getId())
                .setParameter("day", DayKeys.of(day))
                .getResultList());
    }

    @Override
    public Receipt findByKey(User user, String key) throws Exception {
        List<Receipt> found = hydrated(entityManager.createQuery("SELECT e FROM Receipt e WHERE e.owner.id = :owner"
                        + " AND e.clientKey = :key", Receipt.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList());
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public boolean isTaken(String uuid) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e) FROM Receipt e WHERE e.uuid = :uuid", Long.class)
                .setParameter("uuid", uuid)
                .getSingleResult() > 0;
    }

    private List<Receipt> hydrated(List<Receipt> rows) throws Exception {
        for (Receipt row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
