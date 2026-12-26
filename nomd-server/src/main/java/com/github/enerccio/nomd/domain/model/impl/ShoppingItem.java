package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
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

import java.util.ArrayList;
import java.util.List;

/**
 * A row of the user's shopping list: a food, or plain words. A row that planned recipes put there follows them until the user
 * changes it ({@link #isOwn()}).
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "shopping_items")
public class ShoppingItem extends ExtendableEntity {

    /** How many of the last keys are kept. */
    private static final int KEYS = 40;
    private static final Gson GSON = new Gson();

    /** {@code null}: only words. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id")
    @CleanupReference(Policy.WEAK)
    private Food food;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ShoppingItemStatus status = ShoppingItemStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ShoppingItemOrigin origin = ShoppingItemOrigin.HAND;

    /** The key of the phone's request that made it, so that one sent twice counts once. */
    @Column(length = 64)
    private String clientKey;

    /** The words, or the food's name; what the trash calls it. */
    @ExtendedAttribute
    @Transient
    private String text;

    /** What the amount counts, {@code null} without an amount. */
    @ExtendedAttribute
    @Transient
    private String unit;

    @ExtendedAttribute
    @Transient
    private Double amount;

    /** Grams (units of a supplement) of one package or piece, {@code null} when not known. */
    @ExtendedAttribute
    @Transient
    private Double size;

    /** The user changed what planned recipes had put there: it follows them no more. */
    @ExtendedAttribute
    @Transient
    private Boolean own;

    /** It is nothing to eat (dish soap): ticked, it is not put into the inventory. */
    @ExtendedAttribute
    @Transient
    private Boolean notFood;

    /** JSON of the uuids of the planned recipes it is for. */
    @ExtendedAttribute
    @Transient
    private String plans;

    /** The one uuid ({@link Food#sameUuid()}) of the food the planned recipes lack, also when the user picked another one. */
    @ExtendedAttribute
    @Transient
    private String need;

    /** The uuid of the lot in the basket that ticked it, {@code null} without one. */
    @ExtendedAttribute
    @Transient
    private String lot;

    /** The tick put the lot into the basket: taken back, it goes out of it. */
    @ExtendedAttribute
    @Transient
    private Boolean lotMade;

    /** The uuid of the trip it was ticked on. */
    @ExtendedAttribute
    @Transient
    private String trip;

    /** JSON of the keys of the last requests that ticked it or took a tick back: none of them counts twice. */
    @ExtendedAttribute
    @Transient
    private String keys;

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
    }

    public ShoppingItemStatus getStatus() {
        return status;
    }

    public void setStatus(ShoppingItemStatus status) {
        this.status = status;
    }

    public ShoppingItemOrigin getOrigin() {
        return origin;
    }

    public void setOrigin(ShoppingItemOrigin origin) {
        this.origin = origin;
    }

    public String getClientKey() {
        return clientKey;
    }

    public void setClientKey(String clientKey) {
        this.clientKey = clientKey;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    /** What the trash calls it. */
    public String getName() {
        return text;
    }

    public StockUnit getUnit() {
        return unit == null ? null : StockUnit.valueOf(unit);
    }

    public void setUnit(StockUnit unit) {
        this.unit = unit == null ? null : unit.name();
    }

    public Double getAmount() {
        return amount;
    }

    public void setAmount(Double amount) {
        this.amount = amount;
    }

    public Double getSize() {
        return size;
    }

    public void setSize(Double size) {
        this.size = size;
    }

    public boolean isOwn() {
        return Boolean.TRUE.equals(own);
    }

    public void setOwn(boolean own) {
        this.own = own ? Boolean.TRUE : null;
    }

    /** Whether it is only what planned recipes lack, so that their changes change it. */
    public boolean followsPlans() {
        return origin == ShoppingItemOrigin.PLAN && !isOwn() && status == ShoppingItemStatus.OPEN;
    }

    public boolean isNotFood() {
        return Boolean.TRUE.equals(notFood);
    }

    public void setNotFood(boolean notFood) {
        this.notFood = notFood ? Boolean.TRUE : null;
    }

    private static List<String> strings(String json) {
        return json == null ? List.of() : GSON.fromJson(json, new TypeToken<List<String>>() { }.getType());
    }

    private static String json(List<String> strings) {
        return strings == null || strings.isEmpty() ? null : GSON.toJson(strings);
    }

    public List<String> getPlans() {
        return strings(plans);
    }

    public void setPlans(List<String> uuids) {
        plans = json(uuids);
    }

    public String getNeed() {
        return need;
    }

    public void setNeed(String need) {
        this.need = need;
    }

    public String getLot() {
        return lot;
    }

    public void setLot(String lot) {
        this.lot = lot;
    }

    public boolean isLotMade() {
        return Boolean.TRUE.equals(lotMade);
    }

    public void setLotMade(boolean lotMade) {
        this.lotMade = lotMade ? Boolean.TRUE : null;
    }

    public String getTrip() {
        return trip;
    }

    public void setTrip(String trip) {
        this.trip = trip;
    }

    public boolean hasKey(String key) {
        return key != null && strings(keys).contains(key);
    }

    /** Remembers the key of a request that is done, or must not be done any more. */
    public void addKey(String key) {
        if (key != null && !hasKey(key)) {
            List<String> all = new ArrayList<>(strings(keys));
            all.add(key);
            keys = json(all.subList(Math.max(0, all.size() - KEYS), all.size()));
        }
    }

    /** Not in the basket (any more). */
    public void open() {
        status = ShoppingItemStatus.OPEN;
        lot = null;
        lotMade = null;
        trip = null;
    }
}
