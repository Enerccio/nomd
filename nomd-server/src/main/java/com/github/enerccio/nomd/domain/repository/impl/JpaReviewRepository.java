package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.repository.ReviewRepository;

import java.util.List;

public class JpaReviewRepository extends JpaExtendableRepository<Review> implements ReviewRepository {

    @Override
    protected Class<Review> getEntityClass() {
        return Review.class;
    }

    @Override
    public List<Review> findLatest(User user, int limit) throws Exception {
        List<Review> rows = entityManager.createQuery("SELECT e FROM Review e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.toDay DESC, e.fromDay DESC, e.id DESC", Review.class)
                .setParameter("owner", user.getId())
                .setMaxResults(limit)
                .getResultList();
        for (Review row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
