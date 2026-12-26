package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;

/**
 * A change of a lot's amount, in the lot's unit: what is left of the lot is the sum of its moves. A move of a diary entry
 * counts only while the entry is not deleted, so deleting and restoring an entry (also from the trash) puts the food back
 * and takes it again, and it goes for good with either of them. The same goes for a cooking and its moves.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "stock_moves")
public class StockMove extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private StockItem item;

    /** The diary entry that took it, {@code null} for a change by hand. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entry_id")
    @CleanupReference(Policy.OWNED_BY)
    private DiaryEntry entry;

    /** The cooking that took it, or opened the package for it, {@code null} for any other change. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cooking_id")
    @CleanupReference(Policy.OWNED_BY)
    private Cooking cooking;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StockMoveKind kind;

    /** In the lot's unit, below zero when it was taken. */
    @Column(nullable = false)
    private double amount;

    /** The user's day. */
    @Column(nullable = false, length = 10)
    private String day;

    /** The key of the phone's scan that made it, so that a scan sent twice counts once. */
    @Column(length = 64)
    private String clientKey;

    /** What it weighs, when it was taken by weight: the amount is worked out again from it when the size of the package changes. */
    @ExtendedAttribute
    @Transient
    private Double grams;

    /** The whole amount the diary entry ate, grams (units of a supplement), which may be more than was taken. */
    @ExtendedAttribute
    @Transient
    private Double wanted;

    /** The uuid of the lot the food went to or came from (opened, moved). */
    @ExtendedAttribute
    @Transient
    private String otherItem;

    /** The same for all corrections made by saying once that the food ran out: they are taken back together. */
    @ExtendedAttribute
    @Transient
    private String ranOut;

    /** The staple's level before it ran out. */
    @ExtendedAttribute
    @Transient
    private StapleLevel levelBefore;

    public StockItem getItem() {
        return item;
    }

    public void setItem(StockItem item) {
        this.item = item;
    }

    public DiaryEntry getEntry() {
        return entry;
    }

    public void setEntry(DiaryEntry entry) {
        this.entry = entry;
    }

    public Cooking getCooking() {
        return cooking;
    }

    public void setCooking(Cooking cooking) {
        this.cooking = cooking;
    }

    public StockMoveKind getKind() {
        return kind;
    }

    public void setKind(StockMoveKind kind) {
        this.kind = kind;
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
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

    public Double getGrams() {
        return grams;
    }

    public void setGrams(Double grams) {
        this.grams = grams;
    }

    public Double getWanted() {
        return wanted;
    }

    public void setWanted(Double wanted) {
        this.wanted = wanted;
    }

    public String getOtherItem() {
        return otherItem;
    }

    public void setOtherItem(String otherItem) {
        this.otherItem = otherItem;
    }

    public String getRanOut() {
        return ranOut;
    }

    public void setRanOut(String ranOut) {
        this.ranOut = ranOut;
    }

    public StapleLevel getLevelBefore() {
        return levelBefore;
    }

    public void setLevelBefore(StapleLevel levelBefore) {
        this.levelBefore = levelBefore;
    }
}
