package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The inventory of the current user: the lots of food at home, what is left of each as the sum of its moves, and what the
 * diary takes off them. A lot in the basket of a shopping trip that goes on is not in the stock yet. Nothing here refuses
 * a diary entry: more eaten than there was empties the lots, and a food that is not in stock takes nothing.
 */
public interface StockService extends ExtendableService<StockItem, StockItemRepository> {

    /** How many days before its day a lot counts as expiring, unless the user sets it. */
    int WARN_DAYS = 3;

    /** What is less than this (of a package, a piece or a gram) is nothing left. */
    double NOTHING = 0.004;

    /** What is taken first: what is open, then what ends soonest (without a date last), then what is oldest. */
    Comparator<Lot> TAKING = Comparator
            .comparing((Lot lot) -> lot.item().getOpenedOn() == null)
            .thenComparing(lot -> lot.item().getUntil(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(lot -> lot.item().getBoughtOn(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(lot -> lot.item().getId());

    /**
     * A lot with what is left of it, in its unit, never below zero (0 for a staple).
     */
    record Lot(StockItem item, double left) {

        /** What is left weighs so many grams (units of a supplement), {@code null} when a package's size is unknown. */
        public Double measure() {
            Double one = measureOfOne(item);
            return one == null ? null : left * one;
        }

        public boolean isEmpty() {
            return !item.isStaple() && left < NOTHING;
        }
    }

    /**
     * What one unit of the lot's amount is in what the food is measured by: grams, or units of a supplement; {@code
     * null} for a staple and when the size is unknown.
     */
    static Double measureOfOne(StockItem item) {
        return switch (item.getUnit()) {
            case STAPLE -> null;
            case GRAMS -> 1.0;
            case PIECE -> item.getFood() != null && item.getFood().isPerUnit() ? Double.valueOf(1) : positive(item.getSize());
            case PACKAGE -> positive(item.getSize());
        };
    }

    private static Double positive(Double value) {
        return value != null && value > 0 ? value : null;
    }

    /**
     * Food to add. Everything but what it is may be left out.
     *
     * @param food     the food, {@code null} for a name or a barcode no database knows
     * @param name     what to call it without a food
     * @param unit     {@code null}: as the food was kept before, else packages
     * @param amount   in the unit; {@code null}: one
     * @param size     grams (units of a supplement) of a package or a piece; {@code null}: as before, else the food's
     *                 package portion
     * @param place    {@code null}: it waits to be put away
     * @param until    the date, {@code null} for none
     * @param openDays how many days it keeps opened; {@code null}: as before
     * @param boughtOn {@code null}: today
     * @param key      the phone's key of the request: the same key again adds nothing
     */
    record NewLot(Food food, String name, String barcode, StockUnit unit, Double amount, Double size, StapleLevel level,
                  StockPlace place, LocalDate until, StockDateKind dateKind, LocalDate openedOn, Integer openDays,
                  LocalDate boughtOn, Double price, String currency, String note, ShoppingTrip trip, String key) {

        /** So much of the food, waiting to be put away. */
        public static NewLot of(Food food, StockUnit unit, Double amount, Double size) {
            return new NewLot(food, null, null, unit, amount, size, null, null, null, null, null, null, null, null, null,
                    null, null, null);
        }

        public NewLot at(StockPlace where) {
            return new NewLot(food, name, barcode, unit, amount, size, level, where, until, dateKind, openedOn, openDays,
                    boughtOn, price, currency, note, trip, key);
        }

        public NewLot until(LocalDate day, StockDateKind kind) {
            return new NewLot(food, name, barcode, unit, amount, size, level, place, day, kind, openedOn, openDays,
                    boughtOn, price, currency, note, trip, key);
        }
    }

    /** What the diary entry (or the cooking) took from a lot, in the lot's unit (above zero). */
    record Taken(StockItem item, double amount, Double grams) {
    }

    /** How a food was kept the last time: what adding it again starts with. Parts not known are {@code null}. */
    record Remembered(StockPlace place, StockUnit unit, Double size, Integer openDays) {
    }

    /** Food thrown away: what it was, how much in its unit, grams and price where known. */
    record Thrown(StockItem item, LocalDate day, double amount, Double grams, Double price, String currency) {
    }

    /** The user's today (their day start counts). */
    LocalDate today() throws Exception;

    /** How many days ahead the user is warned. */
    int warnDays() throws Exception;

    /** Everything at home, the emptied lots left out, what ends soonest first; loaded with foods and places. */
    List<Lot> stock() throws Exception;

    /** Of {@link #stock()}, what is past its day or gets there within the days the user is warned ahead. */
    List<Lot> expiring() throws Exception;

    /** The lots a diary entry of the food takes from, in the order it takes them. */
    List<Lot> ofFood(Food food) throws Exception;

    /** The lots of a shopping trip, in the order they were scanned. */
    List<Lot> ofTrip(ShoppingTrip trip) throws Exception;

    /** Everything of a trip that is not deleted, the lots taken back again too. */
    List<StockItem> itemsOf(ShoppingTrip trip) throws Exception;

    /** The user's lot of the uuid with what is left. @throws IllegalArgumentException when it is not theirs or gone */
    Lot lot(String uuid) throws Exception;

    /** The moves of the lot, the latest first. */
    List<StockMove> moves(StockItem item) throws Exception;

    /** How the food was kept the last time, never {@code null}. */
    Remembered remembered(Food food) throws Exception;

    /** The food the user last said the barcode is, {@code null} when they never did. */
    Food rememberedFood(String barcode) throws Exception;

    /** The foods the user has had without a barcode (loose goods), the most often bought first. */
    List<Food> loose(int limit) throws Exception;

    /** The lot the key's request added to, {@code null} when it is new. */
    Lot byKey(String key) throws Exception;

    /** Adds a lot. */
    Lot add(NewLot lot) throws Exception;

    /** Adds more of the same to a lot (the same code scanned again); below zero takes it back. */
    Lot addMore(StockItem item, double amount, String key) throws Exception;

    /**
     * Changes what a lot is, not how much of it there is: each {@code null} stays as it is. A new size counts for what
     * the diary took before too. A new unit needs what is left in it.
     *
     * @param left how much there is in the new unit; {@code null} only when the unit stays
     */
    Lot change(StockItem item, Food food, String name, StockUnit unit, Double left, Double size, String note)
            throws Exception;

    /** A change of a lot's own fields. */
    @FunctionalInterface
    interface Change {
        void apply(StockItem item) throws Exception;
    }

    /** Changes fields that do not touch what there is (the photos and what was read from them). */
    Lot update(StockItem item, Change change) throws Exception;

    /**
     * The cold place a lot that waits is to be put into soon, {@code null} when none is known: where the food was kept
     * the last time, what its package says, else the kind of food.
     */
    StoragePlace coldPlace(StockItem item) throws Exception;

    /** Sets a staple's level; a lot that was no staple becomes one. */
    Lot setLevel(StockItem item, StapleLevel level) throws Exception;

    /** Sets the date ({@code null}: none) and how many days it keeps opened ({@code null}: not known). */
    Lot setDate(StockItem item, LocalDate until, StockDateKind kind, Integer openDays) throws Exception;

    /** Sets an estimate: it keeps so many days from today, and why; remembered for the food in such a place. */
    Lot estimate(StockItem item, int days, String note) throws Exception;

    /** The days the food was estimated to keep in such a place, with the reason; {@code null} when it never was. */
    Estimate rememberedEstimate(Food food, StoragePlace kind) throws Exception;

    /** An estimate made before. */
    record Estimate(int days, String note) {
    }

    /** Opens a package: one of several becomes a lot of its own, which is returned. */
    Lot open(StockItem item, LocalDate day) throws Exception;

    /** The package was not opened after all. */
    Lot close(StockItem item) throws Exception;

    /** Takes some by hand (eaten without logging it, given away), at most what there is. */
    Lot take(StockItem item, double amount) throws Exception;

    /** The user says how much there is, in the lot's unit. */
    Lot correct(StockItem item, double left) throws Exception;

    /**
     * Throws away some of the lot, or all that is left ({@code amount null}), which closes it.
     */
    Lot throwAway(StockItem item, Double amount) throws Exception;

    /**
     * The user says the food ran out: every lot of it at home is emptied (a staple is out). A correction, not food thrown
     * away. A lot without a food is emptied alone.
     *
     * @return the lot, empty now
     */
    Lot ranOut(StockItem item) throws Exception;

    /** The food of the lot did not run out after all: takes back the last {@link #ranOut} of the lot, with its other lots. */
    Lot undoRanOut(StockItem item) throws Exception;

    /** The foods the user had and has no more, the latest lot of each, the latest bought first. */
    List<Lot> usedUp(int limit) throws Exception;

    /** Of entries just logged, those that took the last there was of their food. */
    List<DiaryEntry> tookLast(Collection<DiaryEntry> logged) throws Exception;

    /** Takes back the last throwing away of the lot. */
    Lot undoThrowAway(StockItem item) throws Exception;

    /**
     * Puts the lot, or so much of it (which becomes a lot of its own), somewhere else.
     *
     * @param amount in the lot's unit, {@code null} for all
     * @param frozen it was frozen now: its date no longer counts
     * @return the lot at the new place
     */
    Lot move(StockItem item, StockPlace place, Double amount, boolean frozen) throws Exception;

    /**
     * Puts away what was bought: as {@link #move}, with its date when it has one. A food the user keeps as a staple
     * refills the staple instead, which is returned.
     */
    Lot putAway(StockItem item, StockPlace place, Double amount, LocalDate until, StockDateKind kind, boolean frozen)
            throws Exception;

    /**
     * Makes the stock follow a diary entry just saved. A new entry of food in stock takes it off, the opened lot first,
     * then what ends soonest, only from lots bought by the entry's day; a changed one that took something takes what it
     * says now; a planned entry, a recipe's and one the user said was not from the stock take nothing.
     *
     * @param eatenNow the entry is new, or was planned and is eaten now, or its food is another: it may take from the
     *                 stock although it did not before
     */
    void follow(DiaryEntry entry, boolean eatenNow) throws Exception;

    /**
     * Takes food off for a cooking: so much of each lot, in its unit, at most what is left of it. A part of a closed
     * package opens one. Staples, lots in a basket and lots thrown away since give nothing.
     *
     * @param takes the lots' uuids to the amounts
     * @throws IllegalArgumentException when a lot is not the user's or gone
     */
    List<Taken> cook(Cooking cooking, Map<String, Double> takes) throws Exception;

    /** What the cooking took off, also of one taken back. */
    List<Taken> takenBy(Cooking cooking) throws Exception;

    /**
     * What the lot cost, as a receipt says, also of one used up or thrown away since.
     *
     * @param price  what one unit of its amount cost; {@code null}: the receipt does not say, the price stays
     * @param line   the number of the receipt's line
     * @param amount how much of what was bought the receipt has, {@code null} for all of it
     */
    Lot paid(StockItem item, Double price, String currency, String receipt, Integer line, Double amount) throws Exception;

    /** A lot with how much of it was bought, in its unit: 0 of a part split off another lot. */
    record Bought(Lot lot, double amount) {
    }

    /** The lots bought on the user's day, in a basket, at home, used up or thrown away, the oldest first. */
    List<Bought> bought(LocalDate day) throws Exception;

    /**
     * The lots of one food of the user's become lots of the other, which takes its place; so do
     * the texts of receipts that mean it, and what stands for the one stands for the other.
     */
    void replaceFood(Food from, Food to) throws Exception;

    /** The user's switch on an entry: it is taken off the stock, or not (what it took is put back). */
    void setFromStock(DiaryEntry entry, boolean fromStock) throws Exception;

    /** What each of the entries took, by the entry's id; an entry that took nothing is not in it. */
    Map<Long, List<Taken>> takenBy(Collection<DiaryEntry> entries) throws Exception;

    /** What was thrown away on the days, oldest first. */
    List<Thrown> thrownAway(LocalDate from, LocalDate to) throws Exception;
}
