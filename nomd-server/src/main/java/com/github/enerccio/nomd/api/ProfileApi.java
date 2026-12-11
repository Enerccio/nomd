package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.HeightUnit;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.collections.WeightUnit;
import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.energy.WeightTrend;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.ui.workspace.diary.BiometricNames;
import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The user's body and daily energy (the basic settings: sex, age, height, weight, the formula, the activity, the limit),
 * the nutrient targets (read), the statistics, and the catalog the app shows names from: nutrients, measurements,
 * activities of exercise, the choices of the profile.
 */
public class ProfileApi implements NomdApi.Area {

    private static final int MAX_DAYS = 3660;

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private com.github.enerccio.nomd.loc.UserLanguage userLanguage;

    @Autowired
    private SettingService settingService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private NutrientTargetService targetService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ApiViews views;

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private Localization loc;

    @Override
    public List<ApiRoute> routes() {
        List<ApiRoute> routes = new ArrayList<>(new Routes("Profile")
                .get("/profile", "The body and daily energy: the settings and what they compute", call ->
                        ApiJson.ok(profile(energyProfileService.profile())))
                .put("/profile", "Changes the body and daily energy settings", this::saveProfile)
                .post("/profile/preview", "What changed settings would compute, not saved", this::previewProfile)
                .post("/profile/weight", "Records the weight (kg) and the body fat (%) measured now", this::weight)
                .getList("/targets", "The nutrient targets: minimum, maximum, upper limit", this::targets)
                .list());
        routes.addAll(new Routes("Statistics")
                .get("/statistics/nutrients", "Nutrients by day from from to to (nutrients: codes, comma separated)",
                        this::nutrients)
                .get("/statistics/metric", "A measurement by day (metric: weight...)", this::metric)
                .get("/statistics/burned", "The exercise's energy by day", this::burned)
                .get("/statistics/streaks", "Days logged and finished in a row", this::streaks)
                .get("/statistics/trend", "The weight trend and the energy spent (from, to: the days of the points and "
                        + "weeks, default the last 90)", this::trend)
                .get("/statistics/gaps", "Nutrients below their target minimum on the finished days of the last days "
                        + "(days: 7 by default, at most 90), with the foods the user eats that would close them",
                        this::gaps)
                .getList("/statistics/sources", "The foods that gave a nutrient from from to to (default the last 7 days), "
                        + "the most first", this::sources)
                .list());
        routes.addAll(new Routes("Catalog")
                .get("/catalog", "Names and units: nutrients, measurements, meal groups and the choices of the profile",
                        this::catalog)
                .getList("/activities", "Activities of exercise whose name has the words of q", this::activities)
                .list());
        return routes;
    }

    // --- the profile ---

    private JsonObject profile(EnergyProfileService.Profile profile) throws Exception {
        UserSetting setting = profile.setting();
        LocalDate today = setting.dayOf(LocalDateTime.now());
        JsonObject json = new JsonObject();
        json.addProperty("sex", ApiJson.enumName(setting.getSex()));
        ApiJson.put(json, "country", setting.getCountry());
        if (setting.getAge(today) != null) {
            json.addProperty("age", setting.getAge(today));
        }
        ApiJson.put(json, "height", setting.getHeight());
        json.addProperty("heightUnit", ApiJson.enumName(setting.getHeightUnit()));
        json.addProperty("weightUnit", ApiJson.enumName(setting.getWeightUnit()));
        ApiJson.put(json, "weight", profile.weight() == null ? null : profile.weight().getValue());
        ApiJson.put(json, "bodyFat", profile.bodyFat() == null ? null : profile.bodyFat().getValue());
        ApiJson.put(json, "targetWeight", setting.getTargetWeight());
        ApiJson.put(json, "leanMass", setting.getLeanMass());
        json.addProperty("bmrFormula", ApiJson.enumName(setting.getBmrFormula()));
        ApiJson.put(json, "customBmr", setting.getCustomBmr());
        json.addProperty("computeTdee", setting.isComputeTdee());
        json.addProperty("activityLevel", ApiJson.enumName(setting.getActivityLevel()));
        json.addProperty("exerciseNotBudgeted", setting.isExerciseNotBudgeted());
        json.addProperty("automaticCalories", setting.isAutomaticCalories());
        ApiJson.put(json, "calorieChange", setting.getCalorieChange());
        ApiJson.put(json, "waterGoal", setting.getWaterGoal());
        ApiJson.put(json, "waterRecommended", WaterTargets.recommended(
                profile.weight() == null ? null : profile.weight().getValue(), setting.getHeight(), setting.getSex()).amount());
        json.addProperty("waterGlass", ApiJson.round(setting.getWaterGlass()));
        ApiJson.put(json, "bmr", profile.bmr());
        ApiJson.put(json, "tdee", profile.tdee());
        ApiJson.put(json, "dailyEnergy", profile.dailyEnergy());
        ApiJson.put(json, "limit", profile.limit());
        ApiJson.put(json, "balance", profile.balance());
        if (profile.daysToTarget() != null) {
            json.addProperty("daysToTarget", profile.daysToTarget());
        }
        ApiJson.put(json, "targetDay", profile.targetDay() == null ? null : profile.targetDay().toString());
        json.addProperty("targetUnreachable", profile.targetUnreachable());
        json.addProperty("automaticPossible", profile.automaticPossible());
        json.addProperty("exerciseAdds", profile.exerciseAddsToBudget());
        JsonArray equations = new JsonArray();
        profile.equations().forEach((formula, kcal) -> {
            JsonObject item = new JsonObject();
            item.addProperty("formula", ApiJson.enumName(formula));
            ApiJson.put(item, "kcal", kcal);
            equations.add(item);
        });
        json.add("equations", equations);
        return json;
    }

