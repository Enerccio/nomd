package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import jakarta.persistence.*;

/**
 * One nutrient value of a {@link Food}: per 100 g, or per unit for a supplement. A row, not JSON, because the totals
 * of a day are one SQL sum over the diary entries and these rows. A nutrient the food has no row for is unknown, not
 * zero. The owner is the food's.
 */
@Entity
@Table(name = "food_nutrients")
public class FoodNutrient extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Food food;

    /** {@link Nutrient#getCode()}. */
    @Column(nullable = false, length = 32)
    private String nutrient;

    @Column(nullable = false)
    private double amount;

    /** Where this value came from when it is not the food's own source ("label", "kaloricketabulky", "recipe"). */
    @ExtendedAttribute
    @Transient
    private String valueSource;

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
    }

    /** The nutrient, {@code null} for a code this version does not know. */
    public Nutrient getNutrient() {
        return Nutrient.ofCode(nutrient);
    }

    public String getNutrientCode() {
        return nutrient;
    }

    /** Sets the code: a nutrient of the catalog's, or an own nutrient's ({@code OwnNutrient}). */
    public void setNutrientCode(String code) {
        this.nutrient = code;
    }

    public void setNutrient(Nutrient nutrient) {
        this.nutrient = nutrient == null ? null : nutrient.getCode();
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }

    public String getValueSource() {
        return valueSource;
    }

    public void setValueSource(String valueSource) {
        this.valueSource = valueSource;
    }
}
