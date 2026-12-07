package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import jakarta.persistence.*;

/**
 * A user's target for one nutrient: a minimum, a maximum and the tolerable upper intake level (the day warns when food
 * and supplements together pass it). Any of them may be missing. One per nutrient and user.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "nutrient_targets")
public class NutrientTarget extends ExtendableEntity {

    @Column(nullable = false, length = 32)
    private String nutrient;

    @ExtendedAttribute
    @Transient
    private Double minimum;

    @ExtendedAttribute
    @Transient
    private Double maximum;

    @ExtendedAttribute
    @Transient
    private Double upperLimit;

    public Nutrient getNutrient() {
        return Nutrient.ofCode(nutrient);
    }

    public void setNutrient(Nutrient nutrient) {
        this.nutrient = nutrient == null ? null : nutrient.getCode();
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
