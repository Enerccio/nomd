package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingListService.NewItem;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Offer;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Row;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Tick;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InputStreamDownloadCallback;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

/**
 * The shopping list: what is to be bought and what is in the basket, each ticked, changed or taken off; a food or words
 * added; what ran out as offers; the recipes planned to cook, whose missing food is on the list, and one more to plan. It
 * is copied as text or printed. Follows what the phone ticks in the shop.
 */
@Configurable(preConstruction = true)
public class ShoppingListDialog extends Dialog {

    private static final int OFFERS = 30;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private ShoppingListService listService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private StockService stockService;

    private final Runnable onChanged;
    private final FoodPicker food = new FoodPicker(false);
    private final FormulaField amount = new FormulaField();
    private final Select<StockUnit> unit = new Select<>();
    private final Div rows = new Div();
    private final Div offers = new Div();
    private final PlannedRecipes plans;
    private final Button done;
    /** What was typed without picking a food. */
    private String typed;
    private List<Row> shown = List.of();
    private Registration dataChanges;

    /** @param openRecipe opens a recipe, {@code null} where there is nowhere to */
    public ShoppingListDialog(Consumer<Food> openRecipe, Runnable onChanged) {
        this.onChanged = onChanged;
        setHeaderTitle(loc.getValue(NM_L.LABEL_SHOPPING_LIST));
        setWidth("52em");
        food.setLabel(loc.getValue(NM_L.LABEL_FOOD_OR_WORDS));
        food.setAllowCustomValue(true);
        food.addCustomValueSetListener(e -> typed = e.getDetail() == null || e.getDetail().isBlank() ? null : e.getDetail().strip());
        food.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                pick(e.getValue());
            }
        });
        amount.setLabel(loc.getValue(NM_L.LABEL_HOW_MANY));
        amount.setMin(0);
        amount.addClassName(NomdCssStyles.STOCK_AMOUNT);
        ShoppingItemDialog.units(loc, unit);
        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_ITEM), VaadinIcon.PLUS.create(), e -> add());
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Div adding = new Div(food, amount, unit, add);
        adding.addClassName(NomdCssStyles.SHOPPING_ADD);
        rows.addClassNames(NomdCssStyles.STOCK_ROWS, NomdCssStyles.SHOPPING_ROWS);
        offers.addClassName(NomdCssStyles.SHOPPING_OFFERS);
        plans = new PlannedRecipes(loc.getValue(NM_L.LABEL_TO_COOK), true, this::changed);
        plans.setOpenRecipe(openRecipe == null ? null : recipe -> {
            close();
            openRecipe.accept(recipe);
        });
        RecipePicker recipe = new RecipePicker();
        recipe.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                recipe.clear();
                new PlanDialog(e.getValue(), 1.0, null, this::changed).open();
            }
        });
        Button planner = new Button(loc.getValue(NM_L.LABEL_COOKING_PLANNER), VaadinIcon.COMMENTS_O.create(),
                e -> new PlannerDialog(openRecipe == null ? null : dish -> {
                    close();
                    openRecipe.accept(dish);
                }, this::changed).open());
        Div cook = new Div(recipe, planner);
        cook.addClassName(NomdCssStyles.SUGGEST_ASK);
        Div content = new Div(adding, rows, offers, plans, cook);
        content.addClassName(NomdCssStyles.SUGGEST_CONTENT);
        add(content);
        Button copy = new Button(loc.getValue(L.LABEL_COPY), VaadinIcon.COPY.create(), e -> copy());
        Anchor print = new Anchor(new InputStreamDownloadHandler((InputStreamDownloadCallback) event -> {
            byte[] page = page().getBytes(StandardCharsets.UTF_8);
            return new DownloadResponse(new ByteArrayInputStream(page), "shopping-list.html", "text/html; charset=utf-8",
                    page.length);
        }).inline(), "");
        print.setTarget(AnchorTarget.BLANK);
        print.add(new Button(loc.getValue(NM_L.LABEL_PRINT), VaadinIcon.PRINT.create()));
        done = new Button(loc.getValue(NM_L.LABEL_SHOPPING_DONE), e -> run(() -> {
            ShoppingTrip trip = tripService.current();
            if (trip != null) {
                tripService.finish(trip);
            }
        }));
        getFooter().add(copy, print, done, new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        addAttachListener(e -> {
            stopListening();
            // ticked with the phone, a plan changed on a recipe's page
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::show);
        });
        addDetachListener(e -> stopListening());
        show();
    }

    private void stopListening() {
        if (dataChanges != null) {
            dataChanges.remove();
            dataChanges = null;
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        changed();
    }

    private void changed() {
        show();
        onChanged.run();
    }

    private void show() {
        try {
            shown = listService.rows();
            rows.removeAll();
            boolean ticked = false;
            for (Row row : shown) {
                if (row.isTicked() && !ticked) {
                    ticked = true;
                    rows.add(heading(NM_L.LABEL_IN_BASKET));
                }
                rows.add(row(row));
            }
            if (shown.isEmpty()) {
                rows.add(small(loc.getValue(NM_L.MSG_SHOPPING_LIST_EMPTY)));
            }
            offers.removeAll();
            List<Offer> offered = listService.offers(OFFERS);
            offers.setVisible(!offered.isEmpty());
            offers.add(heading(NM_L.LABEL_RAN_OUT_OR_LOW));
            offered.forEach(offer -> offers.add(offer(offer)));
            plans.show(planned -> true);
            done.setVisible(tripService.current() != null);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Span heading(NM_L text) {
        Span heading = new Span(loc.getValue(text));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        return heading;
    }

    private Div row(Row row) {
        String name = StockTexts.shoppingName(loc, row.item());
        Checkbox tick = new Checkbox(name, row.isTicked());
        tick.addValueChangeListener(e -> run(() -> {
            if (e.getValue()) {
                listService.tick(Tick.of(row.item()));
            } else {
                listService.untick(row.item().getUuid(), null, null);
            }
        }));
        Div about = new Div(tick);
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        String much = StockTexts.shoppingAmount(loc, row.item());
        if (!much.isEmpty()) {
            Span amount = new Span(much);
            amount.addClassName(NomdCssStyles.STOCK_LEFT);
            about.add(amount);
        }
        if (row.item().isNotFood()) {
            Span tag = new Span(loc.getValue(NM_L.ENUM_RECEIPT_LINE_NOT_FOOD));
            tag.addClassName(NomdCssStyles.STOCK_TAG);
            about.add(tag);
        }
        String why = StockTexts.shoppingWhy(loc, row);
        if (!why.isEmpty()) {
            about.add(small(why));
        }
        if (row.lot() != null && !StockTexts.name(loc, row.lot().item()).equals(name)) {
            about.add(small(StockTexts.name(loc, row.lot().item()) + ", " + StockTexts.amount(loc, row.lot())));
        }
        Button edit = icon(VaadinIcon.EDIT, loc.getValue(L.LABEL_EDIT) + ": " + name,
                () -> new ShoppingItemDialog(row, this::changed).open());
        edit.setVisible(!row.isTicked());
        Button remove = icon(VaadinIcon.TRASH, loc.getValue(L.LABEL_REMOVE) + ": " + name,
                () -> run(() -> listService.remove(row.item())));
        Div buttons = new Div(edit, remove);
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        Div line = new Div(about, buttons);
        line.addClassName(NomdCssStyles.STOCK_ROW);
        return line;
    }

    private static Button icon(VaadinIcon icon, String label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        button.setTooltipText(label);
        button.setAriaLabel(label);
        return button;
    }

    private Button offer(Offer offer) {
        StockItem item = offer.item();
        String name = StockTexts.name(loc, item);
        Button put = new Button(offer.low() ? name + " · " + loc.getValue(NM_L.LABEL_RUNS_LOW) : name, VaadinIcon.PLUS.create(),
                e -> run(() -> listService.add(new NewItem(item.getFood(), item.getFood() == null ? item.getName() : null, null,
                        null, null, null, ShoppingItemOrigin.RAN_OUT, null))));
        put.addThemeVariants(ButtonVariant.LUMO_SMALL);
        return put;
    }

    private static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
    }

    private void pick(Food picked) {
        typed = null;
        try {
            StockService.Remembered remembered = stockService.remembered(picked);
            unit.setValue(remembered.unit() != null && ShoppingItemDialog.UNITS.contains(remembered.unit()) ? remembered.unit()
                    : StockUnit.PACKAGE);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void add() {
        if (food.getValue() == null && typed == null) {
            food.setInvalid(true);
            food.setErrorMessage(loc.getValue(NM_L.ERROR_WHAT_IS_IT));
            return;
        }
        NewItem item = new NewItem(food.getValue(), food.getValue() == null ? typed : null,
                amount.getValue() == null ? null : unit.getValue(), amount.getValue(), null, null, null, null);
        run(() -> {
            listService.add(item);
            typed = null;
            food.setInvalid(false);
            food.clear();
            amount.setValue(null);
            food.focus();
        });
    }

    private void copy() {
        getUI().ifPresent(ui -> JavascriptLibrary.copyToClipboard(ui.getPage(), StockTexts.shoppingText(loc, shown),
                copied -> Notification.show(loc.getValue(copied ? NM_L.MSG_COPIED_TO_CLIPBOARD
                        : NM_L.MSG_LLM_EXPORT_NOT_COPIED))));
    }

    /** The list as a page that prints itself. */
    private String page() {
        StringBuilder page = new StringBuilder("<!DOCTYPE html><html lang=\"").append(loc.getCurrentLanguage().code())
                .append("\"><head><meta charset=\"utf-8\"><title>").append(html(loc.getValue(NM_L.LABEL_SHOPPING_LIST)))
                .append("</title><style>body{font:14pt sans-serif;margin:2em}ul{list-style:none;padding:0}li{padding:.25em 0}"
                        + "li::before{content:\"\\2610\\00a0\"}small{color:#555}</style></head><body onload=\"print()\"><h1>")
                .append(html(loc.getValue(NM_L.LABEL_SHOPPING_LIST))).append("</h1><ul>");
        for (Row row : shown) {
            if (!row.isTicked()) {
                String much = StockTexts.shoppingAmount(loc, row.item());
                String why = row.plans().isEmpty() ? "" : StockTexts.shoppingWhy(loc, row);
                page.append("<li>").append(html(StockTexts.shoppingName(loc, row.item())))
                        .append(much.isEmpty() ? "" : ", <b>" + html(much) + "</b>")
                        .append(why.isEmpty() ? "" : " <small>" + html(why) + "</small>").append("</li>");
            }
        }
        return page.append("</ul></body></html>").toString();
    }

    private static String html(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }

    // --- for tests ---

    /** Adds a food, or words. */
    void addForTest(Food picked, String words, Double count, StockUnit in) {
        if (picked != null) {
            food.setValue(picked);
        } else {
            typed = words;
        }
        amount.setValue(count);
        unit.setValue(in);
        add();
    }

    /** Ticks the row, or takes the tick back, as its check box does. */
    void tickForTest(String name, boolean value) {
        rows.getChildren().flatMap(line -> line.getChildren()).flatMap(part -> part.getChildren())
                .filter(one -> one instanceof Checkbox box && name.equals(box.getLabel())).map(Checkbox.class::cast)
                .findFirst().orElseThrow().setValue(value);
    }

    /** Puts the offer on the list. */
    void offerForTest(String name) {
        offers.getChildren().filter(one -> one instanceof Button button && button.getText().startsWith(name))
                .map(Button.class::cast).findFirst().orElseThrow().click();
    }

    List<Row> rowsForTest() {
        return shown;
    }

    String textForTest() {
        return rows.getElement().getTextRecursively() + offers.getElement().getTextRecursively() + plans.textForTest();
    }

    String printedForTest() {
        return page();
    }
}
