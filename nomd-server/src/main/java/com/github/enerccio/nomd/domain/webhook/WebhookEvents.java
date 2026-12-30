package com.github.enerccio.nomd.domain.webhook;

import com.github.enerccio.llm.commons.domain.model.impl.Webhook;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.WebhookService;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventSource;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventType;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.WebhookEvent;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.*;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.loc.UserLanguage;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.*;

/**
 * Turns what happens in the diary into the webhooks' events (the data of each, see {@code openapi.yaml} → webhooks) and
 * makes the scheduled ones. Called by the services, for the current user, inside their transactions: an event never
 * breaks what caused it, a failure is only logged. Without a webhook that wants the event nothing is computed.
 */
public class WebhookEvents implements WebhookEventSource {

    private static final Logger log = LoggerFactory.getLogger(WebhookEvents.class);

    /** Measurements from a phone's health store that are events: what a person measures, not the stream of a watch. */
    public static final Set<String> SYNCED_METRICS = Set.of(Biometric.WEIGHT, Biometric.BODY_FAT, Biometric.WAIST,
            Biometric.MUSCLE_MASS, Biometric.MUSCLE_MASS_PERCENT, Biometric.BODY_WATER);

    private static final List<Nutrient> MACROS = List.of(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT);

    @Autowired
    @Lazy
    private WebhookService webhookService;

    @Autowired
    @Lazy
    private DiaryEntryService diaryService;

    @Autowired
    @Lazy
    private DiaryDayService dayService;

    @Autowired
    @Lazy
    private ExerciseService exerciseService;

    @Autowired
    @Lazy
    private BiometricService biometricService;

    @Autowired
    @Lazy
    private EnergyProfileService energyProfileService;

    @Autowired
    @Lazy
    private FoodService foodService;

    @Autowired
    @Lazy
    private SettingService settingService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private UserLanguage userLanguage;

    @Autowired
    private Localization loc;

    @Override
    public List<? extends WebhookEventType> eventTypes() {
        return List.of(WebhookEvent.values());
    }

    /** What the event needs: the webhooks that want it, then the data. */
    @FunctionalInterface
    private interface Data {
        JsonObject build() throws Exception;
    }

    private void fire(WebhookEvent event, LocalDate day, Data data) {
        try {
            if (webhookService.listeners(event).isEmpty()) {
                return;
            }
            webhookService.publish(event, day, data.build());
        } catch (Exception e) {
            log.warn("The webhook event {} was not queued", event.getCode(), e);
        }
    }

    // --- the diary ---

    public void entryAdded(DiaryEntry entry) {
        fire(WebhookEvent.ENTRY_ADDED, entry.getDay(), () -> entry(entry));
        checkBudget(entry.getDay());
    }

    public void entryChanged(DiaryEntry entry) {
        fire(WebhookEvent.ENTRY_CHANGED, entry.getDay(), () -> entry(entry));
        checkBudget(entry.getDay());
    }

    public void entryDeleted(DiaryEntry entry) {
        fire(WebhookEvent.ENTRY_DELETED, entry.getDay(), () -> entry(entry));
    }

    /** {@code diary.cheat.changed}: the day's cheat meal set or taken back, or what it repays of one before changed. */
    public void cheatChanged(LocalDate day) {
        fire(WebhookEvent.CHEAT_CHANGED, day, () -> {
            JsonObject data = new JsonObject();
            JsonObject cheat = cheat(day);
            data.add("cheat", cheat != null ? cheat : off());
            return data;
        });
    }

    /** {@code budget.exceeded} once a day, when today's eaten energy is over the budget (an edit of another day is not). */
    public void checkBudget(LocalDate day) {
        try {
            List<Webhook> listeners = webhookService.listeners(WebhookEvent.BUDGET_EXCEEDED);
            if (listeners.isEmpty() || !day.equals(today())) {
                return;
            }
            List<Webhook> due = listeners.stream().filter(w -> !day.toString().equals(w.getSentFor(WebhookEvent.BUDGET_EXCEEDED))).toList();
            if (due.isEmpty()) {
                return;
            }
            Budget budget = budget(day);
            if (budget.budget() == null || budget.eaten() <= budget.budget()) {
                return;
            }
            JsonObject data = new JsonObject();
            put(data, "eaten", budget.eaten());
            put(data, "budget", budget.budget());
            addCheat(data, day);
            webhookService.publish(WebhookEvent.BUDGET_EXCEEDED, day, data, due);
            for (Webhook webhook : due) {
                webhook.setSentFor(WebhookEvent.BUDGET_EXCEEDED, day.toString());
                webhookService.saveMarks(webhook);
            }
        } catch (Exception e) {
            log.warn("The budget of {} was not checked for the webhooks", day, e);
        }
    }

