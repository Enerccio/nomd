package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.webhook.WebhookEvents;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;

public class DiaryEntryServiceImpl extends ExtendableServiceImpl<DiaryEntry, DiaryEntryRepository> implements DiaryEntryService {

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private SettingService settingService;

    // the webhooks' events: added, changed and deleted entries, the budget passed
    @Autowired
    @Lazy
    private WebhookEvents webhookEvents;

    // a stored recipe's entries are taken from its storage, which logs into the diary by what is left
    @Autowired
    @Lazy
    private BatchService batchService;

    /** Food in stock is taken off it as it is logged. */
    @Autowired
    @Lazy
    private StockService stockService;

    @Override
    @CommonTx
    public DiaryEntry log(LocalDate day, Food food, double amount, String portionKey, String mealGroup) throws Exception {
        return add(day, food, amount, portionKey, mealGroup, null);
    }

    @Override
    @CommonTx
    public DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time)
            throws Exception {
        return add(day, food, amount, portionKey, mealGroup, time, MatchMethod.MANUAL);
    }

    @Override
    @CommonTx
    public DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                          MatchMethod method) throws Exception {
        return add(day, food, amount, portionKey, mealGroup, time, method, false);
    }

    @Override
    @CommonTx
    public DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                          MatchMethod method, boolean planned) throws Exception {
        return add(day, food, amount, portionKey, mealGroup, time, method, planned, true);
    }

    @Override
    @CommonTx
    public DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                          MatchMethod method, boolean planned, boolean fromStock) throws Exception {
        checkOpen(day);
        Food current = food == null ? null : foodService.find(foodService.cache(food));
        if (current == null || !(current.isShared() || current.getOwner().getId().equals(currentUser.getId()))) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        // a database's food the user has their own version of is logged as that version
        Food version = foodService.versionOf(current);
        if (version != null) {
            current = version;
        }
        Amounts.Resolved resolved = Amounts.resolve(current, amount, portionKey);
        DiaryEntry entry = new DiaryEntry();
        entry.setDay(day);
        entry.setFood(current);
        entry.setAmount(amount);
        entry.setPortion(portionKey);
        entry.setUnitLabel(resolved.unitLabel());
        entry.setGrams(resolved.grams());
        entry.setFactor(resolved.factor());
        entry.setMealGroup(mealGroup);
        entry.setTime(time);
        entry.setPosition(nextPosition(day, mealGroup));
        entry.setMatchMethod(method);
        entry.setPlanned(planned || isAhead(day));
        entry.setNotFromStock(!fromStock);
        DiaryEntry saved = save(entry);
        if (!current.isShared()) {
            // the suggestion for next time; a shared food has no per-user place for it yet
            current.setLastAmount(amount);
            current.setLastPortion(portionKey);
            foodService.saveWithoutModification(current);
        }
        webhookEvents.entryAdded(saved);
        return saved;
    }

    /**
     * Saves the entry. A new entry of a stored recipe is taken from its storage ({@link BatchService#storage}). A
     * database's food the user has their own version of becomes that version; a supplement's entry
     * keeps the supplement's values as they are when it is first saved with it, so a later change of the supplement
     * leaves the day alone; any other food's entry keeps none (the food's values count). The stock follows the entry
     * ({@link StockService#follow}): a new one takes from it.
     */
    @Override
    @CommonTx
    public DiaryEntry save(DiaryEntry entry) throws Exception {
        // the food as stored (the entry's may be a proxy of a closed session; its id is known without loading it)
        Long foodId = entry.getFood() == null ? null : entry.getFood().getId();
        Food food = foodId == null ? null : foodService.find(foodId);
        if (food != null && food.isShared()) {
            Food version = foodService.versionOf(food);
            if (version != null) {
                entry.setFood(version);
                food = version;
            }
        }
        keepValues(entry, food);
        if (entry.getId() == null && entry.getBatch() == null && food != null && food.isRecipe() && !food.isShared()) {
            // a new entry of a stored recipe is taken from its storage
            entry.setBatch(batchService.storage(food));
        }
        boolean added = entry.getId() == null;
        DiaryEntry saved = super.save(entry);
        stockService.follow(saved, added);
        return saved;
    }

    /** Keeps a supplement's values in its entry when it has none of this food yet; drops them for any other food. */
    static void keepValues(DiaryEntry entry, Food food, FoodService foodService) throws Exception {
        if (food == null || food.getKind() != FoodKind.SUPPLEMENT || food.getId() == null) {
            entry.setKeptValues(null, null);
        } else if (entry.getKeptValues() == null || !food.getId().equals(entry.getKeptFood())) {
            entry.setKeptCodes(food.getId(), foodService.getAllValues(food));
        }
    }

    private void keepValues(DiaryEntry entry, Food food) throws Exception {
        keepValues(entry, food, foodService);
    }

    @Override
    @CommonTx
    public DiaryEntry change(DiaryEntry entry, double amount, String portionKey, String time) throws Exception {
        return change(entry, amount, portionKey, time, null);
    }

    @Override
    @CommonTx
    public DiaryEntry change(DiaryEntry entry, double amount, String portionKey, String time, Boolean planned)
            throws Exception {
        DiaryEntry current = own(entry);
        checkOpen(current.getDay());
        Amounts.Resolved resolved = Amounts.resolve(current.getFood(), amount, portionKey);
        current.setAmount(amount);
        current.setPortion(portionKey);
        current.setUnitLabel(resolved.unitLabel());
        current.setGrams(resolved.grams());
        current.setFactor(resolved.factor());
        current.setTime(time == null || time.isBlank() ? null : time);
        boolean before = current.isPlanned();
        if (planned != null) {
            current.setPlanned(planned || isAhead(current.getDay()));
        }
        DiaryEntry saved = save(current);
        if (before && !saved.isPlanned()) {
            stockService.follow(saved, true);
        }
        webhookEvents.entryChanged(saved);
        return saved;
    }

    /** How many days a search loads at once. */
    private static final int SEARCH_CHUNK = 62;

    @Override
    @CommonTxReadOnly
    public List<Found> search(Search search) throws Exception {
        LocalDate today = search.today() == null ? LocalDate.now() : search.today();
        int limit = search.limit() <= 0 ? 100 : search.limit();
        LocalDate first = search.from() == null ? LocalDate.of(1900, 1, 1) : search.from();
        LocalDate last = search.to() == null ? LocalDate.of(2999, 12, 31) : search.to();
        if (last.isBefore(first)) {
            throw new IllegalArgumentException("The last day is before the first");
        }
        List<LocalDate> days = findLoggedDays(first, last);
        LocalDate start = search.forward() ? (search.from() == null ? today : search.from())
                : (search.to() == null ? today : search.to());
        List<LocalDate> order = new ArrayList<>(days.stream()
                .filter(day -> search.forward() ? !day.isBefore(start) : !day.isAfter(start)).toList());
        if (!search.forward()) {
            java.util.Collections.reverse(order);
        }
        List<String> words = searchWords(search.text());
        List<MealGroup> groups = groups();
        String group = searchGroup(groups, search.mealGroup());
        List<Found> found = new ArrayList<>();
        for (int i = 0; i < order.size() && found.size() < limit; i += SEARCH_CHUNK) {
            List<LocalDate> chunk = order.subList(i, Math.min(order.size(), i + SEARCH_CHUNK));
            LocalDate low = chunk.stream().min(LocalDate::compareTo).orElseThrow();
            LocalDate high = chunk.stream().max(LocalDate::compareTo).orElseThrow();
            List<DiaryEntry> entries = new ArrayList<>(findDays(low, high));
            entries.sort(java.util.Comparator.comparing(DiaryEntry::getDay));
            if (!search.forward()) {
                java.util.Collections.reverse(entries);
            }
            for (DiaryEntry entry : entries) {
                if (found.size() >= limit) {
                    break;
                }
                if (entry.getFood() == null || !matches(entry, words)
                        || group != null && !group.equals(Objects.toString(MealGroup.resolve(groups, entry.getMealGroup()), ""))) {
                    continue;
                }
                Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
                foodService.getEntryNutrients(entry).forEach((nutrient, value) -> {
                    if (value != null) {
                        values.put(nutrient, value * entry.getFactor());
                    }
                });
                if (search.nutrient() != null) {
                    Double value = values.get(search.nutrient());
                    if (value == null || search.min() != null && value < search.min()
                            || search.max() != null && value > search.max()) {
                        continue;
                    }
                }
                found.add(new Found(entry, values));
            }
        }
        java.util.Comparator<Found> byDay = java.util.Comparator
                .comparingLong((Found f) -> Math.abs(f.entry().getDay().toEpochDay() - today.toEpochDay()))
                .thenComparing(f -> f.entry().getDay(), java.util.Comparator.reverseOrder())
                .thenComparing(f -> Objects.toString(f.entry().getTime(), ""));
        if (search.byName()) {
            java.text.Collator collator = java.text.Collator.getInstance();
            collator.setStrength(java.text.Collator.PRIMARY);
            found.sort(java.util.Comparator.<Found, String>comparing(f -> f.entry().getFood().getName(), collator)
                    .thenComparing(byDay));
        } else {
            found.sort(byDay);
        }
        return found;
    }

    /** The words of a search's text, lower case, without diacritics. */
    private static List<String> searchWords(String text) {
        return com.github.enerccio.nomd.domain.repository.FoodTextQuery.words(text);
    }

    /** Whether every word is in the entry's food name, its brand or its group of foods' name. */
    private static boolean matches(DiaryEntry entry, List<String> words) {
        if (words.isEmpty()) {
            return true;
        }
        Food food = entry.getFood();
        String text = String.join(" ", searchWords(food.getName() + " " + Objects.toString(food.getBrand(), "") + " "
                + Objects.toString(entry.getBundleName(), "")));
        for (String word : words) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    /** The key of the group searched: "" for Other, {@code null} for any group. */
    private static String searchGroup(List<MealGroup> groups, String text) {
        if (text == null) {
            return null;
        }
        if (text.isBlank() || text.trim().equalsIgnoreCase("other")) {
            return "";
        }
        String key = MealGroup.resolve(groups, text);
        if (key == null) {
            throw new IllegalArgumentException("No meal group " + text);
        }
        return key;
    }

    @Override
    @CommonTx
    public List<DiaryEntry> replaceFood(List<DiaryEntry> entries, Food food) throws Exception {
        Food current = food == null ? null : foodService.find(foodService.cache(food));
        if (current == null || !(current.isShared() || current.getOwner().getId().equals(currentUser.getId()))) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        Food version = foodService.versionOf(current);
        if (version != null) {
            current = version;
        }
        // every entry is checked before any is changed
        List<DiaryEntry> owned = new ArrayList<>();
        List<Object[]> amounts = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            DiaryEntry own = own(entry);
            checkOpen(own.getDay());
            owned.add(own);
            amounts.add(keptAmount(own, current));
        }
        List<DiaryEntry> saved = new ArrayList<>();
        for (int i = 0; i < owned.size(); i++) {
            DiaryEntry entry = owned.get(i);
            double amount = (Double) amounts.get(i)[0];
            String portion = (String) amounts.get(i)[1];
            Amounts.Resolved resolved = Amounts.resolve(current, amount, portion);
            entry.setFood(current);
            entry.setAmount(amount);
            entry.setPortion(portion);
            entry.setUnitLabel(resolved.unitLabel());
            entry.setGrams(resolved.grams());
            entry.setFactor(resolved.factor());
            entry.setMatchMethod(MatchMethod.MANUAL);
            // a stored recipe's entry is taken from its storage; another food's from none
            entry.setBatch(current.isRecipe() && !current.isShared() ? batchService.storage(current) : null);
            DiaryEntry done = save(entry);
            stockService.follow(done, true);
            webhookEvents.entryChanged(done);
            saved.add(done);
        }
        return saved;
    }

    /** The amount and portion of the new food that weigh what the entry weighs (see {@link #replaceFood}). */
    private static Object[] keptAmount(DiaryEntry entry, Food food) {
        Double grams = entry.getGrams();
        String name = entry.getFood() == null ? "the entry" : entry.getFood().getName();
        if (grams != null && entry.getPortion() != null && entry.getAmount() != null) {
            com.github.enerccio.nomd.domain.model.Portion same = food.getPortion(entry.getPortion());
            if (same != null) {
                try {
                    Double weight = Amounts.resolve(food, entry.getAmount(), entry.getPortion()).grams();
                    if (weight != null && Math.abs(weight - grams) <= Math.max(0.01, grams * 0.005)) {
                        return new Object[]{entry.getAmount(), entry.getPortion()};
                    }
                } catch (IllegalArgumentException e) {
                    // in grams then
                }
            }
        }
        if (food.isPerUnit()) {
            if (grams != null && food.getUnitGrams() != null && food.getUnitGrams() > 0) {
                return new Object[]{grams / food.getUnitGrams(), null};
            }
            if (grams == null && entry.getFood() != null && entry.getFood().isPerUnit() && entry.getFactor() > 0) {
                return new Object[]{entry.getFactor(), null};
            }
            throw new IllegalArgumentException(food.getName() + " is taken by the unit and does not say what one "
                    + "weighs, so the weight of " + name + " cannot be kept");
        }
        if (grams == null) {
            throw new IllegalArgumentException(name + " has no weight to keep");
        }
        return new Object[]{grams, null};
    }

    @Override
    @CommonTx
    public DiaryEntry eaten(DiaryEntry entry) throws Exception {
        DiaryEntry current = own(entry);
        checkOpen(current.getDay());
        if (isAhead(current.getDay())) {
            throw new IllegalArgumentException("The day " + current.getDay() + " has not come yet");
        }
        if (!current.isPlanned()) {
            return current;
        }
        current.setPlanned(false);
        LocalDateTime now = LocalDateTime.now();
        if (setting().dayOf(now).equals(current.getDay())) {
            current.setTime(now.toLocalTime().withSecond(0).withNano(0).toString());
        }
        DiaryEntry saved = save(current);
        stockService.follow(saved, true);
        webhookEvents.entryChanged(saved);
        return saved;
    }

    @Override
    @CommonTx
    public void convertPlanned(LocalDate day) throws Exception {
        for (DiaryEntry entry : findDay(day)) {
            if (entry.isPlanned()) {
                entry.setPlanned(false);
                DiaryEntry saved = save(entry);
                stockService.follow(saved, true);
                webhookEvents.entryChanged(saved);
            }
        }
    }

    @Override
    @CommonTxReadOnly
    public boolean isAhead(LocalDate day) throws Exception {
        return day.isAfter(setting().dayOf(LocalDateTime.now()));
    }

    private UserSetting setting() throws Exception {
        return settingService.getOrCreate(UserSetting.class);
    }

    @Override
    @CommonTx
    public void remove(List<DiaryEntry> entries) throws Exception {
        List<DiaryEntry> current = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            DiaryEntry own = own(entry);
            checkOpen(own.getDay());
            current.add(own);
        }
        Set<Meal> meals = new LinkedHashSet<>();
        for (DiaryEntry entry : current) {
            delete(entry, false);
            webhookEvents.entryDeleted(entry);
            if (entry.getBundle() != null) {
                meals.add(new Meal(entry.getDay(), resolvedGroup(entry)));
            }
        }
        for (Meal meal : meals) {
            tidy(meal.day(), meal.group());
        }
    }

    @Override
    @CommonTx
    public void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered) throws Exception {
        arrange(day, mealGroup, ordered, null, List.of());
    }

    @Override
    @CommonTx
    public void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered, String bundle,
                        List<DiaryEntry> joining) throws Exception {
        checkOpen(day);
        Set<String> joiningIds = new HashSet<>();
        String bundleName = null;
        if (bundle != null && joining != null && !joining.isEmpty()) {
            List<DiaryEntry> members = bundleEntries(day, bundle);
            bundleName = members.getFirst().getBundleName();
            joining.forEach(entry -> joiningIds.add(entry.getUuid()));
            Set<String> listed = new HashSet<>();
            ordered.forEach(entry -> listed.add(entry.getUuid()));
            if (!listed.containsAll(joiningIds)) {
                throw new IllegalArgumentException("The entries joining the group are not among those arranged");
            }
            String target = MealGroup.resolve(groups(), mealGroup);
            for (DiaryEntry member : members) {
                if (!listed.contains(member.getUuid()) && !Objects.equals(resolvedGroup(member), target)) {
                    throw new IllegalArgumentException("The group is not in that meal");
                }
            }
        }
        List<DiaryEntry> currents = new ArrayList<>();
        for (DiaryEntry entry : ordered) {
            DiaryEntry current = own(entry);
            if (!current.getDay().equals(day)) {
                throw new IllegalArgumentException("Not an entry of " + day);
            }
            currents.add(current);
        }
        Set<Long> moving = new HashSet<>();
        currents.forEach(current -> moving.add(current.getId()));
        String target = MealGroup.resolve(groups(), mealGroup);
        Set<String> left = new LinkedHashSet<>();
        int position = 0;
        for (DiaryEntry current : currents) {
            String from = resolvedGroup(current);
            if (joiningIds.contains(current.getUuid())) {
                if (current.getStack() != null) {
                    throw new IllegalArgumentException("An entry of a supplement stack is not grouped");
                }
                if (current.getBundle() != null && !current.getBundle().equals(bundle)) {
                    left.add(from == null ? "" : from);
                }
                current.setBundle(bundle);
                current.setBundleName(bundleName);
            } else if (!Objects.equals(from, target)) {
                left.add(from == null ? "" : from);
                // into another meal a group goes whole, else the entry leaves it
                if (current.getBundle() != null && !wholeBundle(day, current.getBundle(), moving)) {
                    current.setBundle(null);
                    current.setBundleName(null);
                }
            }
            boolean moved = !Objects.equals(current.getMealGroup(), mealGroup);
            current.setMealGroup(mealGroup);
            current.setPosition(position++);
            DiaryEntry saved = save(current);
            if (moved) {
                webhookEvents.entryChanged(saved);
            }
        }
        tidy(day, target);
        for (String group : left) {
            tidy(day, group.isEmpty() ? null : group);
        }
    }

    /** Whether every entry of the day's group of foods is among the ids. */
    private boolean wholeBundle(LocalDate day, String bundle, Set<Long> ids) throws Exception {
        for (DiaryEntry entry : findDay(day)) {
            if (bundle.equals(entry.getBundle()) && !ids.contains(entry.getId())) {
                return false;
            }
        }
        return true;
    }

    @Override
    @CommonTx
    public String bundle(List<DiaryEntry> entries, String name) throws Exception {
        List<DiaryEntry> chosen = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            DiaryEntry own = own(entry);
            if (chosen.stream().noneMatch(other -> other.getId().equals(own.getId()))) {
                chosen.add(own);
            }
        }
        if (chosen.isEmpty()) {
            throw new IllegalArgumentException("No entries to group");
        }
        LocalDate day = chosen.getFirst().getDay();
        checkOpen(day);
        String meal = resolvedGroup(chosen.getFirst());
        Set<Long> members = new HashSet<>();
        Set<String> joined = new HashSet<>();
        for (DiaryEntry entry : chosen) {
            if (!entry.getDay().equals(day) || !Objects.equals(resolvedGroup(entry), meal)) {
                throw new IllegalArgumentException("A group is of entries of one day and meal");
            }
            if (entry.getStack() != null) {
                throw new IllegalArgumentException("An entry of a supplement stack is not grouped");
            }
            members.add(entry.getId());
            if (entry.getBundle() != null) {
                joined.add(entry.getBundle());
            }
        }
        List<DiaryEntry> mealEntries = groupEntries(day, meal);
        String joinedName = null;
        for (DiaryEntry entry : mealEntries) {
            if (entry.getBundle() != null && joined.contains(entry.getBundle())) {
                members.add(entry.getId());
                if (joinedName == null && entry.getBundleName() != null) {
                    joinedName = entry.getBundleName();
                }
            }
        }
        if (members.size() < 2) {
            throw new IllegalArgumentException("A group needs two entries");
        }
        String key = UUID.randomUUID().toString();
        String finalName = name == null || name.isBlank() ? joinedName : name.strip();
        List<DiaryEntry> together = mealEntries.stream().filter(entry -> members.contains(entry.getId())).toList();
        List<DiaryEntry> order = new ArrayList<>();
        boolean placed = false;
        for (DiaryEntry entry : mealEntries) {
            if (!members.contains(entry.getId())) {
                order.add(entry);
            } else if (!placed) {
                order.addAll(together);
                placed = true;
            }
        }
        for (DiaryEntry entry : together) {
            entry.setBundle(key);
            entry.setBundleName(finalName);
        }
        renumber(order, new HashSet<>(together));
        return key;
    }

    @Override
    @CommonTx
    public void renameBundle(LocalDate day, String bundle, String name) throws Exception {
        checkOpen(day);
        List<DiaryEntry> members = bundleEntries(day, bundle);
        for (DiaryEntry entry : members) {
            entry.setBundleName(name == null || name.isBlank() ? null : name.strip());
            save(entry);
        }
    }

    @Override
    @CommonTx
    public void unbundle(List<DiaryEntry> entries) throws Exception {
        Set<Meal> meals = new LinkedHashSet<>();
        for (DiaryEntry entry : entries) {
            DiaryEntry own = own(entry);
            checkOpen(own.getDay());
            if (own.getBundle() != null) {
                own.setBundle(null);
                own.setBundleName(null);
                save(own);
                meals.add(new Meal(own.getDay(), resolvedGroup(own)));
            }
        }
        for (Meal meal : meals) {
            tidy(meal.day(), meal.group());
        }
    }

    @Override
    @CommonTx
    public void disband(LocalDate day, String bundle) throws Exception {
        checkOpen(day);
        List<DiaryEntry> members = bundleEntries(day, bundle);
        for (DiaryEntry entry : members) {
            entry.setBundle(null);
            entry.setBundleName(null);
            save(entry);
        }
    }

    /** The entries of the day's group of foods; none is an error. */
    private List<DiaryEntry> bundleEntries(LocalDate day, String bundle) throws Exception {
        List<DiaryEntry> members = new ArrayList<>();
        for (DiaryEntry entry : findDay(day)) {
            if (bundle != null && bundle.equals(entry.getBundle())) {
                members.add(entry);
            }
        }
        if (members.isEmpty()) {
            throw new IllegalArgumentException("No group " + bundle + " on " + day);
        }
        return members;
    }

    /** A meal of a day: the day and the key of its group ({@code null}: Other). */
    private record Meal(LocalDate day, String group) {
    }

    /**
     * Keeps the meal's groups of foods whole: a group left with one entry (or an entry of a stack) is no group, and the
     * entries of a group stand together at the place of its first one.
     */
    private void tidy(LocalDate day, String meal) throws Exception {
        List<DiaryEntry> entries = groupEntries(day, meal);
        Map<String, List<DiaryEntry>> byBundle = new LinkedHashMap<>();
        Set<DiaryEntry> changed = new HashSet<>();
        for (DiaryEntry entry : entries) {
            if (entry.getBundle() != null && entry.getStack() != null) {
                entry.setBundle(null);
                entry.setBundleName(null);
                changed.add(entry);
            }
            if (entry.getBundle() != null) {
                byBundle.computeIfAbsent(entry.getBundle(), key -> new ArrayList<>()).add(entry);
            }
        }
        for (List<DiaryEntry> members : byBundle.values()) {
            if (members.size() < 2) {
                members.forEach(entry -> {
                    entry.setBundle(null);
                    entry.setBundleName(null);
                    changed.add(entry);
                });
            }
        }
        List<DiaryEntry> order = new ArrayList<>();
        Set<String> placed = new HashSet<>();
        for (DiaryEntry entry : entries) {
            if (entry.getBundle() == null) {
                order.add(entry);
            } else if (placed.add(entry.getBundle())) {
                order.addAll(byBundle.get(entry.getBundle()));
            }
        }
        renumber(order, changed);
    }

    /** Gives the entries their places in this order; saves those whose place changed and the changed ones. */
    private void renumber(List<DiaryEntry> order, Set<DiaryEntry> changed) throws Exception {
        int position = 0;
        for (DiaryEntry entry : order) {
            int place = position++;
            if (changed.contains(entry) || entry.getPosition() == null || entry.getPosition() != place) {
                entry.setPosition(place);
                save(entry);
            }
        }
    }


    @Override
    @CommonTx
    public List<DiaryEntry> copy(List<DiaryEntry> entries, LocalDate day, String mealGroup) throws Exception {
        return copy(entries, day, mealGroup, false);
    }

    @Override
    @CommonTx
    public List<DiaryEntry> copy(List<DiaryEntry> entries, LocalDate day, String mealGroup, boolean planned)
            throws Exception {
        checkOpen(day);
        int position = nextPosition(day, mealGroup);
        List<DiaryEntry> copies = new ArrayList<>();
        List<DiaryEntry> sources = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            sources.add(own(entry));
        }
        // a group copied (two or more of its entries) is a new group of the copies
        Map<String, Integer> copiedOf = new HashMap<>();
        sources.forEach(source -> {
            if (source.getBundle() != null) {
                copiedOf.merge(source.getBundle(), 1, Integer::sum);
            }
        });
        Map<String, String> newKeys = new HashMap<>();
        for (DiaryEntry source : sources) {
            DiaryEntry copy = new DiaryEntry();
            copy.setDay(day);
            copy.setFood(source.getFood());
            copy.setAmount(source.getAmount());
            copy.setPortion(source.getPortion());
            copy.setUnitLabel(source.getUnitLabel());
            copy.setGrams(source.getGrams());
            copy.setFactor(source.getFactor());
            copy.setTime(source.getTime());
            copy.setMealGroup(mealGroup);
            copy.setPosition(position++);
            copy.setMatchMethod(MatchMethod.MANUAL);
            copy.setNotFromStock(source.isNotFromStock());
            if (source.getBundle() != null && copiedOf.get(source.getBundle()) >= 2) {
                copy.setBundle(newKeys.computeIfAbsent(source.getBundle(), key -> UUID.randomUUID().toString()));
                copy.setBundleName(source.getBundleName());
            }
            // a copy ahead is a plan, a plan copied to today stays one; into a day before today it is eaten there
            copy.setPlanned(planned || isAhead(day)
                    || source.isPlanned() && !day.isBefore(setting().dayOf(LocalDateTime.now())));
            DiaryEntry saved = save(copy);
            copies.add(saved);
            webhookEvents.entryAdded(saved);
        }
        if (!newKeys.isEmpty()) {
            tidy(day, MealGroup.resolve(groups(), mealGroup));
        }
        return copies;
    }

    @Override
    @CommonTx
    public List<DiaryEntry> breakDown(DiaryEntry recipeEntry) throws Exception {
        DiaryEntry entry = own(recipeEntry);
        LocalDate day = entry.getDay();
        checkOpen(day);
        Food recipe = entry.getFood();
        Double weight = recipe.getFinalWeight();
        if (!recipe.isRecipe() || entry.getGrams() == null || weight == null || weight <= 0) {
            throw new IllegalArgumentException("Not a recipe's entry by weight");
        }
        double share = entry.getGrams() / weight;
        String group = resolvedGroup(entry);
        List<DiaryEntry> parts = new ArrayList<>();
        for (RecipeIngredient ingredient : foodService.getIngredients(recipe)) {
            Food food = ingredient.getFood();
            Double amount = ingredient.getAmount() != null ? ingredient.getAmount() * share
                    : ingredient.getGrams() == null ? null : ingredient.getGrams() * share;
            if (amount == null || amount <= 0) {
                continue;
            }
            String portion = ingredient.getAmount() != null ? ingredient.getPortion() : null;
            Amounts.Resolved resolved = Amounts.resolve(food, amount, portion);
            DiaryEntry part = new DiaryEntry();
            part.setDay(day);
            part.setFood(food);
            part.setAmount(amount);
            part.setPortion(portion);
            part.setUnitLabel(resolved.unitLabel());
            part.setGrams(resolved.grams());
            part.setFactor(resolved.factor());
            part.setTime(entry.getTime());
            part.setMealGroup(group);
            part.setMatchMethod(MatchMethod.MANUAL);
            part.setPlanned(entry.isPlanned());
            part.setBundle(entry.getBundle());
            part.setBundleName(entry.getBundleName());
            // the recipe was cooked before: its ingredients left the shelf then
            part.setNotFromStock(true);
            parts.add(save(part));
        }
        // the ingredients take the recipe's place in its group
        List<DiaryEntry> ordered = new ArrayList<>();
        for (DiaryEntry other : groupEntries(day, group)) {
            if (other.getId().equals(entry.getId())) {
                ordered.addAll(parts);
            } else if (parts.stream().noneMatch(part -> part.getId().equals(other.getId()))) {
                ordered.add(other);
            }
        }
        delete(entry, false);
        webhookEvents.entryDeleted(entry);
        for (DiaryEntry part : parts) {
            webhookEvents.entryAdded(part);
        }
        int position = 0;
        for (DiaryEntry other : ordered) {
            other.setMealGroup(group);
            other.setPosition(position++);
            save(other);
        }
        if (entry.getBundle() != null) {
            tidy(day, group);
        }
        return parts;
    }

    @Override
    @CommonTxReadOnly
    public boolean isCompleted(LocalDate day) throws Exception {
        DiaryDay row = diaryDayService.findDay(day);
        return row != null && row.isCompleted();
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryEntry> findDay(LocalDate day) throws Exception {
        return findDays(day, day);
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryEntry> findDays(LocalDate from, LocalDate to) throws Exception {
        List<DiaryEntry> entries = getRepository().findByDays(currentUser, trackingStart.clamp(from), to);
        for (DiaryEntry entry : entries) {
            // the diary shows the food after the session is gone
            entry.setFood((Food) Hibernate.unproxy(entry.getFood()));
        }
        return entries;
    }

    @Override
    @CommonTxReadOnly
    public List<LocalDate> findLoggedDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findLoggedDays(currentUser, trackingStart.clamp(from), to);
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> totals(LocalDate from, LocalDate to) throws Exception {
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        for (Map.Entry<String, Double> sum : getRepository().sumNutrients(currentUser, trackingStart.clamp(from), to).entrySet()) {
            Nutrient nutrient = Nutrient.ofCode(sum.getKey());
            if (nutrient != null) {
                totals.put(nutrient, sum.getValue());
            }
        }
        return totals;
    }

    /** The user's own entry as stored now, never one of another user's. */
    private DiaryEntry own(DiaryEntry entry) throws Exception {
        DiaryEntry current = entry == null || entry.getUuid() == null ? null : findForUser(entry.getUuid());
        if (current == null || current.isDeleted()) {
            throw new IllegalArgumentException("Not an entry of the user");
        }
        return current;
    }

    private void checkOpen(LocalDate day) throws Exception {
        trackingStart.checkOpen(day);
        if (isCompleted(day)) {
            throw new DayCompletedException(day);
        }
    }

    private List<MealGroup> groups() throws Exception {
        return settingService.findOrBlank(UserSetting.class, currentUser).getMealGroups();
    }

    /** The key of the entry's group, {@code null} for Other. */
    private String resolvedGroup(DiaryEntry entry) throws Exception {
        return MealGroup.resolve(groups(), entry.getMealGroup());
    }

    /** The entries of the group of the day in their order. */
    private List<DiaryEntry> groupEntries(LocalDate day, String group) throws Exception {
        List<MealGroup> groups = groups();
        String key = MealGroup.resolve(groups, group);
        List<DiaryEntry> entries = new ArrayList<>();
        for (DiaryEntry entry : findDay(day)) {
            if (Objects.equals(MealGroup.resolve(groups, entry.getMealGroup()), key)) {
                entries.add(entry);
            }
        }
        return DiaryOrder.sort(entries);
    }

    private int nextPosition(LocalDate day, String group) throws Exception {
        int next = 0;
        for (DiaryEntry entry : groupEntries(day, group)) {
            next = Math.max(next, (entry.getPosition() == null ? 0 : entry.getPosition()) + 1);
        }
        return next;
    }
}
