package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;

/**
 * An ingredient of a recipe: a food and how much of it, as entered ({@code amount} of a portion, or grams) and resolved
 * to grams (or units for a supplement). The ingredient's food is a strong reference: a food used in a recipe can't be
 * purged.
 */
@Entity
@Table(name = "recipe_ingredients")
public class RecipeIngredient extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Food recipe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id", nullable = false)
    private Food food;

    /** The amount as entered, in {@link #portion} or grams. */
    @ExtendedAttribute
    @Transient
    private Double amount;

    /** The key of the food's portion the amount is in, {@code null} for grams. */
    @ExtendedAttribute
    @Transient
    private String portion;

    /** The amount in grams (units for a supplement). */
    @ExtendedAttribute
    @Transient
    private Double grams;

    /** Order in the recipe. */
    @ExtendedAttribute
    @Transient
    private Integer position;

    @ExtendedAttribute
    @Transient
    private String note;

    /**
     * The recipe's frying oil: its grams are what the food took in, worked out from the recipe's frying weights
     * ({@link Food#fryingUptake()}), not entered.
     */
    @ExtendedAttribute
    @Transient
    private Boolean frying;

    public Food getRecipe() {
        return recipe;
    }

    public void setRecipe(Food recipe) {
        this.recipe = recipe;
    }

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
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

    public Double getGrams() {
        return grams;
    }

    public void setGrams(Double grams) {
        this.grams = grams;
    }

    public int getPosition() {
        return position == null ? 0 : position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public boolean isFrying() {
        return Boolean.TRUE.equals(frying);
    }

    public void setFrying(boolean frying) {
        this.frying = frying ? Boolean.TRUE : null;
    }
}
