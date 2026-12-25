package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Map;

/**
 * Adds food to the inventory: a food found by name or barcode (one no database here has is asked of Open Food Facts), a
 * name alone, or an unknown product with its photos; how much in packages, pieces or by weight, or as a staple; where
 * (at first where the food was the last time) and until when.
 */
@Configurable(preConstruction = true)
public class StockAddDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockScanService scanService;

    private final Runnable onAdded;
    private final FoodPicker food = new FoodPicker(false);
    private final Span found = new Span();
    private final PhotoPicks photos = new PhotoPicks();
    private final Select<StockUnit> unit = new Select<>();
    private final FormulaField amount = new FormulaField();
    private final FormulaField size = new FormulaField();
    private final Select<StockPlace> place = new Select<>();
    private final DatePicker until = new DatePicker();
    private final Select<StockDateKind> dateKind = new Select<>();
    /** What was typed without picking a food: a name, or a barcode nobody knows. */
    private String typed;

    public StockAddDialog(Runnable onAdded) {
        this.onAdded = onAdded;
        create();
    }

    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_ADD_TO_INVENTORY));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        food.setAllowCustomValue(true);
        food.addCustomValueSetListener(e -> type(e.getDetail()));
        food.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                pick(e.getValue());
            }
        });
        found.addClassName(NomdCssStyles.DASHBOARD_HINT);
        found.setVisible(false);
        Span hint = new Span(loc.getValue(NM_L.MSG_PHOTOS_OF_PRODUCT_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        unit.setLabel(loc.getValue(NM_L.LABEL_AMOUNT));
        unit.setItems(StockUnit.values());
        unit.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        unit.setValue(StockUnit.PACKAGE);
        unit.addValueChangeListener(e -> showUnit());
        amount.setMin(0);
        amount.setValue(1.0);
        size.setLabel(loc.getValue(NM_L.LABEL_SIZE_OF_ONE));
        size.setMin(0);
        Div amounts = new Div(unit, amount, size);
        amounts.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        place.setLabel(loc.getValue(NM_L.LABEL_PLACE));
        place.setItemLabelGenerator(value -> StockTexts.place(loc, value));
        dates(loc, until, dateKind);
        Div where = new Div(place, until, dateKind);
        where.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        try {
            place.setItems(placeService.places());
            place.setValue(placeService.waiting());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        Div fields = new Div(food, found, hint, photos, amounts, where);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        add(fields);
        showUnit();
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
        setWidth("36em");
        food.focus();
    }

    /** The fields of a date printed on a package. */
    static void dates(Localization loc, DatePicker until, Select<StockDateKind> kind) {
        until.setLabel(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        until.setLocale(loc.getLocale());
        until.setClearButtonVisible(true);
        kind.setItems(StockDateKind.USE_BY, StockDateKind.BEST_BEFORE);
        kind.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        kind.setValue(StockDateKind.BEST_BEFORE);
        kind.setAriaLabel(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
    }

    private void showUnit() {
        StockUnit value = unit.getValue();
        amount.setVisible(value != StockUnit.STAPLE);
        amount.setLabel(value == StockUnit.GRAMS ? loc.getValue(NM_L.LABEL_WEIGHT) : loc.getValue(NM_L.LABEL_HOW_MANY));
        String measure = StockTexts.measureUnit(loc, food.getValue());
        amount.setSuffixComponent(value == StockUnit.GRAMS ? new Span(measure) : null);
        size.setVisible(value == StockUnit.PACKAGE
                || value == StockUnit.PIECE && (food.getValue() == null || !food.getValue().isPerUnit()));
        size.setSuffixComponent(new Span(measure));
    }

    /** Something typed that is not in the list: a barcode is looked up, anything else is a name. */
    private void type(String text) {
        typed = text == null || text.isBlank() ? null : text.strip();
        found.setVisible(false);
        if (typed == null || !isBarcode(typed)) {
            return;
        }
        try {
            StockScanService.Found result = scanService.identify(typed.replace(" ", ""));
            if (result.food() != null) {
                food.setValue(result.food());
                return;
            }
            found.setText(loc.getValue(result.lookup() == StockScanService.Lookup.UNREACHABLE
                    ? NM_L.MSG_BARCODE_UNREACHABLE : NM_L.MSG_BARCODE_UNKNOWN));
            found.setVisible(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private static boolean isBarcode(String text) {
        return text.replace(" ", "").matches("\\d{8,14}");
    }

    private void pick(Food picked) {
        typed = null;
        found.setVisible(false);
        try {
            StockService.Remembered remembered = stockService.remembered(picked);
            unit.setValue(remembered.unit() == null ? StockUnit.PACKAGE : remembered.unit());
            size.setValue(remembered.size());
            if (remembered.place() != null) {
                place.setValue(remembered.place());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        showUnit();
    }

    private void save() {
        Map<ProductPhoto, byte[]> pictures = photos.getPhotos();
        Food picked = food.getValue();
        if (picked == null && typed == null && pictures.isEmpty()) {
            food.setInvalid(true);
            food.setErrorMessage(loc.getValue(NM_L.ERROR_WHAT_IS_IT));
            return;
        }
        boolean staple = unit.getValue() == StockUnit.STAPLE;
        if (!staple && (amount.getValue() == null || amount.getValue() <= 0)) {
            amount.setInvalid(true);
            return;
        }
        boolean code = picked == null && typed != null && isBarcode(typed);
        try {
            StockService.Lot lot = stockService.add(new StockService.NewLot(picked, code ? null : typed,
                    code ? typed.replace(" ", "") : null, unit.getValue(), staple ? null : amount.getValue(),
                    size.isVisible() ? size.getValue() : null, staple ? StapleLevel.HAVE : null, place.getValue(),
                    until.getValue(), until.getValue() == null ? null : dateKind.getValue(), null, null, null, null, null,
                    null, null, null));
            for (Map.Entry<ProductPhoto, byte[]> photo : pictures.entrySet()) {
                if (picked == null) {
                    scanService.addPhoto(lot.item(), photo.getKey(), photo.getValue());
                }
            }
            close();
            onAdded.run();
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: picks the food, or types a name or barcode. */
    void enterForTest(Food picked, String text, StockUnit in, Double value, Double one) {
        if (picked != null) {
            food.setValue(picked);
        } else {
            type(text);
        }
        unit.setValue(in);
        amount.setValue(value);
        size.setValue(one);
    }

    void photoForTest(ProductPhoto kind, byte[] data) {
        photos.pickForTest(kind, data);
    }

    void saveForTest() {
        save();
    }
}
