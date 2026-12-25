package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.google.gson.Gson;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Something eaten: a food on a day, with the amount as entered and resolved. {@code factor} is what the food's
 * {@link FoodNutrient} values are multiplied by (grams / 100 for a food or recipe, units for a supplement), so the
 * totals of a day are {@code SUM(n.amount * e.factor)}.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "diary_entries")
public class DiaryEntry extends ExtendableEntity {

    /** The user's day, ISO ({@link DayKeys}). */
    @Column(nullable = false, length = 10)
    private String day;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id", nullable = false)
    private Food food;

    /** Grams eaten; {@code null} for a supplement. */
    @Column
    private Double grams;

    @Column(nullable = false)
    private double factor;

    /**
     * A supplement's values as they were when it was logged (JSON {@code {"food": id, "values": {code: amount}}}), so a
     * later change of the supplement leaves the day alone; {@code null}: the food's values count (every other food).
     */
    @Column(columnDefinition = "clob")
    private String keptValues;

    /** The batch the food was taken from, which then weighs less. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    @CleanupReference(Policy.WEAK)
    private Batch batch;

    /** {@code HH:mm}, optional. */
    @ExtendedAttribute
    @Transient
    private String time;

    /** The group (Breakfast, Lunch, Dinner, Snacks or the user's own). */
    @ExtendedAttribute
    @Transient
    private String mealGroup;

    /** Its place in its group, set when the user orders the group; {@code null} ones follow in the order logged. */
    @ExtendedAttribute
    @Transient
    private Integer position;

    /** As entered: the amount, in {@link #portion} or grams (units for a supplement). */
    @ExtendedAttribute
    @Transient
    private Double amount;

    @ExtendedAttribute
    @Transient
    private String portion;

    /** The portion's name when it was logged, shown even if the food's portion changes later. */
    @ExtendedAttribute
    @Transient
    private String unitLabel;

    /** The words it was logged from ("two eggs"), when logged by language. */
    @ExtendedAttribute
    @Transient
    private String phrase;

    @ExtendedAttribute
    @Transient
    private MatchMethod matchMethod;

    /** The food's name in the program the entry was imported from. */
    @ExtendedAttribute
    @Transient
    private String originName;

    /** The food's id in the program the entry was imported from, when it had one. */
    @ExtendedAttribute
    @Transient
    private String originId;

    /**
     * Planned, not eaten yet: logged ahead (on a later day always), counted in the day's totals as the plan; it becomes
     * an ordinary entry when the user marks it eaten or finishes the day.
     */
    @ExtendedAttribute
    @Transient
    private Boolean planned;

    /** The id of the supplement stack whose taking logged the entry, {@code null} for an entry logged on its own. */
    @ExtendedAttribute
    @Transient
    private Long stack;

    /**
     * The key of the user's group of foods in the meal the entry is in ("salad": vegetables and a sauce), which the diary
     * shows and moves as one; {@code null}: not in one. A group has at least two entries, all of one day and meal.
     */
    @ExtendedAttribute
    @Transient
    private String bundle;

    /** The name the user gave the group (every entry of the group holds it), {@code null} for none. */
    @ExtendedAttribute
    @Transient
    private String bundleName;

    /**
     * The user said the food did not come from the inventory (eaten out): nothing is taken off it. {@code null}: a new
     * entry of a food in stock takes it off.
     */
    @ExtendedAttribute
    @Transient
    private Boolean notFromStock;

    private static final class Kept {
        Long food;
        Map<String, Double> values;

        Kept(Long food, Map<String, Double> values) {
            this.food = food;
            this.values = values;
        }
    }

    private static final Gson GSON = new Gson();

    /** The values kept when the entry was logged (per 100 g, per unit for a supplement), {@code null} when none are. */
    public Map<Nutrient, Double> getKeptValues() {
        Kept kept = kept();
        if (kept == null || kept.values == null) {
            return null;
        }
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        kept.values.forEach((code, amount) -> {
            Nutrient nutrient = Nutrient.ofCode(code);
            if (nutrient != null && amount != null) {
                values.put(nutrient, amount);
            }
        });
        return values;
    }

    /** The id of the food whose values are kept, {@code null} when none are. */
    public Long getKeptFood() {
        Kept kept = kept();
        return kept == null ? null : kept.food;
    }

    /** The values kept when the entry was logged by their codes, own nutrients' too; {@code null} when none are. */
    public Map<String, Double> getKeptCodes() {
        Kept kept = kept();
        return kept == null || kept.values == null ? null : new TreeMap<>(kept.values);
    }

    /** Keeps values by their codes ({@code null}: none). */
    public void setKeptCodes(Long food, Map<String, Double> values) {
        keptValues = values == null ? null : GSON.toJson(new Kept(food, new TreeMap<>(values)));
    }

    /** Keeps the food's values in the entry ({@code null}: none, the food's own count). */
    public void setKeptValues(Long food, Map<Nutrient, Double> values) {
        if (values == null) {
            keptValues = null;
            return;
        }
        Map<String, Double> codes = new TreeMap<>();
        values.forEach((nutrient, amount) -> {
            if (nutrient != null && amount != null) {
                codes.put(nutrient.getCode(), amount);
            }
        });
        keptValues = GSON.toJson(new Kept(food, codes));
    }

    private Kept kept() {
        return keptValues == null || keptValues.isBlank() ? null : GSON.fromJson(keptValues, Kept.class);
    }

    public boolean isPlanned() {
        return Boolean.TRUE.equals(planned);
    }

    public void setPlanned(boolean planned) {
        this.planned = planned ? Boolean.TRUE : null;
    }

    public String getBundle() {
        return bundle;
    }

    public void setBundle(String bundle) {
        this.bundle = bundle;
    }

    public String getBundleName() {
        return bundleName;
    }

    public void setBundleName(String bundleName) {
        this.bundleName = bundleName;
    }

    public Long getStack() {
        return stack;
    }

    public void setStack(Long stack) {
        this.stack = stack;
    }

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
    }

    public Double getGrams() {
        return grams;
    }

    public void setGrams(Double grams) {
        this.grams = grams;
    }

    public double getFactor() {
        return factor;
    }

    public void setFactor(double factor) {
        this.factor = factor;
    }

    public Batch getBatch() {
        return batch;
    }

    public void setBatch(Batch batch) {
        this.batch = batch;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getMealGroup() {
        return mealGroup;
    }

    public void setMealGroup(String mealGroup) {
        this.mealGroup = mealGroup;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public Double getAmount() {
        return amount;
    }

    public void setAmount(Double amount) {
        this.amount = amount;
    }

    public String getPortion() {
        return portion;
    }

    public void setPortion(String portion) {
        this.portion = portion;
    }

    public String getUnitLabel() {
        return unitLabel;
    }

    public void setUnitLabel(String unitLabel) {
        this.unitLabel = unitLabel;
    }

    public String getPhrase() {
        return phrase;
    }

    public void setPhrase(String phrase) {
        this.phrase = phrase;
    }

    public MatchMethod getMatchMethod() {
        return matchMethod;
    }

    public void setMatchMethod(MatchMethod matchMethod) {
        this.matchMethod = matchMethod;
    }

    public String getOriginName() {
        return originName;
    }

    public void setOriginName(String originName) {
        this.originName = originName;
    }

    public String getOriginId() {
        return originId;
    }

    public void setOriginId(String originId) {
        this.originId = originId;
    }

    public boolean isNotFromStock() {
        return Boolean.TRUE.equals(notFromStock);
    }

    public void setNotFromStock(boolean notFromStock) {
        this.notFromStock = notFromStock ? Boolean.TRUE : null;
    }
}
