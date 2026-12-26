package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.ui.workspace.inventory.StockNotices;
import java.util.Set;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.MacroRings;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import com.vaadin.flow.component.checkbox.Checkbox;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Adds a food to a group of the day, or changes an entry: the food (searched for when adding), the amount in grams or
 * one of its portions, and the time (now when the day is today). Under them the macronutrients of the amount and its
 * part of the daily limit, as on the food's page. The search leaves out recipes past their use-by day or thrown away
 * unless Show expired is ticked; a stored recipe shows what is left and until when (a warning once it has passed), and
 * can be logged by weighing what is left: the difference from what was left is logged.
 */
@Configurable(preConstruction = true)
@Extendable
public class DiaryEntryDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private StockService stockService;

    private final LocalDate day;
    private final String group;
    private final DiaryEntry entry;
    private final boolean portionsFirst;
    private final Runnable onSaved;

    private final ComboBox<Food> search = new ComboBox<>();
    private final FormulaField amount = new FormulaField();
    private final Select<String> unit = new Select<>();
    /** The meal an added food goes to (its key; empty: Other). */
    private final Select<String> meal = new Select<>();
    private final TimePicker time = new TimePicker();
    private final Checkbox planned = new Checkbox();
    private final Span weight = new Span();
    /** The product's photo, when Open Food Facts has one. */
    private final Div photo = new Div();
    private final MacroRings rings = new MacroRings();
    private final Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
    private final Checkbox showExpired = new Checkbox();
    private final Span storageLine = new Span();
    private final Checkbox remaining = new Checkbox();
    private final Checkbox withLid = new Checkbox();
    /** What is at home of the food picked, or what the entry took. */
    private final Span stockLine = new Span();
    /** Half a package, one, the rest of the opened one: a click enters it. */
    private final Div stockPortions = new Div();
    private final Checkbox fromStock = new Checkbox();
    private Set<Long> hidden = Set.of();
    /** Of the hidden recipes, those eaten up (the others are past their use-by day or thrown away). */
    private Set<Long> eatenUp = Set.of();
    private Batch storage;
    private Double left;
    private Double presetGrams;
    private Food food;

    /**
     * @param group the key of the group to add to at first, the user may pick another ({@code null}: Other)
     * @param entry the entry to change, {@code null} to add one
     */
    public DiaryEntryDialog(LocalDate day, String group, DiaryEntry entry, boolean portionsFirst, Runnable onSaved) {
        this.day = day;
        this.group = group;
        this.entry = entry;
        this.portionsFirst = portionsFirst;
        this.onSaved = onSaved;
        this.food = entry == null ? null : entry.getFood();
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "fields", type = Div.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "amountRow", type = Div.class),
                    @APILocals(name = "storageRow", type = Div.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "cancel", type = Button.class)})
    private void create() {
        // the day, as it may not be the one in view (a food's Log, the dashboard)
        setHeaderTitle(loc.getValue(entry == null ? NM_L.LABEL_ADD_FOOD : NM_L.LABEL_EDIT_ENTRY) + " · "
                + day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc.getLocale())));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Div fields = new Div();
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        if (entry == null) {
            search.setLabel(loc.getValue(NM_L.LABEL_FOOD));
            search.setWidthFull();
            search.setItemLabelGenerator(this::searchLabel);
            search.setRenderer(OffPhotos.renderer(offPhotos, this::searchLabel));
            search.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
            search.addValueChangeListener(e -> {
                if (e.getValue() != null) {
                    pick(e.getValue());
                }
            });
            showExpired.setLabel(loc.getValue(NM_L.LABEL_SHOW_EXPIRED));
            showExpired.addClassName(NomdCssStyles.DIARY_DIALOG_PLANNED);
            showExpired.addValueChangeListener(e -> search.getDataProvider().refreshAll());
            try {
                hidden = batchService.hiddenRecipes();
                eatenUp = batchService.eatenUpRecipes();
            } catch (Exception e) {
                // nothing hidden then
            }
            fields.add(search, showExpired, meal);
            initMeal();
        } else {
            Span name = new Span(food.displayName(loc.getCurrentLanguage().code()));
            name.addClassName(NomdCssStyles.DIARY_DIALOG_FOOD);
            fields.add(name);
        }
        amount.setLabel(loc.getValue(NM_L.LABEL_AMOUNT));
        amount.setMin(0);
        amount.addValueChangeListener(e -> showWeight());
        unit.setLabel(loc.getValue(NM_L.LABEL_UNIT));
        unit.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                changeUnit(e.getOldValue(), e.getValue());
            }
            showWeight();
        });
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setStep(Duration.ofMinutes(5));
        time.setClearButtonVisible(true);
        weight.addClassName(NomdCssStyles.DIARY_DIALOG_WEIGHT);
        Div amountRow = new Div(amount, unit, time);
        amountRow.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        rings.setVisible(false);
        planned.setLabel(loc.getValue(NM_L.LABEL_PLANNED));
        planned.addClassName(NomdCssStyles.DIARY_DIALOG_PLANNED);
        storageLine.addClassName(NomdCssStyles.DIARY_DIALOG_STORAGE);
        storageLine.setVisible(false);
        remaining.setLabel(loc.getValue(NM_L.LABEL_WEIGH_LEFT));
        remaining.setTooltipText(loc.getValue(NM_L.MSG_WEIGH_LEFT_HINT));
        remaining.setVisible(false);
        remaining.addValueChangeListener(e -> remainingChanged());
        withLid.setLabel(loc.getValue(NM_L.LABEL_WITH_LID));
        withLid.setVisible(false);
        withLid.addValueChangeListener(e -> showWeight());
        Div storageRow = new Div(remaining, withLid);
        storageRow.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        photo.addClassName(NomdCssStyles.OFF_PHOTO);
        photo.setVisible(false);
        stockLine.addClassName(NomdCssStyles.DIARY_DIALOG_STORAGE);
        stockLine.setVisible(false);
        stockPortions.addClassName(NomdCssStyles.DIARY_DIALOG_PORTIONS);
        fromStock.setLabel(loc.getValue(NM_L.LABEL_FROM_STOCK));
        fromStock.setTooltipText(loc.getValue(NM_L.MSG_FROM_STOCK_HINT));
        fromStock.addClassName(NomdCssStyles.DIARY_DIALOG_PLANNED);
        fromStock.setVisible(false);
        fields.add(photo, storageLine, storageRow, stockLine, stockPortions, amountRow, fromStock, planned, weight, rings);
        add(fields);
        if (entry != null) {
            readValues();
            showPhoto();
            units();
            unit.setValue(entry.getPortion() == null || food.getPortion(entry.getPortion()) == null ? Food.GRAMS
                    : entry.getPortion());
            amount.setValue(entry.getAmount() != null ? entry.getAmount()
                    : entry.getGrams() != null ? entry.getGrams() : entry.getFactor());
            time.setValue(entry.getTime() == null ? null : LocalTime.parse(entry.getTime()));
            planned.setValue(entry.isPlanned());
            readStock();
        } else {
            try {
                UserSetting setting = settingService.getOrCreate(UserSetting.class);
                if (setting.dayOf(LocalDateTime.now()).equals(day)) {
                    time.setValue(LocalTime.now().withSecond(0).withNano(0));
                }
            } catch (Exception e) {
                // no time then
            }
        }
        initPlanned();
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        setWidth("32em");
        if (entry == null) {
            search.focus();
        } else {
            amount.focus();
        }
    }

    /** The meals of the user's groups and Other, the one the dialog was opened for picked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "names", type = Map.class),
                    @APILocals(name = "g", type = MealGroup.class),
                    @APILocals(name = "keys", type = List.class)})
    private void initMeal() {
        Map<String, String> names = new java.util.LinkedHashMap<>();
        try {
            for (MealGroup g : settingService.getOrCreate(UserSetting.class)
                    .getMealGroups()) {
                names.put(g.key(), g.name());
            }
        } catch (Exception e) {
            // Other only then
        }
        if (group != null && !names.containsKey(group)) {
            // a group the settings no longer have (a day's own): kept
            names.put(group, group);
        }
        List<String> keys = new ArrayList<>(names.keySet());
        keys.add("");
        meal.setItems(keys);
        meal.setItemLabelGenerator(key -> key.isEmpty() ? loc.getValue(NM_L.LABEL_OTHER) : names.get(key));
        meal.setLabel(loc.getValue(NM_L.LABEL_GROUP));
        meal.setWidthFull();
        meal.setValue(group == null ? "" : group);
    }

    /** The key of the meal picked, {@code null} for Other. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    private String pickedGroup() {
        return meal.getValue() == null || meal.getValue().isEmpty() ? null : meal.getValue();
    }

    /** For tests: picks the meal (its key, {@code null} for Other). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "key", type = String.class)})
    public void pickMealForTest(String key) {
        meal.setValue(key == null ? "" : key);
    }

    /**
     * The Planned box: ticked and fixed on a day ahead (what is logged there is planned); unticking it on today (the
     * food was eaten) puts the time to now, to be changed if it was eaten earlier.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void initPlanned() {
        try {
            if (diaryService.isAhead(day)) {
                planned.setValue(true);
                planned.setEnabled(false);
                planned.setTooltipText(loc.getValue(NM_L.MSG_PLANNED_AHEAD));
                return;
            }
        } catch (Exception e) {
            // as any day then
        }
        planned.addValueChangeListener(e -> {
            if (!e.isFromClient() || e.getValue()) {
                return;
            }
            try {
                if (settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now()).equals(day)) {
                    time.setValue(LocalTime.now().withSecond(0).withNano(0));
                }
            } catch (Exception ex) {
                // the time stays
            }
        });
    }

    /** Starts with the food picked (a food's Log). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "picked", type = Food.class)})
    public void withFood(Food picked) {
        // the search still finds another food
        search.setValue(picked);
    }

    /** The photo of the food's package, so that a product is told from another of a like name. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "found", type = ReferenceStore.Photos.class)})
    private void showPhoto() {
        photo.removeAll();
        ReferenceStore.Photos found = offPhotos.find(food);
        if (found != null) {
            photo.add(OffPhotos.image(offPhotos, found.photo(), OffPhotoCache.Size.FULL,
                    food.displayName(loc.getCurrentLanguage().code())), new Span(loc.getValue(NM_L.MSG_OFF_PHOTO_CREDIT)));
        }
        photo.setVisible(found != null);
    }

    /** A food picked: offered in its last amount, else one of the portion it is offered in, else 100 g. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "picked", type = Food.class)},
            locals = {@APILocals(name = "portion", type = String.class)})
    private void pick(Food picked) {
        food = picked;
        readValues();
        showPhoto();
        units();
        readStorage();
        readStock();
        if (presetGrams != null && !food.isPerUnit()) {
            unit.setValue(Food.GRAMS);
            amount.setValue(presetGrams);
            return;
        }
        if (!food.isShared() && food.getLastAmount() != null
                && (food.getLastPortion() == null || food.getPortion(food.getLastPortion()) != null)) {
            unit.setValue(food.getLastPortion() == null ? Food.GRAMS : food.getLastPortion());
            amount.setValue(food.getLastAmount());
            return;
        }
        String portion = food.isPerUnit() ? null : food.offeredPortion(portionsFirst);
        if (portion != null && food.getPortion(portion).grams() == null) {
            portion = null;
        }
        unit.setValue(portion == null ? Food.GRAMS : portion);
        amount.setValue(portion != null || food.isPerUnit() ? 1.0 : 100.0);
    }

    /**
     * A stored recipe: what is left and until when, a warning once its use-by day has passed; Weigh what is left when
     * what is left is known.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void readStorage() {
        storage = null;
        left = null;
        remaining.setValue(false);
        try {
            if (entry == null && food.isRecipe() && !food.isShared() && food.getId() != null) {
                storage = batchService.storage(food);
            }
            if (storage != null) {
                left = batchService.remaining(storage);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        storageLine.removeClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
        storageLine.setVisible(storage != null);
        remaining.setVisible(storage != null && left != null);
        withLid.setVisible(false);
        if (storage == null) {
            return;
        }
        boolean expired = false;
        try {
            expired = batchService.isExpired(storage);
        } catch (Exception e) {
            // shown as not expired
        }
        storageLine.setText(storageText(expired));
        if (expired) {
            storageLine.addClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
        }
    }

    /**
     * What is at home of the food, with its packages to pick the amount by, and whether the entry is taken off it; of an
     * entry, what it took.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "lots", type = List.class),
                    @APILocals(name = "taken", type = List.class),
                    @APILocals(name = "lot", type = StockService.Lot.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void readStock() {
        stockLine.setVisible(false);
        stockPortions.removeAll();
        fromStock.setVisible(false);
        fromStock.setValue(entry == null || !entry.isNotFromStock());
        if (food.isRecipe() || food.getId() == null) {
            return;
        }
        try {
            List<StockService.Lot> lots = stockService.ofFood(food);
            List<StockService.Taken> taken = entry == null ? List.of()
                    : stockService.takenBy(List.of(entry)).getOrDefault(entry.getId(), List.of());
            if (!taken.isEmpty()) {
                stockLine.setText(loc.getValue(NM_L.MSG_TAKEN_FROM_STOCK).formatted(StockTexts.taken(loc, taken)));
            } else if (!lots.isEmpty()) {
                stockLine.setText(loc.getValue(NM_L.MSG_AT_HOME).formatted(lots.stream()
                        .map(lot -> StockTexts.amount(loc, lot)).collect(java.util.stream.Collectors.joining(", "))));
            } else {
                // nothing to take from; an entry the user kept off the inventory can still be told so
                fromStock.setValue(entry == null || !entry.isNotFromStock());
                return;
            }
            stockLine.setVisible(true);
            fromStock.setVisible(true);
            for (StockService.Lot lot : lots) {
                if (lot.item().getUnit() == StockUnit.PACKAGE && lot.item().getSize() != null) {
                    double size = lot.item().getSize();
                    if (lot.item().getOpenedOn() != null && lot.left() < 1) {
                        portion(NM_L.MSG_THE_REST, lot.left() * size);
                    }
                    portion(NM_L.MSG_HALF_PACKAGE, size / 2);
                    portion(NM_L.MSG_ONE_PACKAGE, size);
                    break;
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "value", type = double.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private void portion(NM_L label, double value) {
        Button button = new Button(loc.getValue(label).formatted(StockTexts.measure(loc, food, value)), e -> {
            unit.setValue(Food.GRAMS);
            amount.setValue(NutrientFormat.round(value));
        });
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        stockPortions.add(button);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "expired", type = boolean.class)},
            locals = {@APILocals(name = "parts", type = List.class),
                    @APILocals(name = "day", type = String.class)})
    private String storageText(boolean expired) {
        List<String> parts = new ArrayList<>();
        parts.add(loc.getValue(storage.getPlace() == null ? NM_L.ENUM_STORAGE_PLACE_FRIDGE
                : storage.getPlace().getLabel()) + (storage.getCookware() == null ? ""
                : " · " + storage.getCookware().getName()));
        if (left != null) {
            parts.add(loc.getValue(NM_L.MSG_STORAGE_LEFT).formatted(NutrientFormat.format(left, "g", loc.getLocale())));
        }
        if (storage.getUseBy() != null) {
            String day = storage.getUseBy().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(loc.getLocale()));
            parts.add(loc.getValue(expired ? NM_L.MSG_STORAGE_EXPIRED : NM_L.MSG_STORAGE_USE_BY).formatted(day));
        }
        return String.join(" · ", parts);
    }

    /** Weigh what is left: the amount is what the scale shows (with the container), the unit grams. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "container", type = Cookware.class)})
    private void remainingChanged() {
        boolean on = remaining.getValue();
        unit.setVisible(!on);
        planned.setVisible(!on);
        Cookware container = storage == null ? null : storage.getCookware();
        withLid.setVisible(on && container != null && container.getLidWeight() != null);
        amount.setLabel(loc.getValue(!on ? NM_L.LABEL_AMOUNT
                : container == null ? NM_L.LABEL_WHAT_IS_LEFT : NM_L.LABEL_WEIGHT_ON_SCALE));
        if (on) {
            unit.setValue(Food.GRAMS);
            amount.setValue(null);
            amount.focus();
        } else if (food != null) {
            pick(food);
            return;
        }
        showWeight();
    }

    /** The grams eaten by what the scale shows of what is left, {@code null} when it can't be counted. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class))
    private Double eatenByRemaining() {
        if (!remaining.getValue() || storage == null || left == null || amount.getValue() == null) {
            return null;
        }
        return left - batchService.net(storage, amount.getValue(), withLid.getValue());
    }

    /** Starts with an amount in grams (the weighing calculator's): the food picked is offered in it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "grams", type = double.class)})
    public void withGrams(double grams) {
        presetGrams = grams;
    }

    /** Grams (units of a supplement) and the food's portions that weigh something. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "keys", type = List.class),
                    @APILocals(name = "portion", type = Portion.class)})
    private void units() {
        List<String> keys = new ArrayList<>();
        keys.add(Food.GRAMS);
        for (Portion portion : food.getPortions()) {
            if (portion.grams() != null || food.isPerUnit()) {
                keys.add(portion.key());
            }
        }
        unit.setItems(keys);
        unit.setItemLabelGenerator(key -> Food.GRAMS.equals(key) ? unitName()
                : Objects.requireNonNullElse(food.getPortion(key), new Portion(key, key, null)).name());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    private String unitName() {
        if (!food.isPerUnit()) {
            return "g";
        }
        return food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    /** The unit changed: the amount is converted so that it weighs the same. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "from", type = String.class),
                    @APIParameter(name = "to", type = String.class)},
            locals = {@APILocals(name = "grams", type = Double.class),
                    @APILocals(name = "portion", type = Portion.class)})
    private void changeUnit(String from, String to) {
        if (food == null || food.isPerUnit() || amount.getValue() == null) {
            return;
        }
        Double grams = grams(amount.getValue(), from);
        Portion portion = food.getPortion(to);
        if (grams == null) {
            return;
        }
        if (portion == null) {
            amount.setValue(NutrientFormat.round(grams));
        } else if (portion.grams() != null && portion.grams() > 0) {
            amount.setValue(NutrientFormat.round(grams / portion.grams()));
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            parameters = {@APIParameter(name = "value", type = double.class),
                    @APIParameter(name = "key", type = String.class)},
            locals = {@APILocals(name = "e", type = IllegalArgumentException.class)})
    private Double grams(double value, String key) {
        try {
            return Amounts.resolve(food, value, Food.GRAMS.equals(key) ? null : key).grams();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "eaten", type = Double.class),
                    @APILocals(name = "grams", type = Double.class)})
    private void showWeight() {
        showMacros();
        if (remaining.getValue()) {
            Double eaten = eatenByRemaining();
            weight.setText(eaten == null ? "" : loc.getValue(NM_L.MSG_REMAINING_EATEN).formatted(
                    NutrientFormat.format(batchService.net(storage, amount.getValue(), withLid.getValue()), "g",
                            loc.getLocale()),
                    NutrientFormat.format(Math.max(0, eaten), "g", loc.getLocale())));
            return;
        }
        if (food == null || amount.getValue() == null || unit.getValue() == null || Food.GRAMS.equals(unit.getValue())) {
            weight.setText("");
            return;
        }
        Double grams = grams(amount.getValue(), unit.getValue());
        weight.setText(grams == null ? "" : "= " + NutrientFormat.format(grams, "g", loc.getLocale()));
    }

    /** The food's values per 100 g (per unit), for the rings. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void readValues() {
        values.clear();
        try {
            values.putAll(foodService.getNutrients(food));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The macronutrients of the amount entered; hidden until there is a food and an amount it can be counted for. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "eaten", type = Double.class),
                    @APILocals(name = "key", type = String.class),
                    @APILocals(name = "resolved", type = Amounts.Resolved.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class)})
    private void showMacros() {
        if (remaining.getValue()) {
            Double eaten = eatenByRemaining();
            if (eaten == null || eaten <= 0) {
                rings.setVisible(false);
            } else {
                rings.show(values, eaten / 100, NutrientFormat.format(eaten, loc.getLocale()) + " g", null);
                rings.setVisible(true);
            }
            return;
        }
        if (food == null || amount.getValue() == null || amount.getValue() <= 0 || unit.getValue() == null) {
            rings.setVisible(false);
            return;
        }
        String key = Food.GRAMS.equals(unit.getValue()) ? null : unit.getValue();
        Amounts.Resolved resolved;
        try {
            resolved = Amounts.resolve(food, amount.getValue(), key);
        } catch (IllegalArgumentException e) {
            rings.setVisible(false);
            return;
        }
        rings.show(values, resolved.factor(), resolved.grams() != null && !food.isPerUnit()
                        ? NutrientFormat.format(resolved.grams(), loc.getLocale()) + " g"
                        : NutrientFormat.format(amount.getValue(), loc.getLocale()),
                food.isPerUnit() ? unitName() : key == null ? null : food.getPortion(key).name());
        rings.setVisible(true);
    }

    /** For tests: picks the food (as from the search) and enters the amount in the unit (a portion's key or grams). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "picked", type = Food.class),
                    @APIParameter(name = "value", type = double.class),
                    @APIParameter(name = "key", type = String.class)})
    public void enterForTest(Food picked, double value, String key) {
        search.setValue(picked);
        unit.setValue(key);
        amount.setValue(value);
    }

    /** For tests: ticks Weigh what is left and enters what the scale shows. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "scale", type = double.class),
                    @APIParameter(name = "lid", type = boolean.class)})
    public void remainingForTest(double scale, boolean lid) {
        remaining.setValue(true);
        withLid.setValue(lid);
        amount.setValue(scale);
    }

    /** For tests: the stored recipe's line, {@code null} when it is hidden. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String storageLineForTest() {
        return storageLine.isVisible() ? storageLine.getText() : null;
    }

    /** For tests: whether the stored recipe's line warns that it is past its use-by day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean expiredForTest() {
        return storageLine.hasClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
    }

    /** For tests: the line under the amount. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String weightForTest() {
        return weight.getText();
    }

    /** For tests: saves as the button does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void saveForTest() {
        save();
    }

    /** For tests: what the search finds for the text, with Show expired ticked or not. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "text", type = String.class),
                    @APIParameter(name = "expired", type = boolean.class)})
    public List<Food> searchForTest(String text, boolean expired) {
        showExpired.setValue(expired);
        return find(text, 0, 50).toList();
    }

    /** For tests: the line of the inventory, {@code null} when it is hidden. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String stockLineForTest() {
        return stockLine.isVisible() ? stockLine.getText() : null;
    }

    /** For tests: ticks or unticks Take from the inventory. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "value", type = boolean.class)})
    public void fromStockForTest(boolean value) {
        fromStock.setValue(value);
    }

    /** For tests: the package portions offered. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Button> portionsForTest() {
        return stockPortions.getChildren().map(Button.class::cast).toList();
    }

    /** For tests: the rings under the fields. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MacroRings.class))
    public MacroRings ringsForTest() {
        return rings;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "portion", type = String.class),
                    @APILocals(name = "timeText", type = String.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "changed", type = DiaryEntry.class),
                    @APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        if (food == null) {
            search.setInvalid(true);
            search.setErrorMessage(loc.getValue(NM_L.ERROR_PICK_FOOD));
            return;
        }
        if (amount.getValue() == null || amount.getValue() <= 0) {
            amount.setInvalid(true);
            return;
        }
        String portion = unit.getValue() == null || Food.GRAMS.equals(unit.getValue()) ? null : unit.getValue();
        String timeText = time.getValue() == null ? null : time.getValue().withSecond(0).toString();
        try {
            if (entry == null && remaining.getValue() && storage != null) {
                try {
                    batchService.logRemaining(day, storage, amount.getValue(), withLid.getValue(), pickedGroup(), timeText);
                } catch (IllegalArgumentException e) {
                    amount.setInvalid(true);
                    amount.setErrorMessage(loc.getValue(NM_L.ERROR_NOT_LESS_LEFT));
                    return;
                }
            } else if (entry == null) {
                StockNotices.last(loc, stockService, List.of(diaryService.add(day, food, amount.getValue(), portion,
                        pickedGroup(), timeText, MatchMethod.MANUAL, planned.getValue(), fromStock.getValue())));
            } else {
                boolean eaten = entry.isPlanned() && !planned.getValue();
                DiaryEntry changed = diaryService.change(entry, amount.getValue(), portion, timeText, planned.getValue());
                if (fromStock.isVisible() && fromStock.getValue() == entry.isNotFromStock()) {
                    stockService.setFromStock(entry, fromStock.getValue());
                }
                if (eaten) {
                    StockNotices.last(loc, stockService, List.of(changed));
                }
            }
            close();
            onSaved.run();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Stream.class),
            parameters = {@APIParameter(name = "text", type = String.class),
                    @APIParameter(name = "offset", type = int.class),
                    @APIParameter(name = "limit", type = int.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private Stream<Food> find(String text, int offset, int limit) {
        try {
            // recipes past their use-by day or thrown away only when asked for
            boolean all = showExpired.getValue();
            return foodService.search(text, offset + limit + (all ? 0 : hidden.size())).stream()
                    .filter(f -> !f.isDeleted() && (all || f.getId() == null || !hidden.contains(f.getId())))
                    .skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "f", type = Food.class)},
            locals = {@APILocals(name = "parts", type = List.class)})
    private String searchLabel(Food f) {
        List<String> parts = FoodSearchLabel.parts(f, loc, foodService);
        if (f.isShared()) {
            parts.add(f.getSource());
        } else if (f.isRecipe()) {
            parts.add(loc.getValue(NM_L.ENUM_FOOD_KIND_RECIPE));
            if (f.getId() != null && hidden.contains(f.getId())) {
                parts.add(loc.getValue(eatenUp.contains(f.getId()) ? NM_L.MSG_EATEN_UP_TAG : NM_L.MSG_EXPIRED_TAG));
            }
        }
        return String.join(" · ", parts);
    }
}
