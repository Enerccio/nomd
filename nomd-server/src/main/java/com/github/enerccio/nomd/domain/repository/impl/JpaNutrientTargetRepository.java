package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.repository.NutrientTargetRepository;
import java.util.List;

public class JpaNutrientTargetRepository extends JpaExtendableRepository<NutrientTarget> implements NutrientTargetRepository {

    @Override
    protected Class<NutrientTarget> getEntityClass() {
        return NutrientTarget.class;
    }

    @Override
    public NutrientTarget findByNutrient(User user, Nutrient nutrient) throws Exception {
        List<NutrientTarget> targets = entityManager.createQuery("SELECT e FROM NutrientTarget e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.nutrient = :nutrient ORDER BY e.id", NutrientTarget.class)
                .setParameter("owner", user.getId())
                .setParameter("nutrient", nutrient.getCode())
                .setMaxResults(1)
                .getResultList();
        return targets.isEmpty() ? null : hydrate(targets.getFirst());
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<NutrientTarget> hydrateAll(List<NutrientTarget> rows) throws Exception {
        for (NutrientTarget row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
