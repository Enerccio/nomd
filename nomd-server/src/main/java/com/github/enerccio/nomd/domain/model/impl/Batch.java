package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * Cooked food that is still somewhere: some of a recipe, in a piece of cookware, with how much is left. A recipe split
 * into two boxes is two batches. Logging from a batch takes its grams off; finishing or throwing it away closes it.
 */
@Entity
@Table(name = "batches")
public class Batch extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Food recipe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cookware_id")
    @CleanupReference(Policy.WEAK)
    private Cookware cookware;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BatchStatus status = BatchStatus.OPEN;

    /** Grams of food left, without the cookware. */
    @ExtendedAttribute
    @Transient
    private Double remaining;

    @ExtendedAttribute
    @Transient
    private String cookedOn;

    @ExtendedAttribute
    @Transient
    private Integer keepForDays;

    @ExtendedAttribute
    @Transient
    private String closedOn;

    public Food getRecipe() {
        return recipe;
    }

    public void setRecipe(Food recipe) {
        this.recipe = recipe;
    }

    public Cookware getCookware() {
        return cookware;
    }

    public void setCookware(Cookware cookware) {
        this.cookware = cookware;
    }

    public BatchStatus getStatus() {
        return status;
    }

    public void setStatus(BatchStatus status) {
        this.status = status;
    }

    public Double getRemaining() {
        return remaining;
    }

    public void setRemaining(Double remaining) {
        this.remaining = remaining;
    }

    public LocalDate getCookedOn() {
        return DayKeys.parse(cookedOn);
    }

    public void setCookedOn(LocalDate cookedOn) {
        this.cookedOn = DayKeys.of(cookedOn);
    }

    public Integer getKeepForDays() {
        return keepForDays;
    }

    public void setKeepForDays(Integer keepForDays) {
        this.keepForDays = keepForDays;
    }

    /** The last day it is good to eat, {@code null} when the cooked day or the keep-for is missing. */
    public LocalDate getUseBy() {
        LocalDate cooked = getCookedOn();
        return cooked == null || keepForDays == null ? null : cooked.plusDays(keepForDays);
    }

    public LocalDate getClosedOn() {
        return DayKeys.parse(closedOn);
    }

    public void setClosedOn(LocalDate closedOn) {
        this.closedOn = DayKeys.of(closedOn);
    }
}
