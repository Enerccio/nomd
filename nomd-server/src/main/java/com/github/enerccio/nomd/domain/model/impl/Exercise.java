package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * Exercise on a day: what, how long and the energy it burned (a sum per day, hence a column).
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "exercises")
public class Exercise extends ExtendableEntity {

    @Column(nullable = false, length = 10)
    private String day;

    @Column(nullable = false)
    private double energy;

    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String name;

    @ExtendedAttribute
    @Transient
    private Double minutes;

    @ExtendedAttribute
    @Transient
    private String origin;

    /** The activity's code in the catalog it was logged from (the Compendium), {@code null} for an imported one. */
    @ExtendedAttribute
    @Transient
    private String activity;

    /** The activity's MET value when it was logged. */
    @ExtendedAttribute
    @Transient
    private Double met;

    /** The weight (kg) the energy was computed with, {@code null} when the energy was entered. */
    @ExtendedAttribute
    @Transient
    private Double weight;

    /** When it started, "HH:mm". */
    @ExtendedAttribute
    @Transient
    private String time;

    /** Where it is in the day's list. */
    @ExtendedAttribute
    @Transient
    private Integer position;

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    /** kcal burned. */
    public double getEnergy() {
        return energy;
    }

    public void setEnergy(double energy) {
        this.energy = energy;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getMinutes() {
        return minutes;
    }

    public void setMinutes(Double minutes) {
        this.minutes = minutes;
    }

    public String getActivity() {
        return activity;
    }

    public void setActivity(String activity) {
        this.activity = activity;
    }

    public Double getMet() {
        return met;
    }

    public void setMet(Double met) {
        this.met = met;
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }
}
