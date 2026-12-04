package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import java.util.Date;
import java.util.List;

public class JpaBiometricRepository extends JpaExtendableRepository<Biometric> implements BiometricRepository {

    @Override
    protected Class<Biometric> getEntityClass() {
        return Biometric.class;
    }

    @Override
    public List<Biometric> findRange(User user, String metric, Date from, Date to) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Biometric e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.metric = :metric AND e.measuredAt >= :from AND e.measuredAt < :to"
                        + " ORDER BY e.measuredAt, e.id", Biometric.class)
                .setParameter("owner", user.getId())
                .setParameter("metric", metric)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList());
    }

    @Override
    public Biometric findLatest(User user, String metric, Date before) throws Exception {
        List<Biometric> found = hydrateAll(entityManager.createQuery("SELECT e FROM Biometric e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.metric = :metric AND e.measuredAt < :before"
                        + " ORDER BY e.measuredAt DESC, e.id DESC", Biometric.class)
                .setParameter("owner", user.getId())
                .setParameter("metric", metric)
                .setParameter("before", before)
                .setMaxResults(1)
                .getResultList());
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public List<Biometric> findAllInRange(User user, Date from, Date to) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Biometric e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.measuredAt >= :from AND e.measuredAt < :to"
                        + " ORDER BY e.measuredAt, e.id", Biometric.class)
                .setParameter("owner", user.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList());
    }

    @Override
    public List<String> findMetrics(User user) throws Exception {
        return entityManager.createQuery("SELECT DISTINCT e.metric FROM Biometric e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.metric", String.class)
                .setParameter("owner", user.getId())
                .getResultList();
    }

    @Override
    public Date findFirstMeasuredAt(User user) throws Exception {
        return entityManager.createQuery("SELECT MIN(e.measuredAt) FROM Biometric e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner", Date.class)
                .setParameter("owner", user.getId())
                .getSingleResult();
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<Biometric> hydrateAll(List<Biometric> rows) throws Exception {
        for (Biometric row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
