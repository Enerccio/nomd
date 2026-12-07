package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.FoodDescription;
import com.github.enerccio.nomd.domain.repository.FoodDescriptionRepository;

import java.util.List;

public class JpaFoodDescriptionRepository extends JpaExtendableRepository<FoodDescription>
        implements FoodDescriptionRepository {

    @Override
    protected Class<FoodDescription> getEntityClass() {
        return FoodDescription.class;
    }

    @Override
    public FoodDescription findByFood(User user, String foodUuid) throws Exception {
        List<FoodDescription> rows = entityManager.createQuery("SELECT e FROM FoodDescription e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.foodUuid = :food ORDER BY e.id", FoodDescription.class)
                .setParameter("owner", user.getId())
                .setParameter("food", foodUuid)
                .getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        FoodDescription row = rows.getFirst();
        hydrate(row);
        return row;
    }

    @Override
    public List<FoodDescription> findAllOf(User user) throws Exception {
        List<FoodDescription> rows = entityManager.createQuery("SELECT e FROM FoodDescription e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.id", FoodDescription.class)
                .setParameter("owner", user.getId())
                .getResultList();
        for (FoodDescription row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
