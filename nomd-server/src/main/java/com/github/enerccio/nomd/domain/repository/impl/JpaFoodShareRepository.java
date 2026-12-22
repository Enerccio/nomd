package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.repository.FoodShareRepository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JpaFoodShareRepository extends JpaExtendableRepository<FoodShare> implements FoodShareRepository {

    private static final String PENDING = " FROM FoodShare e WHERE e.deleted = false AND e.recipient.id = :user"
            + " AND e.status = :status AND e.owner.deleted = false";

    @Override
    protected Class<FoodShare> getEntityClass() {
        return FoodShare.class;
    }

    @Override
    public List<FoodShare> findPending(User recipient) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e" + PENDING + " ORDER BY e.modification DESC, e.id DESC",
                        FoodShare.class)
                .setParameter("user", recipient.getId())
                .setParameter("status", ShareStatus.PENDING)
                .getResultList());
    }

    @Override
    public long countPending(User recipient) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e)" + PENDING, Long.class)
                .setParameter("user", recipient.getId())
                .setParameter("status", ShareStatus.PENDING)
                .getSingleResult();
    }

    @Override
    public List<FoodShare> findSent(User owner, int limit) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM FoodShare e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.recipient.deleted = false"
                        + " ORDER BY e.modification DESC, e.id DESC", FoodShare.class)
                .setParameter("owner", owner.getId())
                .setMaxResults(limit)
                .getResultList());
    }

    @Override
    public List<FoodShare> findSentOf(User owner, String sourceUuid) throws Exception {
        return hydrated(entityManager.createQuery("SELECT e FROM FoodShare e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.sourceUuid = :source AND e.recipient.deleted = false"
                        + " ORDER BY e.modification DESC, e.id DESC", FoodShare.class)
                .setParameter("owner", owner.getId())
                .setParameter("source", sourceUuid)
                .getResultList());
    }

    @Override
    public List<User> findPeople(User user) throws Exception {
        Map<Long, User> people = new LinkedHashMap<>();
        for (String query : List.of(
                "SELECT DISTINCT e.recipient FROM FoodShare e WHERE e.deleted = false AND e.owner.id = :user",
                "SELECT DISTINCT e.owner FROM FoodShare e WHERE e.deleted = false AND e.recipient.id = :user")) {
            for (User other : entityManager.createQuery(query, User.class).setParameter("user", user.getId())
                    .getResultList()) {
                if (!other.isDeleted()) {
                    people.putIfAbsent(other.getId(), other);
                }
            }
        }
        return new ArrayList<>(people.values());
    }

    private List<FoodShare> hydrated(List<FoodShare> rows) throws Exception {
        for (FoodShare row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
