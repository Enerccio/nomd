package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.BatchRepository;
import java.util.List;

public class JpaBatchRepository extends JpaExtendableRepository<Batch> implements BatchRepository {

    @Override
    protected Class<Batch> getEntityClass() {
        return Batch.class;
    }

    @Override
    public List<Batch> findOpen(User user) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Batch e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.status = :status ORDER BY e.creation, e.id", Batch.class)
                .setParameter("owner", user.getId())
                .setParameter("status", BatchStatus.OPEN)
                .getResultList());
    }

    @Override
    public List<Batch> findByRecipe(Food recipe) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Batch e WHERE e.deleted = false"
                        + " AND e.recipe.id = :recipe ORDER BY e.creation, e.id", Batch.class)
                .setParameter("recipe", recipe.getId())
                .getResultList());
    }

    @Override
    public long lastEntryId() throws Exception {
        Long id = entityManager.createQuery("SELECT MAX(e.id) FROM DiaryEntry e", Long.class).getSingleResult();
        return id == null ? 0 : id;
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<Batch> hydrateAll(List<Batch> rows) throws Exception {
        for (Batch row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
