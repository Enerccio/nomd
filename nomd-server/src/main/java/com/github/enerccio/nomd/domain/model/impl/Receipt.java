package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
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
import java.time.LocalTime;
import java.util.List;

/**
 * A shop's receipt: its photos or PDF (resources linked to it), what the language model read from them, as a draft the user
 * corrects, and once confirmed the record of what was bought.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "receipts")
public class Receipt extends ExtendableEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReceiptStatus status = ReceiptStatus.WAITING;

    /** The date printed on it, {@code null} when it could not be read. */
    @Column(length = 10)
    private String day;

    /** The phone's key of the request that brought it. */
    @Column(length = 64)
    private String clientKey;

    /** The shopping trip it completed, {@code null} for none. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    @CleanupReference(Policy.WEAK)
    private ShoppingTrip trip;

    @ExtendedAttribute
    @Transient
    private String shop;

    /** The time printed on it ("17:42"), {@code null} without one. */
    @ExtendedAttribute
    @Transient
    private String time;

    /** What was paid in all, as printed. */
    @ExtendedAttribute
    @Transient
    private Double total;

    /** A discount on the whole purchase, that belongs to no line (above zero). */
    @ExtendedAttribute
    @Transient
    private Double discount;

    /** The currency's ISO code. */
    @ExtendedAttribute
    @Transient
    private String currency;

    /** JSON array of the {@link ReceiptLine}s, in the receipt's order. */
    @ExtendedAttribute
    @Transient
    private String lines;

    /** JSON array of the uuids of the photos or the PDF. */
    @ExtendedAttribute
    @Transient
    private String files;

    /** What the language model says about it. */
    @ExtendedAttribute
    @Transient
    private String words;

    /** Why it could not be read. */
    @ExtendedAttribute
    @Transient
    private String readingError;

    public ReceiptStatus getStatus() {
        return status;
    }

    public void setStatus(ReceiptStatus status) {
        this.status = status;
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

    public ShoppingTrip getTrip() {
        return trip;
    }

    public void setTrip(ShoppingTrip trip) {
        this.trip = trip;
    }

    public String getShop() {
        return shop;
    }

    public void setShop(String shop) {
        this.shop = shop;
    }

    public LocalTime getTime() {
        return time == null ? null : LocalTime.parse(time);
    }

    public void setTime(LocalTime time) {
        this.time = time == null ? null : time.withSecond(0).withNano(0).toString();
    }

    public Double getTotal() {
        return total;
    }

    public void setTotal(Double total) {
        this.total = total;
    }

    public Double getDiscount() {
        return discount;
    }

    public void setDiscount(Double discount) {
        this.discount = discount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public List<ReceiptLine> getLines() {
        return JsonLists.read(lines, ReceiptLine.class);
    }

    public void setLines(List<ReceiptLine> lines) {
        this.lines = JsonLists.write(lines);
    }

    /** The uuids of the photos (in the order they were taken) or of the PDF. */
    public List<String> getFiles() {
        return JsonLists.read(files, String.class);
    }

    public void setFiles(List<String> files) {
        this.files = JsonLists.write(files);
    }

    public String getWords() {
        return words;
    }

    public void setWords(String words) {
        this.words = words;
    }

    public String getReadingError() {
        return readingError;
    }

    public void setReadingError(String readingError) {
        this.readingError = readingError;
    }

    public boolean isDone() {
        return status == ReceiptStatus.DONE;
    }

    /** What the trash calls it. */
    public String getName() {
        return String.join(" ", java.util.stream.Stream.of(shop, day).filter(part -> part != null && !part.isBlank()).toList());
    }
}
