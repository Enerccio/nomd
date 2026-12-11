package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.NutrientParts;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.TreeMap;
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
    public List<Long> findLoggedFoodIds(User user, LocalDate from) throws Exception {
        var query = entityManager.createQuery("SELECT DISTINCT e.food.id FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner" + (from == null ? "" : " AND e.day >= :from"), Long.class)
                .setParameter("owner", user.getId());
        if (from != null) {
            query.setParameter("from", DayKeys.of(from));
        }
        return query.getResultList();
    }

    @Override
    public Map<Long, Usage> findUsage(User user, Collection<Long> foods, LocalDate from) throws Exception {
        Map<Long, Usage> usage = new java.util.HashMap<>();
        if (foods.isEmpty()) {
            return usage;
        }
        var query = entityManager.createQuery("SELECT e.food.id, MAX(e.day), COUNT(e) FROM DiaryEntry e"
                        + " WHERE e.deleted = false AND e.owner.id = :owner AND e.food.id IN :foods"
                        + (from == null ? "" : " AND e.day >= :from") + " GROUP BY e.food.id", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("foods", foods);
        if (from != null) {
            query.setParameter("from", DayKeys.of(from));
        }
        for (Object[] row : query.getResultList()) {
            usage.put(((Number) row[0]).longValue(), new Usage(DayKeys.parse((String) row[1]), ((Number) row[2]).longValue()));
        }
        return usage;
    }

    @Override
    public List<DiaryEntry> findAllByFood(Food food) throws Exception {
        return hydrateAll(entityManager.createQuery("SELECT e FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.food.id = :food ORDER BY e.id", DiaryEntry.class)
                .setParameter("food", food.getId())
                .getResultList());
    }

    /** The user's entries of the days that keep their values, not deleted. */
    private List<DiaryEntry> findKept(User user, LocalDate from, LocalDate to) {
        return entityManager.createQuery("SELECT e FROM DiaryEntry e WHERE e.deleted = false"
                        + " AND e.keptValues IS NOT NULL AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to",
                        DiaryEntry.class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList();
    }

    @Override
    public Map<String, Double> sumNutrients(User user, LocalDate from, LocalDate to) throws Exception {
        // the food's values count even when the food was deleted later: the entry still says what was eaten; summed
        // per food first, so that a food's missing total is counted from its parts (NutrientParts)
        List<Object[]> rows = entityManager.createQuery("SELECT e.food.id, n.nutrient, SUM(n.amount * e.factor)"
                        + " FROM DiaryEntry e, FoodNutrient n WHERE n.food = e.food AND e.deleted = false"
                        + " AND e.keptValues IS NULL"
                        + " AND n.deleted = false AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to"
                        + " GROUP BY e.food.id, n.nutrient", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .getResultList();
        Map<Object, Map<String, Double>> byFood = new LinkedHashMap<>();
        for (Object[] row : rows) {
            byFood.computeIfAbsent(row[0], k -> new LinkedHashMap<>()).put((String) row[1],
                    ((Number) row[2]).doubleValue());
        }
        Map<String, Double> sums = new LinkedHashMap<>();
        for (Map<String, Double> food : byFood.values()) {
            NutrientParts.withTotalCodes(food).forEach((code, amount) -> sums.merge(code, amount, Double::sum));
        }
        // the entries that keep their values (supplements as they were when logged) count those
        for (DiaryEntry entry : findKept(user, from, to)) {
            NutrientParts.withTotalCodes(entry.getKeptCodes())
                    .forEach((code, amount) -> sums.merge(code, amount * entry.getFactor(), Double::sum));
        }
        return sums;
    }

    @Override
    public Map<LocalDate, Map<String, Double>> sumNutrientsByDay(User user, LocalDate from, LocalDate to,
                                                                 Collection<String> codes) throws Exception {
        Map<LocalDate, Map<String, Double>> sums = new TreeMap<>();
        if (codes.isEmpty()) {
            return sums;
        }
        // with the parts of the totals asked, per day and food, so that a food's missing total is counted from them
        List<Object[]> rows = entityManager.createQuery("SELECT e.day, e.food.id, n.nutrient, SUM(n.amount * e.factor)"
                        + " FROM DiaryEntry e, FoodNutrient n WHERE n.food = e.food AND e.deleted = false"
                        + " AND e.keptValues IS NULL"
                        + " AND n.deleted = false AND e.owner.id = :owner AND e.day >= :from AND e.day <= :to"
                        + " AND n.nutrient IN :codes GROUP BY e.day, e.food.id, n.nutrient", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("from", DayKeys.of(from))
                .setParameter("to", DayKeys.of(to))
                .setParameter("codes", NutrientParts.withPartCodes(codes))
                .getResultList();
        Map<LocalDate, Map<Object, Map<String, Double>>> byDayAndFood = new TreeMap<>();
        for (Object[] row : rows) {
            byDayAndFood.computeIfAbsent(DayKeys.parse((String) row[0]), k -> new LinkedHashMap<>())
                    .computeIfAbsent(row[1], k -> new LinkedHashMap<>())
                    .put((String) row[2], ((Number) row[3]).doubleValue());
        }
        byDayAndFood.forEach((day, foods) -> {
            Map<String, Double> ofDay = sums.computeIfAbsent(day, k -> new LinkedHashMap<>());
            for (Map<String, Double> food : foods.values()) {
                addAsked(ofDay, NutrientParts.withTotalCodes(food), codes, 1);
            }
        });
        for (DiaryEntry entry : findKept(user, from, to)) {
            Map<String, Double> ofDay = sums.computeIfAbsent(entry.getDay(), k -> new LinkedHashMap<>());
            addAsked(ofDay, NutrientParts.withTotalCodes(entry.getKeptCodes()), codes, entry.getFactor());
        }
        // a day logged with foods of no value of these nutrients still counts as logged
        for (LocalDate day : findLoggedDays(user, from, to)) {
            sums.computeIfAbsent(day, k -> new LinkedHashMap<>());
        }
        return sums;
    }

    private static void addAsked(Map<String, Double> day, Map<String, Double> values, Collection<String> codes,
                                 double factor) {
        values.forEach((code, amount) -> {
            if (codes.contains(code)) {
                day.merge(code, amount * factor, Double::sum);
            }
        });
    }

    /** Hydrates the loaded rows (their extended attributes). */
    private List<DiaryEntry> hydrateAll(List<DiaryEntry> rows) throws Exception {
        for (DiaryEntry row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
