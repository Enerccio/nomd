package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.APIParameter;
import com.github.enerccio.llm.commons.domain.traits.APILocals;
import com.github.enerccio.llm.commons.domain.traits.APIReturn;
import com.github.enerccio.llm.commons.domain.traits.PublicAPI;
import com.github.enerccio.llm.commons.domain.traits.Extendable;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The storage of a saved recipe of the user's, on its page: not stored (a button stores it), or where it is (a
 * container, the fridge or the freezer), the day it was made, how many days it keeps and its use-by day (a warning once
 * it has passed), what is left; weighing what is left, gauging the days with the language model
 * ({@link StorageGaugeDialog}), thrown away (Eaten up is on the recipe's page). Each change is saved at once.
 */
@Configurable(preConstruction = true)
@Extendable
public class RecipeStorage extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private BatchService batchService;

    @Autowired
    private CookwareService cookwareService;

    private final Food recipe;
    private final Span status = new Span();
    private final Span note = new Span();
    private final Div fields = new Div();
    private final Div buttons = new Div();
    private final ComboBox<Cookware> container = new ComboBox<>();
    private final Select<StoragePlace> place = new Select<>();
    private final DatePicker madeOn = new DatePicker();
    private final IntegerField keepFor = new IntegerField();
    private final Button store = new Button();
    private Batch storage;
    private boolean loading;
    private Runnable onChange = () -> { };

    public RecipeStorage(Food recipe) {
        this.recipe = recipe;
    }

    /** Called when the storage was read again: after each change of it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeStorage.class),
            locals = {@APILocals(name = "title", type = Span.class),
                    @APILocals(name = "gauge", type = Button.class),
                    @APILocals(name = "weigh", type = Button.class),
                    @APILocals(name = "thrown", type = Button.class),
                    @APILocals(name = "header", type = Div.class)})
    public RecipeStorage create() {
        addClassName(NomdCssStyles.RECIPE_STORAGE);
        Span title = new Span(loc.getValue(NM_L.LABEL_STORAGE));
        title.addClassName(NomdCssStyles.RECIPE_STORAGE_TITLE);
        status.addClassName(NomdCssStyles.RECIPE_STORAGE_STATUS);
        note.addClassName(NomdCssStyles.RECIPE_STORAGE_NOTE);

        container.setLabel(loc.getValue(NM_L.LABEL_CONTAINER));
        container.setItemLabelGenerator(Cookware::getName);
        container.setClearButtonVisible(true);
        container.setPlaceholder(loc.getValue(NM_L.LABEL_NO_CONTAINER));
        place.setLabel(loc.getValue(NM_L.LABEL_STORAGE_PLACE));
        place.setItems(StoragePlace.values());
        place.setItemLabelGenerator(p -> loc.getValue(p.getLabel()));
        madeOn.setLabel(loc.getValue(NM_L.LABEL_MADE_ON));
        madeOn.setLocale(loc.getLocale());
        keepFor.setLabel(loc.getValue(NM_L.LABEL_KEEPS_FOR));
        keepFor.setMin(0);
        keepFor.setMax(730);
        keepFor.setStepButtonsVisible(true);
        keepFor.setSuffixComponent(new Span(loc.getValue(NM_L.LABEL_DAYS_UNIT)));
        keepFor.setClearButtonVisible(true);
        container.addValueChangeListener(e -> changed(e.isFromClient()));
        place.addValueChangeListener(e -> changed(e.isFromClient()));
        madeOn.addValueChangeListener(e -> changed(e.isFromClient()));
        keepFor.addValueChangeListener(e -> changed(e.isFromClient()));
        fields.add(container, place, madeOn, keepFor);
        fields.addClassName(NomdCssStyles.RECIPE_STORAGE_FIELDS);

        store.setText(loc.getValue(NM_L.LABEL_STORE));
        store.setIcon(VaadinIcon.ARCHIVE.create());
        store.addClickListener(e -> store());
        Button gauge = new Button(loc.getValue(NM_L.LABEL_GAUGE_WITH_AI), VaadinIcon.MAGIC.create(),
                e -> new StorageGaugeDialog(recipe, this::reload).open());
        gauge.setTooltipText(loc.getValue(NM_L.MSG_GAUGE_HINT));
        Button weigh = new Button(loc.getValue(NM_L.LABEL_WEIGH_LEFT), VaadinIcon.SCALE.create(), e -> openWeigh());
        Button thrown = new Button(loc.getValue(NM_L.LABEL_THROWN_AWAY), e -> close(BatchStatus.DISCARDED));
        thrown.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        buttons.add(gauge, weigh, thrown);
        buttons.addClassName(NomdCssStyles.RECIPE_STORAGE_BUTTONS);

        Div header = new Div(title, status, store);
        header.addClassName(NomdCssStyles.RECIPE_STORAGE_HEADER);
        add(header, fields, note, buttons);
        reload();
        return this;
    }

    /** Reads the storage again (after the gauge, a weighing, a diary entry). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    public void reload() {
        try {
            storage = batchService.storage(recipe);
            loading = true;
            try {
                show();
            } finally {
                loading = false;
            }
            onChange.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "pieces", type = List.class),
                    @APILocals(name = "current", type = Cookware.class)})
    private void show() throws Exception {
        boolean stored = storage != null;
        store.setVisible(!stored);
        fields.setVisible(stored);
        buttons.setVisible(stored);
        note.setVisible(stored && storage.getKeepForNote() != null);
        status.removeClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
        if (!stored) {
            status.setText(loc.getValue(NM_L.MSG_NOT_STORED));
            return;
        }
        List<Cookware> pieces = new ArrayList<>(cookwareService.findPieces());
        Cookware current = storage.getCookware() == null || storage.getCookware().isDeleted() ? null
                : storage.getCookware();
        container.setItems(pieces);
        container.setValue(current == null ? null : pieces.stream()
                .filter(p -> p.getId().equals(current.getId())).findFirst().orElse(null));
        place.setValue(storage.getPlace() == null ? StoragePlace.FRIDGE : storage.getPlace());
        madeOn.setValue(storage.getCookedOn());
        keepFor.setValue(storage.getKeepForDays());
        note.setText(storage.getKeepForNote() == null ? "" : storage.getKeepForNote());
        status.setText(statusText(storage, batchService.remaining(storage), batchService.isExpired(storage)));
        if (batchService.isExpired(storage)) {
            status.addClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
        }
    }

    /** What is left and until when: "640 g left · use by 7 Dec", or that it is past its use-by day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "batch", type = Batch.class),
                    @APIParameter(name = "left", type = Double.class),
                    @APIParameter(name = "expired", type = boolean.class)},
            locals = {@APILocals(name = "parts", type = List.class),
                    @APILocals(name = "useBy", type = LocalDate.class),
                    @APILocals(name = "day", type = String.class)})
    String statusText(Batch batch, Double left, boolean expired) {
        List<String> parts = new ArrayList<>();
        if (left != null) {
            parts.add(loc.getValue(NM_L.MSG_STORAGE_LEFT).formatted(NutrientFormat.format(left, "g", loc.getLocale())));
        }
        LocalDate useBy = batch.getUseBy();
        if (useBy == null) {
            parts.add(loc.getValue(NM_L.MSG_STORAGE_KEEPS_UNKNOWN));
        } else {
            String day = useBy.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()));
            parts.add(loc.getValue(expired ? NM_L.MSG_STORAGE_EXPIRED : NM_L.MSG_STORAGE_USE_BY).formatted(day));
        }
        return String.join(" · ", parts);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void store() {
        try {
            batchService.store(recipe, null);
            reload();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "fromClient", type = boolean.class)},
            locals = {@APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void changed(boolean fromClient) {
        if (loading || !fromClient || storage == null) {
            return;
        }
        if (keepFor.isInvalid()) {
            return;
        }
        try {
            batchService.change(storage, container.getValue(), place.getValue(), madeOn.getValue(), keepFor.getValue());
            reload();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "closed", type = BatchStatus.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void close(BatchStatus closed) {
        if (storage == null) {
            return;
        }
        try {
            batchService.close(storage, closed, null);
            reload();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Weighs what is left: the scale with the container (and its lid), or the food alone without one. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "dialog", type = Dialog.class),
                    @APILocals(name = "piece", type = Cookware.class),
                    @APILocals(name = "scale", type = FormulaField.class),
                    @APILocals(name = "lid", type = Checkbox.class),
                    @APILocals(name = "net", type = Span.class),
                    @APILocals(name = "show", type = Runnable.class),
                    @APILocals(name = "body", type = Div.class),
                    @APILocals(name = "save", type = Button.class)})
    private void openWeigh() {
        if (storage == null) {
            return;
        }
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(loc.getValue(NM_L.LABEL_WEIGH_LEFT));
        Cookware piece = storage.getCookware() == null || storage.getCookware().isDeleted() ? null
                : storage.getCookware();
        FormulaField scale = new FormulaField();
        scale.setLabel(loc.getValue(piece == null ? NM_L.LABEL_WHAT_IS_LEFT : NM_L.LABEL_WEIGHT_ON_SCALE));
        scale.setMin(0);
        scale.setSuffixComponent(new Span("g"));
        Checkbox lid = new Checkbox(loc.getValue(NM_L.LABEL_WITH_LID));
        lid.setVisible(piece != null && piece.getLidWeight() != null);
        Span net = new Span();
        net.addClassName(NomdCssStyles.DIARY_DIALOG_WEIGHT);
        Runnable show = () -> net.setText(scale.getValue() == null || piece == null ? ""
                : loc.getValue(NM_L.MSG_CONTAINER_NET).formatted(
                NutrientFormat.format(batchService.net(storage, scale.getValue(), lid.getValue()), "g", loc.getLocale()),
                NutrientFormat.format(scale.getValue(), "g", loc.getLocale())));
        scale.addValueChangeListener(e -> show.run());
        lid.addValueChangeListener(e -> show.run());
        Div body = new Div(scale, lid, net);
        body.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        dialog.add(body);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> {
            if (scale.getValue() == null || scale.getValue() < 0) {
                scale.setInvalid(true);
                return;
            }
            try {
                batchService.weigh(storage, scale.getValue(), lid.getValue(), null);
                dialog.close();
                reload();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close()), save);
        DialogShortcuts.submitWith(save);
        dialog.open();
        scale.focus();
    }

    /** For tests: the storage shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Batch.class))
    public Batch storageForTest() {
        return storage;
    }

    /** For tests: the status line. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String statusForTest() {
        return status.getText();
    }

    /** For tests: whether the status warns that it is past its use-by day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean expiredForTest() {
        return status.hasClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
    }

    /** For tests: stores it as the button does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void storeForTest() {
        store();
    }

    /** For tests: sets the days it keeps as the field does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "days", type = Integer.class)})
    public void keepForForTest(Integer days) {
        keepFor.setValue(days);
        if (storage != null && !Objects.equals(days, storage.getKeepForDays())) {
            loading = false;
            changed(true);
        }
    }
}
