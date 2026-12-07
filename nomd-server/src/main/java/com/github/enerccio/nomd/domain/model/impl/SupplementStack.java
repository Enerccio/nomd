package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.model.JsonLists;
import jakarta.persistence.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A supplement stack: supplements (or any foods) with their doses, taken together on a schedule (every day or some days
 * of the week, at a time), logged with one tap or by itself. Taking it logs a diary entry of each item, marked with the
 * stack ({@link DiaryEntry#getStack()}); the diary shows the stacks planned for a day and whether they were taken.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "supplement_stacks")
public class SupplementStack extends ExtendableEntity {

    /** An item of the stack: a food's id with the amount (units of a supplement, a number of portions, or grams). */
    public record Item(Long food, Double amount, String portion) {
    }

    @Fulltextable
    @Column(nullable = false)
    private String name;

    /** JSON list of {@link Item}. */
    @ExtendedAttribute
    @Transient
    private String items;

    /** The days of the week it is taken on (comma separated, as {@link DayOfWeek}), {@code null} for every day. */
    @ExtendedAttribute
    @Transient
    private String days;

    /** When it is taken ({@code HH:mm}), the time of its entries; {@code null} for none. */
    @ExtendedAttribute
    @Transient
    private String time;

    /** Whether the diary logs it by itself on the days it is planned (the user may still untick it). */
    @ExtendedAttribute
    @Transient
    private Boolean autoLog;

    /** The first day it is planned (ISO), {@code null} for always. */
    @ExtendedAttribute
    @Transient
    private String activeFrom;

    /** The last day it is planned (ISO), {@code null} for no end. */
    @ExtendedAttribute
    @Transient
    private String activeTo;

    /** Its place among the user's stacks. */
    @ExtendedAttribute
    @Transient
    private Integer position;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** The items in their order, never {@code null}. */
    public List<Item> getItems() {
        return JsonLists.read(items, Item.class);
    }

    public void setItems(List<Item> list) {
        this.items = JsonLists.write(list);
    }

    /** The days of the week it is planned on; all of them for every day. */
    public Set<DayOfWeek> getDays() {
        Set<DayOfWeek> set = EnumSet.noneOf(DayOfWeek.class);
        if (days != null) {
            for (String day : days.split(",")) {
                if (!day.isBlank()) {
                    set.add(DayOfWeek.valueOf(day.strip().toUpperCase(Locale.ROOT)));
                }
            }
        }
        return set.isEmpty() ? EnumSet.allOf(DayOfWeek.class) : set;
    }

    /** Sets the days; none or all of them is every day. */
    public void setDays(Set<DayOfWeek> set) {
        if (set == null || set.isEmpty() || set.size() == DayOfWeek.values().length) {
            this.days = null;
            return;
        }
        List<String> names = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            if (set.contains(day)) {
                names.add(day.name());
            }
        }
        this.days = String.join(",", names);
    }

    /** Whether it is taken every day. */
    public boolean isEveryDay() {
        return days == null || days.isBlank();
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public boolean isAutoLog() {
        return Boolean.TRUE.equals(autoLog);
    }

    public void setAutoLog(boolean autoLog) {
        this.autoLog = autoLog ? Boolean.TRUE : null;
    }

    public LocalDate getActiveFrom() {
        return activeFrom == null ? null : LocalDate.parse(activeFrom);
    }

    public void setActiveFrom(LocalDate day) {
        this.activeFrom = day == null ? null : day.toString();
    }

    public LocalDate getActiveTo() {
        return activeTo == null ? null : LocalDate.parse(activeTo);
    }

    public void setActiveTo(LocalDate day) {
        this.activeTo = day == null ? null : day.toString();
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    /** Whether it is planned on the day: within its dates, on one of its days of the week. */
    public boolean isPlannedOn(LocalDate day) {
        LocalDate from = getActiveFrom();
        LocalDate to = getActiveTo();
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
                && getDays().contains(day.getDayOfWeek());
    }
}
