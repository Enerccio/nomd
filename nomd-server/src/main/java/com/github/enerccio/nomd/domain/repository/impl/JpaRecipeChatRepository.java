package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.repository.RecipeChatRepository;

import java.util.Date;
import java.util.List;

public class JpaRecipeChatRepository extends JpaExtendableRepository<RecipeChat> implements RecipeChatRepository {

    @Override
    protected Class<RecipeChat> getEntityClass() {
        return RecipeChat.class;
    }

    @Override
    public RecipeChat findByKey(User user, String key) throws Exception {
        List<RecipeChat> rows = entityManager.createQuery("SELECT e FROM RecipeChat e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.recipeKey = :key ORDER BY e.id", RecipeChat.class)
                .setParameter("owner", user.getId())
                .setParameter("key", key)
                .getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        RecipeChat row = rows.getFirst();
        hydrate(row);
        return row;
    }

    @Override
    public List<RecipeChat> findPlanners(User user) throws Exception {
        List<RecipeChat> rows = entityManager.createQuery("SELECT e FROM RecipeChat e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.recipeKey LIKE :key ORDER BY e.modification DESC, e.id DESC",
                        RecipeChat.class)
                .setParameter("owner", user.getId())
                .setParameter("key", RecipeChat.PLANNER + "%")
                .getResultList();
        for (RecipeChat row : rows) {
            hydrate(row);
        }
        return rows;
    }

    @Override
    public int trashPhotos(Date before) throws Exception {
        // the time of the delete, as a delete of the user's sets it; one restored from the trash starts a new period
        return entityManager.createQuery("UPDATE Resource r SET r.deleted = true, r.modification = :now"
                        + " WHERE r.deleted = false AND r.clazz = :clazz AND r.modification < :before")
                .setParameter("now", new Date())
                .setParameter("clazz", RecipeChat.class.getName())
                .setParameter("before", before)
                .executeUpdate();
    }
}
