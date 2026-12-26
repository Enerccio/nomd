package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.ProductReading;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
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
 * A lot of the inventory: food bought together, with one date, in one place. Its amount is packages of a size, grams or
 * pieces, kept as the sum of its {@link StockMove}s; a staple has only a level. A product no database knows is a lot
 * without a food: its barcode and photos, and what the language model read from them, until the user confirms it.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "stock_items")
public class StockItem extends ExtendableEntity {

    /** {@code null} for a product not known yet. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id")
    @CleanupReference(Policy.OWNED_BY)
    private Food food;

    /** Where it is; {@code null} (the place is gone) counts as waiting to be put away. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id")
    @CleanupReference(Policy.WEAK)
    private StockPlace place;

    /** The shopping trip it was bought on, {@code null} when it was added at home. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    @CleanupReference(Policy.WEAK)
    private ShoppingTrip trip;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StockUnit unit = StockUnit.PACKAGE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StockStatus status = StockStatus.OPEN;

    /** The code it was scanned by. */
    @Column(length = 32)
    private String barcode;

    /** The date as printed or estimated; {@link #getUntil()} also counts how long it keeps opened. */
    @Column(length = 10)
    private String untilDay;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private StockDateKind dateKind;

    /** What it is called without a food (an unknown product, loose goods); the food's name otherwise wins. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** What one package or piece weighs, grams; {@code null} when unknown (then a weight eaten can't be taken off). */
    @ExtendedAttribute
    @Transient
    private Double size;

    /** A staple's level. */
    @ExtendedAttribute
    @Transient
    private StapleLevel level;

    /** The day the package was opened, {@code null} while it is closed. */
    @ExtendedAttribute
    @Transient
    private String openedOn;

    /** How many days it keeps once opened, as the package says; {@code null} when it does not. */
    @ExtendedAttribute
    @Transient
    private Integer openDays;

    @ExtendedAttribute
    @Transient
    private String boughtOn;

    /** The day it was frozen at home: the date printed before no longer counts. */
    @ExtendedAttribute
    @Transient
    private String frozenOn;

    /** The days of the estimate, counted from {@link #getEstimatedFrom()}. */
    @ExtendedAttribute
    @Transient
    private Integer estimatedDays;

    @ExtendedAttribute
    @Transient
    private String estimatedFrom;

    /** Why it keeps so long (the language model's reasoning). */
    @ExtendedAttribute
    @Transient
    private String estimateNote;

    /**
     * The estimates made for this lot by the kind of place, {@code FREEZER=90 why} a line; kept when it moves or gets a
     * date, so that the next lot of the food starts with them.
     */
    @ExtendedAttribute
    @Transient
    private String madeEstimates;

    /** What one unit of the amount (a package, a piece, a gram) cost, when a receipt gave it. */
    @ExtendedAttribute
    @Transient
    private Double price;

    @ExtendedAttribute
    @Transient
    private String currency;

    /** The uuid of the receipt that gave the price, and the number of its line; {@code null} without one. */
    @ExtendedAttribute
    @Transient
    private String receipt;

    @ExtendedAttribute
    @Transient
    private Integer receiptLine;

    /** How much of what was bought the receipt has, when it has less than was scanned; {@code null}: all of it. */
    @ExtendedAttribute
    @Transient
    private Double receiptAmount;

    @ExtendedAttribute
    @Transient
    private String note;

    /** The uuids of the product's photos, resources linked to the lot. */
    @ExtendedAttribute
    @Transient
    private String photoFront;

    @ExtendedAttribute
    @Transient
    private String photoLabel;

    @ExtendedAttribute
    @Transient
    private String photoDate;

    @ExtendedAttribute
    @Transient
    private ProductReading reading;

    /** What the language model read from the photos (JSON of {@code ProductDraft}), until it is confirmed or dropped. */
    @ExtendedAttribute
    @Transient
    private String draft;

