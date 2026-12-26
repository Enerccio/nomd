package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

public class JpaPlannedRecipeRepository extends JpaExtendableRepository<PlannedRecipe> implements PlannedRecipeRepository {

    private static final String MINE = "SELECT e FROM PlannedRecipe e WHERE e.deleted = false AND e.owner.id = :owner";

    @Override
    protected Class<PlannedRecipe> getEntityClass() {
        return PlannedRecipe.class;
    }

    @Override
    public List<PlannedRecipe> findOpen(User user) throws Exception {
        List<PlannedRecipe> open = hydrated(entityManager.createQuery("SELECT e FROM PlannedRecipe e LEFT JOIN e.cooking c"
                        + " WHERE e.deleted = false AND e.owner.id = :owner AND e.recipe.deleted = false"
                        + " AND (c.id IS NULL OR c.deleted = true)", PlannedRecipe.class)
                .setParameter("owner", user.getId())
                .getResultList());
        return open.stream().sorted(Comparator.comparing(PlannedRecipe::getDay, Comparator.nullsLast(
                Comparator.naturalOrder())).thenComparing(PlannedRecipe::getId)).toList();
    }

    @Override
    public List<PlannedRecipe> findByDays(User user, LocalDate from, LocalDate to) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.recipe.deleted = false AND e.day BETWEEN :from AND :to"
                        + " ORDER BY e.day, e.id", PlannedRecipe.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList());
    }

    @Override
    public List<PlannedRecipe> findByRecipe(User user, Food recipe) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.recipe.id = :recipe ORDER BY e.id", PlannedRecipe.class)
                .setParameter("owner", user.getId())
                .setParameter("recipe", recipe.getId())
                .getResultList());
    }

    @Override
    public PlannedRecipe findByKey(User user, String key) throws Exception {
        List<PlannedRecipe> found = hydrated(entityManager.createQuery("SELECT e FROM PlannedRecipe e"
                        + " WHERE e.owner.id = :owner AND e.clientKey = :key", PlannedRecipe.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList());
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public boolean isTaken(String uuid) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e) FROM PlannedRecipe e WHERE e.uuid = :uuid", Long.class)
                .setParameter("uuid", uuid)
                .getSingleResult() > 0;
    }

    private List<PlannedRecipe> hydrated(List<PlannedRecipe> rows) throws Exception {
        for (PlannedRecipe row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
