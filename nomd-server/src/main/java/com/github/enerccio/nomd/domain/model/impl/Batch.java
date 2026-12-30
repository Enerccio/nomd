package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * Cooked food that is still somewhere: a recipe in storage (the fridge, the freezer), in a piece of cookware or none,
 * with how much is left and how long it keeps. A recipe has one open batch at a time (its storage). What is left is
 * the net weight when it was last weighed ({@link #getRemaining()}, with {@link #getWeighedAfter()}) less the diary's
 * entries taken from it since, and with what {@link Cooking}s put into it or took for another recipe; eating it up or throwing it away closes it.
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

    /** Grams of food left when it was last weighed (or stored), without the cookware. */
    @ExtendedAttribute
    @Transient
    private Double remaining;

    /** The last diary entry's id when it was weighed: the entries after it are taken off {@link #remaining}. */
    @ExtendedAttribute
    @Transient
    private Long weighedAfter;

    /** The last cooking's id when it was weighed: what the cookings after it put in or took out counts. */
    @ExtendedAttribute
    @Transient
    private Long weighedAfterCooking;

    /** Whether a cooking made it: it goes when that is taken back. */
    @ExtendedAttribute
    @Transient
    private Boolean fromCooking;

    /** Whether the recipe was never stored, only marked eaten up: it goes when the mark is taken off. */
    @ExtendedAttribute
    @Transient
    private Boolean onlyMarked;

    @ExtendedAttribute
    @Transient
    private StoragePlace place;

    /** Why it keeps as long as it does (the language model's reasoning), shown with the days. */
    @ExtendedAttribute
    @Transient
    private String keepForNote;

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

    public Long getWeighedAfter() {
        return weighedAfter;
    }

    public void setWeighedAfter(Long weighedAfter) {
        this.weighedAfter = weighedAfter;
    }

    public Long getWeighedAfterCooking() {
        return weighedAfterCooking;
    }

    public void setWeighedAfterCooking(Long weighedAfterCooking) {
        this.weighedAfterCooking = weighedAfterCooking;
    }

    public boolean isFromCooking() {
        return Boolean.TRUE.equals(fromCooking);
    }

    public void setFromCooking(boolean fromCooking) {
        this.fromCooking = fromCooking ? true : null;
    }

    public boolean isOnlyMarked() {
        return Boolean.TRUE.equals(onlyMarked);
    }

    public void setOnlyMarked(boolean onlyMarked) {
        this.onlyMarked = onlyMarked ? true : null;
    }

    public StoragePlace getPlace() {
        return place;
    }

    public void setPlace(StoragePlace place) {
        this.place = place;
    }

    public String getKeepForNote() {
        return keepForNote;
    }

    public void setKeepForNote(String keepForNote) {
        this.keepForNote = keepForNote;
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
    /** The last day it may be eaten: made on plus the days it keeps; {@code null} when either is unknown. */
    public LocalDate getUseBy() {
        LocalDate cooked = getCookedOn();
        return cooked == null || keepForDays == null ? null : cooked.plusDays(keepForDays);
    }

    /** Whether it is still there and {@code today} is after its use-by day. */
    public boolean isExpired(LocalDate today) {
        LocalDate useBy = getUseBy();
        return status == BatchStatus.OPEN && useBy != null && today.isAfter(useBy);
    }

    public LocalDate getClosedOn() {
        return DayKeys.parse(closedOn);
    }

    public void setClosedOn(LocalDate closedOn) {
        this.closedOn = DayKeys.of(closedOn);
    }
}
