package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.SkippedMeal;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.webhook.WebhookEvents;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class DiaryDayServiceImpl extends ExtendableServiceImpl<DiaryDay, DiaryDayRepository> implements DiaryDayService {

    @Autowired
    @Lazy
    private SettingService settingService;

    @Autowired
    @Lazy
    private BiometricService biometricService;

    // the webhooks' events: a day finished, an evaluation written
    @Autowired
    @Lazy
    private WebhookEvents webhookEvents;

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    @Lazy
    private ExerciseService exerciseService;

    @Autowired
    @Lazy
    private EnergyProfileService energyProfileService;

    @Autowired
    @Lazy
    private com.github.enerccio.nomd.domain.service.DiaryEntryService diaryEntryService;

    @Override
    @CommonTxReadOnly
    public DiaryDay findDay(LocalDate day) throws Exception {
        return trackingStart.isHidden(day) ? null : getRepository().findByDay(currentUser, day);
    }

    @Override
    @CommonTx
    public DiaryDay setCompleted(LocalDate day, boolean completed) throws Exception {
        DiaryDay row = dayRow(day);
        boolean finishing = completed && !row.isCompleted();
        if (finishing) {
            // what was planned and not marked eaten counts as eaten once the day is finished
            diaryEntryService.convertPlanned(day);
        }
        row.setCompleted(completed);
        if (finishing && row.getSavedEnergy() > 0) {
            // reopened after it saved calories: it moves at most what it leaves now
            Double left = left(day);
            row.setSavedEnergy(left == null || left < 1 ? 0 : Math.min(row.getSavedEnergy(), left));
        }
        DiaryDay saved = save(row);
        if (finishing) {
            webhookEvents.dayFinished(day);
        }
        return saved;
    }

    @Override
    @CommonTx
    public DiaryDay setAiNote(LocalDate day, String note) throws Exception {
        DiaryDay row = dayRow(day);
        row.setAiNote(note == null || note.isBlank() ? null : note);
        row.setAiNoteAt(note == null || note.isBlank() ? null
                : java.time.LocalDateTime.now().withNano(0).toString());
        DiaryDay saved = save(row);
        webhookEvents.evaluationReady(day, note, saved.isCompleted());
        return saved;
    }

    @Override
    @CommonTx
    public DiaryDay setOpinion(LocalDate day, String opinion) throws Exception {
        if (opinion != null && opinion.strip().length() > MAX_OPINION) {
            throw new IllegalArgumentException("The opinion is longer than " + MAX_OPINION + " characters");
        }
        DiaryDay row = dayRow(day);
        row.setOpinion(opinion == null || opinion.isBlank() ? null : opinion.strip());
        return save(row);
    }

    @Override
    @CommonTx
    public DiaryDay setNote(LocalDate day, String note) throws Exception {
        DiaryDay row = dayRow(day);
        row.setNote(note == null || note.isBlank() ? null : note);
        return save(row);
    }

    @Override
    @CommonTx
    public DiaryDay setCountry(LocalDate day, String country) throws Exception {
        String code = Countries.normalize(country);
        if (code != null && code.equals(settingService.findOrBlank(UserSetting.class, currentUser).getCountry())) {
            code = null;
        }
        DiaryDay row = dayRow(day);
        if (java.util.Objects.equals(code, row.getCountry())) {
            return row;
        }
        row.setCountry(code);
        return save(row);
    }

    @Override
    @CommonTxReadOnly
    public String countryOn(LocalDate day) throws Exception {
        DiaryDay row = findDay(day);
        if (row != null && row.getCountry() != null) {
            return row.getCountry();
        }
        return settingService.findOrBlank(UserSetting.class, currentUser).getCountry();
    }

    @Override
    @CommonTx
    public DiaryDay setCheat(LocalDate day, boolean cheat) throws Exception {
        DiaryDay row = dayRow(day);
        if (row.isCheat() == cheat) {
            return row;
        }
        if (row.isCompleted()) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        if (cheat) {
            LocalDate other = cheatNear(day);
            if (other != null) {
                throw new CheatActiveException(day, other);
            }
        }
        row.setCheat(cheat);
        DiaryDay saved = save(row);
        if (!cheat) {
            // what was repaid on the days after it belongs to this cheat meal only
            for (DiaryDay after : findRows(day.plusDays(1), day.plusDays(Cheat.DAYS))) {
                if (after.getCheatRepay() > 0) {
                    after.setCheatRepay(0);
                    save(after);
                }
            }
        }
        webhookEvents.cheatChanged(day);
        return saved;
    }

    @Override
    @CommonTx
    public DiaryDay setCheatRepay(LocalDate day, double kcal) throws Exception {
        if (!(kcal >= 0)) {
            throw new IllegalArgumentException("A repayment is 0 or more kcal: " + kcal);
        }
        DiaryDay row = dayRow(day);
        if (row.getCheatRepay() == kcal) {
            return row;
        }
        if (row.isCompleted()) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        Cheat cheat = cheatFor(day);
        if (kcal > 0 && (cheat == null || cheat.day().equals(day))) {
            throw new NoCheatDebtException(day);
        }
        row.setCheatRepay(kcal);
        DiaryDay saved = save(row);
        webhookEvents.cheatChanged(day);
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public Cheat cheatFor(LocalDate day) throws Exception {
        List<LocalDate> days = cheatDays(day.minusDays(Cheat.DAYS), day);
        if (days.isEmpty()) {
            return null;
        }
        return cheat(days.getLast());
    }

    /** The cheat meal of the day, with what the user repays on the days after it. */
    private Cheat cheat(LocalDate day) throws Exception {
        java.util.Map<LocalDate, Double> repay = new java.util.HashMap<>();
        Set<LocalDate> holidays = new HashSet<>();
        for (DiaryDay after : findRows(day.plusDays(1), day.plusDays(Cheat.DAYS))) {
            if (after.getCheatRepay() > 0) {
                repay.put(after.getDay(), after.getCheatRepay());
            }
            if (after.isHoliday()) {
                holidays.add(after.getDay());
            }
        }
        return Cheat.of(day, over(day), repay, holidays);
    }

    @Override
    @CommonTxReadOnly
    public double cheatDeficit(LocalDate day) throws Exception {
        Cheat cheat = cheatFor(day);
        return cheat == null ? 0 : cheat.deficit(day);
    }

    @Override
    @CommonTxReadOnly
    public LocalDate cheatNear(LocalDate day) throws Exception {
        for (LocalDate other : cheatDays(day.minusDays(Cheat.DAYS), day.plusDays(Cheat.DAYS))) {
            // one before the day stops counting once it is paid off; one after it always counts, its debt is not known
            if (!other.equals(day) && (other.isAfter(day) || !cheat(other).paidBefore(day))) {
                return other;
            }
        }
        return null;
    }

    @Override
    @CommonTxReadOnly
    public Double budget(LocalDate day, double burned, EnergyProfileService.Profile profile) throws Exception {
        Double limit = limitOn(day, burned, profile).withExercise(burned);
        return limit == null ? null : limit - cheatDeficit(day) + received(day);
    }

    @Override
    @CommonTxReadOnly
    public Saving savingFor(LocalDate day) throws Exception {
        double received = received(day);
        DiaryDay row = findDay(day);
        if (row == null || !row.isCompleted()) {
            return new Saving(0, received, null, null);
        }
        Double available = null;
        LocalDate blockedBy = null;
        if (savingOpen(day)) {
            Double left = left(day);
            if (left != null && left >= 1) {
                blockedBy = savedNextTo(day);
                available = blockedBy == null ? left : null;
            }
        }
        return new Saving(row.getSavedEnergy(), received, available, blockedBy);
    }

    @Override
    @CommonTx
    public DiaryDay setSavedEnergy(LocalDate day, double kcal) throws Exception {
        if (!(kcal >= 0)) {
            throw new IllegalArgumentException("The calories saved are 0 or more: " + kcal);
        }
        DiaryDay row = dayRow(day);
        if (row.getSavedEnergy() == kcal) {
            return row;
        }
        if (kcal == 0) {
            if (!savingOpen(day)) {
                throw new SavingRefusedException(day, null);
            }
        } else {
            Saving saving = savingFor(day);
            if (saving.available() == null) {
                throw new SavingRefusedException(day, saving.blockedBy());
            }
            kcal = Math.min(kcal, saving.available());
        }
        row.setSavedEnergy(kcal);
        return save(row);
    }

    /** Whether what the day saves may change: it is today or yesterday, and the day after it is not finished. */
    private boolean savingOpen(LocalDate day) throws Exception {
        LocalDate today = settingService.findOrBlank(UserSetting.class, currentUser).dayOf(LocalDateTime.now());
        if (!day.equals(today) && !day.equals(today.minusDays(1))) {
            return false;
        }
        DiaryDay next = findDay(day.plusDays(1));
        return next == null || !next.isCompleted();
    }

    /** The day before or after that saved calories (reopened since or not), {@code null} when neither did. */
    private LocalDate savedNextTo(LocalDate day) throws Exception {
        for (LocalDate other : List.of(day.minusDays(1), day.plusDays(1))) {
            DiaryDay row = findDay(other);
            if (row != null && row.getSavedEnergy() > 0) {
                return other;
            }
        }
        return null;
    }

    /** What the day before moved to the day's budget, kcal: nothing while that day is open. */
    private double received(LocalDate day) throws Exception {
        DiaryDay before = findDay(day.minusDays(1));
        return before == null || !before.isCompleted() ? 0 : before.getSavedEnergy();
    }

    /** What the day left of its budget, kcal (negative: over it); {@code null} without a limit. */
    private Double left(LocalDate day) throws Exception {
        double burned = exerciseService.findDays(day, day).stream().mapToDouble(Exercise::getEnergy).sum();
        Double budget = budget(day, burned, energyProfileService.profile());
        return budget == null ? null
                : budget - diaryEntryService.totals(day, day).getOrDefault(Nutrient.ENERGY, 0.0);
    }

    /** The days with a cheat meal from and to (both included), oldest first. */
    private List<LocalDate> cheatDays(LocalDate from, LocalDate to) throws Exception {
        return findRows(from, to).stream().filter(DiaryDay::isCheat).map(DiaryDay::getDay).toList();
    }

    /**
     * What the cheat meal's day ate over its own budget, kcal (0 when not over). Its budget is not lowered by another
     * cheat meal (none is within {@link Cheat#DAYS} days of it), and counts what the day before saved for it.
     */
    private double over(LocalDate day) throws Exception {
        double eaten = diaryEntryService.totals(day, day).getOrDefault(Nutrient.ENERGY, 0.0);
        double burned = exerciseService.findDays(day, day).stream().mapToDouble(Exercise::getEnergy).sum();
        Double budget = limitOn(day, burned, energyProfileService.profile()).withExercise(burned);
        return budget == null ? 0 : Math.max(0, eaten - budget - received(day));
    }

    @Override
    @CommonTxReadOnly
    public DayLimit limitOn(LocalDate day, double burned, EnergyProfileService.Profile profile) throws Exception {
        DiaryDay row = findDay(day);
        boolean holiday = row != null && row.isHoliday();
        DayLimit usual = new DayLimit(profile.limit(), profile.exerciseAddsToBudget(), holiday, null);
        if (profile.limit() == null || profile.tdee() == null) {
            return usual;
        }
        DayLimit raised = new DayLimit(profile.tdee(), profile.exerciseAddsToTdee(), holiday, null);
        double raise = Math.max(0, raised.withExercise(burned) - usual.withExercise(burned));
        DayLimit limit = holiday && raise > 0 ? raised : usual;
        return new DayLimit(limit.limit(), limit.exerciseAdds(), holiday, raise);
    }

    @Override
    @CommonTx
    public DiaryDay setHoliday(LocalDate day, boolean holiday) throws Exception {
        DiaryDay row = dayRow(day);
        if (row.isHoliday() == holiday) {
            return row;
        }
        if (row.isCompleted()) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        row.setHoliday(holiday);
        return save(row);
    }

    @Override
    @CommonTxReadOnly
    public java.util.Set<Long> findSkippedStacks(LocalDate day) throws Exception {
        DiaryDay row = findDay(day);
        return row == null ? java.util.Set.of() : row.getSkippedStacks();
    }

    @Override
    @CommonTx
    public void setStackSkipped(LocalDate day, long stack, boolean skipped) throws Exception {
        DiaryDay row = dayRow(day);
        java.util.Set<Long> ids = row.getSkippedStacks();
        if (skipped ? ids.add(stack) : ids.remove(stack)) {
            row.setSkippedStacks(ids);
            save(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<SkippedMeal> findSkippedMeals(LocalDate day) throws Exception {
        return skippedMeals(day, day).getOrDefault(day, List.of());
    }

    @Override
    @CommonTxReadOnly
    public Map<LocalDate, List<SkippedMeal>> findSkippedMeals(LocalDate from, LocalDate to) throws Exception {
        return skippedMeals(from, to);
    }

    private Map<LocalDate, List<SkippedMeal>> skippedMeals(LocalDate from, LocalDate to) throws Exception {
        Map<LocalDate, List<SkippedMeal>> skipped = new TreeMap<>();
        List<DiaryDay> rows = getRepository().findDays(currentUser, trackingStart.clamp(from), to).stream()
                .filter(row -> !row.getSkippedMeals().isEmpty()).toList();
        if (rows.isEmpty()) {
            return skipped;
        }
        UserSetting setting = settingService.findOrBlank(UserSetting.class, currentUser);
        List<MealGroup> groups = setting.getMealGroups();
        LocalDate today = setting.dayOf(LocalDateTime.now());
        Map<LocalDate, Set<String>> eaten = new HashMap<>();
        for (DiaryEntry entry : diaryEntryService.findDays(rows.getFirst().getDay(), rows.getLast().getDay())) {
            eaten.computeIfAbsent(entry.getDay(), d -> new HashSet<>()).add(MealGroup.resolve(groups, entry.getMealGroup()));
        }
        for (DiaryDay row : rows) {
            Set<String> logged = eaten.getOrDefault(row.getDay(), Set.of());
            boolean over = row.isCompleted() || row.getDay().isBefore(today);
            List<SkippedMeal> meals = new ArrayList<>();
            for (MealGroup group : groups) {
                row.getSkippedMeals().stream().filter(meal -> group.key().equals(meal.group()) && !logged.contains(group.key()))
                        .findFirst().ifPresent(meal -> meals.add(new SkippedMeal(group.key(), meal.planned() && !over)));
            }
            if (!meals.isEmpty()) {
                skipped.put(row.getDay(), meals);
            }
        }
        return skipped;
    }

    @Override
    @CommonTx
    public void skipMeal(LocalDate day, String group, boolean planned) throws Exception {
        UserSetting setting = settingService.findOrBlank(UserSetting.class, currentUser);
        List<MealGroup> groups = setting.getMealGroups();
        String key = MealGroup.resolve(groups, group);
        if (key == null) {
            throw new IllegalArgumentException("No meal group " + group);
        }
        for (DiaryEntry entry : diaryEntryService.findDay(day)) {
            if (key.equals(MealGroup.resolve(groups, entry.getMealGroup()))) {
                throw new IllegalArgumentException("The meal has food logged: it is not skipped");
            }
        }
        LocalDate today = setting.dayOf(LocalDateTime.now());
        markSkipped(day, key, new SkippedMeal(key, day.isAfter(today) || planned && !day.isBefore(today)));
    }

    @Override
    @CommonTx
    public void unskipMeal(LocalDate day, String group) throws Exception {
        String key = MealGroup.resolve(settingService.findOrBlank(UserSetting.class, currentUser).getMealGroups(), group);
        markSkipped(day, key == null ? group : key, null);
    }

    /** Replaces the mark of the group on the day ({@code null}: takes it off). */
    private void markSkipped(LocalDate day, String key, SkippedMeal mark) throws Exception {
        DiaryDay row = dayRow(day);
        List<SkippedMeal> meals = new ArrayList<>(row.getSkippedMeals());
        meals.removeIf(meal -> meal.group().equals(key));
        if (mark != null) {
            meals.add(mark);
        }
        if (Set.copyOf(meals).equals(Set.copyOf(row.getSkippedMeals()))) {
            return;
        }
        if (row.isCompleted()) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        row.setSkippedMeals(meals);
        save(row);
    }

    @Override
    @CommonTxReadOnly
    public Water water(LocalDate day) throws Exception {
        DiaryDay row = findDay(day);
        return waterOf(row == null ? 0 : row.getWater(), day);
    }

    @Override
    @CommonTxReadOnly
    public java.util.Map<LocalDate, Double> findWater(LocalDate from, LocalDate to) throws Exception {
        java.util.Map<LocalDate, Double> water = new java.util.TreeMap<>();
        for (DiaryDay row : getRepository().findDays(currentUser, trackingStart.clamp(from), to)) {
            if (row.getWater() > 0) {
                water.put(row.getDay(), row.getWater());
            }
        }
        return water;
    }

    @Override
    @CommonTx
    public Water setWater(LocalDate day, double ml) throws Exception {
        if (Double.isNaN(ml) || ml < 0 || ml > WaterTargets.LIMIT) {
            throw new IllegalArgumentException("The water is between 0 and " + (long) WaterTargets.LIMIT + " ml");
        }
        DiaryDay row = dayRow(day);
        if (row.isCompleted()) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        row.setWater(Math.round(ml));
        save(row);
        return waterOf(row.getWater(), day);
    }

    @Override
    @CommonTx
    public Water addWater(LocalDate day, double ml) throws Exception {
        DiaryDay row = getRepository().findByDay(currentUser, day);
        double current = row == null ? 0 : row.getWater();
        return setWater(day, Math.max(0, current + ml));
    }

    private Water waterOf(double amount, LocalDate day) throws Exception {
        UserSetting setting = settingService.findOrBlank(UserSetting.class, currentUser);
        return new Water(amount, WaterTargets.of(setting, biometricService.weightOn(day)), setting.getWaterGlass());
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryDay> findRows(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findDays(currentUser, trackingStart.clamp(from), to);
    }

    @Override
    @CommonTxReadOnly
    public List<LocalDate> findCompletedDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findCompletedDays(currentUser, trackingStart.clamp(from), to);
    }

    /** The day's row to change, made when missing; a day before the start of the tracking is not changed. */
    private DiaryDay dayRow(LocalDate day) throws Exception {
        trackingStart.checkOpen(day);
        DiaryDay row = getRepository().findByDay(currentUser, day);
        if (row == null) {
            row = new DiaryDay();
            row.setDay(day);
        }
        return row;
    }
}
