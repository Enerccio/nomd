package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;

/**
 * A recipe the user wants to cook: so much of it, on a day or some day. It counts nothing in the diary, that is what a planned
 * {@link DiaryEntry} does; it reserves the food it needs, which is computed and never stored. Open until it is cooked:
 * while its {@link Cooking} is there and not taken back, it is done.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "planned_recipes")
public class PlannedRecipe extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Food recipe;

    /** What it became, {@code null} while it is only planned. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cooking_id")
    @CleanupReference(Policy.WEAK)
    private Cooking cooking;

    /** The user's day, {@code null} for some day. */
    @Column(length = 10)
    private String day;

    /** The key of the phone's request, so that one sent twice counts once. */
    @Column(length = 64)
    private String clientKey;

    /** The recipe's name then; what the trash calls it, too. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** How much of the whole recipe, as it was when it was planned: counts when the recipe has the portion no more. */
    @ExtendedAttribute
    @Transient
    private Double share;

    /** So many of the recipe's portion of the key, of the whole recipe without one. */
    @ExtendedAttribute
    @Transient
    private Double amount;

    @ExtendedAttribute
    @Transient
    private String portion;

    /** Whether what it lacks is on the shopping list. */
    @ExtendedAttribute
    @Transient
    private Boolean shopping;

    public Food getRecipe() {
        return recipe;
    }

    public void setRecipe(Food recipe) {
        this.recipe = recipe;
    }

    public Cooking getCooking() {
        return cooking;
    }

    public void setCooking(Cooking cooking) {
        this.cooking = cooking;
    }

    /** Whether it is still to be cooked: a cooking taken back leaves it planned. */
    public boolean isOpen() {
        return !isDeleted() && (cooking == null || cooking.isDeleted());
    }

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    /** Whether its day is over: it reserves nothing then, until it gets another day. */
    public boolean isPast(LocalDate today) {
        return day != null && getDay().isBefore(today);
    }

    public String getClientKey() {
        return clientKey;
    }

    public void setClientKey(String clientKey) {
        this.clientKey = clientKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getShare() {
        return share;
    }

    public void setShare(Double share) {
        this.share = share;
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

    public boolean isShopping() {
        return Boolean.TRUE.equals(shopping);
    }

    public void setShopping(boolean shopping) {
        this.shopping = shopping;
    }
}
