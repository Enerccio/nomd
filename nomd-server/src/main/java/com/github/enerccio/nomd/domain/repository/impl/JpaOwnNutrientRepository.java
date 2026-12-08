package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.repository.OwnNutrientRepository;

import java.util.List;

public class JpaOwnNutrientRepository extends JpaExtendableRepository<OwnNutrient> implements OwnNutrientRepository {

    @Override
    protected Class<OwnNutrient> getEntityClass() {
        return OwnNutrient.class;
    }

    @Override
    public List<OwnNutrient> findAllOf(User user) throws Exception {
        List<OwnNutrient> rows = entityManager.createQuery("SELECT e FROM OwnNutrient e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.id", OwnNutrient.class)
                .setParameter("owner", user.getId())
                .getResultList();
        for (OwnNutrient row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