    public void dayFinished(LocalDate day) {
        fire(WebhookEvent.DAY_FINISHED, day, () -> {
            Budget budget = budget(day);
            JsonObject data = budget.json();
            Map<Nutrient, Double> totals = diaryService.totals(day, day);
            JsonArray macros = new JsonArray();
            for (MacroTargets.Target target : MacroTargets.of(setting(), budget.budget()).values()) {
                JsonObject macro = new JsonObject();
                macro.addProperty("nutrient", target.nutrient().getCode());
                put(macro, "amount", totals.getOrDefault(target.nutrient(), 0.0));
                put(macro, "target", target.target());
                put(macro, "below", target.below());
                put(macro, "above", target.above());
                macros.add(macro);
            }
            data.add("macros", macros);
            DiaryDayService.Water water = dayService.water(day);
            WaterEstimateService.InFood inFood = waterEstimateService.inFood(day);
            put(data, "water", water.amount());
            put(data, "waterFood", inFood.food());
            put(data, "waterEstimated", inFood.estimated());
            put(data, "waterGoal", water.goal().amount());
            addCheat(data, day);
            return data;
        });
    }

    /** The evaluation of a day: an event of its own for a finished day and for one not finished yet. */
    public void evaluationReady(LocalDate day, String text, boolean finished) {
        if (text == null || text.isBlank()) {
            return;
        }
        fire(finished ? WebhookEvent.EVALUATION_READY : WebhookEvent.EVALUATION_UNFINISHED, day, () -> {
            JsonObject data = new JsonObject();
            data.addProperty("text", text);
            return data;
        });
    }

    /** A measurement; a private body photo never, a body photo's picture never. */
    public void biometricRecorded(Biometric biometric) {
        if (biometric.isPhotoPrivate()) {
            return;
        }
        LocalDate day = LocalDate.ofInstant(biometric.getMeasuredAt().toInstant(), ZoneId.systemDefault());
        fire(WebhookEvent.BIOMETRIC_RECORDED, day, () -> {
            JsonObject data = new JsonObject();
            data.addProperty("id", biometric.getUuid());
            data.addProperty("metric", biometric.getMetric());
            if (!Biometric.BODY_PHOTO.equals(biometric.getMetric())) {
                put(data, "value", biometric.getValue());
                if (biometric.getUnit() != null) {
                    data.addProperty("unit", biometric.getUnit());
                }
            }
            data.addProperty("measuredAt", biometric.getMeasuredAt().toInstant().toString());
            if (biometric.getOrigin() != null) {
                data.addProperty("origin", biometric.getOrigin());
            }
            return data;
        });
    }

    // --- scheduled ---

    /**
     * The scheduled events of the current user's webhooks that are due at the time: {@code targets.short} (the macronutrients and the water) and
     * {@code diary.nothing_logged} at their hour of the user's day, {@code summary.weekly} once the week has started
     * (the first day of the week of the user's language). Each goes once a day (a week) to a webhook. The platform's
     * worker calls it as each user with a webhook on.
     */
    @Override
    public void runScheduled(LocalDateTime now) {
        try {
            UserSetting setting = setting();
            LocalDate today = setting.dayOf(now);
            List<Webhook> targets = due(WebhookEvent.TARGETS_SHORT, today, w -> !now.isBefore(at(setting, today, w.getHour(WebhookEvent.TARGETS_SHORT))));
            if (!targets.isEmpty()) {
                JsonArray shortOf = shortMacros(today, setting);
                DiaryDayService.Water water = dayService.water(today);
                // the water in the food counts toward the goal, as in the diary's water bar
                WaterEstimateService.InFood inFood = waterEstimateService.inFood(today);
                boolean waterShort = water.amount() + inFood.total() < water.goal().amount();
                if (!shortOf.isEmpty() || waterShort) {
                    JsonObject data = new JsonObject();
                    data.add("macros", shortOf);
                    if (waterShort) {
                        put(data, "water", water.amount());
                        put(data, "waterFood", inFood.food());
                        put(data, "waterEstimated", inFood.estimated());
                        put(data, "waterGoal", water.goal().amount());
                    }
                    webhookService.publish(WebhookEvent.TARGETS_SHORT, today, data, targets);
                }
                mark(targets, WebhookEvent.TARGETS_SHORT, today);
            }
            List<Webhook> nothing = due(WebhookEvent.NOTHING_LOGGED, today,
                    w -> !now.isBefore(at(setting, today, w.getHour(WebhookEvent.NOTHING_LOGGED))));
            if (!nothing.isEmpty()) {
                if (diaryService.findDay(today).isEmpty()) {
                    webhookService.publish(WebhookEvent.NOTHING_LOGGED, today, new JsonObject(), nothing);
                }
                mark(nothing, WebhookEvent.NOTHING_LOGGED, today);
            }
            LocalDate weekStart = weekStart(today);
            List<Webhook> weekly = due(WebhookEvent.WEEKLY_SUMMARY, weekStart, w -> true);
            if (!weekly.isEmpty()) {
                webhookService.publish(WebhookEvent.WEEKLY_SUMMARY, weekStart.minusDays(7), weekly(weekStart.minusDays(7)), weekly);
                mark(weekly, WebhookEvent.WEEKLY_SUMMARY, weekStart);
            }
        } catch (Exception e) {
            log.warn("The scheduled webhook events were not made", e);
        }
    }

