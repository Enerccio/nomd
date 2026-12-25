package com.github.enerccio.nomd.domain.model;

/**
 * A barcode as it is scanned: one of a product, or one a shop printed itself for goods it weighed (an EAN of 13 digits
 * starting with 2), whose first digits name the goods and whose last ones hold the weight or the price.
 *
 * @param code   what the goods are known by: the barcode, of a shop's own one the part without the weight
 * @param own    whether it is a shop's own code: no database has it
 * @param grams  the weight inside, {@code null} when there is none or its format is not known
 */
public record ShopCode(String code, boolean own, Double grams) {

    private static final int GOODS = 7;

    /** @throws IllegalArgumentException when it is no barcode */
    public static ShopCode of(String scanned) {
        String digits = scanned == null ? "" : scanned.replaceAll("[^0-9]", "");
        if (digits.length() < 6 || digits.length() > 14) {
            throw new IllegalArgumentException("Not a barcode: " + scanned);
        }
        if (digits.length() != 13 || digits.charAt(0) != '2') {
            return new ShopCode(digits, false, null);
        }
        // 28 IIIII WWWWW C: the weight in grams; other prefixes hold a price or what the shop likes
        double grams = digits.startsWith("28") ? Integer.parseInt(digits.substring(GOODS, 12)) : 0;
        return new ShopCode(digits.substring(0, GOODS), true, grams > 0 ? grams : null);
    }
}
