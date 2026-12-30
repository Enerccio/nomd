package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.ui.workspace.inventory.PlannerDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.RecipeAtHome;
import com.github.enerccio.nomd.ui.workspace.sharing.ShareDialog;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryDayMemory;
import java.time.LocalDateTime;
import java.time.LocalDate;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.domain.label.NutritionCheck;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.OffSendService;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.BarcodeView;
import com.github.enerccio.nomd.ui.components.food.LabelEntry;
import com.github.enerccio.nomd.ui.components.food.NutrientDetails;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.components.food.NutritionLabel;
import com.github.enerccio.nomd.ui.components.food.PortionTable;
import com.github.enerccio.nomd.ui.components.food.RecipeIngredients;
import com.github.enerccio.nomd.ui.components.food.RecipeFrying;
import com.github.enerccio.nomd.ui.components.food.RecipeStorage;
import com.github.enerccio.nomd.ui.components.food.FoodPhoto;
import com.github.enerccio.nomd.ui.components.food.MacroRings;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One food, in place of the list it was picked from: its name and category, barcodes, portions and the default one,
 * the share of energy of its macronutrients and of the daily limit, its nutrition label (with the fields to enter it,
 * when the food is the user's own), a note and the other nutrients. A food of a database is read only; Duplicate makes
 * it the user's own. A recipe shows its ingredients and final weight above the rest; its values are computed from them
 * as they are edited (read only), and its portions are by count or of a fixed weight.
 */
@Configurable
@Extendable
public class FoodItemView {

    /** The default portion's item that follows the user's setting. */
    static final String DEFAULT = "";

    @Autowired
    private BatchService batchService;
    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private OffSendService offSendService;

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private NutrientEstimateService estimateService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private User currentUser;

    private Food food;
    private final Runnable onBack;
    private final Consumer<Food> onOpen;
    private Consumer<Food> onOpenIngredient = food -> { };

    private boolean editable;
    private boolean valuesEditable;
    private UserSetting setting;

    // the values as edited and as saved, per 100 g (per unit)
    private final Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
    private Map<Nutrient, Double> savedValues = new EnumMap<>(Nutrient.class);
    // the values of the user's own nutrients, as edited and as saved
    private final Map<String, Double> ownValues = new java.util.HashMap<>();
    private Map<String, Double> savedOwnValues = new java.util.HashMap<>();

    private Div root;
    /** The title and the buttons: built again once a new food is saved (Log, Delete and the rest need its id). */
    private Component header;
    private H3 title;
    private TextField nameField;
    private ComboBox<String> categoryField;
    private ComboBox<String> brandField;
    private TextField unitField;
    private FormulaField unitGramsField;
    private Button saveButton;
    /** Shown while the food as saved has a product's barcode. */
    private Button sendOffButton;
    /** A saved recipe of the user's: whether it is eaten up, saved at once. */
    private Checkbox eatenUp;
    private BarcodeView barcodes;
    private PortionTable portions;
    private Select<String> defaultPortion;
    private MacroRings rings;
    private FoodPhoto photoView;
    private RecipeAssistantDialog assistant;
    private Select<LabelTemplate> templateSelect;
    private RadioButtonGroup<Boolean> viewBasis;
    private NutritionLabel label;
    private Div hints;
    private LabelEntry entry;
    private TextArea notes;
    private TextField aiDescription;
    /** The user's description of the food as saved, "" for none. */
    private String savedDescription = "";
    private NutrientDetails details;
    private RecipeIngredients ingredients;
    private RecipeFrying frying;
    private RecipeStorage storage;
    private RecipeAtHome atHome;
    private Button duplicateButton;
    private boolean loading;
    // the values the language model estimated
    private Set<Nutrient> estimated = Set.of();
    // the vitamins and minerals copied from measured foods, with their references
    private Map<Nutrient, String> referenced = Map.of();

    /**
     * @param food   the food to show
     * @param onBack back to the list
     * @param onOpen shows another food instead (a copy just made)
     */
    public FoodItemView(Food food, Runnable onBack, Consumer<Food> onOpen) {
        this.food = food;
        this.onBack = onBack;
        this.onOpen = onOpen;
    }

    /** The food in the page's address: its uuid, a reference database's food by its source, {@code new} until saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String getAddress() {
        if (food.isTransient()) {
            return food.getSource() + ":" + food.getSourceId();
        }
        return food.getId() == null ? "new" : food.getUuid();
    }

    /** Called with an ingredient's food the user double-clicked in a recipe. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpenIngredient", type = Consumer.class)})
    public void setOnOpenIngredient(Consumer<Food> onOpenIngredient) {
        this.onOpenIngredient = onOpenIngredient;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "sharedBy", type = Span.class)})
    public Component create() throws Exception {
        setting = settingService.getOrCreate(UserSetting.class);
        // a new food (not saved yet) is the user's
        editable = food.getId() == null && !food.isTransient()
                || !food.isShared() && !food.isDeleted() && food.getOwner().getId().equals(currentUser.getId());
        // a recipe's values come from its ingredients
        valuesEditable = editable && !food.isRecipe();
        root = new Div();
        root.addClassName(NomdCssStyles.FOOD_ITEM);
        header = createHeader();
        root.add(header);
        if (editable) {
            root.add(createNameRow());
        } else {
            root.add(createSubtitle());
        }
        if (editable && food.getSharedBy() != null) {
            Span sharedBy = new Span(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SHARED_BY), food.getSharedBy()));
            sharedBy.addClassName(NomdCssStyles.FOOD_ITEM_SUBTITLE);
            root.add(sharedBy);
        }
        if (food.isRecipe()) {
            ingredients = new RecipeIngredients(editable).create();
            ingredients.setOnChange(this::ingredientsChanged);
            ingredients.setOnOpen(onOpenIngredient::accept);
            root.add(ingredients);
            frying = new RecipeFrying(editable);
            frying.setOnChange(this::ingredientsChanged);
            frying.setDraft(this::recipeDraft);
            root.add(frying);
            if (editable && food.getId() != null) {
                // where the cooked recipe is kept, what is left and how long it keeps
                storage = new RecipeStorage(food).create();
                storage.setOnChange(this::showEatenUp);
                atHome = new RecipeAtHome(food, this::leave, storage::reload);
                root.add(atHome, storage);
            }
        }
        root.add(createTop(), createLabelRow(), createDescription(), createNotes(), createDetails());
        photoView.pasteInto(root);
        load();
        return root;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "back", type = Button.class),
                    @APILocals(name = "duplicate", type = Button.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "share", type = Button.class),
                    @APILocals(name = "log", type = Button.class),
                    @APILocals(name = "assistant", type = Button.class),
                    @APILocals(name = "estimate", type = Button.class),
                    @APILocals(name = "menu", type = ContextMenu.class),
                    @APILocals(name = "e", type = Exception.class)})
    private Component createHeader() {
        Button back = new Button(VaadinIcon.ARROW_LEFT.create(), e -> leave(onBack));
        back.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        back.setTooltipText(loc.getValue(NM_L.LABEL_BACK));
        back.setAriaLabel(loc.getValue(NM_L.LABEL_BACK));
        title = new H3();
        title.addClassName(NomdCssStyles.FOOD_ITEM_TITLE);
        Button duplicate = new Button(loc.getValue(NM_L.LABEL_DUPLICATE), VaadinIcon.COPY.create(),
                e -> leave(this::duplicate));
        duplicate.setTooltipText(loc.getValue(editable ? NM_L.MSG_DUPLICATE_HINT : NM_L.MSG_DUPLICATE_SHARED_HINT));
        duplicateButton = duplicate;
        Div header = new Div(back, title, duplicate);
        header.addClassName(NomdCssStyles.FOOD_ITEM_HEADER);
        addVersionButtons(header);
        if (editable && food.getId() != null) {
            Button share = new Button(loc.getValue(NM_L.LABEL_SHARE_WITH_USER), VaadinIcon.SHARE.create(),
                    e -> leave(() -> new ShareDialog(food).open()));
            header.add(share);
        }
        sendOffButton = new Button(loc.getValue(NM_L.LABEL_SEND_TO_OFF), VaadinIcon.UPLOAD.create(),
                e -> leave(() -> new OffSendDialog(food).open()));
        sendOffButton.setVisible(offSendService.barcode(food) != null);
        header.add(sendOffButton);
        if (!food.isDeleted() && (food.getId() != null || food.isTransient())) {
            // to the day the diary is on (today, or the day it was left on)
            Button log = new Button(loc.getValue(NM_L.LABEL_LOG_FOOD), VaadinIcon.PLUS.create(), e -> leave(this::logFood));
            log.setTooltipText(loc.getValue(NM_L.MSG_LOG_FOOD_HINT));
            header.add(log);
        }
        if (editable && food.isRecipe() && food.getId() != null) {
            eatenUp = new Checkbox(loc.getValue(NM_L.LABEL_EATEN_UP));
            eatenUp.setTooltipText(loc.getValue(NM_L.MSG_EATEN_UP_HINT));
            eatenUp.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    markEatenUp(e.getValue());
                }
            });
            header.add(eatenUp);
            showEatenUp();
        }
        if (editable && food.isRecipe()) {
            Button assistant = new Button(loc.getValue(NM_L.LABEL_ASSISTANT), VaadinIcon.MAGIC.create(),
                    e -> openAssistant());
            assistant.setTooltipText(loc.getValue(NM_L.MSG_RECIPE_ASSISTANT_HINT));
            header.add(assistant);
        }
        try {
            // the food (a recipe's ingredients, down to their foods) lacking values the user may set: water, fiber,
            // sugars estimated, vitamins and minerals copied from measured foods
            boolean water = food.getId() != null && estimateService.candidates(food).stream()
                    .anyMatch(NutrientEstimateService.Candidate::writable);
            boolean micro = food.getId() != null && estimateService.microCandidates(food).stream()
                    .anyMatch(NutrientEstimateService.Candidate::writable);
            if (water || micro) {
                Button estimate = new Button(loc.getValue(NM_L.LABEL_ESTIMATE_VALUES), VaadinIcon.MAGIC.create());
                ContextMenu menu = new ContextMenu(estimate);
                menu.setOpenOnClick(true);
                menu.addItem(loc.getValue(NM_L.LABEL_ESTIMATE_WATER_FIBER_SUGARS), e -> leave(this::estimateValues))
                        .setEnabled(water);
                menu.addItem(loc.getValue(NM_L.LABEL_ESTIMATE_MICRO), e -> leave(this::estimateMicro))
                        .setEnabled(micro);
                header.add(estimate);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        if (editable) {
            saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save(() -> { }));
            saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            saveButton.setEnabled(false);
            header.add(saveButton);
        }
        addRemoveButtons(header);
        return header;
    }

    /** Shows whether the recipe is eaten up. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void showEatenUp() {
        try {
            eatenUp.setValue(Boolean.TRUE.equals(batchService.eatenUp(List.of(food)).get(food.getId())));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Marks the recipe eaten up or not; its storage follows. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "eaten", type = boolean.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void markEatenUp(boolean eaten) {
        try {
            batchService.setEatenUp(List.of(food), eaten);
            storage.reload();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: the checkbox Eaten up, {@code null} for none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Checkbox.class))
    public Checkbox eatenUpForTest() {
        return eatenUp;
    }

    /** The user's own food gets Merge into… (not a recipe) and Delete. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "header", type = Div.class)},
            locals = {@APILocals(name = "name", type = String.class),
                    @APILocals(name = "merge", type = Button.class),
                    @APILocals(name = "delete", type = Button.class)})
    private void addRemoveButtons(Div header) {
        if (!editable || food.getId() == null || food.isTransient()) {
            return;
        }
        String name = food.displayName(loc.getCurrentLanguage().code());
        if (!food.isRecipe()) {
            Button merge = new Button(loc.getValue(NM_L.LABEL_MERGE_INTO_BUTTON), VaadinIcon.COMPRESS_SQUARE.create(),
                    e -> leave(() -> new MergeFoodDialog(food, this::merged).open()));
            merge.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            merge.setTooltipText(loc.getValue(NM_L.MSG_MERGE_INTO_HINT));
            header.add(merge);
        }
        Button delete = new Button(loc.getValue(L.LABEL_DELETE), VaadinIcon.TRASH.create(),
                e -> ConfirmDialog.show(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_DELETE_FOOD_CONFIRM), name),
                        this::delete, () -> { }));
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        header.add(delete);
    }

    /** After a merge: the food it went into. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "into", type = Food.class)})
    private void merged(Food into) {
        Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_FOOD_MERGED),
                into.displayName(loc.getCurrentLanguage().code())));
        onOpen.accept(into);
    }

    /** The food to the trash, back to the list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void delete() {
        try {
            foodService.delete(foodService.find(food.getId()), false);
            Notification.success(loc.getValue(NM_L.MSG_FOOD_DELETED));
            onBack.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "row", type = Div.class)})
    private Component createNameRow() throws Exception {
        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setValueChangeMode(ValueChangeMode.EAGER);
        nameField.addClassName(NomdCssStyles.FOOD_ITEM_NAME);
        nameField.addValueChangeListener(e -> {
            title.setText(e.getValue());
            changed();
        });
        categoryField = new ComboBox<>(loc.getValue(NM_L.LABEL_CATEGORY));
        categoryField.setItems(foodEditService.categories());
        categoryField.setAllowCustomValue(true);
        categoryField.setClearButtonVisible(true);
        categoryField.addCustomValueSetListener(e -> categoryField.setValue(e.getDetail()));
        categoryField.addValueChangeListener(e -> changed());
        categoryField.addClassName(NomdCssStyles.FOOD_ITEM_CATEGORY);
        brandField = new ComboBox<>(loc.getValue(NM_L.LABEL_BRAND));
        brandField.setItems(foodEditService.brands());
        brandField.setAllowCustomValue(true);
        brandField.setClearButtonVisible(true);
        brandField.addCustomValueSetListener(e -> brandField.setValue(e.getDetail()));
        brandField.addValueChangeListener(e -> changed());
        brandField.addClassName(NomdCssStyles.FOOD_ITEM_BRAND);
        Div row = new Div(nameField, brandField, categoryField);
        if (food.isPerUnit()) {
            // a supplement's values are per unit: what one is called (tablet, capsule, scoop)
            unitField = new TextField(loc.getValue(NM_L.LABEL_UNIT_NAME));
            unitField.setPlaceholder(loc.getValue(NM_L.MSG_UNIT_PLACEHOLDER));
            unitField.setValueChangeMode(ValueChangeMode.EAGER);
            unitField.addValueChangeListener(e -> changed());
            unitField.addClassName(NomdCssStyles.FOOD_ITEM_UNIT);
            // what one unit weighs: grams of a dose, and the weight of the portions of units
            unitGramsField = new FormulaField(loc.getValue(NM_L.LABEL_UNIT_GRAMS));
            unitGramsField.setMin(0);
            unitGramsField.setSuffixComponent(new Span("g"));
            unitGramsField.setTooltipText(loc.getValue(NM_L.MSG_UNIT_GRAMS_HINT));
            unitGramsField.setValueChangeMode(ValueChangeMode.LAZY);
            unitGramsField.addValueChangeListener(e -> {
                if (portions != null) {
                    portions.setUnitGrams(unitGrams());
                }
                changed();
            });
            unitGramsField.addClassName(NomdCssStyles.FOOD_ITEM_UNIT);
            row.add(unitField, unitGramsField);
        }
        row.addClassName(NomdCssStyles.FOOD_ITEM_NAME_ROW);
        return row;
    }

    /** A read-only food: where it is from and its category under the name. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "parts", type = List.class),
                    @APILocals(name = "subtitle", type = Span.class)})
    private Component createSubtitle() {
        List<String> parts = new ArrayList<>();
        if (food.isShared()) {
            parts.add(food.getSource());
        }
        if (food.getBrand() != null) {
            parts.add(food.getBrand());
        }
        if (food.getCategory() != null) {
            parts.add(food.getCategory());
        }
        Span subtitle = new Span(String.join(" · ", parts));
        subtitle.addClassName(NomdCssStyles.FOOD_ITEM_SUBTITLE);
        return subtitle;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "portionColumn", type = Div.class),
                    @APILocals(name = "ringColumn", type = Div.class),
                    @APILocals(name = "top", type = Div.class)})
    private Component createTop() {
        barcodes = new BarcodeView(editable).create();
        barcodes.setOnChange(this::changed);

        portions = new PortionTable(editable, food.isRecipe(), food.isPerUnit()).create();
        portions.setOnSelect(portion -> {
            if (!loading) {
                portionChanged();
            }
        });
        portions.setOnChange(() -> {
            updateDefaultPortionItems();
            portionChanged();
            changed();
        });
        defaultPortion = new Select<>();
        defaultPortion.setLabel(loc.getValue(NM_L.LABEL_DEFAULT_PORTION));
        defaultPortion.setReadOnly(!editable);
        defaultPortion.addValueChangeListener(e -> changed());
        defaultPortion.addClassName(NomdCssStyles.FOOD_ITEM_DEFAULT_PORTION);
        Div portionColumn = new Div(portions, defaultPortion);
        portionColumn.addClassName(NomdCssStyles.FOOD_ITEM_PORTIONS);

        rings = new MacroRings();
        templateSelect = new Select<>();
        templateSelect.setLabel(loc.getValue(NM_L.LABEL_NUTRITION_LABEL));
        templateSelect.setItemLabelGenerator(template -> NutrientFormat.templateName(loc, template));
        templateSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                rememberTemplate(e.getValue());
            }
            if (!loading && e.getValue() != null) {
                templateChanged();
            }
        });
        templateSelect.addClassName(NomdCssStyles.FOOD_ITEM_TEMPLATE);
        Div ringColumn = new Div(rings, templateSelect);
        ringColumn.addClassName(NomdCssStyles.FOOD_ITEM_RING_COLUMN);

        photoView = new FoodPhoto(editable);
        photoView.setOnChange(this::changed);
        Div top = new Div(photoView, barcodes, portionColumn, ringColumn);
        top.addClassName(NomdCssStyles.FOOD_ITEM_TOP);
        return top;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "labelColumn", type = Div.class),
                    @APILocals(name = "row", type = Div.class)})
    private Component createLabelRow() {
        viewBasis = new RadioButtonGroup<>();
        viewBasis.setItems(false, true);
        viewBasis.setValue(false);
        viewBasis.addValueChangeListener(e -> {
            if (!loading) {
                refresh(true);
            }
        });
        label = new NutritionLabel();
        hints = new Div();
        hints.addClassName(NomdCssStyles.FOOD_ITEM_HINTS);
        Div labelColumn = new Div(viewBasis, label, hints);
        labelColumn.addClassName(NomdCssStyles.FOOD_ITEM_LABEL_COLUMN);
        Div row = new Div(labelColumn);
        row.addClassName(NomdCssStyles.FOOD_ITEM_LABEL_ROW);
        if (valuesEditable) {
            entry = new LabelEntry(values);
            entry.setOnChange(() -> {
                refresh(false);
                changed();
            });
            entry.setOnBasisChange(perPortion -> {
                saveSetting(fresh -> fresh.setLabelEntryPerPortion(perPortion));
                refresh(true);
            });
            row.add(entry);
        }
        return row;
    }

    /**
     * The user's own description of the food for the language model, of any food: with the rest of an editable food
     * when it is saved, at once for a food the user can't edit (a shared one).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class))
    private Component createDescription() {
        aiDescription = new TextField(loc.getValue(NM_L.LABEL_AI_DESCRIPTION));
        aiDescription.setPlaceholder(loc.getValue(NM_L.MSG_AI_DESCRIPTION_PLACEHOLDER));
        aiDescription.setHelperText(loc.getValue(NM_L.MSG_AI_DESCRIPTION_HINT));
        aiDescription.setMaxLength(FoodDescriptionService.MAX_LENGTH);
        aiDescription.setClearButtonVisible(true);
        aiDescription.addClassName(NomdCssStyles.FOOD_ITEM_DESCRIPTION);
        boolean saved = food.getId() != null && !food.isTransient() && !food.isDeleted();
        if (editable) {
            aiDescription.setValueChangeMode(ValueChangeMode.LAZY);
            aiDescription.addValueChangeListener(e -> changed());
        } else {
            aiDescription.setReadOnly(!saved);
            aiDescription.setValueChangeMode(ValueChangeMode.ON_CHANGE);
            aiDescription.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    saveDescription();
                }
            });
        }
        return aiDescription;
    }

    /** Saves the description of a food the user can't edit otherwise. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void saveDescription() {
        try {
            foodDescriptionService.setDescription(food, aiDescription.getValue());
            savedDescription = aiDescription.getValue().strip();
            Notification.success(loc.getValue(NM_L.MSG_AI_DESCRIPTION_SAVED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "url", type = String.class),
                    @APILocals(name = "source", type = Div.class),
                    @APILocals(name = "both", type = Div.class)})
    private Component createNotes() {
        notes = new TextArea(loc.getValue(NM_L.LABEL_NOTE));
        notes.setReadOnly(!editable);
        notes.setValueChangeMode(ValueChangeMode.LAZY);
        notes.addValueChangeListener(e -> changed());
        notes.addClassName(NomdCssStyles.FOOD_ITEM_NOTES);
        String url = food.isRecipe() ? food.getSourceUrl() : null;
        if (url == null || !url.matches("(?i)https?://.+")) {
            return notes;
        }
        Div source = new Div(new Span(loc.getValue(NM_L.LABEL_RECIPE_PAGE) + ":"), PlannerDialog.page(url));
        source.addClassName(NomdCssStyles.STOCK_ABOUT);
        Div both = new Div(notes, source);
        both.addClassName(NomdCssStyles.FOOD_ITEM_SOURCE);
        return both;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class))
    private Component createDetails() {
        details = new NutrientDetails(valuesEditable, values, ownValues).create();
        details.setOnChange(() -> {
            refresh(false);
            changed();
        });
        return details;
    }

    /** Shows the food as saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "oil", type = List.class),
                    @APILocals(name = "selected", type = String.class),
                    @APILocals(name = "description", type = String.class),
                    @APILocals(name = "templates", type = List.class)})
    private void load() throws Exception {
        loading = true;
        try {
            values.clear();
            values.putAll(foodService.getNutrients(food));
            estimated = food.getId() == null ? Set.of() : estimateService.estimated(food);
            referenced = food.getId() == null ? Map.of() : estimateService.referenced(food);
            savedValues = new EnumMap<>(Nutrient.class);
            savedValues.putAll(values);
            ownValues.clear();
            ownValues.putAll(ownNutrientService.values(food));
            savedOwnValues = new java.util.HashMap<>(ownValues);
            title.setText(food.displayName(loc.getCurrentLanguage().code()));
            photoView.show(food);
            duplicateButton.setEnabled(food.getId() != null || food.isTransient());
            sendOffButton.setVisible(offSendService.barcode(food) != null);
            if (ingredients != null) {
                ingredients.show(food, savedIngredients(false), food.getCookedWeight(), setting.isPortionsFirst());
                List<RecipeIngredient> oil = savedIngredients(true);
                frying.show(food, oil.isEmpty() ? null : oil.getFirst());
                ingredients.setRawWeight(food.getRawWeight() == null ? 0 : food.getRawWeight());
                portions.setFinalWeight(food.getFinalWeight());
            }
            if (editable) {
                nameField.setValue(food.getName() == null ? "" : food.getName());
                categoryField.setValue(food.getCategory());
                brandField.setValue(food.getBrand());
                if (unitField != null) {
                    unitField.setValue(food.getUnitName() == null ? "" : food.getUnitName());
                    unitGramsField.setValue(food.getUnitGrams());
                }
            }
            barcodes.setBarcodes(food.getBarcodes());
            // the portion the food is offered in (none for grams): the label shows it, or 100 g
            String selected = food.offeredPortion(setting.isPortionsFirst());
            portions.setUnitGrams(food.getUnitGrams());
            portions.setPortions(food.getPortions(), selected);
            updateDefaultPortionItems();
            defaultPortion.setValue(food.getDefaultPortion() == null ? DEFAULT : food.getDefaultPortion());
            notes.setValue(food.getNotes() == null ? "" : food.getNotes());
            String description = foodDescriptionService.describe(food);
            savedDescription = description == null ? "" : description;
            aiDescription.setValue(savedDescription);
            List<LabelTemplate> templates = setting.getLabelTemplates();
            templateSelect.setItems(templates);
            templateSelect.setValue(setting.getLabelTemplate());
            viewBasis.setValue(selected != null && portionUsable(portions.getSelected()));
            if (entry != null) {
                entry.setCarbsWithoutFiber(food.isCarbsWithoutFiber());
                entry.show(setting.getLabelTemplate(), setting.isLabelEntryPerPortion(), portions.getSelected(),
                        food.isPerUnit());
            }
        } finally {
            loading = false;
        }
        refresh(true);
        updateSave();
    }

    /** The label template was picked: everything that follows its lines. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void templateChanged() {
        if (entry != null) {
            entry.show(templateSelect.getValue(), setting.isLabelEntryPerPortion(), portions.getSelected(),
                    food.isPerUnit());
        }
        refresh(true);
    }

    /** The selected portion (or its weight) changed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void portionChanged() {
        if (entry != null) {
            entry.setPortion(portions.getSelected());
        }
        refresh(true);
    }

    /**
     * Draws what follows the values: the label, the rings, the hints and (when {@code withDetails}) the other
     * nutrients, which are fields being typed in otherwise.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "withDetails", type = boolean.class)},
            locals = {@APILocals(name = "template", type = LabelTemplate.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "basis", type = String.class),
                    @APILocals(name = "detailsBasis", type = String.class)})
    private void refresh(boolean withDetails) {
        LabelTemplate template = templateSelect.getValue();
        if (template == null) {
            return;
        }
        Portion portion = portions.getSelected();
        boolean portionUsable = portionUsable(portion);
        viewBasis.setItemLabelGenerator(perPortion -> perPortion
                ? (portionUsable ? portionText(portion) : loc.getValue(NM_L.LABEL_PER_PORTION))
                : baseText());
        viewBasis.setItemEnabledProvider(perPortion -> !perPortion || portionUsable);
        boolean perPortion = Boolean.TRUE.equals(viewBasis.getValue()) && portionUsable;
        double factor = !perPortion ? 1 : food.isPerUnit() ? portion.unitCount() : portion.grams() / 100.0;
        String basis = perPortion ? portionText(portion) : baseText();
        label.show(template, values, factor, basis);
        rings.show(values, factor, food.isPerUnit() ? NutrientFormat.format(factor, loc.getLocale())
                        : NutrientFormat.format(perPortion ? portion.grams() : 100, loc.getLocale()) + " g",
                food.isPerUnit() ? unitName() : (perPortion ? portion.name() : null));
        drawHints();
        if (withDetails) {
            double detailsFactor = entry != null ? entry.getFactor() : factor;
            String detailsBasis = entry != null
                    ? (entry.isPerPortion() ? portionText(portion) : baseText()) : basis;
            details.show(LabelItems.nutrientsOf(template), detailsFactor, detailsBasis);
            if (entry != null) {
                entry.showValues();
            }
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "hint", type = NutritionCheck.Hint.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "line", type = Div.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "value", type = Double.class),
                    @APILocals(name = "copied", type = Map.class)})
    private void drawHints() {
        hints.removeAll();
        Locale locale = loc.getLocale();
        for (NutritionCheck.Hint hint : NutritionCheck.check(values, food.isPerUnit())) {
            String text = switch (hint.kind()) {
                case ENERGY_LOW, ENERGY_HIGH -> String.format(locale, loc.getValue(
                                hint.kind() == NutritionCheck.Kind.ENERGY_LOW ? NM_L.MSG_HINT_ENERGY_LOW : NM_L.MSG_HINT_ENERGY_HIGH),
                        Math.round(hint.amounts().get(0)), range(hint.amounts().get(1), hint.amounts().get(2)));
                case OVER_WEIGHT -> String.format(locale, loc.getValue(NM_L.MSG_HINT_OVER_WEIGHT),
                        NutrientFormat.format(hint.amounts().getFirst(), locale));
                case PART_OVER_WHOLE -> String.format(locale, loc.getValue(NM_L.MSG_HINT_PART_OVER_WHOLE),
                        partNames(hint.nutrients()), loc.getValue(hint.nutrients().getFirst().getLabel()));
            };
            Div line = new Div(VaadinIcon.WARNING.create(), new Span(text));
            line.addClassName(NomdCssStyles.FOOD_ITEM_HINT);
            hints.add(line);
        }
        if (entry != null ? entry.isCarbsWithoutFiber() : food.isCarbsWithoutFiber()) {
            Div line = new Div(VaadinIcon.INFO_CIRCLE.create(), new Span(loc.getValue(NM_L.MSG_HINT_CARBS_WITHOUT_FIBER)));
            line.addClassName(NomdCssStyles.FOOD_ITEM_HINT);
            hints.add(line);
        }
        for (Nutrient nutrient : estimated) {
            Double value = values.get(nutrient);
            if (value != null && value.equals(savedValues.get(nutrient))) {
                Div line = new Div(VaadinIcon.MAGIC.create(), new Span(String.format(locale,
                        loc.getValue(NM_L.MSG_HINT_VALUE_ESTIMATED), loc.getValue(nutrient.getLabel()),
                        NutrientFormat.format(value, locale))));
                line.addClassName(NomdCssStyles.FOOD_ITEM_HINT);
                hints.add(line);
            }
        }
        // the copied vitamins and minerals, a line per set of references
        Map<String, List<String>> copied = new LinkedHashMap<>();
        referenced.forEach((nutrient, references) -> {
            Double value = values.get(nutrient);
            if (value != null && value.equals(savedValues.get(nutrient))) {
                copied.computeIfAbsent(references, key -> new ArrayList<>()).add(loc.getValue(nutrient.getLabel()));
            }
        });
        copied.forEach((references, names) -> {
            Div line = new Div(VaadinIcon.MAGIC.create(), new Span(String.format(locale,
                    loc.getValue(NM_L.MSG_HINT_VALUES_REFERENCED), String.join(", ", names), references)));
            line.addClassName(NomdCssStyles.FOOD_ITEM_HINT);
            hints.add(line);
        });
    }

    /** The food's missing vitamins and minerals (a recipe's ingredients'), copied from measured foods with AI. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateMicro() {
        try {
            new MicroEstimateDialog(estimateService.microCandidates(food), () -> {
                try {
                    Food fresh = foodService.find(food.getId());
                    onOpen.accept(fresh == null ? food : fresh);
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            }).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The food's missing water, fiber and sugars, or its ingredients' down to their foods, estimated with AI. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateValues() {
        try {
            new NutrientEstimateDialog(estimateService.candidates(food), () -> {
                try {
                    Food fresh = foodService.find(food.getId());
                    onOpen.accept(fresh == null ? food : fresh);
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            }).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "nutrients", type = List.class)},
            locals = {@APILocals(name = "names", type = List.class),
                    @APILocals(name = "part", type = Nutrient.class)})
    private String partNames(List<Nutrient> nutrients) {
        List<String> names = new ArrayList<>();
        for (Nutrient part : nutrients.subList(1, nutrients.size())) {
            names.add(loc.getValue(part.getLabel()));
        }
        return String.join(" + ", names);
    }

    /** The ingredients or the final weight changed: the values, the weights and all that shows them follow. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "computed", type = FoodService.RecipeValues.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void ingredientsChanged() {
        try {
            FoodService.RecipeValues computed = foodService.computeValues(allIngredients(),
                    ingredients.getCookedWeight());
            values.clear();
            values.putAll(computed.per100());
            ingredients.setRawWeight(computed.rawWeight());
            portions.setFinalWeight(computed.finalWeight());
            refresh(true);
            changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The saved recipe's ingredients: its frying oil ({@code oil}), or the others. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "oil", type = boolean.class)})
    private List<RecipeIngredient> savedIngredients(boolean oil) throws Exception {
        if (food.getId() == null) {
            return List.of();
        }
        return foodService.getIngredients(food).stream().filter(i -> i.isFrying() == oil).toList();
    }

    /** The ingredients in the editor with the frying oil, as the recipe is computed and saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "all", type = List.class),
                    @APILocals(name = "oil", type = RecipeIngredient.class)})
    private List<RecipeIngredient> allIngredients() {
        List<RecipeIngredient> all = new ArrayList<>(ingredients.getIngredients());
        RecipeIngredient oil = frying.getRow();
        if (oil != null) {
            all.add(oil);
        }
        return all;
    }

    /** For tests: the recipe's deep frying. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeFrying.class))
    public RecipeFrying fryingForTest() {
        return frying;
    }

    // --- the recipe assistant ---

    /** Opens the recipe assistant beside the recipe; the same one again while the recipe is open. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void openAssistant() {
        if (assistant == null) {
            assistant = new RecipeAssistantDialog(() -> food, this::recipeDraft, this::applyRecipeDraft);
            // the recipe left (back, another food): its assistant goes with it
            root.addDetachListener(e -> assistant.close());
        }
        assistant.open();
    }

    /** The recipe as it stands in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryAssistantService.RecipeDraft.class))
    public DiaryAssistantService.RecipeDraft recipeDraft() {
        return new DiaryAssistantService.RecipeDraft(blankToNull(nameField.getValue()), ingredients.getIngredients(),
                ingredients.getCookedWeight(), cleanPortions());
    }

    /** Puts the recipe the assistant changed into the editor, as changes of the user's (saved with Save). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "draft", type = DiaryAssistantService.RecipeDraft.class)},
            locals = {@APILocals(name = "selected", type = Portion.class)})
    public void applyRecipeDraft(DiaryAssistantService.RecipeDraft draft) {
        if (draft.name() != null && !draft.name().equals(nameField.getValue().strip())) {
            nameField.setValue(draft.name());
        }
        Portion selected = portions.getSelected();
        portions.setPortions(draft.portions(), selected == null ? null : selected.key());
        updateDefaultPortionItems();
        ingredients.apply(draft.ingredients(), draft.cookedWeight());
    }

    /** For tests: the food's photo. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = FoodPhoto.class))
    public FoodPhoto photoForTest() {
        return photoView;
    }

    /** For tests: saves as Save does (no confirmation is asked when nothing in the diary changes). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void saveForTest() {
        save(() -> { });
    }

    /** For tests: the food as last saved or loaded. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Food.class))
    public Food foodForTest() {
        return food;
    }

    /** For tests: the recipe assistant (opened). */
    /** For tests: what of a saved recipe is at home, {@code null} for any other food. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeAtHome.class))
    public RecipeAtHome atHomeForTest() {
        return atHome;
    }

    /** For tests: the storage of a saved recipe, {@code null} for any other food. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeStorage.class))
    public RecipeStorage storageForTest() {
        return storage;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeAssistantDialog.class))
    public RecipeAssistantDialog assistantForTest() {
        openAssistant();
        return assistant;
    }

    // --- changes ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void changed() {
        if (!loading) {
            updateSave();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void updateSave() {
        if (saveButton != null) {
            saveButton.setEnabled(isDirty());
        }
    }

    /** Whether anything differs from the food as saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isDirty() {
        if (!editable) {
            return false;
        }
        if (food.getId() == null) {
            // a new food is worth keeping once it has a name or ingredients
            return !nameField.getValue().isBlank() || (ingredients != null && !ingredients.getIngredients().isEmpty());
        }
        return !Objects.equals(nameField.getValue().trim(), food.getName())
                || photoView.isChanged()
                || (ingredients != null && ingredients.isChanged())
                || (frying != null && frying.isChanged())
                || !Objects.equals(blankToNull(categoryField.getValue()), blankToNull(food.getCategory()))
                || !Objects.equals(blankToNull(brandField.getValue()), blankToNull(food.getBrand()))
                || unitField != null && !Objects.equals(blankToNull(unitField.getValue()), blankToNull(food.getUnitName()))
                || unitGramsField != null && !Objects.equals(unitGrams(), food.getUnitGrams())
                || !barcodes.getBarcodes().equals(food.getBarcodes())
                || !Objects.equals(blankToNull(notes.getValue()), blankToNull(food.getNotes()))
                || !aiDescription.getValue().strip().equals(savedDescription)
                || !cleanPortions().equals(food.getPortions())
                || !Objects.equals(chosenDefaultPortion(), food.getDefaultPortion())
                || (valuesEditable && !sameValues(values, savedValues))
                || (valuesEditable && !ownValues.equals(savedOwnValues));
    }

    /** Leaves the food (back, or to another): with unsaved changes the user first discards, saves or stays. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "then", type = Runnable.class)},
            locals = {@APILocals(name = "dialog", type = Dialog.class),
                    @APILocals(name = "discard", type = Button.class),
                    @APILocals(name = "saveAndGo", type = Button.class),
                    @APILocals(name = "stay", type = Button.class)})
    void leave(Runnable then) {
        if (!isDirty()) {
            then.run();
            return;
        }
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(loc.getValue(NM_L.MSG_FOOD_UNSAVED));
        dialog.setCloseOnOutsideClick(false);
        Button discard = new Button(loc.getValue(NM_L.LABEL_DISCARD_CHANGES), e -> {
            dialog.close();
            then.run();
        });
        discard.addThemeVariants(ButtonVariant.LUMO_ERROR);
        Button saveAndGo = new Button(loc.getValue(NM_L.LABEL_SAVE_AND_CONTINUE), e -> {
            dialog.close();
            save(then);
        });
        saveAndGo.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button stay = new Button(loc.getValue(NM_L.LABEL_RETURN_TO_EDITING), e -> dialog.close());
        dialog.getFooter().add(discard, stay, saveAndGo);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(discard);
        DialogShortcuts.submitWith(saveAndGo);
        dialog.open();
    }

    /** Saves the food, first telling what it changes in the diary; runs {@code then} once saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "then", type = Runnable.class)},
            locals = {@APILocals(name = "name", type = String.class),
                    @APILocals(name = "changedPortions", type = Set.class),
                    @APILocals(name = "use", type = FoodEditService.DiaryUse.class),
                    @APILocals(name = "warnings", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save(Runnable then) {
        try {
            String name = nameField.getValue().trim();
            if (name.isEmpty()) {
                Notification.error(loc.getValue(NM_L.ERROR_FOOD_NAME_EMPTY));
                return;
            }
            boolean valuesChanged = valuesEditable && !sameValues(values, savedValues);
            // a recipe's values follow its ingredients
            boolean recipeValuesChanged = ingredients != null && !sameValues(values, savedValues);
            Set<String> changedPortions = changedPortions(food.getPortions(), cleanPortions());
            FoodEditService.DiaryUse use = foodEditService.diaryUse(food);
            List<String> warnings = new ArrayList<>();
            if ((valuesChanged || recipeValuesChanged) && use.entries() > 0) {
                warnings.add(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SAVE_CHANGES_DIARY), use.entries()));
            }
            int inPortions = use.inPortions(changedPortions);
            if (inPortions > 0) {
                warnings.add(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SAVE_CHANGES_PORTIONS), inPortions));
            }
            if (warnings.isEmpty()) {
                doSave(name, valuesChanged, then);
            } else {
                warnings.add(loc.getValue(NM_L.MSG_SAVE_ANYWAY));
                ConfirmDialog.show(String.join("\n\n", warnings), () -> doSave(name, valuesChanged, then), () -> { });
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "valuesChanged", type = boolean.class),
                    @APIParameter(name = "then", type = Runnable.class)},
            locals = {@APILocals(name = "saved", type = FoodEditService.Saved.class),
                    @APILocals(name = "message", type = String.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void doSave(String name, boolean valuesChanged, Runnable then) {
        try {
            food.setName(name);
            food.setCategory(blankToNull(categoryField.getValue()));
            food.setBrand(blankToNull(brandField.getValue()));
            if (unitField != null) {
                food.setUnitName(blankToNull(unitField.getValue()));
                food.setUnitGrams(unitGrams());
            }
            food.setBarcodes(barcodes.getBarcodes());
            food.setNotes(blankToNull(notes.getValue()));
            food.setPortions(cleanPortions());
            food.setDefaultPortion(chosenDefaultPortion());
            boolean wasNew = food.getId() == null;
            FoodEditService.Saved saved;
            if (ingredients != null) {
                food.setCookedWeight(ingredients.getCookedWeight());
                frying.applyTo(food);
                saved = foodEditService.saveRecipe(food, allIngredients());
            } else {
                if (valuesChanged && entry != null) {
                    food.setCarbsWithoutFiber(entry.isCarbsWithoutFiber());
                }
                saved = foodEditService.save(food, valuesChanged ? new EnumMap<>(values) : null);
            }
            food = saved.food();
            if (wasNew && ingredients != null) {
                // the conversation with the assistant held while the recipe was not saved
                recipeChatService.adopt(food.getUuid());
            }
            if (photoView.isChanged()) {
                food = photoView.apply(food);
            }
            if (!aiDescription.getValue().strip().equals(savedDescription)) {
                foodDescriptionService.setDescription(food, aiDescription.getValue());
            }
            if (valuesEditable && !ownValues.equals(savedOwnValues)) {
                ownNutrientService.setValues(food, ownValues);
            }
            if (wasNew) {
                PageHistory.changed(PageHistory.Change.REPLACE);
                showSaved();
            }
            String message = loc.getValue(NM_L.MSG_FOOD_SAVED);
            if (saved.entriesUpdated() > 0) {
                message += " " + String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ENTRIES_UPDATED), saved.entriesUpdated());
            }
            Notification.success(message);
            load();
            if (atHome != null) {
                atHome.reload(food);
            }
            then.run();
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().contains("itself")) {
                // a recipe in itself (through another recipe)
                Notification.error(loc.getValue(NM_L.ERROR_RECIPE_IN_ITSELF));
            } else {
                UIUtils.internalServerError(loc, e);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * A new food just saved gets what a saved one has: the header's Log, Estimate, Merge and Delete, and a recipe's
     * storage and what of it is at home under its ingredients.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "fresh", type = Component.class)})
    private void showSaved() {
        Component fresh = createHeader();
        root.replace(header, fresh);
        header = fresh;
        if (ingredients != null && editable && storage == null) {
            storage = new RecipeStorage(food).create();
            storage.setOnChange(this::showEatenUp);
            atHome = new RecipeAtHome(food, this::leave, storage::reload);
            root.addComponentAtIndex(root.indexOf(ingredients) + 1, atHome);
            root.addComponentAtIndex(root.indexOf(atHome) + 1, storage);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "name", type = String.class),
                    @APILocals(name = "copy", type = Food.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void duplicate() {
        try {
            String name = String.format(loc.getLocale(), loc.getValue(NM_L.MSG_COPY_NAME), food.displayName(loc.getCurrentLanguage().code()));
            Food copy = foodEditService.duplicate(food, name);
            Notification.success(loc.getValue(NM_L.MSG_FOOD_DUPLICATED));
            onOpen.accept(copy);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * A database's (shared) food gets Edit for me (or My version, when the user has one), the user's version of one gets
     * Back to the original.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "header", type = Div.class)},
            locals = {@APILocals(name = "edit", type = Button.class),
                    @APILocals(name = "original", type = Food.class),
                    @APILocals(name = "name", type = String.class),
                    @APILocals(name = "back", type = Button.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void addVersionButtons(Div header) {
        try {
            if (food.isShared() && !food.isDeleted() && (food.getId() != null || food.isTransient())) {
                boolean has = foodService.versionOf(food) != null;
                Button edit = new Button(loc.getValue(has ? NM_L.LABEL_MY_VERSION : NM_L.LABEL_EDIT_FOR_ME),
                        VaadinIcon.EDIT.create(), e -> leave(this::personalize));
                edit.setTooltipText(loc.getValue(has ? NM_L.MSG_MY_VERSION_HINT : NM_L.MSG_EDIT_FOR_ME_HINT));
                header.add(edit);
            } else if (editable && food.getId() != null && food.getBasedOn() != null) {
                Food original = foodService.original(food);
                if (original != null) {
                    String name = original.displayName(loc.getCurrentLanguage().code());
                    Button back = new Button(loc.getValue(NM_L.LABEL_BACK_TO_ORIGINAL), VaadinIcon.ROTATE_LEFT.create(),
                            e -> ConfirmDialog.show(String.format(loc.getLocale(),
                                    loc.getValue(NM_L.MSG_BACK_TO_ORIGINAL_CONFIRM), name), this::revert, () -> { }));
                    back.setTooltipText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_BACK_TO_ORIGINAL_HINT), name));
                    header.add(back);
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens the user's own version of this database's food, made now when they have none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void personalize() {
        try {
            onOpen.accept(foodEditService.personalize(food));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Goes back from the user's version to the original and shows it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "original", type = Food.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void revert() {
        try {
            Food original = foodEditService.revert(food);
            Notification.success(loc.getValue(NM_L.MSG_BACK_TO_ORIGINAL_DONE));
            onOpen.accept(original);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens the diary's Add food with this food, on the day the diary is on. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "fresh", type = UserSetting.class),
                    @APILocals(name = "day", type = LocalDate.class),
                    @APILocals(name = "dialog", type = DiaryEntryDialog.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void logFood() {
        try {
            UserSetting fresh = settingService.getOrCreate(UserSetting.class);
            LocalDate day = DiaryDayMemory.get(fresh.dayOf(LocalDateTime.now()));
            DiaryEntryDialog dialog = new DiaryEntryDialog(day, null, null, fresh.isPortionsFirst(), () -> {
                // what is left of a stored recipe changed
                if (storage != null) {
                    storage.reload();
                }
            });
            dialog.withFood(food.getId() == null ? food : foodService.find(food.getId()));
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- settings remembered as they are picked ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "template", type = LabelTemplate.class)})
    private void rememberTemplate(LabelTemplate template) {
        saveSetting(fresh -> fresh.setLabelTemplate(template.key()));
    }

    /**
     * Changes one setting on the settings as they are stored now: the copy read when the page opened may be older than a
     * save elsewhere (the settings page, the phone), which saving it would undo.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "change", type = Consumer.class)},
            locals = {@APILocals(name = "fresh", type = UserSetting.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void saveSetting(Consumer<UserSetting> change) {
        try {
            UserSetting fresh = settingService.getOrCreate(UserSetting.class);
            change.accept(fresh);
            setting = (UserSetting) settingService.save(fresh);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- helpers ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "value", type = String.class),
                    @APILocals(name = "items", type = List.class),
                    @APILocals(name = "names", type = Map.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "base", type = String.class)})
    private void updateDefaultPortionItems() {
        String value = defaultPortion.getValue();
        List<String> items = new ArrayList<>();
        items.add(DEFAULT);
        items.add(Food.GRAMS);
        Map<String, String> names = new java.util.HashMap<>();
        for (Portion portion : portions.getPortions()) {
            items.add(portion.key());
            names.put(portion.key(), portion.name());
        }
        // a supplement is counted in its units, not grams
        String base = food.isPerUnit() ? (unitField == null || unitField.getValue().isBlank()
                ? loc.getValue(NM_L.LABEL_UNITS) : unitField.getValue().strip()) : loc.getValue(NM_L.LABEL_GRAMS);
        defaultPortion.setItemLabelGenerator(key -> DEFAULT.equals(key)
                ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_DEFAULT_PORTION_SETTING),
                setting.isPortionsFirst() ? loc.getValue(NM_L.LABEL_FIRST_PORTION) : base)
                : Food.GRAMS.equals(key) ? base : names.getOrDefault(key, key));
        boolean before = loading;
        loading = true;
        try {
            defaultPortion.setItems(items);
            defaultPortion.setValue(value != null && items.contains(value) ? value : DEFAULT);
        } finally {
            loading = before;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            locals = {@APILocals(name = "value", type = String.class)})
    private String chosenDefaultPortion() {
        String value = defaultPortion.getValue();
        return value == null || DEFAULT.equals(value) ? null : value;
    }

    /** The weight of one unit as typed, {@code null} for none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            locals = {@APILocals(name = "value", type = Double.class)})
    private Double unitGrams() {
        Double value = unitGramsField == null ? null : unitGramsField.getValue();
        return value != null && value > 0 ? value : food.isPerUnit() && unitGramsField == null ? food.getUnitGrams() : null;
    }

    /** The portions as edited, the names trimmed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "name", type = String.class),
                    @APILocals(name = "grams", type = Double.class)})
    private List<Portion> cleanPortions() {
        List<Portion> list = new ArrayList<>();
        for (Portion portion : portions.getPortions()) {
            String name = portion.name() == null || portion.name().isBlank() ? loc.getValue(NM_L.LABEL_NEW_PORTION)
                    : portion.name().trim();
            Double grams = portion.grams() != null && portion.grams() > 0 ? portion.grams() : null;
            if (food.isPerUnit() && portion.isOfUnits()) {
                // a supplement's portion of units weighs what they do
                list.add(Portion.ofUnits(portion.key(), name, portion.units(), unitGrams()));
                continue;
            }
            list.add(new Portion(portion.key(), name, grams, food.isRecipe() && portion.isByCount() ? portion.servings() : null));
        }
        return list;
    }

    static Set<String> changedPortions(List<Portion> before, List<Portion> after) {
        Set<String> changed = new LinkedHashSet<>();
        for (Portion old : before) {
            Portion now = after.stream().filter(p -> p.key().equals(old.key())).findFirst().orElse(null);
            if (now == null || !Objects.equals(old.grams(), now.grams()) || !Objects.equals(old.units(), now.units())) {
                changed.add(old.key());
            }
        }
        return changed;
    }

    static boolean sameValues(Map<Nutrient, Double> a, Map<Nutrient, Double> b) {
        if (!a.keySet().equals(b.keySet())) {
            return false;
        }
        for (Map.Entry<Nutrient, Double> value : a.entrySet()) {
            double x = value.getValue();
            double y = b.get(value.getKey());
            if (Math.abs(x - y) > 1e-9 * Math.max(1, Math.abs(y))) {
                return false;
            }
        }
        return true;
    }

    /** "503" or "480–520". */
    private static String range(double low, double high) {
        return Math.round(low) == Math.round(high) ? String.valueOf(Math.round(low))
                : Math.round(low) + "–" + Math.round(high);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)})
    private boolean portionUsable(Portion portion) {
        if (food.isPerUnit()) {
            // a supplement's portion of units: its values are the unit's times the units
            return portion != null && portion.isOfUnits();
        }
        return portion != null && portion.grams() != null && portion.grams() > 0;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = double.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "value", type = Double.class)})
    private double amount(Nutrient nutrient) {
        Double value = values.get(nutrient);
        return value == null ? 0 : value;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    private String baseText() {
        return food.isPerUnit()
                ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_PER_PORTION), unitName())
                : loc.getValue(NM_L.LABEL_PER_100_G);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "portion", type = Portion.class)})
    private String portionText(Portion portion) {
        if (food.isPerUnit()) {
            return String.format(loc.getLocale(), loc.getValue(NM_L.MSG_PER_PORTION_UNITS), portion.name(),
                    NutrientFormat.format(portion.unitCount(), loc.getLocale()), unitName());
        }
        return String.format(loc.getLocale(), loc.getValue(NM_L.MSG_PER_PORTION_GRAMS), portion.name(),
                NutrientFormat.format(portion.grams(), loc.getLocale()));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    private String unitName() {
        return food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
