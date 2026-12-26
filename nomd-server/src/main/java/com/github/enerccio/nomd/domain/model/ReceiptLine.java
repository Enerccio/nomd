package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.collections.StockUnit;

/**
 * A line of a receipt: what the shop printed, and the food the user is asked to confirm.
 *
 * @param number   the line's number on this receipt, from 1; it stays the line's
 * @param text     as printed; of an unreadable line what can be read of it, {@code null} for nothing
 * @param name     what it is in plain words, as the language model reads the shop's short text or the user named it
 * @param unit     what the amount counts: packages, pieces or grams
 * @param amount   how much was bought
 * @param size     grams of one package or piece, {@code null} when the receipt does not say
 * @param price    what was paid for the whole line, its discounts taken off; {@code null} when it cannot be read
 * @param discount the discounts taken off it (above zero), {@code null} for none
 * @param food     the uuid of the food it means, {@code null} when it goes by its name
 * @param match    how the food is known, {@code null} without one
 * @param item     the uuid of the scanned lot it is, when that lot has no food
 * @param out      the user (or its kind) leaves it out
 */
public record ReceiptLine(int number, String text, String name, ReceiptLineKind kind, StockUnit unit, Double amount,
                          Double size, Double price, Double discount, String food, ReceiptMatch match, String item,
                          boolean out) {

    public ReceiptLine {
        kind = kind == null ? ReceiptLineKind.FOOD : kind;
        unit = unit == null || unit == StockUnit.STAPLE ? StockUnit.PACKAGE : unit;
        amount = amount == null || !(amount > 0) ? Double.valueOf(1) : amount;
        size = size == null || !(size > 0) || unit == StockUnit.GRAMS ? null : size;
    }

    /** A line as read, without a food: left out unless it is food. */
    public static ReceiptLine read(int number, String text, String name, ReceiptLineKind kind, StockUnit unit,
                                   Double amount, Double size, Double price, Double discount) {
        return new ReceiptLine(number, text, name, kind, unit, amount, size, price, discount, null, null, null,
                kind != null && kind != ReceiptLineKind.FOOD);
    }

    public ReceiptLine withFood(String uuid, ReceiptMatch how, Double one) {
        return new ReceiptLine(number, text, name, kind, unit, amount, one != null ? one : size, price, discount, uuid,
                how, null, out);
    }

    public ReceiptLine withItem(String lot) {
        return new ReceiptLine(number, text, name, kind, unit, amount, size, price, discount, null,
                ReceiptMatch.SCANNED, lot, out);
    }

    /** What to call it without a food. */
    public String label() {
        return name != null && !name.isBlank() ? name : text;
    }
}
