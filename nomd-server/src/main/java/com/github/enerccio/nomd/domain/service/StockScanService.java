package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;

import java.time.LocalDate;

/**
 * What the camera sees: the food of a barcode (the user's foods, the databases, Open Food Facts online), the basket of a
 * shopping trip, and the photos of products nobody knows, which the language model reads into drafts to confirm.
 */
public interface StockScanService {

    /** How a barcode was looked up. */
    enum Lookup {
        /** A food has it. */
        FOUND,
        /** Nobody knows it. */
        NOT_FOUND,
        /** No food here has it, and Open Food Facts could not be asked now. */
        UNREACHABLE,
    }

    /** The food of a barcode, {@code null} unless it is known. */
    record Found(Lookup lookup, Food food) {
    }

    /**
     * A code scanned into the basket: its lot, whether it counted one more of what is there already, and the uuid of the row
     * of the shopping list it ticked, {@code null} for none.
     */
    record Scanned(StockService.Lot lot, Lookup lookup, boolean more, String ticked) {
    }

    /** Looks a barcode up; what Open Food Facts gives is stored. */
    Found identify(String barcode) throws Exception;

    /**
     * A code scanned while shopping: a package more in the basket. The same key again changes nothing.
     *
     * @param trip {@code null}: the one that goes on, begun when there is none
     * @param key  the scan's key, made by the phone
     */
    Scanned scan(ShoppingTrip trip, String barcode, String key) throws Exception;

    /** Loose goods put into the basket: a food, or only a name; its weight is asked at home. */
    Scanned addLoose(ShoppingTrip trip, Food food, String name, String key) throws Exception;

    /** Looks the barcode of an unknown lot up again; the lot, with its food when it is known now. */
    StockService.Lot identifyAgain(StockItem item) throws Exception;

    /**
     * Keeps a photo of an unknown lot (another one of the same kind is replaced) and has the photos read soon, unless the
     * user reads them by hand.
     */
    StockService.Lot addPhoto(StockItem item, ProductPhoto kind, byte[] photo) throws Exception;

    /** The photo of the lot, {@code null} for none. */
    byte[] photo(StockItem item, ProductPhoto kind) throws Exception;

    /** Has the photos of the lot, or of every unknown one ({@code null}), read now in the background. */
    void read(StockItem item) throws Exception;

    /** Goes on with the photos that waited when the server stopped. Called when the inventory is looked at. */
    void resume() throws Exception;

    /**
     * Confirms what was read of the lot, as the user corrected it: it gets its food, created now when it is a new one,
     * and its date.
     *
     * @param name  {@code null}: as read
     * @param size  of the package, {@code null}: as read
     * @param until {@code null}: as read
     */
    StockService.Lot confirm(StockItem item, String name, String brand, Double size, LocalDate until) throws Exception;

    /** Drops what was read of the lot; its photos stay. */
    StockService.Lot dropDraft(StockItem item) throws Exception;

    /** The food an unknown lot is, picked by the user: it and the barcode belong together from now on. */
    StockService.Lot setFood(StockItem item, Food food) throws Exception;
}
