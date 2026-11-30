package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.ExerciseRepository;
import java.time.LocalDate;
import java.util.List;

public class JpaExerciseRepository extends JpaExtendableRepository<Exercise> implements ExerciseRepository {

    @Override
    protected Class<Exercise> getEntityClass() {
        return Exercise.class;
    }

    @Override
    public List<Exercise> findByDays(User user, LocalDate from, LocalDate to) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM Exercise e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to ORDER BY e.day, e.id", Exercise.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList());
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<Exercise> hydrateAll(List<Exercise> rows) throws Exception {
        for (Exercise row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
