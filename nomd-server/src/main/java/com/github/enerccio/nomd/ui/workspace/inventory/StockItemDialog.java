package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Objects;

/**
 * A lot of the inventory: what there is and until when, changed and saved together; opening, taking, moving and throwing
 * away, each done at once; and what happened to it.
 */
@Configurable(preConstruction = true)
public class StockItemDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockScanService scanService;

    private final Runnable onChanged;
    private Lot lot;
    private final Div content = new Div();
    private FormulaField left;
    private FormulaField size;
    private Select<StockUnit> unit;
    private Select<StapleLevel> level;
    private DatePicker until;
    private Select<StockDateKind> dateKind;
    private IntegerField openDays;
    private TextField note;
    private FoodPicker food;

    public StockItemDialog(Lot lot, Runnable onChanged) {
        this.lot = lot;
        this.onChanged = onChanged;
        addClassName(NomdCssStyles.DIARY_DIALOG);
        content.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        add(content);
        Button delete = new Button(loc.getValue(L.LABEL_DELETE), e -> ConfirmDialog.show(
                loc.getValue(NM_L.MSG_REMOVE_STOCK).formatted(StockTexts.name(loc, this.lot.item())), () -> {
                    try {
                        stockService.delete(this.lot.item(), false);
                        close();
                        onChanged.run();
                    } catch (Exception ex) {
                        UIUtils.internalServerError(loc, ex);
                    }
                }));
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(delete, new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        setWidth("38em");
        show();
    }

    private interface Action {
        Lot run() throws Exception;
    }

    /** Does one thing to the lot at once; what is there then is shown, the dialog closes when nothing is left. */
    private void run(Action action) {
        try {
            lot = action.run();
            onChanged.run();
            if (lot.isEmpty() || lot.item().getStatus() != StockStatus.OPEN) {
                close();
            } else {
                show();
            }
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void show() {
        StockItem item = lot.item();
        setHeaderTitle(StockTexts.name(loc, item));
        content.removeAll();
        Span state = new Span(StockTexts.amount(loc, lot) + " · " + StockTexts.place(loc, item.getPlace())
                + (item.getOpenedOn() == null ? "" : " · " + loc.getValue(NM_L.MSG_OPENED_ON)
                        .formatted(StockTexts.day(loc, item.getOpenedOn())))
                + (item.getFrozenOn() == null ? "" : " · " + loc.getValue(NM_L.MSG_FROZEN_ON)
                        .formatted(StockTexts.day(loc, item.getFrozenOn())))
                + (StockTexts.price(loc, item) == null ? "" : " · " + StockTexts.price(loc, item)));
        state.addClassName(NomdCssStyles.DASHBOARD_HINT);
        content.add(state, new StockPhotos(item));
        food = null;
        if (item.getFood() == null) {
            food = new FoodPicker(false);
            food.setLabel(loc.getValue(NM_L.LABEL_PICK_THE_FOOD));
            content.add(food);
        }
        content.add(actions(), amounts(), dates());
        note = new TextField(loc.getValue(NM_L.LABEL_NOTE));
        note.setValue(Objects.requireNonNullElse(item.getNote(), ""));
        note.setWidthFull();
        content.add(note, history());
    }

    private Div actions() {
        StockItem item = lot.item();
        Div buttons = new Div();
        buttons.addClassName(NomdCssStyles.KITCHENWARE_BUTTONS);
        if (lot.isEmpty()) {
            undo(buttons);
            return buttons;
        }
        if (item.getUnit() == StockUnit.PACKAGE) {
            if (item.getOpenedOn() == null) {
                buttons.add(new Button(loc.getValue(NM_L.LABEL_OPEN_PACKAGE),
                        e -> run(() -> stockService.open(lot.item(), stockService.today()))));
            } else {
                buttons.add(new Button(loc.getValue(NM_L.LABEL_NOT_OPENED), e -> run(() -> stockService.close(lot.item()))));
            }
        }
        if (!item.isStaple()) {
            buttons.add(new Button(loc.getValue(NM_L.LABEL_TAKE_OUT),
                    e -> new StockAmountDialog(lot, NM_L.LABEL_TAKE_OUT, false, (amount, place, frozen) ->
                            run(() -> stockService.take(lot.item(), amount == null ? lot.left() : amount))).open()));
        }
        buttons.add(new Button(loc.getValue(L.LABEL_MOVE),
                e -> new StockAmountDialog(lot, null, true, (amount, place, frozen) ->
                        run(() -> stockService.move(lot.item(), place, amount, frozen))).open()));
        buttons.add(new Button(loc.getValue(NM_L.LABEL_ESTIMATE_WITH_AI), e -> new KeepingDialog(lot.item(), () -> {
            try {
                lot = stockService.lot(lot.item().getUuid());
                onChanged.run();
                show();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        }).open()));
        if (!item.isStaple()) {
            buttons.add(new Button(loc.getValue(NM_L.LABEL_RAN_OUT),
                    e -> run(() -> StockNotices.ranOut(loc, stockService, lot, onChanged))));
        }
        Button away = new Button(loc.getValue(NM_L.LABEL_THROW_AWAY), e -> {
            if (lot.item().isStaple()) {
                run(() -> stockService.throwAway(lot.item(), null));
            } else {
                new StockAmountDialog(lot, NM_L.LABEL_THROW_AWAY, false, (amount, place, frozen) ->
                        run(() -> stockService.throwAway(lot.item(), amount))).open();
            }
        });
        away.addThemeVariants(ButtonVariant.LUMO_ERROR);
        buttons.add(away);
        return buttons;
    }

    /** Of food that is used up: what emptied it last is taken back when the user said it by hand. */
    private void undo(Div buttons) {
        try {
            List<StockMove> moves = stockService.moves(lot.item());
            boolean ranOut = !moves.isEmpty() && moves.getFirst().getRanOut() != null;
            if (ranOut || lot.item().getStatus() == StockStatus.THROWN_AWAY) {
                buttons.add(new Button(loc.getValue(NM_L.LABEL_UNDO), e -> run(() -> ranOut
                        ? stockService.undoRanOut(lot.item()) : stockService.undoThrowAway(lot.item()))));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div amounts() {
        StockItem item = lot.item();
        String measure = StockTexts.measureUnit(loc, item.getFood());
        unit = new Select<>();
        unit.setLabel(loc.getValue(NM_L.LABEL_AMOUNT));
        unit.setItems(StockUnit.values());
        unit.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        unit.setValue(item.getUnit());
        left = new FormulaField();
        left.setLabel(loc.getValue(NM_L.LABEL_HOW_MUCH_LEFT));
        left.setMin(0);
        left.setValue(item.isStaple() ? null : com.github.enerccio.nomd.ui.components.food.NutrientFormat.round(lot.left()));
        size = new FormulaField();
        size.setLabel(loc.getValue(NM_L.LABEL_SIZE_OF_ONE));
        size.setSuffixComponent(new Span(measure));
        size.setMin(0);
        size.setValue(item.getSize());
        level = new Select<>();
        level.setLabel(loc.getValue(NM_L.LABEL_HOW_MUCH_LEFT));
        level.setItems(StapleLevel.values());
        level.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        level.setValue(item.getLevel() == null ? StapleLevel.HAVE : item.getLevel());
        Runnable visible = () -> {
            boolean staple = unit.getValue() == StockUnit.STAPLE;
            level.setVisible(staple);
            left.setVisible(!staple);
            size.setVisible(unit.getValue() == StockUnit.PACKAGE || unit.getValue() == StockUnit.PIECE
                    && (item.getFood() == null || !item.getFood().isPerUnit()));
        };
        unit.addValueChangeListener(e -> {
            if (e.getValue() != lot.item().getUnit()) {
                left.setValue(null);
            }
            visible.run();
        });
        visible.run();
        Div row = new Div(unit, left, size, level);
        row.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        return row;
    }

    private Div dates() {
        StockItem item = lot.item();
        until = new DatePicker();
        dateKind = new Select<>();
        StockAddDialog.dates(loc, until, dateKind);
        if (item.getDateKind() == StockDateKind.ESTIMATED) {
            dateKind.setItems(StockDateKind.values());
        }
        until.setValue(item.getUntilDay());
        if (item.getDateKind() != null) {
            dateKind.setValue(item.getDateKind());
        }
        openDays = new IntegerField(loc.getValue(NM_L.LABEL_KEEPS_OPENED));
        openDays.setMin(1);
        openDays.setValue(item.getOpenDays());
        openDays.setClearButtonVisible(true);
        Div row = new Div(until, dateKind, openDays);
        row.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        if (item.getEstimateNote() != null && item.getDateKind() == StockDateKind.ESTIMATED) {
            Span why = new Span(item.getEstimateNote());
            why.addClassName(NomdCssStyles.DASHBOARD_HINT);
            Div both = new Div(row, why);
            return both;
        }
        return row;
    }

    private Details history() {
        Div moves = new Div();
        moves.addClassName(NomdCssStyles.STOCK_VALUES);
        try {
            for (StockMove move : stockService.moves(lot.item())) {
                String amount = StockTexts.amount(loc, lot.item(), Math.abs(move.getAmount()));
                moves.add(new Span(StockTexts.day(loc, move.getDay()) + " · " + loc.getValue(move.getRanOut() != null ? NM_L.LABEL_RAN_OUT
                                : move.getKind().getLabel())
                                + (move.getCooking() == null || move.getCooking().getName() == null ? ""
                                : ": " + move.getCooking().getName())),
                        new Span((move.getAmount() < 0 ? "−" : "+") + amount));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        return new Details(loc.getValue(NM_L.LABEL_INVENTORY_HISTORY), moves);
    }

    private void save() {
        StockItem item = lot.item();
        boolean staple = unit.getValue() == StockUnit.STAPLE;
        if (!staple && left.getValue() == null) {
            left.setInvalid(true);
            return;
        }
        if (openDays.isInvalid()) {
            return;
        }
        try {
            if (food != null && food.getValue() != null) {
                lot = scanService.setFood(item, food.getValue());
            }
            if (staple) {
                if (!item.isStaple() || item.getLevel() != level.getValue()) {
                    lot = stockService.setLevel(item, level.getValue());
                }
                lot = stockService.change(item, null, null, null, null, null, note.getValue());
            } else {
                boolean other = unit.getValue() != item.getUnit();
                boolean corrected = Math.abs(left.getValue() - lot.left()) > 0.01;
                lot = stockService.change(item, null, null, other ? unit.getValue() : null,
                        other || corrected ? left.getValue() : null,
                        size.isVisible() && !Objects.equals(size.getValue(), item.getSize()) ? size.getValue() : null,
                        note.getValue());
            }
            if (!Objects.equals(until.getValue(), item.getUntilDay())
                    || until.getValue() != null && dateKind.getValue() != item.getDateKind()
                    || !Objects.equals(openDays.getValue(), item.getOpenDays())) {
                boolean same = Objects.equals(until.getValue(), item.getUntilDay()) && (until.getValue() == null
                        || dateKind.getValue() == item.getDateKind());
                Integer days = openDays.getValue();
                lot = same ? stockService.update(item, one -> one.setOpenDays(days))
                        : stockService.setDate(item, until.getValue(), until.getValue() == null ? null
                                : dateKind.getValue(), days);
            }
            close();
            onChanged.run();
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** How much of the lot, and where to when it is moved. */
    @Configurable(preConstruction = true)
    static class StockAmountDialog extends Dialog {

        /** @see StockAmountDialog */
        interface Chosen {
            void accept(Double amount, StockPlace place, boolean frozen);
        }

        @Autowired
        private Localization loc;

        @Autowired
        private StockPlaceService placeService;

        StockAmountDialog(Lot lot, NM_L title, boolean moving, Chosen onChosen) {
            String text = title == null ? loc.getValue(L.LABEL_MOVE) : loc.getValue(title);
            setHeaderTitle(text + " · " + StockTexts.name(loc, lot.item()));
            Div fields = new Div();
            fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
            FormulaField amount = new FormulaField();
            amount.setLabel(loc.getValue(NM_L.LABEL_AMOUNT) + " (" + loc.getValue(lot.item().getUnit().getLabel()) + ")");
            amount.setMin(0);
            amount.setValue(com.github.enerccio.nomd.ui.components.food.NutrientFormat.round(lot.left()));
            amount.setVisible(!lot.item().isStaple());
            Select<StockPlace> place = new Select<>();
            Checkbox frozen = new Checkbox(loc.getValue(NM_L.LABEL_FREEZING_NOW));
            frozen.setVisible(false);
            if (moving) {
                place.setLabel(loc.getValue(NM_L.LABEL_PLACE));
                place.setItemLabelGenerator(value -> StockTexts.place(loc, value));
                place.addValueChangeListener(e -> {
                    boolean freezer = e.getValue() != null && e.getValue().getKind()
                            == com.github.enerccio.nomd.domain.collections.StoragePlace.FREEZER;
                    frozen.setVisible(freezer);
                    frozen.setValue(freezer);
                });
                try {
                    place.setItems(placeService.places().stream()
                            .filter(one -> !one.getId().equals(lot.item().getPlace().getId())).toList());
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
                fields.add(place, frozen);
            }
            fields.add(amount);
            add(fields);
            Button done = new Button(text, e -> {
                if (moving && place.getValue() == null) {
                    place.setInvalid(true);
                    return;
                }
                Double value = amount.getValue();
                if (amount.isVisible() && (value == null || value <= 0)) {
                    amount.setInvalid(true);
                    return;
                }
                close();
                // all that is left, said as such: rounding leaves no crumbs
                boolean all = !amount.isVisible() || value >= lot.left() - 0.01;
                onChosen.accept(all ? null : value, place.getValue(), frozen.getValue());
            });
            done.setThemeName("primary");
            getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), done);
            setWidth("24em");
        }
    }
}