    /** The settings of a body applied onto the user's (a field left out keeps its value); the manual limit. */
    private record Applied(UserSetting setting, Double manualLimit) {
    }

    private Applied apply(JsonObject body) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalDate today = setting.dayOf(LocalDateTime.now());
        if (body.has("age")) {
            setting.setAge(ApiJson.integer(body, "age"), today);
        }
        if (body.has("sex")) {
            setting.setSex(ApiJson.enumOf(Sex.class, ApiJson.string(body, "sex")));
        }
        if (body.has("country")) {
            setting.setCountry(Countries.normalize(ApiJson.string(body, "country")));
        }
        if (body.has("height")) {
            setting.setHeight(ApiJson.number(body, "height"));
        }
        if (body.has("heightUnit")) {
            setting.setHeightUnit(ApiJson.enumOf(HeightUnit.class, ApiJson.string(body, "heightUnit")));
        }
        if (body.has("weightUnit")) {
            setting.setWeightUnit(ApiJson.enumOf(WeightUnit.class, ApiJson.string(body, "weightUnit")));
        }
        if (body.has("leanMass")) {
            setting.setLeanMass(ApiJson.number(body, "leanMass"));
        }
        if (body.has("targetWeight")) {
            setting.setTargetWeight(ApiJson.number(body, "targetWeight"));
        }
        if (body.has("bmrFormula")) {
            setting.setBmrFormula(ApiJson.enumOf(BmrFormula.class, ApiJson.string(body, "bmrFormula")));
        }
        if (body.has("customBmr")) {
            setting.setCustomBmr(ApiJson.number(body, "customBmr"));
        }
        if (body.has("computeTdee")) {
            setting.setComputeTdee(Boolean.TRUE.equals(ApiJson.bool(body, "computeTdee")));
        }
        if (body.has("activityLevel")) {
            setting.setActivityLevel(ApiJson.enumOf(ActivityLevel.class, ApiJson.string(body, "activityLevel")));
        }
        if (body.has("exerciseNotBudgeted")) {
            setting.setExerciseNotBudgeted(Boolean.TRUE.equals(ApiJson.bool(body, "exerciseNotBudgeted")));
        }
        if (body.has("automaticCalories")) {
            setting.setAutomaticCalories(Boolean.TRUE.equals(ApiJson.bool(body, "automaticCalories")));
        }
        if (body.has("calorieChange")) {
            setting.setCalorieChange(ApiJson.number(body, "calorieChange"));
        }
        if (body.has("waterGoal")) {
            Double goal = ApiJson.number(body, "waterGoal");
            checkWater(goal);
            setting.setWaterGoal(goal);
        }
        if (body.has("waterGlass")) {
            Double glass = ApiJson.number(body, "waterGlass");
            checkWater(glass);
            setting.setWaterGlass(glass);
        }
        Double manual = ApiJson.number(body, "manualLimit");
        if (manual == null && !setting.isAutomaticCalories()) {
            // a manual limit not sent stays what it is
            manual = energyProfileService.profile().limit();
        }
        return new Applied(setting, manual);
    }

    private static void checkWater(Double ml) {
        if (ml != null && (ml < 0 || ml > WaterTargets.LIMIT)) {
            throw new IllegalArgumentException("water is in ml, 0 to " + (long) WaterTargets.LIMIT);
        }
    }

    private ApiResponse saveProfile(ApiCall call) throws Exception {
        Applied applied = apply(ApiJson.body(call));
        return ApiJson.ok(profile(energyProfileService.save(applied.setting(), applied.manualLimit())));
    }

    private ApiResponse previewProfile(ApiCall call) throws Exception {
        Applied applied = apply(ApiJson.body(call));
        return ApiJson.ok(profile(energyProfileService.preview(applied.setting(), applied.manualLimit())));
    }

    private ApiResponse weight(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        double weight = ApiJson.requiredNumber(body, "weight");
        if (weight <= 0 || weight > 700) {
            throw new IllegalArgumentException("weight is in kg");
        }
        energyProfileService.enterWeight(weight, ApiJson.number(body, "bodyFat"));
        return ApiJson.ok(profile(energyProfileService.profile()));
    }

    /** The targets; energy's maximum is the daily calorie limit in force (computed when automatic), not the stored one. */
    private ApiResponse targets(ApiCall call) throws Exception {
        JsonArray array = new JsonArray();
        Map<Nutrient, NutrientTarget> targets = targetService.findTargets();
        Double limit = energyProfileService.profile().limit();
        if (limit != null && !targets.containsKey(Nutrient.ENERGY)) {
            JsonObject json = new JsonObject();
            json.addProperty("nutrient", Nutrient.ENERGY.getCode());
            ApiJson.put(json, "maximum", limit);
            array.add(json);
        }
        for (Map.Entry<Nutrient, NutrientTarget> entry : targets.entrySet()) {
            NutrientTarget target = entry.getValue();
            JsonObject json = new JsonObject();
            json.addProperty("nutrient", entry.getKey().getCode());
            ApiJson.put(json, "minimum", target.getMinimum());
            ApiJson.put(json, "maximum", entry.getKey() == Nutrient.ENERGY ? limit : target.getMaximum());
            ApiJson.put(json, "upperLimit", target.getUpperLimit());
            array.add(json);
        }
        return ApiJson.ok(array);
    }

    // --- statistics ---

    private record Range(LocalDate from, LocalDate to) {
    }

    private static Range range(ApiCall call) {
        LocalDate from = ApiJson.day(call.request().query("from"));
        LocalDate to = ApiJson.day(call.request().query("to"));
        if (to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new IllegalArgumentException("from is before to, at most " + MAX_DAYS + " days apart");
        }
        return new Range(from, to);
    }

    private static JsonArray points(Map<LocalDate, Double> byDay) {
        JsonArray points = new JsonArray();
        byDay.forEach((day, value) -> {
            if (value != null) {
                JsonObject point = new JsonObject();
                point.addProperty("day", day.toString());
                point.addProperty("value", ApiJson.round(value));
                points.add(point);
            }
        });
        return points;
    }

    private ApiResponse nutrients(ApiCall call) throws Exception {
        Range range = range(call);
        List<Nutrient> nutrients = new ArrayList<>();
        String codes = call.request().query("nutrients");
        for (String code : (codes == null || codes.isBlank() ? "energy" : codes).split(",")) {
            Nutrient nutrient = Nutrient.ofCode(code.strip());
            if (nutrient == null) {
                throw new IllegalArgumentException("No nutrient " + code);
            }
            nutrients.add(nutrient);
        }
        Map<LocalDate, Map<Nutrient, Double>> byDay = statisticsService.nutrientsByDay(range.from(), range.to(), nutrients);
        JsonArray series = new JsonArray();
        for (Nutrient nutrient : nutrients) {
            Map<LocalDate, Double> values = new java.util.TreeMap<>();
            byDay.forEach((day, map) -> values.put(day, map.get(nutrient)));
            JsonObject item = new JsonObject();
            item.addProperty("code", nutrient.getCode());
            item.addProperty("name", text(nutrient.getLabel()));
            item.addProperty("unit", nutrient.getUnit().getSymbol());
            item.add("points", points(values));
            series.add(item);
        }
        JsonObject json = new JsonObject();
        json.add("series", series);
        return ApiJson.ok(json);
    }

    private ApiResponse metric(ApiCall call) throws Exception {
        Range range = range(call);
        String metric = call.request().query("metric");
        if (metric == null || !BiometricNames.METRICS.containsKey(metric)) {
            throw new IllegalArgumentException("No metric " + metric);
        }
        JsonObject json = new JsonObject();
        json.addProperty("code", metric);
        json.addProperty("name", text(BiometricNames.METRICS.get(metric).label()));
        ApiJson.put(json, "unit", BiometricNames.unit(metric));
        json.add("points", points(statisticsService.metricByDay(metric, range.from(), range.to())));
        return ApiJson.ok(json);
    }

    private ApiResponse burned(ApiCall call) throws Exception {
        Range range = range(call);
        JsonObject json = new JsonObject();
        json.addProperty("code", "burned");
        json.addProperty("unit", "kcal");
        json.add("points", points(statisticsService.burnedByDay(range.from(), range.to())));
        return ApiJson.ok(json);
    }

    private ApiResponse streaks(ApiCall call) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        StatisticsService.Streaks streaks = statisticsService.streaks(setting.dayOf(LocalDateTime.now()));
        JsonObject json = new JsonObject();
        json.addProperty("current", streaks.current());
        json.addProperty("longest", streaks.longest());
        json.addProperty("logged", streaks.logged());
        json.addProperty("finished", streaks.finished());
        json.addProperty("finishedRun", streaks.finishedRun());
        LocalDate first = statisticsService.firstDay();
        ApiJson.put(json, "firstDay", first == null ? null : first.toString());
        return ApiJson.ok(json);
    }

    private ApiResponse trend(ApiCall call) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalDate today = setting.dayOf(LocalDateTime.now());
        String fromText = call.request().query("from");
        String toText = call.request().query("to");
        LocalDate to = toText == null || toText.isBlank() ? today : ApiJson.day(toText);
        LocalDate from = fromText == null || fromText.isBlank() ? to.minusDays(89) : ApiJson.day(fromText);
        if (to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new IllegalArgumentException("from is before to, at most " + MAX_DAYS + " days apart");
        }
        WeightTrend.Result result = statisticsService.trend(today);
        EnergyProfileService.Profile profile = energyProfileService.profile();
        JsonObject json = new JsonObject();
        ApiJson.put(json, "trend", result.trend() == null ? null : ApiJson.round(result.trend()));
        ApiJson.put(json, "lastReading", result.lastReading() == null ? null : result.lastReading().toString());
        ApiJson.put(json, "weeklyChange", result.weeklyChange() == null ? null : ApiJson.round(result.weeklyChange()));
        WeightTrend.Estimate estimate = result.estimate();
        if (estimate != null) {
            json.add("estimate", estimate(estimate));
        }
        ApiJson.put(json, "equationDailyEnergy", profile.dailyEnergy() == null ? null
                : (double) Math.round(profile.dailyEnergy()));
        ApiJson.put(json, "limit", profile.limit() == null ? null : (double) Math.round(profile.limit()));
        Double change = profile.limit() == null ? null : result.weeklyChangeEating(profile.limit());
        ApiJson.put(json, "limitWeeklyChange", change == null ? null : ApiJson.round(change));
        JsonArray points = new JsonArray();
        for (WeightTrend.Point point : result.points()) {
            if (!point.day().isBefore(from) && !point.day().isAfter(to)) {
                JsonObject item = new JsonObject();
                item.addProperty("day", point.day().toString());
                ApiJson.put(item, "reading", point.reading() == null ? null : ApiJson.round(point.reading()));
                item.addProperty("trend", Math.round(point.trend() * 100) / 100.0);
                points.add(item);
            }
        }
        json.add("points", points);
        JsonArray weeks = new JsonArray();
        for (WeightTrend.Week week : result.weeks()) {
            if (!week.start().plusDays(6).isBefore(from) && !week.start().isAfter(to)) {
                JsonObject item = new JsonObject();
                item.addProperty("start", week.start().toString());
                item.addProperty("finishedDays", week.finishedDays());
                ApiJson.put(item, "averageEaten", week.averageEaten() == null ? null
                        : (double) Math.round(week.averageEaten()));
                ApiJson.put(item, "trend", week.trend() == null ? null : Math.round(week.trend() * 100) / 100.0);
                ApiJson.put(item, "change", week.change() == null ? null : Math.round(week.change() * 100) / 100.0);
                ApiJson.put(item, "dailyEnergy", week.estimate() == null ? null
                        : (double) Math.round(week.estimate().dailyEnergy()));
                weeks.add(item);
            }
        }
        json.add("weeks", weeks);
        return ApiJson.ok(json);
    }

    private ApiResponse gaps(ApiCall call) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalDate today = setting.dayOf(LocalDateTime.now());
        String daysText = call.request().query("days");
        int days = daysText == null || daysText.isBlank() ? 7 : (int) Math.round(Double.parseDouble(daysText.strip()));
        if (days < 1 || days > StatisticsService.USUAL_DAYS) {
            throw new IllegalArgumentException("days is 1 to " + StatisticsService.USUAL_DAYS);
        }
        StatisticsService.Gaps result = statisticsService.gaps(today, days);
        JsonObject json = new JsonObject();
        json.addProperty("from", result.from().toString());
        json.addProperty("to", result.to().toString());
        json.addProperty("finishedDays", result.finishedDays());
        JsonArray gaps = new JsonArray();
        for (StatisticsService.Gap gap : result.gaps()) {
            JsonObject item = new JsonObject();
            item.addProperty("nutrient", gap.nutrient().getCode());
            item.addProperty("unit", gap.nutrient().getUnit().getSymbol());
            item.addProperty("average", ApiJson.round(gap.average()));
            item.addProperty("minimum", ApiJson.round(gap.minimum()));
            JsonArray foods = new JsonArray();
            for (StatisticsService.Suggestion suggestion : gap.suggestions()) {
                JsonObject food = new JsonObject();
                food.addProperty("id", ApiViews.foodId(suggestion.food()));
                food.addProperty("name", suggestion.food().displayName(views.language()));
                food.addProperty("amount", ApiJson.round(suggestion.usual().amount()));
                ApiJson.put(food, "portion", suggestion.usual().portion());
                ApiJson.put(food, "grams", suggestion.usual().grams());
                food.addProperty("gives", ApiJson.round(suggestion.amount()));
                food.addProperty("days", suggestion.days());
                foods.add(food);
            }
            item.add("foods", foods);
            gaps.add(item);
        }
        json.add("gaps", gaps);
        return ApiJson.ok(json);
    }

    private ApiResponse sources(ApiCall call) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalDate today = setting.dayOf(LocalDateTime.now());
        String code = call.request().query("nutrient");
        Nutrient nutrient = code == null ? null : Nutrient.ofCode(code.strip());
        if (nutrient == null) {
            throw new IllegalArgumentException("nutrient is a nutrient's code: " + code);
        }
        String fromText = call.request().query("from");
        String toText = call.request().query("to");
        LocalDate to = toText == null || toText.isBlank() ? today : ApiJson.day(toText);
        LocalDate from = fromText == null || fromText.isBlank() ? to.minusDays(6) : ApiJson.day(fromText);
        if (to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new IllegalArgumentException("from is before to, at most " + MAX_DAYS + " days apart");
        }
        JsonArray list = new JsonArray();
        for (StatisticsService.Source source : statisticsService.sources(nutrient, from, to)) {
            JsonObject item = new JsonObject();
            item.addProperty("id", ApiViews.foodId(source.food()));
            item.addProperty("name", source.food().displayName(views.language()));
            item.addProperty("amount", ApiJson.round(source.amount()));
            item.addProperty("share", ApiJson.round(source.share()));
            item.addProperty("days", source.days());
            list.add(item);
        }
        return ApiJson.ok(list);
    }

    private static JsonObject estimate(WeightTrend.Estimate estimate) {
        JsonObject json = new JsonObject();
        json.addProperty("from", estimate.from().toString());
        json.addProperty("to", estimate.to().toString());
        json.addProperty("finishedDays", estimate.finishedDays());
        json.addProperty("averageEaten", (double) Math.round(estimate.averageEaten()));
        json.addProperty("trendChange", Math.round(estimate.trendChange() * 100) / 100.0);
        json.addProperty("dailyEnergy", (double) Math.round(estimate.dailyEnergy()));
        return json;
    }

    // --- the catalog ---

    /** The units a nutrient may be shown and typed in, none when it has only its stored one. */
    private static JsonArray units(String code, NutrientUnit stored) {
        JsonArray array = new JsonArray();
        List<InputUnit> units = InputUnit.of(code, stored);
        if (units.size() > 1) {
            for (InputUnit unit : units) {
                JsonObject item = new JsonObject();
                item.addProperty("key", unit.key());
                item.addProperty("symbol", unit.symbol());
                item.addProperty("toStored", unit.toStored());
                array.add(item);
            }
        }
        return array;
    }

    private ApiResponse catalog(ApiCall call) throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        JsonObject json = new JsonObject();
        JsonArray nutrients = new JsonArray();
        for (Nutrient nutrient : Nutrient.values()) {
            JsonObject item = new JsonObject();
            item.addProperty("code", nutrient.getCode());
            item.addProperty("name", text(nutrient.getLabel()));
            item.addProperty("unit", nutrient.getUnit().getSymbol());
            ApiJson.put(item, "parent", nutrient.getParent() == null ? null : nutrient.getParent().getCode());
            item.add("units", units(nutrient.getCode(), nutrient.getUnit()));
            if (item.get("units").getAsJsonArray().isEmpty()) {
                item.remove("units");
            }
            nutrients.add(item);
        }
        for (OwnNutrient own : ownNutrientService.findOwn()) {
            JsonObject item = new JsonObject();
            item.addProperty("code", own.getCode());
            item.addProperty("name", own.getName());
            item.addProperty("unit", own.getUnit().getSymbol());
            item.addProperty("own", true);
            ApiJson.put(item, "minimum", own.getMinimum());
            ApiJson.put(item, "maximum", own.getMaximum());
            ApiJson.put(item, "upperLimit", own.getUpperLimit());
            JsonArray units = units(own.getCode(), own.getUnit());
            if (!units.isEmpty()) {
                item.add("units", units);
            }
            nutrients.add(item);
        }
        json.add("nutrients", nutrients);
        JsonArray metrics = new JsonArray();
        for (String metric : BiometricNames.METRICS.keySet()) {
            JsonObject item = new JsonObject();
            item.addProperty("code", metric);
            item.addProperty("name", text(BiometricNames.METRICS.get(metric).label()));
            ApiJson.put(item, "unit", BiometricNames.unit(metric));
            item.addProperty("manual", BiometricNames.MANUAL.contains(metric));
            metrics.add(item);
        }
        json.add("metrics", metrics);
        json.add("mealGroups", DiaryApi.mealGroups(setting));
        json.addProperty("portionsFirst", setting.isPortionsFirst());
        json.add("sexes", choices(Sex.values(), Sex::getLabel));
        json.add("activityLevels", choices(ActivityLevel.values(), ActivityLevel::getLabel));
        json.add("bmrFormulas", choices(BmrFormula.values(), BmrFormula::getLabel));
        return ApiJson.ok(json);
    }

    /** A text in the user's language: an API call has no session of the UI whose language {@code loc} would take. */
    private String text(com.github.enerccio.llm.commons.loc.LocalizationKey key) {
        return loc.getValue(com.github.enerccio.llm.commons.loc.Language.of(userLanguage.code()), key);
    }

    private <E extends Enum<E>> JsonArray choices(E[] values, java.util.function.Function<E, com.github.enerccio.nomd.loc.NM_L> label) {
        JsonArray array = new JsonArray();
        for (E value : values) {
            JsonObject item = new JsonObject();
            item.addProperty("code", ApiJson.enumName(value));
            item.addProperty("name", text(label.apply(value)));
            array.add(item);
        }
        return array;
    }

    private ApiResponse activities(ApiCall call) throws Exception {
        String text = call.request().query("q");
        String[] words = text == null ? new String[0] : text.toLowerCase(Locale.ROOT).strip().split("\\s+");
        JsonArray array = new JsonArray();
        String language = userLanguage.code();
        for (Activity activity : activityCatalog.all()) {
            String heading = activityCatalog.translate(activity.heading(), language);
            String description = activityCatalog.describe(activity, language);
            String name = (activity.heading() + " " + activity.description() + " " + heading + " " + description)
                    .toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String word : words) {
                if (!word.isEmpty() && !name.contains(word)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                JsonObject item = new JsonObject();
                item.addProperty("code", activity.code());
                item.addProperty("heading", heading);
                item.addProperty("description", description);
                item.addProperty("met", activity.met());
                array.add(item);
                if (array.size() >= 100) {
                    break;
                }
            }
        }
        return ApiJson.ok(array);
    }
}