    /** The first day of the week the day is in, by the user's language ({@code summary.weekly} is about the week before). */
    public LocalDate weekStart(LocalDate day) {
        DayOfWeek first = WeekFields.of(Locale.forLanguageTag(userLanguage.code())).getFirstDayOfWeek();
        return day.with(TemporalAdjusters.previousOrSame(first));
    }

    /** When the hour comes in the user's day: an hour before the day's start is the next calendar morning. */
    static LocalDateTime at(UserSetting setting, LocalDate day, int hour) {
        LocalTime time = LocalTime.of(hour, 0);
        return time.isBefore(setting.getDayStart()) ? day.plusDays(1).atTime(time) : day.atTime(time);
    }

    private List<Webhook> due(WebhookEvent event, LocalDate key, java.util.function.Predicate<Webhook> time) throws Exception {
        List<Webhook> due = new ArrayList<>();
        for (Webhook webhook : webhookService.listeners(event)) {
            if (!key.toString().equals(webhook.getSentFor(event)) && time.test(webhook)) {
                due.add(webhook);
            }
        }
        return due;
    }

    private void mark(List<Webhook> webhooks, WebhookEvent event, LocalDate key) throws Exception {
        for (Webhook webhook : webhooks) {
            webhook.setSentFor(event, key.toString());
            webhookService.saveMarks(webhook);
        }
    }

    private JsonArray shortMacros(LocalDate day, UserSetting setting) throws Exception {
        Budget budget = budget(day);
        Map<Nutrient, Double> totals = diaryService.totals(day, day);
        JsonArray list = new JsonArray();
        for (MacroTargets.Target target : MacroTargets.of(setting, budget.budget()).values()) {
            Double aim = target.target() != null ? target.target() : target.below();
            double amount = totals.getOrDefault(target.nutrient(), 0.0);
            if (aim != null && amount < aim) {
                JsonObject macro = new JsonObject();
                macro.addProperty("nutrient", target.nutrient().getCode());
                put(macro, "amount", amount);
                put(macro, "target", aim);
                list.add(macro);
            }
        }
        return list;
    }

    /** The summary of the seven days from the day. */
    JsonObject weekly(LocalDate from) throws Exception {
        LocalDate to = from.plusDays(6);
        int logged = diaryService.findLoggedDays(from, to).size();
        int finished = dayService.findCompletedDays(from, to).size();
        Map<Nutrient, Double> totals = diaryService.totals(from, to);
        JsonObject data = new JsonObject();
        data.addProperty("from", from.toString());
        data.addProperty("to", to.toString());
        data.addProperty("daysLogged", logged);
        data.addProperty("daysFinished", finished);
        JsonArray cheats = new JsonArray();
        dayService.findRows(from, to).stream().filter(com.github.enerccio.nomd.domain.model.impl.DiaryDay::isCheat)
                .forEach(row -> cheats.add(row.getDay().toString()));
        data.add("cheatMeals", cheats);
        JsonObject average = new JsonObject();
        if (logged > 0) {
            put(average, "energy", totals.getOrDefault(Nutrient.ENERGY, 0.0) / logged);
            for (Nutrient macro : MACROS) {
                put(average, macro.getCode(), totals.getOrDefault(macro, 0.0) / logged);
            }
        }
        data.add("average", average);
        ZoneId zone = ZoneId.systemDefault();
        Biometric start = biometricService.latest(Biometric.WEIGHT, Date.from(from.atStartOfDay(zone).toInstant()));
        Biometric end = biometricService.latest(Biometric.WEIGHT, Date.from(to.plusDays(1).atStartOfDay(zone).toInstant()));
        if (start != null) {
            put(data, "weightStart", start.getValue());
        }
        if (end != null) {
            put(data, "weightEnd", end.getValue());
        }
        if (start != null && end != null && end.getMeasuredAt().after(start.getMeasuredAt())) {
            put(data, "weightChange", end.getValue() - start.getValue());
        }
        return data;
    }

    // --- the data ---

    /**
     * The day's energy: eaten, burned, the limit and the budget (the limit plus exercise when it adds, less what a cheat
     * meal before takes off), what is left.
     */
    public record Budget(double eaten, double burned, Double limit, Double budget) {

