package com.github.enerccio.nomd.domain.model.impl;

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

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }
}
