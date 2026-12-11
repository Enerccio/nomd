package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.energy.WeightTrend;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumMap;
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
    private User currentUser;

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
