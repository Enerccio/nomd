package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

/** How the inventory is written: names, amounts ("2 × 500 g", "250 / 500 g"), days and places. */
public final class StockTexts {

    private StockTexts() {
    }

    public static String name(Localization loc, StockItem item) {
        if (item.getFood() != null) {
            return item.getFood().displayName(loc.getCurrentLanguage().code());
        }
        if (item.getName() != null && !item.getName().isBlank()) {
            return item.getName();
        }
        return loc.getValue(NM_L.LABEL_UNKNOWN_PRODUCT) + (item.getBarcode() == null ? "" : " " + item.getBarcode());
    }

    /** The place's name; the waiting one is named by the application. */
    public static String place(Localization loc, StockPlace place) {
        return place == null || place.isWaiting() ? loc.getValue(NM_L.LABEL_TO_PUT_AWAY) : place.getName();
    }

    /** What a food is measured by: g, or the unit of a supplement. */
    public static String measureUnit(Localization loc, Food food) {
        return food == null || !food.isPerUnit() ? "g"
                : food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    public static String measure(Localization loc, Food food, double value) {
        return NutrientFormat.format(value, measureUnit(loc, food), loc.getLocale());
    }

    /** What is left of the lot. */
    public static String amount(Localization loc, Lot lot) {
        StockItem item = lot.item();
        return item.isStaple() ? loc.getValue(item.getLevel().getLabel()) : amount(loc, item, lot.left());
    }

    /** So much of a food in the unit: "2 × 500 g", "750 g", "4 pcs". */
    public static String amount(Localization loc, Food food, StockUnit unit, double amount, Double size) {
        StockItem item = new StockItem();
        item.setFood(food);
        item.setUnit(unit);
        item.setSize(size);
        return amount(loc, item, amount);
    }

    /** "1,234.50 CZK"; a whole number without decimals. */
    public static String money(Localization loc, double value, String currency) {
        NumberFormat format = NumberFormat.getNumberInstance(loc.getLocale());
        double rounded = Math.round(value * 100) / 100.0;
        format.setMinimumFractionDigits(rounded == Math.rint(rounded) ? 0 : 2);
        format.setMaximumFractionDigits(2);
        return format.format(rounded) + (currency == null || currency.isBlank() ? "" : " " + currency);
    }

    /** What the lot cost ("29.90 CZK a package", "20 CZK per 100 g"), {@code null} when no receipt said it. */
    public static String price(Localization loc, StockItem item) {
        if (item.getPrice() == null || item.isStaple()) {
            return null;
        }
        return switch (item.getUnit()) {
            case GRAMS -> loc.getValue(NM_L.MSG_PRICE_WEIGHT).formatted(money(loc, item.getPrice() * 100, item.getCurrency()));
            case PIECE -> loc.getValue(NM_L.MSG_PRICE_PIECE).formatted(money(loc, item.getPrice(), item.getCurrency()));
            default -> loc.getValue(NM_L.MSG_PRICE_PACKAGE).formatted(money(loc, item.getPrice(), item.getCurrency()));
        };
    }

    /** What to call a receipt: its shop and day, or only that it is one. */
    public static String receipt(Localization loc, Receipt receipt) {
        String shop = receipt.getShop() == null ? loc.getValue(NM_L.ENUM_DOMAIN_RECEIPT) : receipt.getShop();
        return receipt.getDay() == null ? shop : shop + " · " + day(loc, receipt.getDay());
    }

    /** How far a receipt that is not confirmed is. */
    public static String state(Localization loc, Receipt receipt) {
        return loc.getValue(receipt.getStatus().isReading() ? NM_L.MSG_RECEIPT_READING
                : receipt.getStatus() == ReceiptStatus.FAILED ? NM_L.ERROR_RECEIPT_NOT_READ : NM_L.MSG_RECEIPT_WAITS);
    }

    /** So much of the lot: "2 × 500 g", "250 / 500 g" of a package begun, "750 g", "4 pcs". */
    public static String amount(Localization loc, StockItem item, double amount) {
        String count = NutrientFormat.format(amount, loc.getLocale());
        Double one = StockService.measureOfOne(item);
        return switch (item.getUnit()) {
            case STAPLE -> "";
            case GRAMS -> measure(loc, item.getFood(), amount);
            case PIECE -> loc.getValue(NM_L.MSG_STOCK_PIECES).formatted(count);
            case PACKAGE -> one == null ? loc.getValue(NM_L.MSG_STOCK_PACKAGES).formatted(count)
                    : amount > 0 && amount < 1 ? NutrientFormat.format(amount * one, loc.getLocale()) + " / "
                            + measure(loc, item.getFood(), one)
                    : count + " × " + measure(loc, item.getFood(), one);
        };
    }

    public static String day(Localization loc, LocalDate day) {
        return day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()));
    }

    /** "Use by 3 Jan 2027", "Estimated until ...", empty without a date. */
    public static String until(Localization loc, StockItem item) {
        return item.getUntil() == null ? ""
                : loc.getValue(item.getUntilKind().getLabel()) + " " + day(loc, item.getUntil());
    }

    /** What a diary entry took: "250 / 500 g (Fridge)", more than one apart by commas. */
    public static String taken(Localization loc, List<StockService.Taken> taken) {
        List<String> parts = new ArrayList<>();
        for (StockService.Taken one : taken) {
            parts.add((one.grams() != null && one.grams() > 0 ? measure(loc, one.item().getFood(), one.grams())
                    : amount(loc, one.item(), one.amount())) + " (" + place(loc, one.item().getPlace()) + ")");
        }
        return String.join(", ", parts);
    }
}
