package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.TripStatus;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;

/**
 * A shopping trip: what is scanned in the shop (its {@link StockItem}s) until the user says Done, when it is all bought and
 * waits to be put away. A user has at most one open trip, so two phones fill the same one.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "shopping_trips")
public class ShoppingTrip extends ExtendableEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TripStatus status = TripStatus.OPEN;

    /** The shop as the user names it, {@code null} when not given. */
    @ExtendedAttribute
    @Transient
    private String shop;

    /** The user's day it began. */
    @ExtendedAttribute
    @Transient
    private String day;

    /** When it was done, epoch milliseconds. */
    @ExtendedAttribute
    @Transient
    private Long doneAt;

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = status;
    }

    public String getShop() {
        return shop;
    }

    public void setShop(String shop) {
        this.shop = shop;
    }

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    public Long getDoneAt() {
        return doneAt;
    }

    public void setDoneAt(Long doneAt) {
        this.doneAt = doneAt;
    }

    public boolean isOpen() {
        return status == TripStatus.OPEN;
    }

    /** What the trash calls it. */
    public String getName() {
        return shop == null || shop.isBlank() ? day : shop + " " + day;
    }
}
