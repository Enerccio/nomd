package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.FoodState;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.StockTransferService;
import com.github.enerccio.nomd.domain.transfer.NomdFile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class DataTransferServiceImpl implements DataTransferService {

    /** The source of imported values when the file names none. */
    static final String IMPORT_VALUE_SOURCE = "import";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<String, Nutrient> BY_CODE = new HashMap<>();
    private static final int MAX_WARNINGS = 500;
    private static final Pattern TIME = Pattern.compile("^([01][0-9]|2[0-3]):[0-5][0-9]$");
    private static final LocalDate FIRST_DAY = LocalDate.of(1900, 1, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(2999, 12, 31);

    static {
        for (Nutrient nutrient : Nutrient.values()) {
            BY_CODE.put(nutrient.getCode(), nutrient);
        }
    }

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private NutrientTargetService targetService;

    @Autowired
    private StockTransferService stockTransferService;

    // --- export ---

    /** One read-only transaction: the ingredients' and entries' foods are loaded lazily. */
    @Override
    @CommonTxReadOnly
    public String exportData() throws Exception {
        // the whole diary, also before the start of the tracking
        return trackingStart.everything(this::exportAll);
    }

    private String exportAll() throws Exception {
        List<Food> foods = new ArrayList<>();
        for (Food food : foodService.findAllForUser()) {
            if (!food.isDeleted()) {
                foods.add(food);
            }
        }
        Set<Long> included = new HashSet<>();
        foods.forEach(f -> included.add(f.getId()));
        List<NomdFile.DayEntry> diary = exportDiary(foods, included);
        NomdFile.Inventory inventory = stockTransferService.export(food -> {
            if (!food.isShared() && included.add(food.getId())) {
                foods.add(food);
            }
            return ref(food);
        });
        List<NomdFile.FoodEntry> entries = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            Food food = foods.get(i);
            NomdFile.RecipeEntry recipe = null;
            if (food.isRecipe()) {
                List<NomdFile.IngredientEntry> ingredients = new ArrayList<>();
                for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                    Food used = ingredient.getFood();
                    // an own ingredient deleted since is written too, so the recipe stays whole
                    if (!used.isShared() && included.add(used.getId())) {
                        foods.add(used);
                    }
                    NomdFile.FoodRef ref = ref(used);
                    ingredients.add(new NomdFile.IngredientEntry(ref, ingredient.getAmount(), ingredient.getPortion(),
                            ingredient.getGrams(), ingredient.getNote(), ingredient.isFrying() ? true : null));
                }
                String valueSource = foodService.getValueSource(food);
                recipe = new NomdFile.RecipeEntry(ingredients, food.getCookedWeight(), food.getServings(),
                        food.getCookedOn() == null ? null : food.getCookedOn().toString(),
                        !FoodServiceImpl.RECIPE_VALUE_SOURCE.equals(valueSource) && valueSource != null ? true : null,
                        food.getFryingBefore() == null && food.getFryingAfter() == null ? null
                                : new NomdFile.FryingEntry(food.getFryingBefore(), food.getFryingAfter(),
                                food.getFryingCrumbs(), food.getFryingLoss(), food.getFryingNote()));
            }
            Map<String, Double> nutrients = new TreeMap<>();
            for (Map.Entry<Nutrient, Double> value : foodService.getNutrients(food).entrySet()) {
                nutrients.put(value.getKey().getCode(), value.getValue());
            }
            List<NomdFile.PortionEntry> portions = new ArrayList<>();
            for (Portion portion : food.getPortions()) {
                portions.add(new NomdFile.PortionEntry(portion.key(), portion.name(), portion.grams(), portion.servings(),
                        portion.units()));
            }
            entries.add(new NomdFile.FoodEntry(food.getUuid(), food.getName(), lower(food.getKind()), food.getBrand(),
                    food.getCategory(), food.getNotes(), emptyToNull(food.getAliases()), emptyToNull(food.getBarcodes()),
                    food.getSource(), food.getSourceId(), food.getSourceUrl(), lower(food.getState()),
                    lower(food.getProvenance()), food.getDensity(), food.getUnitName(), emptyToNull(portions),
                    food.getDefaultPortion(), nutrients, food.isRecipe() ? null : foodService.getValueSource(food), recipe,
                    foodDescriptionService.describe(food), food.isPerUnit() ? food.getUnitGrams() : null));
        }
        return GSON.toJson(new NomdFile.File(NomdFile.FORMAT, NomdFile.VERSION, Instant.now().toString(), "nomd", entries,
                diary, exportBiometrics(), exportExercise(), exportTargets(), inventory));
    }

    /** The diary by day; an own food an entry uses that is deleted since is added to the foods, so the entry stays whole. */
    private List<NomdFile.DayEntry> exportDiary(List<Food> foods, Set<Long> included) throws Exception {
        Map<LocalDate, List<NomdFile.DiaryItem>> byDay = new TreeMap<>();
        Map<LocalDate, DiaryDay> rows = new HashMap<>();
        for (DiaryDay row : diaryDayService.findAllForUser()) {
            if (!row.isDeleted()) {
                rows.put(row.getDay(), row);
                byDay.computeIfAbsent(row.getDay(), d -> new ArrayList<>());
            }
        }
        // in the diary's order, so a group's entries stand together
        for (DiaryEntry entry : com.github.enerccio.nomd.domain.model.DiaryOrder.sort(
                diaryEntryService.findDays(FIRST_DAY, LAST_DAY))) {
            if (entry.isDeleted()) {
                continue;
            }
            Food food = entry.getFood();
            if (!food.isShared() && included.add(food.getId())) {
                foods.add(food);
            }
            boolean portion = entry.getPortion() != null;
            NomdFile.Origin origin = entry.getOriginName() == null && entry.getOriginId() == null ? null
                    : new NomdFile.Origin(entry.getOriginName(), entry.getOriginId());
            byDay.computeIfAbsent(entry.getDay(), d -> new ArrayList<>()).add(new NomdFile.DiaryItem(ref(food),
                    entry.getAmount(), entry.getPortion(), entry.getGrams(), portion ? null : entry.getUnitLabel(),
                    entry.getTime(), entry.getMealGroup(), entry.getPhrase(), origin, entry.isPlanned() ? true : null,
                    entry.getBundle(), entry.getBundleName(), stockTransferService.taken(entry),
                    entry.isNotFromStock() ? true : null));
        }
        List<NomdFile.DayEntry> days = new ArrayList<>();
        for (Map.Entry<LocalDate, List<NomdFile.DiaryItem>> day : byDay.entrySet()) {
            DiaryDay row = rows.get(day.getKey());
            days.add(new NomdFile.DayEntry(day.getKey().toString(), row != null && row.isCompleted() ? true : null,
                    row == null ? null : row.getNote(), emptyToNull(day.getValue())));
        }
        return emptyToNull(days);
    }

    private List<NomdFile.BiometricEntry> exportBiometrics() throws Exception {
        List<NomdFile.BiometricEntry> biometrics = new ArrayList<>();
        List<Biometric> all = new ArrayList<>(biometricService.findAllForUser());
        all.sort(Comparator.comparing(Biometric::getMeasuredAt).thenComparing(Biometric::getMetric));
        for (Biometric biometric : all) {
            if (!biometric.isDeleted()) {
                biometrics.add(new NomdFile.BiometricEntry(biometric.getMetric(),
                        OffsetDateTime.ofInstant(biometric.getMeasuredAt().toInstant(), ZoneId.systemDefault()).toString(),
                        biometric.getValue(), biometric.getUnit(), biometric.getOrigin()));
            }
        }
        return emptyToNull(biometrics);
    }

    private List<NomdFile.ExerciseEntry> exportExercise() throws Exception {
        List<NomdFile.ExerciseEntry> exercise = new ArrayList<>();
        for (Exercise row : exerciseService.findDays(FIRST_DAY, LAST_DAY)) {
            if (!row.isDeleted()) {
                exercise.add(new NomdFile.ExerciseEntry(row.getDay().toString(), row.getName(), row.getMinutes(),
                        row.getEnergy(), row.getOrigin()));
            }
        }
        return emptyToNull(exercise);
    }

    private List<NomdFile.TargetEntry> exportTargets() throws Exception {
        List<NomdFile.TargetEntry> targets = new ArrayList<>();
        for (Map.Entry<Nutrient, NutrientTarget> target : targetService.findTargets().entrySet()) {
            targets.add(new NomdFile.TargetEntry(target.getKey().getCode(), target.getValue().getMinimum(),
                    target.getValue().getMaximum(), target.getValue().getUpperLimit()));
        }
        return emptyToNull(targets);
    }

    /** A shared food by its source and id, an own one by its uuid (its id in the file). */
    private static NomdFile.FoodRef ref(Food food) {
        return food.isShared() ? new NomdFile.FoodRef(null, food.getSource(), food.getSourceId())
                : new NomdFile.FoodRef(food.getUuid(), null, null);
    }

    // --- import ---

    private static final class Run {
        int created;
        int updated;
        int days;
        int diaryEntries;
        int biometrics;
        int exercises;
        int targets;
        final Map<String, StockItem> stock = new HashMap<>();
        final Set<String> warnings = new LinkedHashSet<>();
        final Map<String, NomdFile.FoodEntry> entries = new LinkedHashMap<>();
        final Map<String, Food> foods = new HashMap<>();
        final Set<String> recipesDone = new HashSet<>();

        void warn(String text) {
            if (warnings.size() < MAX_WARNINGS) {
                warnings.add(text);
            }
        }
    }

    /**
     * Not one transaction: each food is written in its own (through {@link FoodService}), as the other imports do. An
     * import that stops half way is run again (it updates what it imported).
     */
    @Override
    @NoTx
    public Result importData(String json) throws Exception {
        // kept also before the start of the tracking (hidden there)
        return trackingStart.everything(() -> importAll(json));
    }

    private Result importAll(String json) throws Exception {
        NomdFile.File file;
        try {
            file = GSON.fromJson(json, NomdFile.File.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not JSON: " + e.getMessage(), e);
        }
        if (file == null || !NomdFile.FORMAT.equals(file.format())) {
            throw new IllegalArgumentException("not a nomd data file (\"format\": \"" + NomdFile.FORMAT + "\")");
        }
        if (file.version() == null || file.version() != NomdFile.VERSION) {
            throw new IllegalArgumentException("version " + file.version() + " of the nomd data file is not supported (only "
                    + NomdFile.VERSION + ")");
        }
        Run run = new Run();
        importFoods(run, file.foods() == null ? List.of() : file.foods());
        if (file.inventory() != null) {
            Map<String, Food> resolved = new HashMap<>();
            run.stock.putAll(stockTransferService.load(file.inventory(),
                    (what, ref) -> entryFood(run, what, ref, resolved), run::warn));
        }
        if (file.diary() != null) {
            importDiary(run, file.diary());
        }
        if (file.biometrics() != null) {
            importBiometrics(run, file.biometrics());
        }
        if (file.exercise() != null) {
            importExercise(run, file.exercise());
        }
        if (file.targets() != null) {
            importTargets(run, file.targets());
        }
        return new Result(run.created, run.updated, run.days, run.diaryEntries, run.biometrics, run.exercises,
                run.targets, List.copyOf(run.warnings));
    }

    private void importFoods(Run run, List<NomdFile.FoodEntry> foods) throws Exception {
        for (NomdFile.FoodEntry entry : foods) {
            if (entry == null || blank(entry.id()) || blank(entry.name())) {
                run.warn("A food without an id or a name was left out");
                continue;
            }
            if (run.entries.putIfAbsent(entry.id(), entry) != null) {
                throw new IllegalArgumentException("the id \"" + entry.id() + "\" is used by more than one food");
            }
        }
        // the foods first, without ingredients, so that ingredients find them
        for (NomdFile.FoodEntry entry : run.entries.values()) {
            Food food = saveFood(run, entry);
            run.foods.put(entry.id(), food);
            if (!food.isRecipe() || entry.recipe() == null) {
                foodService.setNutrients(food, nutrients(run, entry), valueSource(entry));
            }
        }
        for (NomdFile.FoodEntry entry : run.entries.values()) {
            if (run.foods.get(entry.id()).isRecipe() && entry.recipe() != null) {
                importRecipe(run, entry, new HashSet<>());
            }
        }
    }

    /** Each day of the file replaces that day: its entries are deleted, the file's written. */
    private void importDiary(Run run, List<NomdFile.DayEntry> days) throws Exception {
        TreeMap<LocalDate, NomdFile.DayEntry> byDay = new TreeMap<>();
        for (NomdFile.DayEntry day : days) {
            LocalDate date = day == null ? null : date(run, "A diary day", day.day());
            if (date == null) {
                run.warn("A diary day without a date (YYYY-MM-DD) was left out");
            } else if (byDay.putIfAbsent(date, day) != null) {
                throw new IllegalArgumentException("the diary has the day " + date + " more than once");
            }
        }
        if (byDay.isEmpty()) {
            return;
        }
        for (DiaryEntry old : diaryEntryService.findDays(byDay.firstKey(), byDay.lastKey())) {
            if (!old.isDeleted() && byDay.containsKey(old.getDay())) {
                diaryEntryService.delete(old, false);
            }
        }
        Map<String, Food> resolved = new HashMap<>();
        for (Map.Entry<LocalDate, NomdFile.DayEntry> day : byDay.entrySet()) {
            NomdFile.DayEntry entry = day.getValue();
            boolean completed = Boolean.TRUE.equals(entry.completed());
            DiaryDay row = diaryDayService.findDay(day.getKey());
            if (row != null || completed) {
                diaryDayService.setCompleted(day.getKey(), completed);
            }
            if (row != null || !blank(entry.note())) {
                diaryDayService.setNote(day.getKey(), entry.note());
            }
            // a group's key of the file is a new key here
            Map<String, String> bundles = new HashMap<>();
            for (NomdFile.DiaryItem item : entry.entries() == null ? List.<NomdFile.DiaryItem>of() : entry.entries()) {
                if (item != null && importEntry(run, day.getKey(), item, resolved, bundles)) {
                    run.diaryEntries++;
                }
            }
            run.days++;
        }
    }

    private boolean importEntry(Run run, LocalDate day, NomdFile.DiaryItem item, Map<String, Food> resolved,
                                Map<String, String> bundles) throws Exception {
        String what = day + " " + (item.origin() != null && item.origin().name() != null ? "\"" + item.origin().name() + "\"" : "an entry");
        Food food = entryFood(run, what, item.food(), resolved);
        if (food == null) {
            return false;
        }
        String portion = trim(item.portion());
        if (portion != null && food.getPortion(portion) == null) {
            run.warn(what + ": the food \"" + food.getName() + "\" has no portion \"" + portion + "\"; its grams are used");
            portion = null;
        }
        Amounts.Resolved amounts;
        Double amount;
        try {
            if (portion != null && (food.getPortion(portion).grams() != null || food.isPerUnit())) {
                amount = item.amount() == null ? 1.0 : item.amount();
                amounts = Amounts.resolve(food, amount, portion);
            } else if (food.isPerUnit() && item.amount() != null) {
                amount = item.amount();
                amounts = Amounts.resolve(food, amount, null);
            } else if (item.grams() != null) {
                amount = item.grams();
                portion = null;
                amounts = Amounts.resolve(food, amount, null);
            } else if (item.amount() != null && portion == null) {
                amount = item.amount();
                amounts = Amounts.resolve(food, amount, null);
            } else {
                run.warn(what + ": no amount in grams; left out");
                return false;
            }
        } catch (IllegalArgumentException e) {
            run.warn(what + ": " + e.getMessage() + "; left out");
            return false;
        }
        DiaryEntry entry = new DiaryEntry();
        entry.setDay(day);
        entry.setFood(food);
        entry.setAmount(amount);
        entry.setPortion(portion);
        entry.setGrams(amounts.grams());
        entry.setFactor(amounts.factor());
        entry.setUnitLabel(portion != null ? amounts.unitLabel() : trim(item.unitLabel()));
        String time = trim(item.time());
        if (time != null && !TIME.matcher(time).matches()) {
            run.warn(what + ": the time \"" + time + "\" is not HH:mm; left out");
            time = null;
        }
        entry.setTime(time);
        entry.setMealGroup(trim(item.meal()));
        entry.setPhrase(trim(item.phrase()));
        entry.setMatchMethod(MatchMethod.IMPORT);
        entry.setPlanned(Boolean.TRUE.equals(item.planned()));
        if (trim(item.bundle()) != null) {
            entry.setBundle(bundles.computeIfAbsent(trim(item.bundle()), key -> java.util.UUID.randomUUID().toString()));
            entry.setBundleName(trim(item.bundleName()));
        }
        if (item.origin() != null) {
            entry.setOriginName(trim(item.origin().name()));
            entry.setOriginId(trim(item.origin().id()));
        }
        entry.setNotFromStock(Boolean.TRUE.equals(item.notFromStock()));
        entry = diaryEntryService.save(entry);
        if (item.stock() != null && !run.stock.isEmpty()) {
            stockTransferService.loadTaken(entry, item.stock(), run.stock);
        }
        return true;
    }

    /** A diary entry's food: one of the file (imported above), or one on the server, own first. */
    private Food entryFood(Run run, String what, NomdFile.FoodRef ref, Map<String, Food> resolved) throws Exception {
        if (ref == null) {
            run.warn(what + ": no food; left out");
            return null;
        }
        if (!blank(ref.ref())) {
            Food food = run.foods.get(ref.ref());
            if (food == null) {
                run.warn(what + ": the food \"" + ref.ref() + "\" is not in the file; left out");
            }
            return food;
        }
        if (!blank(ref.source()) && !blank(ref.sourceId())) {
            String key = ref.source().trim() + "\n" + ref.sourceId().trim();
            if (!resolved.containsKey(key)) {
                resolved.put(key, foodService.findBySource(ref.source().trim(), ref.sourceId().trim()));
            }
            Food food = resolved.get(key);
            if (food == null) {
                run.warn(what + ": the food " + ref.source() + " " + ref.sourceId() + " is not on this server; left out");
            }
            return food;
        }
        run.warn(what + ": refers to no food; left out");
        return null;
    }

    /** A biometric of the same metric, time and origin is updated; others are added. */
    private void importBiometrics(Run run, List<NomdFile.BiometricEntry> biometrics) throws Exception {
        Map<String, Biometric> existing = new HashMap<>();
        for (Biometric old : biometricService.findAllForUser()) {
            if (!old.isDeleted()) {
                existing.put(biometricKey(old.getMetric(), old.getMeasuredAt(), old.getOrigin()), old);
            }
        }
        for (NomdFile.BiometricEntry entry : biometrics) {
            if (entry == null || blank(entry.metric()) || entry.value() == null || entry.value().isNaN()
                    || entry.value().isInfinite()) {
                run.warn("A biometric without a metric or a value was left out");
                continue;
            }
            String metric = entry.metric().trim();
            if (metric.length() > 32 || !metric.matches("[a-z0-9_]+")) {
                run.warn("The biometric metric \"" + metric + "\" is not a code (a-z, 0-9, _); left out");
                continue;
            }
            Date at = instant(entry.at());
            if (at == null) {
                run.warn("The " + metric + " of \"" + entry.at() + "\" has no date or time nomd reads; left out");
                continue;
            }
            String origin = trim(entry.origin());
            String key = biometricKey(metric, at, origin);
            Biometric biometric = existing.get(key);
            if (biometric == null) {
                biometric = new Biometric();
                biometric.setMetric(metric);
                biometric.setMeasuredAt(at);
                biometric.setOrigin(origin);
            }
            biometric.setValue(entry.value());
            biometric.setUnit(trim(entry.unit()));
            existing.put(key, biometricService.save(biometric));
            run.biometrics++;
        }
    }

    private static String biometricKey(String metric, Date at, String origin) {
        return metric + "\n" + at.getTime() + "\n" + (origin == null ? "" : origin);
    }

    /** An ISO date-time with an offset, a local date-time (the server's zone) or a date (its start). */
    private static Date instant(String text) {
        if (blank(text)) {
            return null;
        }
        String value = text.trim();
        try {
            return Date.from(OffsetDateTime.parse(value).toInstant());
        } catch (DateTimeParseException e) {
            // not with an offset
        }
        try {
            return Date.from(LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toInstant());
        } catch (DateTimeParseException e) {
            // not a local date-time
        }
        try {
            return Date.from(LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toInstant());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** The days the file has replace the exercise of those days. */
    private void importExercise(Run run, List<NomdFile.ExerciseEntry> exercise) throws Exception {
        TreeMap<LocalDate, List<NomdFile.ExerciseEntry>> byDay = new TreeMap<>();
        for (NomdFile.ExerciseEntry entry : exercise) {
            LocalDate day = entry == null ? null : date(run, "An exercise", entry.day());
            if (day == null || entry.energy() == null || entry.energy() < 0 || entry.energy().isNaN() || entry.energy().isInfinite()) {
                run.warn("An exercise without a day or an energy of 0 or more was left out");
                continue;
            }
            byDay.computeIfAbsent(day, d -> new ArrayList<>()).add(entry);
        }
        if (byDay.isEmpty()) {
            return;
        }
        for (Exercise old : exerciseService.findDays(byDay.firstKey(), byDay.lastKey())) {
            if (!old.isDeleted() && byDay.containsKey(old.getDay())) {
                exerciseService.delete(old, false);
            }
        }
        for (Map.Entry<LocalDate, List<NomdFile.ExerciseEntry>> day : byDay.entrySet()) {
            for (NomdFile.ExerciseEntry entry : day.getValue()) {
                Exercise row = new Exercise();
                row.setDay(day.getKey());
                row.setEnergy(entry.energy());
                row.setName(trim(entry.name()));
                row.setMinutes(entry.minutes() != null && entry.minutes() >= 0 ? entry.minutes() : null);
                row.setOrigin(trim(entry.origin()));
                exerciseService.save(row);
                run.exercises++;
            }
        }
    }

    private void importTargets(Run run, List<NomdFile.TargetEntry> targets) throws Exception {
        for (NomdFile.TargetEntry entry : targets) {
            Nutrient nutrient = entry == null || entry.nutrient() == null ? null : BY_CODE.get(entry.nutrient().trim());
            if (nutrient == null) {
                run.warn("The target of \"" + (entry == null ? null : entry.nutrient()) + "\" is not a nutrient of nomd's catalog; left out");
                continue;
            }
            targetService.setTarget(nutrient, nonNegative(entry.minimum()), nonNegative(entry.maximum()),
                    nonNegative(entry.upperLimit()));
            run.targets++;
        }
    }

    private static Double nonNegative(Double value) {
        return value != null && value >= 0 && !value.isNaN() && !value.isInfinite() ? value : null;
    }

    private Food saveFood(Run run, NomdFile.FoodEntry entry) throws Exception {
        Food food = null;
        if (!blank(entry.source()) && !blank(entry.sourceId())) {
            food = own(foodService.findBySource(entry.source().trim(), entry.sourceId().trim()));
        }
        if (food == null) {
            food = own(foodService.findVisible(entry.id()));
        }
        boolean created = food == null;
        if (created) {
            food = new Food();
        }
        food.setName(entry.name().trim());
        FoodKind kind = parse(run, entry, "kind", entry.kind(), FoodKind.class);
        food.setKind(kind == null ? (entry.recipe() != null ? FoodKind.RECIPE : FoodKind.FOOD) : kind);
        if (food.getKind() != FoodKind.RECIPE && entry.recipe() != null) {
            run.warn("\"" + entry.name() + "\": ingredients of a food that is not a recipe were left out");
        }
        food.setBrand(trim(entry.brand()));
        food.setCategory(trim(entry.category()));
        food.setNotes(blank(entry.notes()) ? null : entry.notes());
        food.setAliases(entry.aliases() == null ? List.of() : entry.aliases());
        food.setBarcodes(entry.barcodes() == null ? List.of() : entry.barcodes());
        if (!blank(entry.source())) {
            food.setSource(entry.source().trim());
            food.setSourceId(trim(entry.sourceId()));
        }
        food.setSourceUrl(trim(entry.sourceUrl()));
        food.setState(parse(run, entry, "state", entry.state(), FoodState.class));
        Provenance provenance = parse(run, entry, "provenance", entry.provenance(), Provenance.class);
        food.setProvenance(provenance == null ? Provenance.IMPORT : provenance);
        food.setDensity(entry.density() != null && entry.density() > 0 ? entry.density() : null);
        food.setUnitName(trim(entry.unitName()));
        food.setUnitGrams(food.isPerUnit() ? positive(entry.unitGrams()) : null);
        List<Portion> portions = new ArrayList<>();
        if (entry.portions() != null) {
            for (NomdFile.PortionEntry portion : entry.portions()) {
                if (portion == null || blank(portion.key()) || blank(portion.name())) {
                    run.warn("\"" + entry.name() + "\": a portion without a key or a name was left out");
                } else {
                    portions.add(new Portion(portion.key().trim(), portion.name().trim(),
                            portion.grams() != null && portion.grams() > 0 ? portion.grams() : null,
                            food.isRecipe() ? positive(portion.servings()) : null,
                            food.isPerUnit() ? positive(portion.units()) : null));
                }
            }
        }
        food.setPortions(portions);
        String defaultPortion = trim(entry.defaultPortion());
        if (defaultPortion != null && !Food.GRAMS.equals(defaultPortion)
                && portions.stream().noneMatch(p -> p.key().equals(defaultPortion))) {
            run.warn("\"" + entry.name() + "\": the default portion \"" + defaultPortion + "\" is not one of its portions");
            food.setDefaultPortion(null);
        } else {
            food.setDefaultPortion(defaultPortion);
        }
        if (food.isRecipe() && entry.recipe() != null) {
            food.setCookedWeight(positive(entry.recipe().cookedWeight()));
            food.setServings(positive(entry.recipe().servings()));
            // a recipe's servings are its portion by count
            Double servings = positive(entry.recipe().servings());
            if (servings != null && portions.stream().noneMatch(Portion::isByCount)) {
                portions.add(new Portion(uniqueKey(portions, "servings"), "1/" + format(servings), null, servings));
                food.setPortions(portions);
            }
            food.setCookedOn(date(run, entry, entry.recipe().cookedOn()));
            NomdFile.FryingEntry frying = entry.recipe().frying();
            if (frying != null) {
                food.setFryingBefore(positive(frying.before()));
                food.setFryingAfter(positive(frying.after()));
                food.setFryingCrumbs(positive(frying.crumbs()));
                food.setFryingLoss(positive(frying.loss()));
                food.setFryingNote(trim(frying.note()));
            }
        }
        food = foodService.save(food);
        if (entry.aiDescription() != null) {
            foodDescriptionService.setDescription(food, entry.aiDescription());
        }
        if (created) {
            run.created++;
        } else {
            run.updated++;
        }
        return food;
    }

    /** A recipe's ingredients and values; recipes it uses come first, so their values are there when it is computed. */
    private void importRecipe(Run run, NomdFile.FoodEntry entry, Set<String> path) throws Exception {
        if (run.recipesDone.contains(entry.id())) {
            return;
        }
        if (!path.add(entry.id())) {
            throw new IllegalArgumentException("the recipe \"" + entry.name() + "\" contains itself");
        }
        Food recipe = run.foods.get(entry.id());
        List<RecipeIngredient> ingredients = new ArrayList<>();
        double raw = 0;
        boolean missing = false;
        List<NomdFile.IngredientEntry> lines = entry.recipe().ingredients() == null ? List.of() : entry.recipe().ingredients();
        for (NomdFile.IngredientEntry line : lines) {
            Food food = line == null ? null : ingredientFood(run, entry, line.food(), path);
            if (food == null) {
                missing = true;
                continue;
            }
            Double grams = line.grams();
            Double amount = line.amount() != null ? line.amount() : grams;
            String portion = trim(line.portion());
            if (portion != null && food.getPortion(portion) == null) {
                run.warn("\"" + entry.name() + "\": the ingredient \"" + food.getName() + "\" has no portion \"" + portion + "\"; its grams are used");
                portion = null;
                amount = grams;
            }
            if (amount == null) {
                run.warn("\"" + entry.name() + "\": the ingredient \"" + food.getName() + "\" has no amount; left out");
                missing = true;
                continue;
            }
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(food);
            ingredient.setAmount(amount);
            ingredient.setPortion(portion);
            ingredient.setGrams(grams);
            ingredient.setNote(trim(line.note()));
            ingredient.setFrying(Boolean.TRUE.equals(line.frying()));
            ingredients.add(ingredient);
            if (grams != null && !food.isPerUnit()) {
                raw += grams;
            }
        }
        if (Boolean.TRUE.equals(entry.recipe().valuesAsGiven())) {
            recipe.setRawWeight(raw > 0 ? raw : null);
            recipe = foodService.save(recipe);
            foodService.setIngredientsAsGiven(recipe, ingredients);
            foodService.setNutrients(recipe, nutrients(run, entry), valueSource(entry));
        } else {
            if (missing) {
                run.warn("\"" + entry.name() + "\": computed without the ingredients that were left out");
            }
            foodService.setIngredients(recipe, ingredients);
        }
        run.foods.put(entry.id(), foodService.findVisible(recipe.getUuid()));
        run.recipesDone.add(entry.id());
        path.remove(entry.id());
    }

    private Food ingredientFood(Run run, NomdFile.FoodEntry recipe, NomdFile.FoodRef ref, Set<String> path) throws Exception {
        if (ref == null) {
            run.warn("\"" + recipe.name() + "\": an ingredient without a food was left out");
            return null;
        }
        if (!blank(ref.ref())) {
            NomdFile.FoodEntry entry = run.entries.get(ref.ref());
            if (entry == null) {
                run.warn("\"" + recipe.name() + "\": the ingredient \"" + ref.ref() + "\" is not in the file; left out");
                return null;
            }
            if (run.foods.get(entry.id()).isRecipe() && entry.recipe() != null) {
                importRecipe(run, entry, path);
            }
            return run.foods.get(entry.id());
        }
        if (!blank(ref.source()) && !blank(ref.sourceId())) {
            Food food = foodService.findBySource(ref.source().trim(), ref.sourceId().trim());
            if (food == null) {
                run.warn("\"" + recipe.name() + "\": the ingredient " + ref.source() + " " + ref.sourceId()
                        + " is not on this server; left out");
            }
            return food;
        }
        run.warn("\"" + recipe.name() + "\": an ingredient refers to no food; left out");
        return null;
    }

    private static Map<Nutrient, Double> nutrients(Run run, NomdFile.FoodEntry entry) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (entry.nutrients() == null) {
            return values;
        }
        for (Map.Entry<String, Double> value : entry.nutrients().entrySet()) {
            Nutrient nutrient = BY_CODE.get(value.getKey());
            if (nutrient == null) {
                run.warn("\"" + entry.name() + "\": the nutrient \"" + value.getKey() + "\" is not in nomd's catalog; left out");
            } else if (value.getValue() == null || value.getValue() < 0 || value.getValue().isNaN() || value.getValue().isInfinite()) {
                run.warn("\"" + entry.name() + "\": the value of " + value.getKey() + " is not a number of 0 or more; left out");
            } else {
                values.put(nutrient, value.getValue());
            }
        }
        return values;
    }

    private static String valueSource(NomdFile.FoodEntry entry) {
        return blank(entry.valueSource()) ? IMPORT_VALUE_SOURCE : entry.valueSource().trim();
    }

    /** The food when it is the user's own (a shared one is never updated by an import), else {@code null}. */
    private static Food own(Food food) {
        return food == null || food.isShared() || food.isDeleted() ? null : food;
    }

    private static <E extends Enum<E>> E parse(Run run, NomdFile.FoodEntry entry, String field, String value, Class<E> type) {
        if (blank(value)) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            run.warn("\"" + entry.name() + "\": unknown " + field + " \"" + value + "\"; left out");
            return null;
        }
    }

    private static LocalDate date(Run run, NomdFile.FoodEntry entry, String text) {
        return date(run, "\"" + entry.name() + "\"", text);
    }

    private static LocalDate date(Run run, String what, String text) {
        if (blank(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            run.warn(what + ": the date \"" + text + "\" is not YYYY-MM-DD; left out");
            return null;
        }
    }

    private static String lower(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase(Locale.ROOT);
    }

    private static <T> List<T> emptyToNull(List<T> list) {
        return list == null || list.isEmpty() ? null : list;
    }

    private static Double positive(Double value) {
        return value != null && value > 0 ? value : null;
    }

    private static String trim(String text) {
        return blank(text) ? null : text.trim();
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    /** The key, or the key with a number when a portion has it already. */
    private static String uniqueKey(List<Portion> portions, String key) {
        java.util.Set<String> used = new java.util.HashSet<>();
        portions.forEach(p -> used.add(p.key()));
        String candidate = key;
        for (int i = 2; used.contains(candidate); i++) {
            candidate = key + i;
        }
        return candidate;
    }

    private static String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
