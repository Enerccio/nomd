package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Row;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Tick;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A row of the shopping list: its words or its food, how much, whether it is food at all; and which of the things in the
 * basket it is, when a scan did not tick it (another brand), to be remembered for the next time.
 */
@Configurable(preConstruction = true)
public class ShoppingItemDialog extends Dialog {

    static final List<StockUnit> UNITS = List.of(StockUnit.PACKAGE, StockUnit.PIECE, StockUnit.GRAMS);

    @Autowired
    private Localization loc;

    @Autowired
    private ShoppingListService listService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private StockService stockService;

    private final ShoppingItem item;
    private final Runnable onChanged;
    private final TextField words = new TextField();
    private final FoodPicker food = new FoodPicker(false);
    private final FormulaField amount = new FormulaField();
    private final Select<StockUnit> unit = new Select<>();
    private final FormulaField size = new FormulaField();
    private final Checkbox notFood = new Checkbox();
    private final Select<Lot> basket = new Select<>();
    private final Checkbox remember = new Checkbox();

    public ShoppingItemDialog(Row row, Runnable onChanged) {
        this.item = row.item();
        this.onChanged = onChanged;
        setHeaderTitle(StockTexts.shoppingName(loc, item));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        setWidth("32em");
        words.setLabel(loc.getValue(NM_L.LABEL_FOOD_OR_WORDS));
        words.setMaxLength(ShoppingListService.MAX_TEXT);
        words.setWidthFull();
        words.setValue(item.getText() == null ? "" : item.getText());
        words.setVisible(item.getFood() == null);
        food.setValue(item.getFood());
        amount.setLabel(loc.getValue(NM_L.LABEL_HOW_MANY));
        amount.setMin(0);
        amount.setValue(item.getAmount());
        units(loc, unit);
        unit.setValue(item.getUnit() == null ? StockUnit.PACKAGE : item.getUnit());
        size.setLabel(loc.getValue(NM_L.LABEL_SIZE_OF_ONE));
        size.setMin(0);
        size.setValue(item.getSize());
        unit.addValueChangeListener(e -> showUnit());
        food.addValueChangeListener(e -> showUnit());
        Div amounts = new Div(amount, unit, size);
        amounts.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        notFood.setLabel(loc.getValue(NM_L.ENUM_RECEIPT_LINE_NOT_FOOD));
        notFood.setTooltipText(loc.getValue(NM_L.MSG_NOT_FOOD_HINT));
        notFood.setValue(item.isNotFood());
        Div fields = new Div(words, food, amounts, notFood);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        if (!row.isTicked()) {
            inBasket(fields);
        }
        add(fields);
        showUnit();
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
    }

    static void units(Localization loc, Select<StockUnit> unit) {
        unit.setLabel(loc.getValue(NM_L.LABEL_AMOUNT));
        unit.setItems(UNITS);
        unit.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        unit.setValue(StockUnit.PACKAGE);
    }

    /** What is in the basket for nothing on the list: one of it may be this. */
    private void inBasket(Div fields) {
        try {
            ShoppingTrip trip = tripService.current();
            Set<String> used = new HashSet<>();
            for (Row other : listService.rows()) {
                if (other.lot() != null) {
                    used.add(other.lot().item().getUuid());
                }
            }
            List<Lot> lots = trip == null ? List.of() : stockService.ofTrip(trip).stream()
                    .filter(lot -> !used.contains(lot.item().getUuid())).toList();
            if (lots.isEmpty()) {
                return;
            }
            basket.setLabel(loc.getValue(NM_L.LABEL_WHICH_IN_BASKET));
            basket.setItems(lots);
            basket.setEmptySelectionAllowed(true);
            basket.setItemLabelGenerator(lot -> lot == null ? "" : StockTexts.name(loc, lot.item()) + ", "
                    + StockTexts.amount(loc, lot));
            basket.setWidthFull();
            remember.setVisible(false);
            basket.addValueChangeListener(e -> {
                Lot lot = e.getValue();
                boolean both = lot != null && lot.item().getFood() != null && item.getFood() != null;
                remember.setVisible(both);
                remember.setValue(both);
                if (both) {
                    remember.setLabel(loc.getValue(NM_L.MSG_REMEMBER_STANDS_FOR).formatted(
                            StockTexts.name(loc, lot.item()), StockTexts.shoppingName(loc, item)));
                }
            });
            fields.add(basket, remember);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void showUnit() {
        boolean grams = unit.getValue() == StockUnit.GRAMS;
        String measure = StockTexts.measureUnit(loc, food.getValue());
        size.setVisible(!grams);
        size.setSuffixComponent(new Span(measure));
        amount.setSuffixComponent(grams ? new Span(measure) : null);
        notFood.setVisible(food.getValue() == null);
    }

    private void save() {
        try {
            Row changed = null;
            boolean same = item.getFood() == null ? food.getValue() == null && words.getValue().strip().equals(item.getText())
                    : food.getValue() == null || food.getValue().getId() != null
                    && food.getValue().getId().equals(item.getFood().getId());
            StockUnit in = amount.getValue() == null ? null : unit.getValue();
            Double one = amount.getValue() == null || !size.isVisible() ? null : size.getValue();
            if (!same || !java.util.Objects.equals(amount.getValue(), item.getAmount()) || in != item.getUnit()
                    || !java.util.Objects.equals(one, item.getSize()) || notFood.getValue() != item.isNotFood()) {
                changed = listService.change(item, same ? null : food.getValue(), words.getValue(), in, amount.getValue(), one,
                        notFood.getValue());
            }
            if (basket.getValue() != null) {
                listService.tick(Tick.of(changed == null ? item : changed.item(), basket.getValue(), remember.getValue()));
            }
            close();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        onChanged.run();
    }

    /** For tests: how much of it, and which thing in the basket it is. */
    void saveForTest(Double count, StockUnit in, Double one, Lot scanned) {
        unit.setValue(in);
        amount.setValue(count);
        size.setValue(one);
        if (scanned != null) {
            basket.setValue(basket.getListDataView().getItems()
                    .filter(lot -> lot.item().getUuid().equals(scanned.item().getUuid())).findFirst().orElseThrow());
        }
        save();
    }
}
