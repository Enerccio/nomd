package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.PackageSizes;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.html.Span;


import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    /** A change the model proposes: "Throw away: Milk, 1 × 500 g (Fridge)". */
    public static String proposal(Localization loc, StockProposal proposal) {
        if (proposal.kind() == StockProposalKind.COOK || proposal.kind() == StockProposalKind.PLAN) {
            return cooked(loc, proposal);
        }
        if (proposal.kind() == StockProposalKind.BUY) {
            String name = proposal.food() == null ? proposal.name()
                    : proposal.food().displayName(loc.getCurrentLanguage().code());
            return loc.getValue(NM_L.MSG_PROPOSAL_BUY).formatted(proposal.amount() == null ? name : name + ", "
                    + amount(loc, proposal.food(), proposal.unit() == null ? StockUnit.PACKAGE : proposal.unit(),
                    proposal.amount(), proposal.size() != null ? proposal.size() : PackageSizes.of(proposal.food())));
        }
        StockItem item = proposal.item();
        List<String> parts = new ArrayList<>();
        NM_L what;
        if (item == null) {
            what = NM_L.MSG_PROPOSAL_ADD;
            StockUnit unit = proposal.unit() == null ? StockUnit.PACKAGE : proposal.unit();
            parts.add(proposal.food() == null ? proposal.name()
                    : proposal.food().displayName(loc.getCurrentLanguage().code()));
            if (unit != StockUnit.STAPLE) {
                parts.add(amount(loc, proposal.food(), unit, proposal.amount() == null ? 1 : proposal.amount(),
                        proposal.size() != null ? proposal.size() : PackageSizes.of(proposal.food())));
            }
            parts.add(place(loc, proposal.place()));
        } else {
            parts.add(name(loc, item));
            if (proposal.amount() != null) {
                parts.add(amount(loc, item, proposal.amount()));
            }
            if (proposal.place() != null) {
                what = NM_L.MSG_PROPOSAL_MOVE;
                parts.add(place(loc, item.getPlace()) + " → " + place(loc, proposal.place()));
                if (proposal.frozen()) {
                    parts.add(loc.getValue(NM_L.LABEL_FREEZING_NOW));
                }
            } else {
                what = switch (proposal.reason()) {
                    case THROWN_AWAY -> NM_L.MSG_PROPOSAL_THROW;
                    case RAN_OUT -> NM_L.MSG_PROPOSAL_RAN_OUT;
                    case EATEN -> NM_L.MSG_PROPOSAL_EATEN;
                };
            }
        }
        if (proposal.until() != null) {
            parts.add(loc.getValue(proposal.dateKind().getLabel()) + " " + day(loc, proposal.until()));
        }
        return loc.getValue(what).formatted(String.join(", ", parts));
    }

    /** "Cooked: Chili, half of the recipe. Taken: Beans 200 g, ... Not at home: Cream". */
    private static String cooked(Localization loc, StockProposal proposal) {
        boolean ahead = proposal.kind() == StockProposalKind.PLAN;
        String text = loc.getValue(ahead ? NM_L.MSG_PROPOSAL_PLAN : NM_L.MSG_PROPOSAL_COOKED).formatted(
                proposal.food().displayName(loc.getCurrentLanguage().code()), share(loc, proposal.amount(), null));
        if (ahead) {
            text += ", " + (proposal.until() == null ? loc.getValue(NM_L.LABEL_SOME_DAY) : weekday(loc, proposal.until()));
        }
        if (proposal.plan() != null) {
            List<String> takes = new ArrayList<>();
            List<String> lacks = new ArrayList<>();
            for (CookingService.Line line : proposal.plan().lines()) {
                Food food = line.ingredient().food();
                for (CookingService.Take take : line.takes()) {
                    takes.add(name(loc, take.lot().item()) + " " + (take.measure() == null
                            ? amount(loc, take.lot().item(), take.amount()) : measure(loc, food, take.measure())));
                }
                if (line.leftover() != null) {
                    takes.add(food.displayName(loc.getCurrentLanguage().code()) + " " + measure(loc, food, line.leftover()));
                }
                if (line.ingredient().have() != StockAdvisorService.Have.HAVE) {
                    lacks.add(food.displayName(loc.getCurrentLanguage().code()) + (line.ingredient().lacking() == null ? ""
                            : " " + measure(loc, food, line.ingredient().lacking())));
                }
            }
            text += ahead && takes.isEmpty() ? "" : ". " + (takes.isEmpty() ? loc.getValue(NM_L.MSG_COOKING_TAKES_NOTHING)
                    : loc.getValue(NM_L.MSG_COOKING_TAKES).formatted(String.join(", ", takes)));
            text += lacks.isEmpty() ? "" : ". " + loc.getValue(NM_L.MSG_COOKING_LACKS).formatted(String.join(", ", lacks));
        }
        return proposal.store() ? text + ". " + loc.getValue(ahead ? NM_L.MSG_MISSING_TO_LIST : NM_L.MSG_COOKING_STORED)
                : text;
    }

    /** How much of a recipe: "the whole recipe", "0.5 × the whole recipe", "3 × 1 bowl". */
    public static String share(Localization loc, Double amount, String portion) {
        String of = portion == null ? loc.getValue(NM_L.LABEL_WHOLE_RECIPE) : portion;
        return amount == null || amount == 1 ? of : NutrientFormat.format(amount, loc.getLocale()) + " × " + of;
    }

    /** How much of its recipe is planned. */
    public static String share(Localization loc, PlannedRecipe planned) {
        Portion portion = planned.getPortion() == null ? null : planned.getRecipe().getPortion(planned.getPortion());
        return portion == null && planned.getPortion() != null ? share(loc, planned.getShare(), null)
                : share(loc, planned.getAmount(), portion == null ? null : portion.name());
    }

    /** What holds food: "Steaks (Mon, 28 Dec)". */
    public static String heldBy(Localization loc, RecipePlanService.Held held) {
        return purpose(loc, held.food(), held.day());
    }

    private static String purpose(Localization loc, Food food, LocalDate day) {
        String name = food.displayName(loc.getCurrentLanguage().code());
        return day == null ? name : name + " (" + weekday(loc, day) + ")";
    }

    /** "Mon, 28 Dec". */
    public static String weekday(Localization loc, LocalDate day) {
        return day.getDayOfWeek().getDisplayName(TextStyle.SHORT, loc.getLocale()) + ", " + day(loc, day);
    }

    /** What of a lot is spoken for: "Planned: 200 g for Steaks (28 Dec 2026)". */
    public static String reservation(Localization loc, StockItem item, RecipePlanService.Reservation one) {
        return loc.getValue(one.by().planned() != null ? NM_L.MSG_RESERVED_TO_COOK : NM_L.MSG_RESERVED_TO_EAT)
                .formatted(weighed(loc, item, one.amount()), heldBy(loc, one.by()));
    }

    /** What of a stored recipe is spoken for, in grams. */
    public static String reservationOfStored(Localization loc, RecipePlanService.Reservation one) {
        return loc.getValue(NM_L.MSG_RESERVED_TO_COOK).formatted(measure(loc, null, one.amount()), heldBy(loc, one.by()));
    }

    /** So much of a lot by its weight where that is known. */
    private static String weighed(Localization loc, StockItem item, double amount) {
        Double one = StockService.measureOfOne(item);
        return one == null ? amount(loc, item, amount) : measure(loc, item.getFood(), amount * one);
    }

    /** How much of a row of the shopping list is to be bought, empty when it does not say. */
    public static String shoppingAmount(Localization loc, ShoppingItem item) {
        return item.getAmount() == null || item.getUnit() == null ? ""
                : amount(loc, item.getFood(), item.getUnit(), item.getAmount(), item.getSize());
    }

    public static String shoppingName(Localization loc, ShoppingItem item) {
        return item.getFood() == null ? item.getText() : item.getFood().displayName(loc.getCurrentLanguage().code());
    }

    /** Why it is on the shopping list: "for Steaks (28 Dec 2026)", "Ran out"; empty for what the user typed. */
    public static String shoppingWhy(Localization loc, ShoppingListService.Row row) {
        if (!row.plans().isEmpty()) {
            return loc.getValue(NM_L.MSG_SHOPPING_FOR).formatted(String.join(", ", row.plans().stream()
                    .map(planned -> purpose(loc, planned.getRecipe(), planned.getDay())).toList()));
        }
        return row.item().getOrigin() == ShoppingItemOrigin.RAN_OUT ? loc.getValue(NM_L.LABEL_RAN_OUT_OR_LOW) : "";
    }

    /** The rows still to be bought as text, a line each, to send or to print. */
    public static String shoppingText(Localization loc, List<ShoppingListService.Row> rows) {
        StringBuilder text = new StringBuilder();
        for (ShoppingListService.Row row : rows) {
            if (!row.isTicked()) {
                String amount = shoppingAmount(loc, row.item());
                String why = row.plans().isEmpty() ? "" : shoppingWhy(loc, row);
                text.append("- ").append(shoppingName(loc, row.item())).append(amount.isEmpty() ? "" : ", " + amount)
                        .append(why.isEmpty() ? "" : " (" + why + ")").append('\n');
            }
        }
        return text.toString();
    }

    /** What is missing of an ingredient: "Rice 200 g". */
    public static String lacking(Localization loc, StockAdvisorService.Ingredient one) {
        String name = one.food().displayName(loc.getCurrentLanguage().code());
        return one.lacking() == null ? name : name + " " + measure(loc, one.food(), one.lacking());
    }

    /** "Rice 200 g": an ingredient with what so much of the recipe takes. */
    public static String ingredient(Localization loc, StockAdvisorService.Ingredient one) {
        String name = one.food().displayName(loc.getCurrentLanguage().code());
        return one.needed() == null ? name : name + " " + measure(loc, one.food(), one.needed());
    }

    /** How much of an ingredient is at home: "At home", "120 g of 300 g at home", "Missing". */
    public static Span haveTag(Localization loc, StockAdvisorService.Ingredient one) {
        boolean known = one.available() != null && one.needed() != null;
        Span tag = new Span(switch (one.have()) {
            case HAVE -> loc.getValue(NM_L.LABEL_AT_HOME);
            case PARTLY -> known ? loc.getValue(NM_L.MSG_SO_MUCH_AT_HOME).formatted(measure(loc, one.food(), one.available()),
                    measure(loc, one.food(), one.needed())) : loc.getValue(NM_L.LABEL_NOT_ENOUGH);
            case MISSING -> loc.getValue(NM_L.LABEL_MISSING);
        });
        tag.addClassName(NomdCssStyles.STOCK_TAG);
        switch (one.have()) {
            case HAVE -> tag.addClassName(NomdCssStyles.STOCK_TAG_COLD);
            case PARTLY -> tag.addClassName(NomdCssStyles.STOCK_TAG_SOON);
            case MISSING -> tag.addClassName(NomdCssStyles.STOCK_TAG_SPOILED);
        }
        return tag;
    }

    /** "Cooked on 3 Jan 2027: the whole recipe. Takes: Rice 200 g". */
    public static String cooking(Localization loc, CookingService.Cooked cooked) {
        Cooking cooking = cooked.cooking();
        List<String> taken = new ArrayList<>();
        // the lots of one food together
        Map<String, Double> weighed = new LinkedHashMap<>();
        Map<String, Food> foods = new HashMap<>();
        for (StockService.Taken one : cooked.taken()) {
            String name = name(loc, one.item());
            if (one.grams() != null && one.grams() > 0) {
                weighed.merge(name, one.grams(), Double::sum);
                foods.putIfAbsent(name, one.item().getFood());
            } else {
                taken.add(name + " " + amount(loc, one.item(), one.amount()));
            }
        }
        List<String> together = new ArrayList<>();
        weighed.forEach((name, grams) -> together.add(name + " " + measure(loc, foods.get(name), grams)));
        taken.addAll(0, together);
        for (Cooking.Leftover one : cooking.getLeftovers()) {
            taken.add(one.name() + " " + NutrientFormat.format(one.grams(), "g", loc.getLocale()));
        }
        return loc.getValue(NM_L.MSG_COOKED_ON).formatted(day(loc, cooking.getDay()),
                share(loc, cooking.getAmount(), cooking.getPortion())) + ". "
                + (taken.isEmpty() ? loc.getValue(NM_L.MSG_COOKING_TAKES_NOTHING)
                : loc.getValue(NM_L.MSG_COOKING_TAKES).formatted(String.join(", ", taken)));
    }

    /** Why there is nothing to suggest from; {@code null} when there is food. */
    public static String state(Localization loc, StockState state) {
        return switch (state) {
            case FOOD -> null;
            case EMPTY -> loc.getValue(NM_L.MSG_NOTHING_TO_EAT);
            case UNUSED -> loc.getValue(NM_L.MSG_INVENTORY_UNUSED);
            case SPOILED -> loc.getValue(NM_L.MSG_ONLY_SPOILED);
        };
    }

    /** What covers an ingredient a recipe lacks: "Butter: replace it with Olive oil". */
    public static String cover(Localization loc, DiaryAssistantService.Cover cover) {
        String ingredient = cover.ingredient().displayName(loc.getCurrentLanguage().code());
        String text = cover.item() == null ? loc.getValue(NM_L.MSG_COVER_WITHOUT).formatted(ingredient)
                : loc.getValue(cover.guess() ? NM_L.MSG_COVER_GUESS : NM_L.MSG_COVER_REPLACEMENT)
                        .formatted(ingredient, name(loc, cover.item().item()));
        return cover.note() == null || cover.note().isBlank() ? text : text + " – " + cover.note().strip();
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
