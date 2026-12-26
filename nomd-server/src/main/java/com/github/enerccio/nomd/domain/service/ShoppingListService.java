package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.repository.ShoppingItemRepository;
import com.github.enerccio.nomd.domain.service.StockService.Lot;

import java.util.Collection;
import java.util.List;

/**
 * The user's shopping list, one of each user. What planned recipes lack is on it by itself ({@link #follow}), added up over the
 * recipes; what ran out is only offered; the rest the user puts there. A row the user typed or changed is theirs: no
 * plan changes it. A ticked row is in the basket of the trip that goes on, and off the list once the trip is done.
 */
public interface ShoppingListService extends ExtendableService<ShoppingItem, ShoppingItemRepository> {

    int MAX_TEXT = 200;

    /**
     * A row as it is shown.
     *
     * @param plans the planned recipes it is for
     * @param lot   what is in the basket for it, {@code null} when nothing is
     */
    record Row(ShoppingItem item, List<PlannedRecipe> plans, Lot lot) {

        public boolean isTicked() {
            return item.getStatus() == com.github.enerccio.nomd.domain.collections.ShoppingItemStatus.TICKED;
        }
    }

    /**
     * Makes the list follow the planned recipes and the food at home: a row of what they lack gets the amount they lack now,
     * a new one is made, one nobody needs goes. A row covers what the plans it was ticked, changed or taken off for lack;
     * a row the user typed covers its amount. A tick whose food was taken out of the basket again is taken back. Writes only
     * what is different, so reading the list calls it.
     */
    void follow() throws Exception;

    /** The list as it is now ({@link #follow} first): what is to be bought, then what is ticked. */
    List<Row> rows() throws Exception;

    /** The user's row of the uuid. @throws IllegalArgumentException when it is not theirs or not on the list */
    Row row(String uuid) throws Exception;

    /**
     * What ran out, or runs low.
     *
     * @param low a staple running low, not out
     */
    record Offer(StockItem item, boolean low) {
    }

    /** What the list could have, the latest bought first: nothing of it is on the list by itself. */
    List<Offer> offers(int limit) throws Exception;

    /**
     * Something to buy.
     *
     * @param food    {@code null} for plain words
     * @param text    the words
     * @param unit    {@code null} without an amount: packages when there is one
     * @param size    grams (units of a supplement) of one package; {@code null}: as it was bought the last time
     * @param notFood it is nothing to eat; {@code null}: as the last time the user wrote it
     * @param key     the phone's key: the same key again adds nothing
     */
    record NewItem(Food food, String text, StockUnit unit, Double amount, Double size, Boolean notFood,
                   ShoppingItemOrigin origin, String key) {

        public static NewItem of(Food food, StockUnit unit, Double amount) {
            return new NewItem(food, null, unit, amount, null, null, null, null);
        }

        public static NewItem of(String text) {
            return new NewItem(null, text, null, null, null, null, null, null);
        }
    }

    /** Puts something on the list; the same food, or the same words, there already is one row with both amounts. */
    Row add(NewItem item) throws Exception;

    /**
     * Changes a row, which is the user's from now on.
     *
     * @param food    {@code null}: it stays
     * @param text    the words of a row without a food; {@code null}: they stay
     * @param unit    the unit of the amount
     * @param amount  {@code null}: no amount
     * @param notFood {@code null}: it stays
     */
    Row change(ShoppingItem item, Food food, String text, StockUnit unit, Double amount, Double size, Boolean notFood)
            throws Exception;

    /** Takes a row off the list. What planned recipes lack does not come back for these plans. */
    void remove(ShoppingItem item) throws Exception;

    /**
     * Something of the list is in the basket. What the phone knew of the row is told too: a plan may have changed the list
     * since, and what was bought is bought.
     *
     * @param key      the phone's key: the same key again does nothing
     * @param item     the row's uuid
     * @param trip     the trip's uuid; {@code null}: the one that goes on, begun when there is none
     * @param scan     the key of a scan, or the uuid of a lot in the basket, that it is; {@code null}: loose goods, put into
     *                 the basket now
     * @param remember the food scanned stands for the row's from now on
     * @param food     the row's food, {@code null} for words
     */
    record Tick(String key, String item, String trip, String scan, boolean remember, Food food, String text, StockUnit unit,
                Double amount, Double size, Boolean notFood) {

        /** Loose goods, ticked by hand on the trip that goes on. */
        public static Tick of(ShoppingItem item) {
            return new Tick(null, item.getUuid(), null, null, false, null, null, null, null, null, null);
        }

        public static Tick of(ShoppingItem item, Lot scanned, boolean remember) {
            return new Tick(null, item.getUuid(), null, scanned.item().getUuid(), remember, null, null, null, null, null, null);
        }
    }

    /** Ticks a row; the row, {@code null} when the list has it no more (what was bought is in the basket all the same). */
    Row tick(Tick tick) throws Exception;

    /**
     * Takes a tick back: loose goods go out of the basket, what was scanned stays there.
     *
     * @param item the row's uuid
     * @param of   the key of the tick, which does nothing should it come later; {@code null}: the row's tick
     * @return the row, {@code null} when the list has it no more
     */
    Row untick(String item, String key, String of) throws Exception;

    /**
     * Something came into the basket: the row it is for is ticked (the same food or a version of it, what stands for it, else
     * the same words).
     *
     * @return the row, {@code null} when it is not on the list, or its row is ticked already
     */
    ShoppingItem scanned(StockItem item) throws Exception;

    /** The trip is done: what was ticked is off the list. */
    void done(ShoppingTrip trip) throws Exception;

    /** The trip was dropped: nothing is ticked any more. */
    void dropped(ShoppingTrip trip) throws Exception;

    /** Bought without scanning, as a receipt says: off the list. */
    void bought(Collection<StockItem> items) throws Exception;
}
