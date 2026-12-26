package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.CookingRepository;

import java.util.List;

public class JpaCookingRepository extends JpaExtendableRepository<Cooking> implements CookingRepository {

    private static final String MINE = "SELECT e FROM Cooking e WHERE e.deleted = false AND e.owner.id = :owner";

    @Override
    protected Class<Cooking> getEntityClass() {
        return Cooking.class;
    }

    @Override
    public List<Cooking> findMine(User user) throws Exception {
        return findAfter(user, Long.MIN_VALUE);
    }

    @Override
    public List<Cooking> findByRecipe(User user, Food recipe, int limit) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.recipe.id = :recipe ORDER BY e.id DESC", Cooking.class)
                .setParameter("owner", user.getId())
                .setParameter("recipe", recipe.getId())
                .setMaxResults(limit)
                .getResultList());
    }

    @Override
    public List<Cooking> findByBatch(User user, Batch batch) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.batch.id = :batch ORDER BY e.id", Cooking.class)
                .setParameter("owner", user.getId())
                .setParameter("batch", batch.getId())
                .getResultList());
    }

    @Override
    public List<Cooking> findAfter(User user, long id) throws Exception {
        return hydrated(entityManager.createQuery(MINE + " AND e.id > :id ORDER BY e.id", Cooking.class)
                .setParameter("owner", user.getId())
                .setParameter("id", id)
                .getResultList());
    }

    @Override
    public long lastId() throws Exception {
        Long id = entityManager.createQuery("SELECT MAX(e.id) FROM Cooking e", Long.class).getSingleResult();
        return id == null ? 0 : id;
    }

    @Override
    public Cooking findByKey(User user, String key) throws Exception {
        List<Cooking> found = hydrated(entityManager.createQuery("SELECT e FROM Cooking e WHERE e.owner.id = :owner"
                        + " AND e.clientKey = :key", Cooking.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList());
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public boolean isTaken(String uuid) throws Exception {
        return entityManager.createQuery("SELECT COUNT(e) FROM Cooking e WHERE e.uuid = :uuid", Long.class)
                .setParameter("uuid", uuid)
                .getSingleResult() > 0;
    }

    private List<Cooking> hydrated(List<Cooking> rows) throws Exception {
        for (Cooking row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
