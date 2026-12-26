package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.ReceiptService.LineChange;
import com.github.enerccio.nomd.domain.service.ReceiptService.Planned;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Objects;
import java.util.function.Consumer;

/** Corrects a line of a receipt: which food it is (or only its name), how much of it, the size of one and the price. */
@Configurable(preConstruction = true)
public class ReceiptLineDialog extends Dialog {

    @Autowired
    private Localization loc;

    private final Planned planned;
    private final Consumer<LineChange> onChanged;
    private final FoodPicker food = new FoodPicker(false);
    private final Select<StockUnit> unit = new Select<>();
    private final FormulaField amount = new FormulaField();
    private final FormulaField size = new FormulaField();
    private final FormulaField price = new FormulaField();
    /** Typed without picking a food. */
    private String typed;

    public ReceiptLineDialog(Planned planned, String currency, Consumer<LineChange> onChanged) {
        this.planned = planned;
        this.onChanged = onChanged;
        ReceiptLine line = planned.line();
        setHeaderTitle(line.text() == null ? loc.getValue(NM_L.ENUM_RECEIPT_LINE_UNREADABLE) : line.text());
        addClassName(NomdCssStyles.DIARY_DIALOG);
        food.setLabel(loc.getValue(NM_L.LABEL_PICK_THE_FOOD));
        food.setAllowCustomValue(true);
        food.setWidthFull();
        if (planned.food() != null) {
            food.setValue(planned.food());
        } else if (line.name() != null) {
            food.setPlaceholder(line.name());
        }
        food.addCustomValueSetListener(e -> typed = e.getDetail() == null || e.getDetail().isBlank() ? null
                : e.getDetail().strip());
        food.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                typed = null;
            }
        });
        Span hint = new Span(loc.getValue(NM_L.MSG_RECEIPT_NO_FOOD));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        unit.setLabel(loc.getValue(NM_L.LABEL_AMOUNT));
        unit.setItems(StockUnit.PACKAGE, StockUnit.PIECE, StockUnit.GRAMS);
        unit.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        unit.setValue(line.unit());
        unit.addValueChangeListener(e -> showUnit());
        amount.setMin(0);
        amount.setValue(line.amount());
        size.setLabel(loc.getValue(NM_L.LABEL_SIZE_OF_ONE));
        size.setMin(0);
        size.setValue(line.size());
        price.setLabel(loc.getValue(NM_L.LABEL_PRICE));
        price.setSuffixComponent(new Span(Objects.requireNonNullElse(currency, "")));
        price.setValue(line.price());
        Div amounts = new Div(unit, amount, size, price);
        amounts.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        Div fields = new Div(food, hint, amounts);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        add(fields);
        showUnit();
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
        setWidth("36em");
    }

    private void showUnit() {
        boolean weight = unit.getValue() == StockUnit.GRAMS;
        amount.setLabel(loc.getValue(weight ? NM_L.LABEL_WEIGHT : NM_L.LABEL_HOW_MANY));
        String measure = StockTexts.measureUnit(loc, food.getValue());
        amount.setSuffixComponent(weight ? new Span(measure) : null);
        size.setVisible(!weight);
        size.setSuffixComponent(new Span(measure));
    }

    private void save() {
        if (amount.getValue() == null || amount.getValue() <= 0) {
            amount.setInvalid(true);
            return;
        }
        Food picked = food.getValue();
        boolean same = picked != null && planned.food() != null && Objects.equals(picked.getUuid(), planned.food().getUuid());
        String name = typed;
        if (picked == null && name == null && planned.food() != null) {
            // the proposed food was taken away: it goes by its name
            name = planned.line().label();
        }
        double one = size.isVisible() && size.getValue() != null ? size.getValue() : 0;
        close();
        onChanged.accept(new LineChange(same ? null : picked, picked == null ? name : null, unit.getValue(), amount.getValue(),
                one, price.getValue(), Boolean.FALSE));
    }

    void saveForTest(Food picked, String name, double count) {
        food.setValue(picked);
        typed = name;
        amount.setValue(count);
        save();
    }
}
