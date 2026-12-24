package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.repository.impl.StaleSaves;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import com.github.enerccio.nomd.domain.repository.FoodNutrientRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class JpaFoodNutrientRepository extends JpaExtendableRepository<FoodNutrient> implements FoodNutrientRepository {

    @Override
    protected Class<FoodNutrient> getEntityClass() {
        return FoodNutrient.class;
    }

    @Override
    public List<FoodNutrient> findByFood(Food food) throws Exception {
        if (food == null || food.getId() == null) {
            return List.of();
        }
        return hydrateAll(entityManager.createQuery("SELECT e FROM FoodNutrient e WHERE e.deleted = false"
                        + " AND e.food.id = :food ORDER BY e.id", FoodNutrient.class)
                .setParameter("food", food.getId())
                .getResultList());
    }

    @Override
    public void saveAll(Collection<FoodNutrient> rows) throws Exception {
        if (rows.isEmpty()) {
            return;
        }
        for (FoodNutrient row : rows) {
            if (row.getId() != null && !entityManager.contains(row)) {
                throw new IllegalArgumentException("Not read in this transaction: " + row.getId());
            }
            Runs.saving(row);
            listener.serialize(row);
            if (row.getUuid() == null) {
                row.setUuid(UUID.randomUUID().toString());
            }
            if (row.getCreation() == null) {
                row.setCreation(AppClock.now());
            }
            row.setModification(AppClock.now());
            if (row.getId() == null) {
                entityManager.persist(row);
            }
        }
        entityManager.flush();
        for (FoodNutrient row : rows) {
            StaleSaves.written(entityManager.getEntityManagerFactory(), row);
            entityManager.detach(row);
        }
    }

    @Override
    public Map<String, Double> findAmounts(Food food) throws Exception {
        Map<String, Double> amounts = new LinkedHashMap<>();
        if (food == null || food.getId() == null) {
            return amounts;
        }
        for (Object[] row : entityManager.createQuery("SELECT e.nutrient, e.amount FROM FoodNutrient e"
                        + " WHERE e.deleted = false AND e.food.id = :food ORDER BY e.id", Object[].class)
                .setParameter("food", food.getId())
                .getResultList()) {
            amounts.put((String) row[0], (Double) row[1]);
        }
        return amounts;
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<FoodNutrient> hydrateAll(List<FoodNutrient> rows) throws Exception {
        for (FoodNutrient row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
