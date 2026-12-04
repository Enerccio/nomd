package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JpaDiaryEntryRepository extends JpaExtendableRepository<DiaryEntry> implements DiaryEntryRepository {

    @Override
    protected Class<DiaryEntry> getEntityClass() {
        return DiaryEntry.class;
    }

    @Override
    public List<DiaryEntry> findByDays(User user, LocalDate from, LocalDate to) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to ORDER BY e.day, e.creation, e.id",
                        DiaryEntry.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList());
    }

    @Override
    public List<LocalDate> findLoggedDays(User user, LocalDate from, LocalDate to) throws Exception {
        List<LocalDate> days = new ArrayList<>();
        for (String day : entityManager.createQuery("SELECT DISTINCT e.day FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to ORDER BY e.day", String.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList()) {
            days.add(DayKeys.parse(day));
        }
        return days;
    }

    @Override
    public List<DiaryEntry> findByFood(User user, Food food) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.food.id = :food ORDER BY e.day, e.creation, e.id", DiaryEntry.class)
                .setParameter("owner", user.getId())
                .setParameter("food", food.getId())
                .getResultList());
    }

    @Override
    public List<DiaryEntry> findAllByFood(Food food) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.food.id = :food ORDER BY e.id", DiaryEntry.class)
                .setParameter("food", food.getId())
                .getResultList());
    }

    @Override
    public Map<String, Double> sumNutrients(User user, LocalDate from, LocalDate to) throws Exception {
        // the food's values count even when the food was deleted later: the entry still says what was eaten
        List<Object[]> rows = entityManager.createQuery("SELECT n.nutrient, SUM(n.amount * e.factor)"
                        + " FROM DiaryEntry e, FoodNutrient n WHERE n.food = e.food AND e.deleted = false"
                        + " AND n.deleted = false AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to"
                        + " GROUP BY n.nutrient", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList();
        Map<String, Double> sums = new LinkedHashMap<>();
        for (Object[] row : rows) {
            sums.put((String) row[0], ((Number) row[1]).doubleValue());
        }
        return sums;
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<DiaryEntry> hydrateAll(List<DiaryEntry> rows) throws Exception {
        for (DiaryEntry row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
