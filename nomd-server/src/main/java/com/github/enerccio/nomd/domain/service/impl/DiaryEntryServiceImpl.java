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
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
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
     * Saves the entry. A database's food the user has their own version of becomes that version; a supplement's entry
     * keeps the supplement's values as they are when it is first saved with it, so a later change of the supplement
     * leaves the day alone; any other food's entry keeps none (the food's values count).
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
        return super.save(entry);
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
        if (planned != null) {
            current.setPlanned(planned || isAhead(current.getDay()));
        }
        DiaryEntry saved = save(current);
        webhookEvents.entryChanged(saved);
        return saved;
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
        webhookEvents.entryChanged(saved);
        return saved;
    }

    @Override
    @CommonTx
    public void convertPlanned(LocalDate day) throws Exception {
        for (DiaryEntry entry : findDay(day)) {
            if (entry.isPlanned()) {
                entry.setPlanned(false);
                webhookEvents.entryChanged(save(entry));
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
        for (DiaryEntry entry : current) {
            delete(entry, false);
            webhookEvents.entryDeleted(entry);
        }
    }

    @Override
    @CommonTx
    public void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered) throws Exception {
        checkOpen(day);
        int position = 0;
        for (DiaryEntry entry : ordered) {
            DiaryEntry current = own(entry);
            if (!current.getDay().equals(day)) {
                throw new IllegalArgumentException("Not an entry of " + day);
            }
            boolean moved = !Objects.equals(current.getMealGroup(), mealGroup);
            current.setMealGroup(mealGroup);
            current.setPosition(position++);
            DiaryEntry saved = save(current);
            if (moved) {
                webhookEvents.entryChanged(saved);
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
        for (DiaryEntry entry : entries) {
            DiaryEntry source = own(entry);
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
            // a copy ahead is a plan, a plan copied to today stays one; into a day before today it is eaten there
            copy.setPlanned(planned || isAhead(day)
                    || source.isPlanned() && !day.isBefore(setting().dayOf(LocalDateTime.now())));
            DiaryEntry saved = save(copy);
            copies.add(saved);
            webhookEvents.entryAdded(saved);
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
