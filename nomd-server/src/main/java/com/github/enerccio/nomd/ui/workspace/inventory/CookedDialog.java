package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.CookingService.Cooked;
import com.github.enerccio.nomd.domain.service.CookingService.Line;
import com.github.enerccio.nomd.domain.service.CookingService.Plan;
import com.github.enerccio.nomd.domain.service.CookingService.StandIn;
import com.github.enerccio.nomd.domain.service.CookingService.Take;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A recipe was cooked: how much of it, and what that takes off the inventory, ingredient by ingredient and lot by lot,
 * each amount to be changed, with another food at home for what is missing; what was cooked can be stored. Nothing is
 * taken until it is confirmed.
 */
@Configurable(preConstruction = true)
public class CookedDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private BatchService batchService;

    /** So much of a lot, or of a stored recipe, in the field. */
    private final class Row {
        private final Lot lot;
        private final Batch batch;
        /** What one of the lot's unit is in the field's; 1 when the field counts the lot's unit. */
        private final double one;
        private final double most;
        private final FormulaField field = new FormulaField();

        Row(Lot lot, Batch batch, double one, double most) {
            this.lot = lot;
            this.batch = batch;
            this.one = one;
            this.most = most;
        }

        double value() {
            Double value = field.getValue();
            return value == null || !(value > 0) ? 0 : Math.min(value, most);
        }
    }

    /** Another food at home the user picked for an ingredient. */
    private static final class Pick {
        private final Food named;
        private final String lot;
        private boolean remember;

        Pick(Food named, String lot) {
            this.named = named;
            this.lot = lot;
        }
    }

    private final Food recipe;
    private final Runnable onCooked;
    /** The same key when the button is pressed twice: it is cooked once. */
    private final String key = UUID.randomUUID().toString();
    private final RecipeShare share;
    private final Div lines = new Div();
    private final Checkbox store = new Checkbox();
    private final Span storeNote = new Span();
    private final Button cook;
    private final List<Row> rows = new ArrayList<>();
    private final List<Pick> picks = new ArrayList<>();

    /**
     * @param amount  how many of the portion, or of the whole recipe
     * @param portion the portion's key, {@code null} for the whole recipe
     */
    public CookedDialog(Food recipe, Double amount, String portion, Runnable onCooked) {
        this.recipe = recipe;
        this.onCooked = onCooked;
        setHeaderTitle(loc.getValue(NM_L.LABEL_COOKED) + ": " + recipe.displayName(loc.getCurrentLanguage().code()));
        setWidth("42em");
        share = new RecipeShare(recipe, this::show);
        Span hint = new Span(loc.getValue(NM_L.MSG_COOKED_HINT));
        hint.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        lines.addClassName(NomdCssStyles.COOKING_LINES);
        store.setLabel(loc.getValue(NM_L.LABEL_STORE_COOKED));
        storeNote.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        Div storing = new Div(store, storeNote);
        storing.addClassName(NomdCssStyles.COOKING_STORE);
        Div content = new Div(share, hint, lines, storing);
        content.addClassName(NomdCssStyles.SUGGEST_CONTENT);
        add(content);
        cook = new Button(loc.getValue(NM_L.LABEL_COOKED), e -> cook());
        cook.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), cook);
        try {
            // as it was the last time
            List<Cooking> latest = cookingService.latest(recipe, 1);
            store.setValue(!latest.isEmpty() && latest.getFirst().getStored() != null);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        share.set(amount == null ? 1 : amount, portion);
    }

    /** What so much of it takes, as the plan says; the foods the user picked stay. */
    private void show() {
        Double part = share.share();
        share.setInvalid(part == null);
        cook.setEnabled(part != null);
        if (part == null) {
            return;
        }
        try {
            Plan plan = cookingService.plan(recipe, part, null);
            lines.removeAll();
            rows.clear();
            for (Line line : plan.lines()) {
                lines.add(line(line));
            }
            if (plan.lines().isEmpty()) {
                lines.add(small(loc.getValue(NM_L.MSG_COOKING_TAKES_NOTHING)));
            }
            storeNote.setText(storeText(plan));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private String storeText(Plan plan) throws Exception {
        List<String> parts = new ArrayList<>();
        if (plan.weight() != null) {
            parts.add(NutrientFormat.format(plan.weight(), "g", loc.getLocale()));
        }
        Batch stored = batchService.storage(recipe);
        Double left = stored == null ? null : batchService.remaining(stored);
        if (stored != null && batchService.isExpired(stored)) {
            parts.add(loc.getValue(NM_L.MSG_STORED_IS_PAST));
        } else if (left != null && left > 0) {
            parts.add(loc.getValue(NM_L.MSG_ADDED_TO_STORED).formatted(NutrientFormat.format(left, "g", loc.getLocale())));
        }
        return String.join(" · ", parts);
    }

    private Div line(Line line) throws Exception {
        Ingredient one = line.ingredient();
        Div box = new Div();
        box.addClassName(NomdCssStyles.COOKING_LINE);
        Div about = new Div(new Span(StockTexts.ingredient(loc, one)), StockTexts.haveTag(loc, one));
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        box.add(about);
        Span note = small("");
        List<Row> mine = new ArrayList<>();
        Runnable changed = () -> note.setText(note(line, mine));
        if (one.stored() != null) {
            mine.add(row(box, null, one.stored(), 1, one.available() == null ? Double.MAX_VALUE : one.available(),
                    line.leftover(), changed));
        }
        List<Lot> shown = new ArrayList<>(one.lots());
        shown.addAll(one.spoiled());
        for (Lot lot : shown) {
            if (!lot.item().isStaple()) {
                Double taken = line.takes().stream().filter(take -> take.lot().item().getUuid().equals(lot.item().getUuid()))
                        .map(Take::amount).findFirst().orElse(null);
                mine.add(row(box, lot, taken, changed));
            }
        }
        double lacking = one.lacking() == null ? 0 : one.lacking();
        for (Pick pick : List.copyOf(picks)) {
            if (!pick.named.getUuid().equals(one.food().getUuid())
                    || shown.stream().anyMatch(lot -> lot.item().getUuid().equals(pick.lot))) {
                continue;
            }
            Lot lot = stockService.lot(pick.lot);
            Double measure = StockService.measureOfOne(lot.item());
            double amount = measure == null ? 0 : Math.min(lot.left(), lacking / measure);
            lacking -= measure == null ? 0 : amount * measure;
            mine.add(row(box, lot, amount, changed));
            Checkbox remember = new Checkbox(loc.getValue(NM_L.MSG_REMEMBER_STANDS_FOR).formatted(
                    StockTexts.name(loc, lot.item()), one.food().displayName(loc.getCurrentLanguage().code())), pick.remember);
            remember.addValueChangeListener(e -> pick.remember = e.getValue());
            box.add(remember);
        }
        box.add(note);
        changed.run();
        for (Lot named : one.named()) {
            Button is = new Button(loc.getValue(NM_L.MSG_IS_IT_THIS).formatted(StockTexts.name(loc, named.item())),
                    e -> becomes(named, one.food()));
            is.addThemeVariants(ButtonVariant.LUMO_SMALL);
            box.add(is);
        }
        if (one.stored() == null) {
            Button other = new Button(loc.getValue(NM_L.LABEL_ELSE_AT_HOME),
                    e -> new AtHomePicker(one.food(), lot -> pick(one.food(), lot)).open());
            other.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            box.add(other);
        }
        return box;
    }

    /** What the line comes to with the amounts in its fields. */
    private String note(Line line, List<Row> mine) {
        if (line.ingredient().isStaple() && mine.isEmpty()) {
            return loc.getValue(NM_L.MSG_STAPLE_TAKES_NOTHING);
        }
        if (mine.stream().allMatch(row -> row.value() == 0)) {
            return loc.getValue(NM_L.MSG_NOTHING_TAKEN);
        }
        return !line.ingredient().isStaple() && line.ingredient().stored() == null
                && mine.stream().allMatch(row -> row.value() >= row.most - 0.05) ? loc.getValue(NM_L.MSG_TAKES_THE_LAST) : "";
    }

    private Row row(Div box, Lot lot, Double taken, Runnable changed) {
        Double measure = StockService.measureOfOne(lot.item());
        double one = measure == null ? 1 : measure;
        return row(box, lot, null, one, lot.left() * one, taken == null ? null : Double.valueOf(taken * one), changed);
    }

    private Row row(Div box, Lot lot, Batch batch, double one, double most, Double value, Runnable changed) {
        Row row = new Row(lot, batch, one, most);
        String name = lot == null ? loc.getValue(NM_L.LABEL_LEFTOVER) : StockTexts.name(loc, lot.item());
        Div about = new Div(new Span(name));
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        Span taken = small("");
        if (lot == null) {
            about.add(small(most == Double.MAX_VALUE ? "" : NutrientFormat.format(most, "g", loc.getLocale())));
        } else {
            StockItem item = lot.item();
            about.add(small(StockTexts.amount(loc, lot) + " · " + StockTexts.place(loc, item.getPlace())));
            if (item.getOpenedOn() != null) {
                about.add(tag(loc.getValue(StockMoveKind.OPENED.getLabel()), null));
            }
            if (item.getUntil() != null) {
                about.add(tag(StockTexts.until(loc, item), item.isSpoiled(today())
                        ? NomdCssStyles.STOCK_TAG_SPOILED : null));
            }
        }
        boolean measured = lot == null || StockService.measureOfOne(lot.item()) != null;
        row.field.setMin(0);
        row.field.addClassName(NomdCssStyles.COOKING_AMOUNT);
        row.field.setAriaLabel(name);
        row.field.setSuffixComponent(new Span(!measured ? loc.getValue(lot.item().getUnit().getLabel())
                : lot == null ? "g" : StockTexts.measureUnit(loc, lot.item().getFood())));
        row.field.setValue(value == null || value <= 0 ? null : Double.valueOf(Math.round(value * 10) / 10.0));
        Runnable show = () -> taken.setText(lot == null || !measured || row.value() == 0 ? ""
                : StockTexts.amount(loc, lot.item(), row.value() / one));
        show.run();
        row.field.addValueChangeListener(e -> {
            show.run();
            changed.run();
        });
        Div amount = new Div(taken, row.field);
        amount.addClassName(NomdCssStyles.STOCK_ABOUT);
        Div line = new Div(about, amount);
        line.addClassName(NomdCssStyles.STOCK_ROW);
        box.add(line);
        rows.add(row);
        return row;
    }

    private LocalDate today() {
        try {
            return stockService.today();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Span tag(String text, String style) {
        Span tag = new Span(text);
        tag.addClassName(NomdCssStyles.STOCK_TAG);
        if (style != null) {
            tag.addClassName(style);
        }
        return tag;
    }

    private static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
    }

    private void pick(Food named, Lot lot) {
        if (lot.item().getFood() == null) {
            becomes(lot, named);
            return;
        }
        picks.add(new Pick(named, lot.item().getUuid()));
        show();
    }

    /** What was only a name is the food from now on. */
    private void becomes(Lot lot, Food food) {
        try {
            scanService.setFood(lot.item(), food);
            show();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void cook() {
        if (share.share() == null) {
            share.setInvalid(true);
            return;
        }
        try {
            Map<String, Double> takes = new LinkedHashMap<>();
            Map<String, Double> leftovers = new LinkedHashMap<>();
            for (Row row : rows) {
                if (row.value() > 0 && row.lot != null) {
                    // all of it when the rounded field says so
                    double amount = row.value() >= row.most - 0.05 ? row.lot.left() : row.value() / row.one;
                    takes.merge(row.lot.item().getUuid(), amount, Double::sum);
                } else if (row.value() > 0) {
                    leftovers.merge(row.batch.getUuid(), row.value(), Double::sum);
                }
            }
            List<StandIn> standIns = new ArrayList<>();
            for (Pick pick : picks) {
                Food atHome = pick.remember ? stockService.lot(pick.lot).item().getFood() : null;
                if (atHome != null) {
                    standIns.add(new StandIn(pick.named, atHome));
                }
            }
            Cooked cooked = cookingService.cook(recipe, new CookingService.Request(key, share.getAmount(), share.getPortion(),
                    null, takes, leftovers, standIns, store.getValue()));
            close();
            StockNotices.cooked(loc, cookingService, cooked, onCooked);
            onCooked.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- for tests ---

    void shareForTest(Double amount, String portion) {
        share.set(amount, portion);
    }

    /** Sets the amount in the field of the n-th lot shown. */
    void amountForTest(int row, Double value) {
        rows.get(row).field.setValue(value);
    }

    List<Double> amountsForTest() {
        return rows.stream().map(row -> row.field.getValue()).toList();
    }

    void pickForTest(Food named, Lot lot, boolean remember) {
        pick(named, lot);
        picks.forEach(pick -> pick.remember = remember);
    }

    void storeForTest(boolean value) {
        store.setValue(value);
    }

    String textForTest() {
        return lines.getElement().getTextRecursively() + " " + storeNote.getText();
    }

    void cookForTest() {
        cook();
    }
}