        JsonObject json() {
            JsonObject json = new JsonObject();
            put(json, "eaten", eaten);
            put(json, "burned", burned);
            put(json, "limit", limit);
            put(json, "budget", budget);
            put(json, "left", budget == null ? null : budget - eaten);
            return json;
        }
    }

    Budget budget(LocalDate day) throws Exception {
        double eaten = diaryService.totals(day, day).getOrDefault(Nutrient.ENERGY, 0.0);
        double burned = exerciseService.findDays(day, day).stream().mapToDouble(Exercise::getEnergy).sum();
        EnergyProfileService.Profile profile = energyProfileService.profile();
        return new Budget(eaten, burned, dayService.limitOn(day, burned, profile).limit(), dayService.budget(day, burned, profile));
    }

    /** Adds the cheat meal that concerns the day, when there is one. */
    private void addCheat(JsonObject data, LocalDate day) throws Exception {
        JsonObject cheat = cheat(day);
        if (cheat != null) {
            data.add("cheat", cheat);
        }
    }

    /**
     * The cheat meal that concerns the day, as the API's {@code DayCheat} (without {@code blockedBy}): the day's own,
     * or the one before it that lowers its budget; {@code null} when none.
     */
    JsonObject cheat(LocalDate day) throws Exception {
        DiaryDayService.Cheat cheat = dayService.cheatFor(day);
        if (cheat == null) {
            return null;
        }
        JsonObject json = new JsonObject();
        json.addProperty("on", cheat.day().equals(day));
        json.addProperty("day", cheat.day().toString());
        put(json, "over", cheat.over());
        put(json, "perDay", cheat.perDay());
        json.addProperty("until", cheat.until().toString());
        put(json, "deficit", cheat.deficit(day));
        put(json, "repay", cheat.repaid(day));
        put(json, "remaining", cheat.remaining(day));
        return json;
    }

    private static JsonObject off() {
        JsonObject json = new JsonObject();
        json.addProperty("on", false);
        return json;
    }

    JsonObject entry(DiaryEntry entry) throws Exception {
        Food food = (Food) Hibernate.unproxy(entry.getFood());
        Map<Nutrient, Double> values = foodService.getEntryNutrients(entry);
        double factor = entry.getFactor();
        JsonObject data = new JsonObject();
        data.addProperty("entryId", entry.getUuid());
        List<MealGroup> groups = setting().getMealGroups();
        String key = MealGroup.resolve(groups, entry.getMealGroup());
        JsonObject group = new JsonObject();
        if (key == null) {
            group.add("key", com.google.gson.JsonNull.INSTANCE);
            group.addProperty("name", loc.getValue(loc.resolveLanguage(userLanguage.code()), NM_L.LABEL_OTHER));
        } else {
            group.addProperty("key", key);
            group.addProperty("name", groups.stream().filter(g -> g.key().equals(key)).map(MealGroup::name).findFirst().orElse(key));
        }
        data.add("mealGroup", group);
        JsonObject foodJson = new JsonObject();
        foodJson.addProperty("id", food.getUuid());
        foodJson.addProperty("name", food.displayName(userLanguage.code()));
        data.add("food", foodJson);
        put(data, "grams", entry.getGrams());
        if (entry.getPortion() != null) {
            JsonObject portion = new JsonObject();
            portion.addProperty("name", entry.getUnitLabel());
            put(portion, "count", entry.getAmount());
            data.add("portion", portion);
        }
        if (entry.getTime() != null) {
            data.addProperty("time", entry.getTime());
        }
        if (entry.isPlanned()) {
            data.addProperty("planned", true);
        }
        com.github.enerccio.nomd.domain.model.impl.DiaryDay day = dayService.findDay(entry.getDay());
        if (day != null && day.isCheat()) {
            data.addProperty("cheatMeal", true);
        }
        put(data, "energy", times(values.get(Nutrient.ENERGY), factor));
        put(data, "protein", times(values.get(Nutrient.PROTEIN), factor));
        put(data, "carbs", times(values.get(Nutrient.CARBS), factor));
        put(data, "fat", times(values.get(Nutrient.FAT), factor));
        return data;
    }

    private static Double times(Double value, double factor) {
        return value == null ? null : value * factor;
    }

    private UserSetting setting() throws Exception {
        return settingService.getOrCreate(UserSetting.class);
    }

    private LocalDate today() throws Exception {
        return setting().dayOf(LocalDateTime.now());
    }

    /** A number to one decimal place, nothing when there is none. */
    static void put(JsonObject json, String name, Double value) {
        if (value != null && !value.isNaN() && !value.isInfinite()) {
            json.addProperty(name, BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().doubleValue());
        }
    }
}
