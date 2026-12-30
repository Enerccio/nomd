package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.SkippedMeal;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * What a day has besides its entries: whether the user marked it completed (analysis uses completed days only) and a
 * note. A day without a row is simply not completed.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "diary_days")
public class DiaryDay extends ExtendableEntity {

    @Column(nullable = false, length = 10)
    private String day;

    @Column(nullable = false)
    private boolean completed;

    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String note;

    /** The language model's evaluation of the day (Markdown), the last one asked for. */
    @ExtendedAttribute
    @Transient
    private String aiNote;

    /** When the evaluation was written, ISO date and time. */
    @ExtendedAttribute
    @Transient
    private String aiNoteAt;

    /** What the user tells the evaluator about the day (their view of it), read by every evaluation of the day. */
    @ExtendedAttribute
    @Transient
    private String opinion;

    /**
     * The country the user spent the day in when it is not the one they live in, ISO 3166-1 alpha-2; {@code null}: the
     * one of the settings.
     */
    @ExtendedAttribute
    @Transient
    private String country;

    /**
     * Whether the day has a cheat meal: what it eats over its budget is taken off the budgets of the seven days after it
     * ({@code null}: not).
     */
    @ExtendedAttribute
    @Transient
    private Boolean cheat;

    /**
     * What the user repays on the day of a cheat meal before it, kcal, on top of the day's share ({@code null}: nothing
     * more): the debt is paid off sooner.
     */
    @ExtendedAttribute
    @Transient
    private Double cheatRepay;

    /**
     * What the user moved of the finished day's unused budget to the day after it, kcal ({@code null}: nothing). It
     * counts only while the day is finished.
     */
    @ExtendedAttribute
    @Transient
    private Double savedEnergy;

    /** Whether the day is a holiday: its limit is what the user burns in a day ({@code null}: not). */
    @ExtendedAttribute
    @Transient
    private Boolean holiday;

    /** The water the user drank on the day, ml; {@code null}: none logged. */
    @ExtendedAttribute
    @Transient
    private Double water;

    /**
     * The ids of the supplement stacks the user unticked on the day (comma separated): one that logs itself does not log
     * itself again.
     */
    @ExtendedAttribute
    @Transient
    private String skippedStacks;

    /** JSON array of the meals the user skipped on the day or means to skip ({@link SkippedMeal}), {@code null}: none. */
    @ExtendedAttribute
    @Transient
    private String skippedMeals;

    /** The meals marked skipped, or planned to be, as the user marked them. */
    public java.util.List<SkippedMeal> getSkippedMeals() {
        return skippedMeals == null ? java.util.List.of() : JsonLists.read(skippedMeals, SkippedMeal.class);
    }

    public void setSkippedMeals(java.util.List<SkippedMeal> meals) {
        this.skippedMeals = meals == null || meals.isEmpty() ? null : JsonLists.write(meals);
    }

    /** The stacks the user unticked on the day. */
    public java.util.Set<Long> getSkippedStacks() {
        java.util.Set<Long> ids = new java.util.LinkedHashSet<>();
        if (skippedStacks != null) {
            for (String id : skippedStacks.split(",")) {
                if (!id.isBlank()) {
                    ids.add(Long.parseLong(id.strip()));
                }
            }
        }
        return ids;
    }

    public void setSkippedStacks(java.util.Set<Long> ids) {
        this.skippedStacks = ids == null || ids.isEmpty() ? null
                : String.join(",", ids.stream().map(String::valueOf).toList());
    }

    /** The water drunk on the day, ml (0 when none was logged). */
    public double getWater() {
        return water == null ? 0 : water;
    }

    public void setWater(double water) {
        this.water = water <= 0 ? null : water;
    }

    /** Whether the day has a cheat meal. */
    public boolean isCheat() {
        return Boolean.TRUE.equals(cheat);
    }

    public void setCheat(boolean cheat) {
        this.cheat = cheat ? Boolean.TRUE : null;
    }

    /** Whether the day is a holiday: its limit is what the user burns in a day, so they maintain. */
    public boolean isHoliday() {
        return Boolean.TRUE.equals(holiday);
    }

    public void setHoliday(boolean holiday) {
        this.holiday = holiday ? Boolean.TRUE : null;
    }

    /** What the user repays on the day of a cheat meal before it on top of the day's share, kcal (0: nothing more). */
    public double getCheatRepay() {
        return cheatRepay == null ? 0 : cheatRepay;
    }

    public void setCheatRepay(double cheatRepay) {
        this.cheatRepay = cheatRepay <= 0 ? null : cheatRepay;
    }

    /** What the user moved of the day's unused budget to the day after it, kcal (0: nothing). */
    public double getSavedEnergy() {
        return savedEnergy == null ? 0 : savedEnergy;
    }

    public void setSavedEnergy(double savedEnergy) {
        this.savedEnergy = savedEnergy <= 0 ? null : savedEnergy;
    }

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public String getNote() {
        return note;
    }

    public String getOpinion() {
        return opinion;
    }

    public void setOpinion(String opinion) {
        this.opinion = opinion;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getAiNote() {
        return aiNote;
    }

    public void setAiNote(String aiNote) {
        this.aiNote = aiNote;
    }

    public String getAiNoteAt() {
        return aiNoteAt;
    }

    public void setAiNoteAt(String aiNoteAt) {
        this.aiNoteAt = aiNoteAt;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }
}
