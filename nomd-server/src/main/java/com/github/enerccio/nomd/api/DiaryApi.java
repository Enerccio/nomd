package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.SkippedMeal;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.ui.workspace.diary.BiometricNames;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The diary in the API: a day with its entries, exercise, measurements, supplements and energy budget; adding, changing,
 * moving, copying and removing entries; exercise; measurements; ticking a supplement stack; finishing a day.
 */
public class DiaryApi implements NomdApi.Area {

    @Autowired
    private StockService stockService;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private InventoryViews stock;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OwnNutrientService ownNutrientService;

    @Autowired
    private ApiViews views;

    @Autowired
    private SettingService settingService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.BatchService batchService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.TrackingStartService trackingStart;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Diary")
                .get("/days/{day}", "A day of the diary: entries, exercise, measurements, supplements, totals, budget",
                        call -> ApiJson.ok(day(day(call))))
                .put("/days/{day}", "Finishes or reopens a day, sets its note, its water, its cheat meal, whether it is a holiday, the calories saved for the next day and the meals skipped", this::changeDay)
                .get("/calendar", "The days logged and finished between from and to", this::calendar)
                .get("/diary/search", "Finds entries by words, days, meal and a nutrient's amount", this::search)
                .post("/days/{day}/entries", "Logs a food on the day", this::addEntry)
                .put("/entries/{entry}", "Changes an entry's amount, portion, time or group", this::changeEntry)
                .post("/entries/{entry}/eaten", "Marks a planned entry eaten, at the time now when its day is today",
                        this::eatenEntry)
                .delete("/entries/{entry}", "Removes an entry", this::removeEntry)
                .post("/entries/copy", "Copies entries to a day and group", this::copyEntries)
                .post("/entries/replace", "Replaces the food of entries, each keeping its weight", this::replaceFood)
                .post("/days/{day}/arrange", "Puts entries of the day into a group in this order", this::arrange)
                .post("/days/{day}/bundles", "Groups entries of a meal as one dish; the answer is the day", this::bundle)
                .put("/days/{day}/bundles/{bundle}", "Names a group of entries; the answer is the day", this::renameBundle)
                .delete("/days/{day}/bundles/{bundle}", "Disbands a group of entries (they stay in the meal); the answer "
                        + "is the day", this::disband)
                .post("/days/{day}/unbundle", "Takes entries out of their groups; the answer is the day", this::unbundle)
                .post("/days/{day}/exercises", "Logs exercise on the day", this::addExercise)
                .put("/exercises/{exercise}", "Changes exercise", this::changeExercise)
                .delete("/exercises/{exercise}", "Removes exercise", this::removeExercise)
                .post("/days/{day}/biometrics", "Records a measurement on the day", this::addBiometric)
                .put("/biometrics/{biometric}", "Changes a measurement", this::changeBiometric)
                .delete("/biometrics/{biometric}", "Removes a measurement", this::removeBiometric)
                .get("/biometrics/{biometric}/photo", "The photo of a body photo's measurement (the image)", this::biometricPhoto)
                .put("/days/{day}/stacks/{stack}", "Ticks (taken) or unticks a supplement stack on the day",
                        this::takeStack)
                .list();
    }

    private static LocalDate day(ApiCall call) {
        return ApiJson.day(call.parameter("day"));
    }

    private UserSetting setting() throws Exception {
        return settingService.getOrCreate(UserSetting.class);
    }

    /**
     * The day as the app shows it; stacks that log themselves are logged first, as when the web opens the day. A day
     * before the start of the tracking is shown as it was, closed.
     */
    JsonObject day(LocalDate day) throws Exception {
        if (trackingStart.isHidden(day)) {
            return trackingStart.everything(() -> dayJson(day, true));
        }
        return dayJson(day, false);
    }

    private JsonObject dayJson(LocalDate day, boolean beforeStart) throws Exception {
        UserSetting setting = setting();
        LocalDate today = setting.dayOf(LocalDateTime.now());
        if (!beforeStart) {
            stackService.logAutomatic(day, today);
        }
        DiaryDay row = dayService.findDay(day);
        // each group in the order the user gave it
        List<DiaryEntry> entries = com.github.enerccio.nomd.domain.model.DiaryOrder.sort(diaryService.findDay(day));
        List<Exercise> exercises = exerciseService.findDays(day, day);
        JsonObject json = new JsonObject();
        json.addProperty("day", day.toString());
        json.addProperty("today", today.toString());
        json.addProperty("dayStart", setting.getDayStart().toString());
        json.addProperty("completed", beforeStart || row != null && row.isCompleted());
        if (beforeStart) {
            json.addProperty("beforeStart", true);
        }
        ApiJson.put(json, "note", row == null ? null : row.getNote());
        ApiJson.put(json, "country", row == null ? null : row.getCountry());
        ApiJson.put(json, "opinion", row == null ? null : row.getOpinion());
        ApiJson.put(json, "aiNote", row == null ? null : row.getAiNote());
        json.add("entries", ApiJson.array(entries, views::entry));
        List<PlannedRecipe> toCook = planService.ofDays(day, day);
        if (!toCook.isEmpty()) {
            json.add("cooking", stock.planned(toCook));
        }
        json.add("exercises", ApiJson.array(exercises, ApiViews::exercise));
        json.add("biometrics", ApiJson.array(biometricService.findDay(day), ApiViews::biometric));
        JsonArray stacks = new JsonArray();
        Set<Long> skipped = dayService.findSkippedStacks(day);
        for (SupplementStack stack : stackService.plannedOn(day)) {
            JsonObject item = new JsonObject();
            item.addProperty("stack", stack.getUuid());
            item.addProperty("name", stack.getName());
            ApiJson.put(item, "time", stack.getTime());
            item.addProperty("autoLog", stack.isAutoLog());
            item.addProperty("taken", entries.stream().anyMatch(e -> stack.getId().equals(e.getStack())));
            item.addProperty("skipped", skipped.contains(stack.getId()));
            stacks.add(item);
        }
        json.add("stacks", stacks);
        Map<Nutrient, Double> totals = diaryService.totals(day, day);
        json.add("totals", ApiJson.withOwn(ApiJson.nutrients(totals, 1), ownNutrientService.totals(day, day), 1));
        double burned = exercises.stream().mapToDouble(Exercise::getEnergy).sum();
        EnergyProfileService.Profile profile = energyProfileService.profile();
        double eaten = totals.getOrDefault(Nutrient.ENERGY, 0.0);
        JsonObject budget = new JsonObject();
        budget.addProperty("eaten", ApiJson.round(eaten));
        budget.addProperty("burned", ApiJson.round(burned));
        DiaryDayService.DayLimit limit = dayService.limitOn(day, burned, profile);
        ApiJson.put(budget, "limit", limit.limit());
        budget.addProperty("exerciseAdds", limit.exerciseAdds());
        Double total = dayService.budget(day, burned, profile);
        ApiJson.put(budget, "budget", total);
        ApiJson.put(budget, "left", total == null ? null : total - eaten);
        boolean completed = beforeStart || row != null && row.isCompleted();
        JsonArray macros = new JsonArray();
        for (MacroTargets.Target target : MacroTargets.of(setting, total).values()) {
            JsonObject macro = new JsonObject();
            macro.addProperty("nutrient", target.nutrient().getCode());
            ApiJson.put(macro, "target", target.target() == null ? null : ApiJson.round(target.target()));
            ApiJson.put(macro, "below", target.below() == null ? null : ApiJson.round(target.below()));
            ApiJson.put(macro, "above", target.above() == null ? null : ApiJson.round(target.above()));
            // a target from the budget is not missed before the day is finished (as the web's bars)
            macro.addProperty("belowNow", target.target() == null || completed);
            macros.add(macro);
        }
        budget.add("macros", macros);
        json.add("budget", budget);
        json.add("water", water(dayService.water(day), waterEstimateService.inFood(day)));
        json.add("cheat", cheat(day, row != null && row.isCheat()));
        json.add("saving", saving(dayService.savingFor(day)));
        JsonObject holiday = new JsonObject();
        holiday.addProperty("on", limit.holiday());
        ApiJson.put(holiday, "raise", limit.raise() == null ? null : ApiJson.round(limit.raise()));
        json.add("holiday", holiday);
        json.add("mealGroups", mealGroups(setting));
        json.add("skippedMeals", ApiJson.array(dayService.findSkippedMeals(day), DiaryApi::skippedMeal));
        return json;
    }

    /** The day's cheat meal: whether it has one or may, and the one that concerns it with what it takes off. */
    private JsonObject cheat(LocalDate day, boolean on) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("on", on);
        LocalDate near = dayService.cheatNear(day);
        ApiJson.put(json, "blockedBy", near == null ? null : near.toString());
        DiaryDayService.Cheat cheat = dayService.cheatFor(day);
        if (cheat != null) {
            json.addProperty("day", cheat.day().toString());
            json.addProperty("over", ApiJson.round(cheat.over()));
            json.addProperty("perDay", ApiJson.round(cheat.perDay()));
            json.addProperty("until", cheat.until().toString());
            json.addProperty("deficit", ApiJson.round(cheat.deficit(day)));
            json.addProperty("repay", ApiJson.round(cheat.repaid(day)));
            json.addProperty("remaining", ApiJson.round(cheat.remaining(day)));
        }
        return json;
    }

    /** The calories saved around the day (a {@code DaySaving}). */
    private static JsonObject saving(DiaryDayService.Saving saving) {
        JsonObject json = new JsonObject();
        json.addProperty("moved", ApiJson.round(saving.moved()));
        json.addProperty("received", ApiJson.round(saving.received()));
        ApiJson.put(json, "available", saving.available());
        ApiJson.put(json, "blockedBy", saving.blockedBy() == null ? null : saving.blockedBy().toString());
        return json;
    }

    /** The day's water against its goal, ml: drunk, and in the food (known and estimated) when given. */
    static JsonObject water(DiaryDayService.Water water, WaterEstimateService.InFood inFood) {
        JsonObject json = new JsonObject();
        json.addProperty("amount", ApiJson.round(water.amount()));
        if (inFood != null) {
            json.addProperty("food", ApiJson.round(inFood.food()));
            json.addProperty("estimated", ApiJson.round(inFood.estimated()));
        }
        json.addProperty("goal", ApiJson.round(water.goal().amount()));
        json.addProperty("goalAutomatic", water.goal().automatic());
        json.addProperty("goalSource", water.goal().source().name().toLowerCase(java.util.Locale.ROOT));
        json.addProperty("glass", ApiJson.round(water.glass()));
        return json;
    }

    private static JsonObject skippedMeal(SkippedMeal meal) {
        JsonObject json = new JsonObject();
        json.addProperty("mealGroup", meal.group());
        json.addProperty("state", meal.planned() ? "planned" : "skipped");
        return json;
    }

    /** Marks a meal skipped or planned to be, or takes that back (a {@code MealSkip}). */
    private void skipMeal(LocalDate day, JsonObject skip) throws Exception {
        String group = ApiJson.string(skip, "mealGroup");
        String state = ApiJson.string(skip, "state");
        switch (state == null ? "" : state) {
            case "skipped" -> dayService.skipMeal(day, group, false);
            case "planned" -> dayService.skipMeal(day, group, true);
            case "none" -> dayService.unskipMeal(day, group);
            default -> throw new IllegalArgumentException("The state is skipped, planned or none");
        }
    }

    static JsonArray mealGroups(UserSetting setting) {
        JsonArray groups = new JsonArray();
        for (MealGroup group : setting.getMealGroups()) {
            JsonObject item = new JsonObject();
            item.addProperty("key", group.key());
            item.addProperty("name", group.name());
            groups.add(item);
        }
        return groups;
    }

    private ApiResponse changeDay(ApiCall call) throws Exception {
        LocalDate day = day(call);
        JsonObject body = ApiJson.body(call);
        Boolean completed = ApiJson.bool(body, "completed");
        if (Boolean.FALSE.equals(completed)) {
            // reopened first, so the water of the same call may change the day
            dayService.setCompleted(day, false);
        }
        if (ApiJson.has(body, "note")) {
            dayService.setNote(day, ApiJson.string(body, "note"));
        }
        if (ApiJson.has(body, "opinion")) {
            dayService.setOpinion(day, ApiJson.string(body, "opinion"));
        }
        if (body.has("country")) {
            dayService.setCountry(day, ApiJson.string(body, "country"));
        }
        if (ApiJson.has(body, "water") && ApiJson.number(body, "water") != null) {
            dayService.setWater(day, ApiJson.number(body, "water"));
        }
        if (ApiJson.has(body, "waterAdd") && ApiJson.number(body, "waterAdd") != null) {
            dayService.addWater(day, ApiJson.number(body, "waterAdd"));
        }
        if (ApiJson.bool(body, "cheat") != null) {
            dayService.setCheat(day, ApiJson.bool(body, "cheat"));
        }
        if (ApiJson.bool(body, "holiday") != null) {
            dayService.setHoliday(day, ApiJson.bool(body, "holiday"));
        }
        if (body.has("cheatRepay")) {
            Double repay = ApiJson.number(body, "cheatRepay");
            dayService.setCheatRepay(day, repay == null ? 0 : repay);
        }
        if (ApiJson.has(body, "skipMeal")) {
            skipMeal(day, body.getAsJsonObject("skipMeal"));
        }
        if (Boolean.TRUE.equals(completed)) {
            // finished last, after the water of the same call
            dayService.setCompleted(day, true);
        }
        if (body.has("saveEnergy")) {
            // only a finished day saves calories: after finishing it in the same call
            Double kcal = ApiJson.number(body, "saveEnergy");
            dayService.setSavedEnergy(day, kcal == null ? 0 : kcal);
        }
        return ApiJson.ok(day(day));
    }

    private ApiResponse calendar(ApiCall call) throws Exception {
        LocalDate from = ApiJson.day(call.request().query("from"));
        LocalDate to = ApiJson.day(call.request().query("to"));
        if (to.isBefore(from) || from.plusDays(400).isBefore(to)) {
            throw new IllegalArgumentException("from is before to, at most 400 days apart");
        }
        // the days before the start of the tracking too: the diary shows them
        return trackingStart.everything(() -> {
            JsonObject json = new JsonObject();
            json.add("logged", ApiJson.strings(diaryService.findLoggedDays(from, to), LocalDate::toString));
            json.add("completed", ApiJson.strings(dayService.findCompletedDays(from, to), LocalDate::toString));
            json.add("cooking", ApiJson.strings(planService.ofDays(from, to).stream().map(PlannedRecipe::getDay)
                    .distinct().sorted().toList(), LocalDate::toString));
            return ApiJson.ok(json);
        });
    }

    /** The entries of a search of the diary (see {@link DiaryEntryService.Search}). */
    private ApiResponse search(ApiCall call) throws Exception {
        var request = call.request();
        String nutrientCode = blank(request.query("nutrient"));
        Nutrient nutrient = nutrientCode == null ? null : Nutrient.ofCode(nutrientCode);
        if (nutrientCode != null && nutrient == null) {
            throw new IllegalArgumentException("No nutrient " + nutrientCode);
        }
        String limit = blank(request.query("limit"));
        DiaryEntryService.Search search = new DiaryEntryService.Search(blank(request.query("q")),
                dayOrNull(request.query("from")), dayOrNull(request.query("to")), request.query("mealGroup"), nutrient,
                number(request.query("min")), number(request.query("max")), "true".equals(request.query("forward")),
                "name".equals(request.query("sort")), limit == null ? 100 : Math.max(1, Math.min(500, Integer.parseInt(limit))),
                setting().dayOf(LocalDateTime.now()));
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        // the search reaches before the start of the tracking, as the diary does
        for (DiaryEntryService.Found found : trackingStart.everything(() -> diaryService.search(search))) {
            array.add(views.entry(found.entry()));
        }
        return ApiJson.ok(array);
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static LocalDate dayOrNull(String text) {
        return blank(text) == null ? null : ApiJson.day(text.strip());
    }

    private static Double number(String text) {
        try {
            return blank(text) == null ? null : Double.valueOf(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + text);
        }
    }

    // --- entries ---

    private String group(JsonObject body) throws Exception {
        String group = ApiJson.string(body, "mealGroup");
        return group == null ? null : MealGroup.resolve(setting().getMealGroups(), group);
    }

    /**
     * The key of the food's portion a call names: its key, or its name in any case (what an agent reads in the food's
     * description); anything else as it is, which the diary refuses.
     */
    static String portionKey(Food food, String portion) {
        if (portion == null || food == null || food.getPortion(portion) != null) {
            return portion;
        }
        return food.getPortions().stream().filter(p -> p.name() != null && p.name().strip().equalsIgnoreCase(portion.strip()))
                .map(Portion::key).findFirst().orElse(portion);
    }

    private ApiResponse addEntry(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Food food = views.food(ApiJson.requiredString(body, "food"));
        if (Boolean.TRUE.equals(ApiJson.bool(body, "remaining"))) {
            // what is left of a stored recipe, weighed in its container: the difference is logged
            Batch storage = batchService.storage(food);
            if (storage == null) {
                throw new IllegalArgumentException("The food is not stored: log the amount eaten");
            }
            DiaryEntry entry = batchService.logRemaining(day(call), storage, ApiJson.requiredNumber(body, "amount"),
                    Boolean.TRUE.equals(ApiJson.bool(body, "withLid")), group(body), time(ApiJson.string(body, "time")));
            return ApiJson.ok(views.entry(reload(List.of(entry)).getFirst()));
        }
        DiaryEntry entry = diaryService.add(day(call), food, ApiJson.requiredNumber(body, "amount"),
                portionKey(food, ApiJson.string(body, "portion")), group(body), time(ApiJson.string(body, "time")),
                MatchMethod.MANUAL, Boolean.TRUE.equals(ApiJson.bool(body, "planned")),
                !Boolean.FALSE.equals(ApiJson.bool(body, "fromStock")));
        return ApiJson.ok(logged(List.of(entry)).get(0));
    }

    private DiaryEntry entry(ApiCall call) throws Exception {
        return entry(call.parameter("entry"));
    }

    /** Entries the services saved, loaded again as their days load them (with their foods). */
    List<DiaryEntry> reload(List<DiaryEntry> saved) throws Exception {
        List<DiaryEntry> list = new ArrayList<>();
        java.util.Map<LocalDate, List<DiaryEntry>> days = new java.util.HashMap<>();
        for (DiaryEntry entry : saved) {
            List<DiaryEntry> day = days.get(entry.getDay());
            if (day == null) {
                day = diaryService.findDay(entry.getDay());
                days.put(entry.getDay(), day);
            }
            day.stream().filter(e -> e.getId().equals(entry.getId())).findFirst().ifPresent(list::add);
        }
        return list;
    }

    /** The user's entry, loaded as the day loads it (with its food), as the diary's services take it. */
    DiaryEntry entry(String id) throws Exception {
        DiaryEntry found = diaryService.findForUser(id);
        if (found != null && !found.isDeleted()) {
            for (DiaryEntry entry : diaryService.findDay(found.getDay())) {
                if (entry.getId().equals(found.getId())) {
                    return entry;
                }
            }
        }
        throw new ApiException(404, "No entry " + id);
    }

    private ApiResponse changeEntry(ApiCall call) throws Exception {
        DiaryEntry entry = entry(call);
        boolean planned = entry.isPlanned();
        JsonObject body = ApiJson.body(call);
        Double amount = ApiJson.number(body, "amount");
        String portion = ApiJson.has(body, "amount") ? portionKey(entry.getFood(), ApiJson.string(body, "portion")) : entry.getPortion();
        String time = ApiJson.has(body, "time") ? time(ApiJson.string(body, "time")) : entry.getTime();
        entry = diaryService.change(entry, amount == null ? entry.getAmount() == null ? 0 : entry.getAmount() : amount,
                portion, time, ApiJson.bool(body, "planned"));
        if (body.has("mealGroup")) {
            String group = group(body);
            if (!java.util.Objects.equals(group, MealGroup.resolve(setting().getMealGroups(), entry.getMealGroup()))) {
                // to the end of the other meal
                List<DiaryEntry> ordered = new ArrayList<>();
                for (DiaryEntry other : diaryService.findDay(entry.getDay())) {
                    if (java.util.Objects.equals(group, MealGroup.resolve(setting().getMealGroups(), other.getMealGroup()))) {
                        ordered.add(other);
                    }
                }
                ordered.add(entry);
                diaryService.arrange(entry.getDay(), group, ordered);
                entry = reload(List.of(entry)).getFirst();
            }
        }
        return ApiJson.ok(planned && !entry.isPlanned() ? logged(List.of(entry)).get(0) : views.entry(entry));
    }

    /** Entries just logged; one that took the last there was of its food says so. */
    JsonArray logged(List<DiaryEntry> entries) throws Exception {
        List<Long> last = stockService.tookLast(entries).stream().map(DiaryEntry::getId).toList();
        return ApiJson.array(entries, entry -> {
            JsonObject json = views.entry(entry);
            if (last.contains(entry.getId())) {
                json.addProperty("lastOne", true);
            }
            return json;
        });
    }

    private ApiResponse eatenEntry(ApiCall call) throws Exception {
        return ApiJson.ok(logged(List.of(diaryService.eaten(entry(call)))).get(0));
    }

    private ApiResponse removeEntry(ApiCall call) throws Exception {
        diaryService.remove(List.of(entry(call)));
        return ApiJson.done();
    }

    private ApiResponse copyEntries(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        List<DiaryEntry> entries = new ArrayList<>();
        for (String id : ApiJson.strings(body, "entries")) {
            entries.add(entry(id));
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("entries is empty");
        }
        List<DiaryEntry> copies = diaryService.copy(entries, ApiJson.day(ApiJson.requiredString(body, "day")), group(body),
                Boolean.TRUE.equals(ApiJson.bool(body, "planned")));
        return ApiJson.ok(logged(reload(copies)));
    }

    private ApiResponse replaceFood(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        List<DiaryEntry> entries = new ArrayList<>();
        for (String id : ApiJson.strings(body, "entries")) {
            entries.add(entry(id));
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("entries is empty");
        }
        Food food = views.food(ApiJson.requiredString(body, "food"));
        return ApiJson.ok(ApiJson.array(reload(diaryService.replaceFood(entries, food)), views::entry));
    }

    /** Entries of the day into a group (none is Other) in the order of the list; the answer is the day. */
    private ApiResponse arrange(ApiCall call) throws Exception {
        LocalDate day = day(call);
        JsonObject body = ApiJson.body(call);
        List<DiaryEntry> entries = new ArrayList<>();
        for (String id : ApiJson.strings(body, "entries")) {
            DiaryEntry entry = entry(id);
            if (!entry.getDay().equals(day)) {
                throw new IllegalArgumentException("Not an entry of " + day + ": " + id);
            }
            entries.add(entry);
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("entries is empty");
        }
        List<DiaryEntry> joining = new ArrayList<>();
        if (ApiJson.has(body, "join")) {
            for (String id : ApiJson.strings(body, "join")) {
                joining.add(entry(id));
            }
        }
        String bundle = ApiJson.string(body, "bundle");
        if (!joining.isEmpty() && bundle == null) {
            throw new IllegalArgumentException("join needs the bundle the entries join");
        }
        diaryService.arrange(day, group(body), entries, bundle, joining);
        return ApiJson.ok(day(day));
    }

    /** The entries of the body's list, of the day. */
    private List<DiaryEntry> dayEntries(LocalDate day, JsonObject body) throws Exception {
        List<DiaryEntry> entries = new ArrayList<>();
        for (String id : ApiJson.strings(body, "entries")) {
            DiaryEntry entry = entry(id);
            if (!entry.getDay().equals(day)) {
                throw new IllegalArgumentException("Not an entry of " + day + ": " + id);
            }
            entries.add(entry);
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("entries is empty");
        }
        return entries;
    }

    private ApiResponse bundle(ApiCall call) throws Exception {
        LocalDate day = day(call);
        JsonObject body = ApiJson.body(call);
        diaryService.bundle(dayEntries(day, body), ApiJson.string(body, "name"));
        return ApiJson.ok(day(day));
    }

    private ApiResponse renameBundle(ApiCall call) throws Exception {
        LocalDate day = day(call);
        diaryService.renameBundle(day, call.parameter("bundle"), ApiJson.string(ApiJson.body(call), "name"));
        return ApiJson.ok(day(day));
    }

    private ApiResponse disband(ApiCall call) throws Exception {
        LocalDate day = day(call);
        diaryService.disband(day, call.parameter("bundle"));
        return ApiJson.ok(day(day));
    }

    private ApiResponse unbundle(ApiCall call) throws Exception {
        LocalDate day = day(call);
        diaryService.unbundle(dayEntries(day, ApiJson.body(call)));
        return ApiJson.ok(day(day));
    }

    /** "HH:mm", or null. */
    static String time(String text) {
        if (text == null) {
            return null;
        }
        try {
            LocalTime time = LocalTime.parse(text.length() == 4 ? "0" + text : text);
            return String.format("%02d:%02d", time.getHour(), time.getMinute());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a time (08:30): " + text);
        }
    }

    // --- exercise ---

    private ApiResponse addExercise(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        Exercise exercise = exerciseService.log(day(call), ApiJson.requiredString(body, "activity"),
                ApiJson.requiredNumber(body, "minutes"), time(ApiJson.string(body, "time")), ApiJson.number(body, "energy"));
        return ApiJson.ok(ApiViews.exercise(exercise));
    }

    private Exercise exercise(ApiCall call) throws Exception {
        Exercise exercise = exerciseService.findForUser(call.parameter("exercise"));
        if (exercise == null || exercise.isDeleted()) {
            throw new ApiException(404, "No exercise " + call.parameter("exercise"));
        }
        return exercise;
    }

    private ApiResponse changeExercise(ApiCall call) throws Exception {
        Exercise exercise = exercise(call);
        JsonObject body = ApiJson.body(call);
        Double minutes = ApiJson.number(body, "minutes");
        exercise = exerciseService.change(exercise, ApiJson.string(body, "activity"),
                minutes != null ? minutes : exercise.getMinutes() == null ? 0 : exercise.getMinutes(),
                ApiJson.has(body, "time") ? time(ApiJson.string(body, "time")) : exercise.getTime(),
                ApiJson.number(body, "energy"));
        return ApiJson.ok(ApiViews.exercise(exercise));
    }

    private ApiResponse removeExercise(ApiCall call) throws Exception {
        exerciseService.remove(List.of(exercise(call)));
        return ApiJson.done();
    }

    // --- measurements ---

    /** The moment of a measurement: the day at the time ("HH:mm"), now on today without a time, noon on another day. */
    private Date at(LocalDate day, String time) throws Exception {
        LocalDateTime when;
        if (time != null) {
            when = day.atTime(LocalTime.parse(time(time)));
        } else if (day.equals(setting().dayOf(LocalDateTime.now()))) {
            when = LocalDateTime.now();
        } else {
            when = day.atTime(12, 0);
        }
        return Date.from(when.atZone(ZoneId.systemDefault()).toInstant());
    }

    private ApiResponse addBiometric(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String metric = ApiJson.requiredString(body, "metric");
        Date at = at(day(call), ApiJson.string(body, "time"));
        Biometric biometric;
        if (Biometric.BODY_PHOTO.equals(metric)) {
            byte[] photo = ApiJson.bytes(body, "photo");
            if (photo == null) {
                throw new IllegalArgumentException("photo is missing");
            }
            biometric = biometricService.recordPhoto("body.jpg", photo, at, Boolean.TRUE.equals(ApiJson.bool(body, "private")));
        } else {
            if (!BiometricNames.METRICS.containsKey(metric)) {
                throw new IllegalArgumentException("No metric " + metric);
            }
            biometric = biometricService.record(metric, ApiJson.requiredNumber(body, "value"), BiometricNames.unit(metric), at);
        }
        return ApiJson.ok(ApiViews.biometric(biometric));
    }

    private Biometric biometric(ApiCall call) throws Exception {
        Biometric biometric = biometricService.findForUser(call.parameter("biometric"));
        if (biometric == null || biometric.isDeleted()) {
            throw new ApiException(404, "No measurement " + call.parameter("biometric"));
        }
        return biometric;
    }

    private ApiResponse changeBiometric(ApiCall call) throws Exception {
        Biometric biometric = biometric(call);
        JsonObject body = ApiJson.body(call);
        Double value = ApiJson.number(body, "value");
        Date at = biometric.getMeasuredAt();
        String time = ApiJson.string(body, "time");
        if (time != null) {
            LocalDate day = at.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            at = at(day, time);
        }
        biometric = biometricService.change(biometric, value == null ? biometric.getValue() : value, at);
        Boolean photoPrivate = ApiJson.bool(body, "private");
        if (photoPrivate != null && biometric.getPhoto() != null) {
            biometric = biometricService.setPhotoPrivate(biometric, photoPrivate);
        }
        return ApiJson.ok(ApiViews.biometric(biometric));
    }

    private ApiResponse biometricPhoto(ApiCall call) throws Exception {
        Biometric biometric = biometric(call);
        Resource resource = biometric.getPhoto() == null ? null : resourceService.findImage(biometric.getPhoto());
        if (resource == null) {
            throw new ApiException(404, "The measurement has no photo");
        }
        return FoodsApi.image(resource, resourceService.getResourceData(resource));
    }

    private ApiResponse removeBiometric(ApiCall call) throws Exception {
        biometricService.delete(biometric(call), false);
        return ApiJson.done();
    }

    // --- supplements ---

    private ApiResponse takeStack(ApiCall call) throws Exception {
        LocalDate day = day(call);
        SupplementStack stack = stackService.findForUser(call.parameter("stack"));
        if (stack == null || stack.isDeleted()) {
            throw new ApiException(404, "No stack " + call.parameter("stack"));
        }
        Boolean taken = ApiJson.bool(ApiJson.body(call), "taken");
        if (taken == null) {
            throw new IllegalArgumentException("taken is missing");
        }
        if (taken) {
            stackService.take(stack, day);
        } else {
            stackService.untake(stack, day);
        }
        return ApiJson.ok(day(day));
    }
}
