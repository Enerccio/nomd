package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.NutrientParts;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.energy.WeightTrend;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class StatisticsServiceImpl implements StatisticsService {

    /** Before any diary: the start of "all the time". */
    private static final LocalDate EPOCH = LocalDate.of(1900, 1, 1);

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private DiaryEntryRepository diaryEntryRepository;

    @Autowired
    private BiometricRepository biometricRepository;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private NutrientTargetService targetService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private User currentUser;

    /** Suggestions a gap lists at most. */
    private static final int SUGGESTIONS = 5;

    /** A suggestion gives at least this share of the minimum with its usual amount. */
    private static final double SMALLEST_SHARE = 0.02;

    @Override
    @CommonTxReadOnly
    public Map<LocalDate, Map<Nutrient, Double>> nutrientsByDay(LocalDate from, LocalDate to,
                                                               Collection<Nutrient> nutrients) throws Exception {
        List<String> codes = nutrients.stream().map(Nutrient::getCode).toList();
        Map<LocalDate, Map<Nutrient, Double>> days = new TreeMap<>();
        diaryEntryRepository.sumNutrientsByDay(currentUser, trackingStart.clamp(from), to, codes).forEach((day, sums) -> {
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            sums.forEach((code, amount) -> {
                Nutrient nutrient = Nutrient.ofCode(code);
                if (nutrient != null) {
                    values.put(nutrient, amount);
                }
            });
            days.put(day, values);
        });
        return days;
    }

    @Override
    @CommonTxReadOnly
    public Map<LocalDate, Double> burnedByDay(LocalDate from, LocalDate to) throws Exception {
        Map<LocalDate, Double> burned = new TreeMap<>();
        for (Exercise exercise : exerciseService.findDays(from, to)) {
            burned.merge(exercise.getDay(), exercise.getEnergy(), Double::sum);
        }
        return burned;
    }

    @Override
    @CommonTxReadOnly
    public Map<LocalDate, Double> metricByDay(String metric, LocalDate from, LocalDate to) throws Exception {
        ZoneId zone = ZoneId.systemDefault();
        Map<LocalDate, Double> values = new TreeMap<>();
        for (Biometric biometric : biometricRepository.findRange(currentUser, metric,
                trackingStart.clamp(Date.from(from.atStartOfDay(zone).toInstant())), Date.from(to.plusDays(1).atStartOfDay(zone).toInstant()))) {
            // oldest first: the last of the day stays
            values.put(LocalDate.ofInstant(biometric.getMeasuredAt().toInstant(), zone), biometric.getValue());
        }
        return values;
    }

    @Override
    @CommonTxReadOnly
    public List<String> metrics() throws Exception {
        List<String> metrics = new ArrayList<>(biometricRepository.findMetrics(currentUser));
        metrics.remove(Biometric.BODY_PHOTO);
        LocalDate start = trackingStart.start();
        if (start != null) {
            // a metric measured only before the start of the tracking is not offered
            Date from = TrackingStartService.midnight(start);
            Date to = TrackingStartService.midnight(LocalDate.of(9999, 12, 31));
            metrics.removeIf(metric -> {
                try {
                    return biometricRepository.findRange(currentUser, metric, from, to).isEmpty();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        return metrics;
    }

    @Override
    @CommonTxReadOnly
    public LocalDate firstDay() throws Exception {
        List<LocalDate> logged = diaryEntryRepository.findLoggedDays(currentUser, trackingStart.clamp(EPOCH),
                LocalDate.of(9999, 12, 31));
        Date measured = biometricRepository.findFirstMeasuredAt(currentUser);
        if (measured != null && trackingStart.isHidden(measured)) {
            // measured before the start of the tracking: the range starts with it at the latest
            measured = TrackingStartService.midnight(trackingStart.start());
        }
        LocalDate first = logged.isEmpty() ? null : logged.getFirst();
        if (measured != null) {
            LocalDate day = LocalDate.ofInstant(measured.toInstant(), ZoneId.systemDefault());
            first = first == null || day.isBefore(first) ? day : first;
        }
        return first;
    }

    @Override
    @CommonTxReadOnly
    public Streaks streaks(LocalDate today) throws Exception {
        List<LocalDate> logged = diaryEntryRepository.findLoggedDays(currentUser, trackingStart.clamp(EPOCH), today);
        List<LocalDate> finished = diaryDayService.findCompletedDays(EPOCH, today);
        int longest = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : logged) {
            run = previous != null && previous.plusDays(1).equals(day) ? run + 1 : 1;
            longest = Math.max(longest, run);
            previous = day;
        }
        return new Streaks(runUpTo(new HashSet<>(logged), today), longest, logged.size(), finished.size(),
                runUpTo(new HashSet<>(finished), today));
    }

    @Override
    @CommonTxReadOnly
    public WeightTrend.Result trend(LocalDate today) throws Exception {
        LocalDate from = trackingStart.clamp(EPOCH);
        Map<LocalDate, Double> weights = metricByDay(Biometric.WEIGHT, from, today);
        Set<LocalDate> finished = new HashSet<>(diaryDayService.findCompletedDays(from, today));
        Map<LocalDate, Double> eaten = new TreeMap<>();
        diaryEntryRepository.sumNutrientsByDay(currentUser, from, today, List.of(Nutrient.ENERGY.getCode()))
                .forEach((day, sums) -> {
                    Double kcal = sums.get(Nutrient.ENERGY.getCode());
                    if (finished.contains(day) && kcal != null && kcal > 0) {
                        eaten.put(day, kcal);
                    }
                });
        return WeightTrend.analyze(weights, eaten, today);
    }

    @Override
    @CommonTxReadOnly
    public Gaps gaps(LocalDate today, int days) throws Exception {
        LocalDate from = trackingStart.clamp(today.minusDays(Math.max(1, days) - 1L));
        List<LocalDate> finished = diaryDayService.findCompletedDays(from, today);
        List<Gap> gaps = new ArrayList<>();
        if (finished.size() < GAP_MIN_DAYS) {
            return new Gaps(from, today, finished.size(), gaps);
        }
        Map<Nutrient, Double> minimums = minimums();
        Set<Nutrient> wanted = minimums.keySet();
        Set<LocalDate> done = new HashSet<>(finished);
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        nutrientsByDay(from, today, wanted).forEach((day, values) -> {
            if (done.contains(day)) {
                values.forEach((nutrient, amount) -> totals.merge(nutrient, amount, Double::sum));
            }
        });
        List<FoodUse> uses = null;
        for (Nutrient nutrient : wanted) {
            double minimum = minimums.get(nutrient);
            // a finished day without a value of it ate none
            double average = totals.getOrDefault(nutrient, 0.0) / finished.size();
            if (average >= minimum) {
                continue;
            }
            if (uses == null) {
                uses = usage(today.minusDays(USUAL_DAYS - 1L), today);
            }
            List<Suggestion> suggestions = new ArrayList<>();
            for (FoodUse use : uses) {
                Double value = use.values().get(nutrient);
                double amount = value == null ? 0 : value * use.usual().factor();
                if (amount >= minimum * SMALLEST_SHARE) {
                    suggestions.add(new Suggestion(use.food(), use.usual(), amount, use.days().size()));
                }
            }
            // what the usual amount gives, and how often it is eaten (a daily food before a rare one)
            suggestions.sort(Comparator.comparingDouble((Suggestion s) -> -s.amount() * Math.sqrt(s.days())));
            gaps.add(new Gap(nutrient, average, minimum,
                    List.copyOf(suggestions.subList(0, Math.min(SUGGESTIONS, suggestions.size())))));
        }
        gaps.sort(Comparator.comparingDouble((Gap gap) -> gap.average() / gap.minimum())
                .thenComparing(gap -> gap.nutrient().ordinal()));
        return new Gaps(from, today, finished.size(), gaps);
    }

    @Override
    @CommonTxReadOnly
    public List<Source> sources(Nutrient nutrient, LocalDate from, LocalDate to) throws Exception {
        Map<Long, Food> foods = new HashMap<>();
        Map<Long, Double> amounts = new HashMap<>();
        Map<Long, Set<LocalDate>> days = new HashMap<>();
        Map<Long, Map<Nutrient, Double>> cache = new HashMap<>();
        double all = 0;
        for (DiaryEntry entry : eaten(from, to)) {
            if (entry.isPlanned() || entry.getFood() == null) {
                continue;
            }
            Double value = values(entry, cache).get(nutrient);
            if (value == null || value * entry.getFactor() <= 0) {
                continue;
            }
            double amount = value * entry.getFactor();
            Long id = entry.getFood().getId();
            foods.putIfAbsent(id, entry.getFood());
            amounts.merge(id, amount, Double::sum);
            days.computeIfAbsent(id, k -> new HashSet<>()).add(entry.getDay());
            all += amount;
        }
        List<Source> sources = new ArrayList<>();
        for (Map.Entry<Long, Double> amount : amounts.entrySet()) {
            sources.add(new Source(foods.get(amount.getKey()), amount.getValue(), amount.getValue() / all,
                    days.get(amount.getKey()).size()));
        }
        sources.sort(Comparator.comparingDouble((Source s) -> -s.amount()));
        return sources;
    }

    /** The entries from and to, their foods loaded: the UI shows them after the session is gone. */
    private List<DiaryEntry> eaten(LocalDate from, LocalDate to) throws Exception {
        List<DiaryEntry> entries = diaryEntryRepository.findByDays(currentUser, trackingStart.clamp(from), to);
        for (DiaryEntry entry : entries) {
            if (entry.getFood() != null) {
                entry.setFood((Food) Hibernate.unproxy(entry.getFood()));
            }
        }
        return entries;
    }

    /**
     * The minimum of each nutrient: the user's target's; else, for protein, carbohydrates, fat and fiber, where the diary
     * warns below (their shares of the daily limit, or the warnings the user set).
     */
    private Map<Nutrient, Double> minimums() throws Exception {
        Map<Nutrient, Double> minimums = new EnumMap<>(Nutrient.class);
        EnergyProfileService.Profile profile = energyProfileService.profile();
        for (MacroTargets.Target target : MacroTargets.of(profile.setting(), profile.limit()).values()) {
            if (target.below() != null && target.below() > 0) {
                minimums.put(target.nutrient(), target.below());
            }
        }
        targetService.findTargets().forEach((nutrient, target) -> {
            if (target.getMinimum() != null && target.getMinimum() > 0) {
                minimums.put(nutrient, target.getMinimum());
            }
        });
        minimums.remove(Nutrient.ENERGY);
        return minimums;
    }

    /** A food the user ate: its values, on which days, and how it is usually eaten. */
    private record FoodUse(Food food, Map<Nutrient, Double> values, Set<LocalDate> days, Usual usual) {
    }

    /** The foods eaten from and to (planned entries not) and how each is usually eaten. */
    private List<FoodUse> usage(LocalDate from, LocalDate to) throws Exception {
        Map<Long, List<DiaryEntry>> byFood = new LinkedHashMap<>();
        for (DiaryEntry entry : eaten(from, to)) {
            if (!entry.isPlanned() && entry.getFood() != null && entry.getFactor() > 0) {
                byFood.computeIfAbsent(entry.getFood().getId(), k -> new ArrayList<>()).add(entry);
            }
        }
        Map<Long, Map<Nutrient, Double>> cache = new HashMap<>();
        List<FoodUse> uses = new ArrayList<>();
        for (List<DiaryEntry> entries : byFood.values()) {
            Set<LocalDate> days = new HashSet<>();
            entries.forEach(entry -> days.add(entry.getDay()));
            DiaryEntry last = entries.getLast();
            uses.add(new FoodUse(last.getFood(), values(last, cache), days, usual(entries)));
        }
        return uses;
    }

    /**
     * How a food is usually eaten: the amount and portion of most of its entries when they share one (2 of "1 slice"),
     * else the middle of their weights (the middle factor).
     */
    static Usual usual(List<DiaryEntry> entries) {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, DiaryEntry> examples = new HashMap<>();
        for (DiaryEntry entry : entries) {
            if (entry.getAmount() != null && entry.getAmount() > 0) {
                String key = entry.getPortion() + "|" + entry.getAmount();
                counts.merge(key, 1, Integer::sum);
                examples.putIfAbsent(key, entry);
            }
        }
        String common = counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        if (common != null && counts.get(common) * 2 >= entries.size()) {
            DiaryEntry entry = examples.get(common);
            String portion = entry.getPortion() == null || Food.GRAMS.equals(entry.getPortion()) ? null
                    : entry.getUnitLabel() != null ? entry.getUnitLabel()
                    : entry.getFood().getPortion(entry.getPortion()) == null ? null
                    : entry.getFood().getPortion(entry.getPortion()).name();
            if (portion != null || entry.getPortion() == null || Food.GRAMS.equals(entry.getPortion())) {
                return new Usual(entry.getAmount(), portion, entry.getGrams(), entry.getFactor());
            }
        }
        List<DiaryEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingDouble(DiaryEntry::getFactor));
        DiaryEntry middle = sorted.get(sorted.size() / 2);
        Food food = middle.getFood();
        double factor = middle.getFactor();
        return new Usual(food.isPerUnit() ? factor : factor * 100, null, food.isPerUnit() ? middle.getGrams()
                : Double.valueOf(factor * 100), factor);
    }

    /** The values of an entry's food (those it kept, a supplement's), per food once. */
    private Map<Nutrient, Double> values(DiaryEntry entry, Map<Long, Map<Nutrient, Double>> cache) throws Exception {
        if (entry.getKeptCodes() != null && !entry.getKeptCodes().isEmpty()) {
            return foodService.getEntryNutrients(entry);
        }
        Map<Nutrient, Double> values = cache.get(entry.getFood().getId());
        if (values == null) {
            // a total the food lacks counts from its parts
            values = NutrientParts.withTotals(foodService.getNutrients(entry.getFood()));
            cache.put(entry.getFood().getId(), values);
        }
        return values;
    }

    /** The days in a row up to today, or up to yesterday when today is not among them yet. */
    private static int runUpTo(Set<LocalDate> days, LocalDate today) {
        LocalDate day = days.contains(today) ? today : today.minusDays(1);
        int run = 0;
        while (days.contains(day)) {
            run++;
            day = day.minusDays(1);
        }
        return run;
    }
}
