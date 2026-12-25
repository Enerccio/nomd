package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;

/** What the language model read of an unknown product, beside its photos: corrected and confirmed, or dropped. */
@Configurable(preConstruction = true)
public class ProductConfirmDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StockScanService scanService;

    private final StockItem item;
    private final Runnable onDone;
    private final TextField name = new TextField();
    private final TextField brand = new TextField();
    private final FormulaField size = new FormulaField();
    private final DatePicker until = new DatePicker();

    public ProductConfirmDialog(StockItem item, Runnable onDone) {
        this.item = item;
        this.onDone = onDone;
        create(ProductDraft.of(item.getDraft()));
    }

    private void create(ProductDraft draft) {
        setHeaderTitle(loc.getValue(NM_L.LABEL_CHECK_AND_CONFIRM));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Span hint = new Span(loc.getValue(draft.hasFood() ? NM_L.MSG_PRODUCT_DRAFT : NM_L.MSG_PRODUCT_NAME_ONLY));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        name.setLabel(loc.getValue(L.LABEL_NAME));
        name.setValue(draft.name() == null ? "" : draft.name());
        name.setWidthFull();
        brand.setLabel(loc.getValue(NM_L.LABEL_BRAND));
        brand.setValue(draft.brand() == null ? "" : draft.brand());
        // a known food keeps its name and brand
        name.setReadOnly(draft.food() != null);
        brand.setReadOnly(draft.food() != null);
        brand.setVisible(draft.hasFood());
        size.setLabel(loc.getValue(NM_L.LABEL_SIZE_OF_ONE));
        size.setSuffixComponent(new Span("g"));
        size.setMin(0);
        size.setValue(draft.size());
        until.setLabel(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        until.setLocale(loc.getLocale());
        until.setValue(draft.until() == null ? null : LocalDate.parse(draft.until()));
        Div row = new Div(brand, size, until);
        row.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        Div values = new Div();
        values.addClassName(NomdCssStyles.STOCK_VALUES);
        for (Nutrient nutrient : Nutrient.values()) {
            Double value = draft.values().get(nutrient.getCode());
            if (value != null) {
                values.add(new Span(loc.getValue(nutrient.getLabel())),
                        new Span(NutrientFormat.format(value, nutrient.getUnit().getSymbol(), loc.getLocale())));
            }
        }
        values.setVisible(values.getComponentCount() > 0);
        Div fields = new Div(new StockPhotos(item), hint, name, row, values);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        if (draft.text() != null && !draft.text().isBlank()) {
            Span text = new Span(draft.text());
            text.addClassName(NomdCssStyles.DASHBOARD_HINT);
            fields.add(text);
        }
        add(fields);
        Button drop = new Button(loc.getValue(NM_L.LABEL_DROP_DRAFT), e -> drop());
        drop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        Button save = new Button(loc.getValue(NM_L.LABEL_CONFIRM_PRODUCT), e -> save());
        save.setThemeName("primary");
        getFooter().add(drop, new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
        setWidth("36em");
    }

    private void drop() {
        try {
            scanService.dropDraft(item);
            close();
            onDone.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void save() {
        if (name.getValue().isBlank()) {
            name.setInvalid(true);
            return;
        }
        try {
            scanService.confirm(item, name.getValue().strip(), brand.getValue().strip(), size.getValue(), until.getValue());
            close();
            onDone.run();
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    void saveForTest(String text) {
        name.setValue(text);
        save();
    }
}
