package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;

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