    /** Why the photos could not be read. */
    @ExtendedAttribute
    @Transient
    private String readingError;

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
    }

    public StockPlace getPlace() {
        return place;
    }

    public void setPlace(StockPlace place) {
        this.place = place;
    }

    public ShoppingTrip getTrip() {
        return trip;
    }

    public void setTrip(ShoppingTrip trip) {
        this.trip = trip;
    }

    public StockUnit getUnit() {
        return unit;
    }

    public void setUnit(StockUnit unit) {
        this.unit = unit;
    }

    public StockStatus getStatus() {
        return status;
    }

    public void setStatus(StockStatus status) {
        this.status = status;
    }

    public String getBarcode() {
        return barcode;
    }

    public void setBarcode(String barcode) {
        this.barcode = barcode;
    }

    public LocalDate getUntilDay() {
        return DayKeys.parse(untilDay);
    }

    public void setUntilDay(LocalDate untilDay) {
        this.untilDay = DayKeys.of(untilDay);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getSize() {
        return size;
    }

    public void setSize(Double size) {
        this.size = size;
    }

    public StapleLevel getLevel() {
        return level;
    }

    public void setLevel(StapleLevel level) {
        this.level = level;
    }

    public LocalDate getOpenedOn() {
        return DayKeys.parse(openedOn);
    }

    public void setOpenedOn(LocalDate openedOn) {
        this.openedOn = DayKeys.of(openedOn);
    }

    public Integer getOpenDays() {
        return openDays;
    }

    public void setOpenDays(Integer openDays) {
        this.openDays = openDays;
    }

    public LocalDate getBoughtOn() {
        return DayKeys.parse(boughtOn);
    }

    public void setBoughtOn(LocalDate boughtOn) {
        this.boughtOn = DayKeys.of(boughtOn);
    }

    public LocalDate getFrozenOn() {
        return DayKeys.parse(frozenOn);
    }

    public void setFrozenOn(LocalDate frozenOn) {
        this.frozenOn = DayKeys.of(frozenOn);
    }

    public Integer getEstimatedDays() {
        return estimatedDays;
    }

    public void setEstimatedDays(Integer estimatedDays) {
        this.estimatedDays = estimatedDays;
    }

    public LocalDate getEstimatedFrom() {
        return DayKeys.parse(estimatedFrom);
    }

    public void setEstimatedFrom(LocalDate estimatedFrom) {
        this.estimatedFrom = DayKeys.of(estimatedFrom);
    }

    public String getEstimateNote() {
        return estimateNote;
    }

    public void setEstimateNote(String estimateNote) {
        this.estimateNote = estimateNote;
    }

    /** Remembers an estimate for the kind of place. */
    public void rememberEstimate(StoragePlace kind, int days, String why) {
        StringBuilder text = new StringBuilder(kind.name()).append('=').append(days).append(' ')
                .append(why == null ? "" : why.replaceAll("\\s+", " ").strip());
        if (madeEstimates != null) {
            madeEstimates.lines().filter(line -> !line.startsWith(kind.name() + "="))
                    .forEach(line -> text.append('\n').append(line));
        }
        madeEstimates = text.toString();
    }

    /** The days estimated for the kind of place and why (may be empty), {@code null} when none were. */
    public java.util.Map.Entry<Integer, String> madeEstimate(StoragePlace kind) {
        if (madeEstimates != null) {
            for (String line : madeEstimates.split("\n")) {
                if (line.startsWith(kind.name() + "=")) {
                    String[] parts = line.substring(kind.name().length() + 1).split(" ", 2);
                    return java.util.Map.entry(Integer.valueOf(parts[0]), parts.length > 1 ? parts[1] : "");
                }
            }
        }
        return null;
    }

    public Double getPrice() {
        return price;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getReceipt() {
        return receipt;
    }

    public void setReceipt(String receipt) {
        this.receipt = receipt;
    }

    public Double getReceiptAmount() {
        return receiptAmount;
    }

    public void setReceiptAmount(Double receiptAmount) {
        this.receiptAmount = receiptAmount;
    }

    public Integer getReceiptLine() {
        return receiptLine;
    }

    public void setReceiptLine(Integer receiptLine) {
        this.receiptLine = receiptLine;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getPhotoFront() {
        return photoFront;
    }

    public void setPhotoFront(String photoFront) {
        this.photoFront = photoFront;
    }

    public String getPhotoLabel() {
        return photoLabel;
    }

    public void setPhotoLabel(String photoLabel) {
        this.photoLabel = photoLabel;
    }

    public String getPhotoDate() {
        return photoDate;
    }

    public void setPhotoDate(String photoDate) {
        this.photoDate = photoDate;
    }

    public ProductReading getReading() {
        return reading;
    }

    public void setReading(ProductReading reading) {
        this.reading = reading;
    }

    public String getDraft() {
        return draft;
    }

    public void setDraft(String draft) {
        this.draft = draft;
    }

    public String getReadingError() {
        return readingError;
    }

    public void setReadingError(String readingError) {
        this.readingError = readingError;
    }

    /** What the date means; an estimate when nothing says otherwise. */
    public StockDateKind getDateKind() {
        return untilDay == null ? null : dateKind == null ? StockDateKind.ESTIMATED : dateKind;
    }

    public void setDateKind(StockDateKind dateKind) {
        this.dateKind = dateKind;
    }

    /** The last day it keeps opened, {@code null} while it is closed or the package does not say. */
    public LocalDate getOpenUntil() {
        LocalDate opened = getOpenedOn();
        return opened == null || openDays == null ? null : opened.plusDays(openDays);
    }

    /** The day that counts: the date, or the last day it keeps opened when that is sooner; {@code null} for none. */
    public LocalDate getUntil() {
        LocalDate open = getOpenUntil();
        LocalDate until = getUntilDay();
        return open != null && (until == null || open.isBefore(until)) ? open : until;
    }

    /** What {@link #getUntil()} means: how long it keeps opened is about quality unless the date is a use-by. */
    public StockDateKind getUntilKind() {
        LocalDate until = getUntil();
        if (until == null) {
            return null;
        }
        return getDateKind() == StockDateKind.USE_BY || until.equals(getUntilDay()) ? getDateKind()
                : StockDateKind.BEST_BEFORE;
    }

    /** Whether the day that counts has passed. */
    public boolean isPast(LocalDate today) {
        LocalDate until = getUntil();
        return until != null && today.isAfter(until);
    }

    /** Whether it is past a use-by day: only this is spoiled. */
    public boolean isSpoiled(LocalDate today) {
        return isPast(today) && getUntilKind() == StockDateKind.USE_BY;
    }

    public boolean isStaple() {
        return unit == StockUnit.STAPLE;
    }

    /** Whether it waits to be put away. */
    public boolean isWaiting() {
        return place == null || place.isWaiting();
    }

    /** Whether it is in the basket of a trip that goes on: not bought yet, so not in the stock. */
    public boolean isInBasket() {
        return trip != null && trip.isOpen() && !trip.isDeleted();
    }

    /** The uuid of the photo of this kind, {@code null} without one. */
    public String getPhoto(ProductPhoto kind) {
        return switch (kind) {
            case FRONT -> photoFront;
            case LABEL -> photoLabel;
            case DATE -> photoDate;
        };
    }

    public void setPhoto(ProductPhoto kind, String uuid) {
        switch (kind) {
            case FRONT -> photoFront = uuid;
            case LABEL -> photoLabel = uuid;
            case DATE -> photoDate = uuid;
        }
    }

    public boolean hasPhotos() {
        return photoFront != null || photoLabel != null || photoDate != null;
    }

    /** What the lists and the trash call it: the food's name, else its own, else the barcode. */
    public String getLabel() {
        if (food != null) {
            return food.getName();
        }
        return name != null && !name.isBlank() ? name : barcode;
    }
}
