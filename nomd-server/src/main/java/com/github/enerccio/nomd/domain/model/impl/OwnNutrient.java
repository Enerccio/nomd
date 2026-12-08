package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A nutrient a user tracks for themselves, beyond the catalog ({@code Nutrient}): hyaluronic acid, collagen. Its values
 * are rows of {@link FoodNutrient} with its {@link #getCode() code} on the user's own foods, so the day sums count it as
 * any other; its targets are its own. Nobody else sees it.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "own_nutrients")
public class OwnNutrient extends ExtendableEntity {

    /** The start of every own nutrient's code; no code of the catalog starts with it. */
    public static final String PREFIX = "own_";

    @Column(nullable = false, length = 32)
    private String code;

    @ExtendedAttribute
    @Transient
    private String name;

    @ExtendedAttribute
    @Transient
    private NutrientUnit unit;

    @ExtendedAttribute
    @Transient
    private Double minimum;

    @ExtendedAttribute
    @Transient
    private Double maximum;

    @ExtendedAttribute
    @Transient
    private Double upperLimit;

    /** Whether the code is one of an own nutrient (of anyone). */
    public static boolean isOwnCode(String code) {
        return code != null && code.startsWith(PREFIX);
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** The unit its values are stored in: g, mg, µg or IU. */
    public NutrientUnit getUnit() {
        return unit == null ? NutrientUnit.MG : unit;
    }

    public void setUnit(NutrientUnit unit) {
        this.unit = unit;
    }

    public Double getMinimum() {
        return minimum;
    }

    public void setMinimum(Double minimum) {
        this.minimum = minimum;
    }

    public Double getMaximum() {
        return maximum;
    }

    public void setMaximum(Double maximum) {
        this.maximum = maximum;
    }

    public Double getUpperLimit() {
        return upperLimit;
    }

    public void setUpperLimit(Double upperLimit) {
        this.upperLimit = upperLimit;
    }
}
