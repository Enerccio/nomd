package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import java.time.LocalDate;
import java.util.List;

public class JpaDiaryDayRepository extends JpaExtendableRepository<DiaryDay> implements DiaryDayRepository {

    @Override
    protected Class<DiaryDay> getEntityClass() {
        return DiaryDay.class;
    }

    @Override
    public DiaryDay findByDay(User user, LocalDate day) throws Exception {
        List<DiaryDay> days = entityManager.createQuery("SELECT e FROM DiaryDay e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.day = :day ORDER BY e.id", DiaryDay.class)
                .setParameter("owner", user.getId())
                .setParameter("day", DayKeys.of(day))
                .setMaxResults(1)
                .getResultList();
        return days.isEmpty() ? null : hydrate(days.getFirst());
    }

    @Override
    public List<DiaryDay> findDays(User user, LocalDate from, LocalDate to) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM DiaryDay e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to ORDER BY e.day", DiaryDay.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList());
    }

    @Override
    public List<LocalDate> findCompletedDays(User user, LocalDate from, LocalDate to) throws Exception {
        List<String> days = entityManager.createQuery("SELECT e.day FROM DiaryDay e WHERE e.deleted = false"
                        + " AND e.completed = true AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to"
                        + " ORDER BY e.day", String.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList();
        return days.stream().map(DayKeys::parse).toList();
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<DiaryDay> hydrateAll(List<DiaryDay> rows) throws Exception {
        for (DiaryDay row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
