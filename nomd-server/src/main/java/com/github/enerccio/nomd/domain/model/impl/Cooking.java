package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;
import java.util.List;

/**
 * A recipe cooked: so much of it on a day. What it took off the inventory are its {@link StockMove}s, what it took of
 * stored recipes and what it put into the recipe's own storage are kept here; all of it counts only while the cooking is
 * not deleted, so deleting it takes everything back, and restoring it from the trash does it again.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "cookings")
public class Cooking extends ExtendableEntity {

    private static final Gson GSON = new Gson();

    /** What was taken of the stored rest of another recipe. */
    public record Leftover(String batch, String name, double grams) {
    }

    /** {@code null} once the recipe is gone. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id")
    @CleanupReference(Policy.WEAK)
    private Food recipe;

    /** The storage the cooked food went into, {@code null} when it was not stored. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    @CleanupReference(Policy.WEAK)
    private Batch batch;

    /** The user's day. */
    @Column(nullable = false, length = 10)
    private String day;

    /** The key of the phone's request, so that one sent twice counts once. */
    @Column(length = 64)
    private String clientKey;

    /** The recipe's name then. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** How much of the whole recipe was made: 0.5 is half of it. */
    @ExtendedAttribute
    @Transient
    private Double share;

    /** The share as the user said it: so many of the recipe's portion of the name; of the whole recipe without one. */
    @ExtendedAttribute
    @Transient
    private Double amount;

    @ExtendedAttribute
    @Transient
    private String portion;

    /** Grams put into the storage, {@code null} when that is not known or it was not stored. */
    @ExtendedAttribute
    @Transient
    private Double stored;

    /** The uuid of the storage past its day that was closed for the new one. */
    @ExtendedAttribute
    @Transient
    private String closedBatch;

    /** JSON of the {@link Leftover}s. */
    @ExtendedAttribute
    @Transient
    private String leftovers;

    public Food getRecipe() {
        return recipe;
    }

    public void setRecipe(Food recipe) {
        this.recipe = recipe;
    }

    public Batch getBatch() {
        return batch;
    }

    public void setBatch(Batch batch) {
        this.batch = batch;
    }

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    public String getClientKey() {
        return clientKey;
    }

    public void setClientKey(String clientKey) {
        this.clientKey = clientKey;
    }

    /** What the trash calls it, too. */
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

    public Double getStored() {
        return stored;
    }

    public void setStored(Double stored) {
        this.stored = stored;
    }

    public String getClosedBatch() {
        return closedBatch;
    }

    public void setClosedBatch(String closedBatch) {
        this.closedBatch = closedBatch;
    }

    public List<Leftover> getLeftovers() {
        return leftovers == null ? List.of() : GSON.fromJson(leftovers, new TypeToken<List<Leftover>>() { }.getType());
    }

    public void setLeftovers(List<Leftover> list) {
        leftovers = list == null || list.isEmpty() ? null : GSON.toJson(list);
    }
}
