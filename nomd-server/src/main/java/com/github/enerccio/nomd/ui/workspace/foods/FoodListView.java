package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import java.util.Objects;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.inventory.PlannerDialog;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.text.Collator;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * One section of the foods: the user's recipes or custom foods (all of them, filtered by the text), or the shared food
 * databases (searched, read only), with their energy.
 */
@Configurable
@Extendable
public class FoodListView {

    // the keys of the columns, kept with the table's sort in the settings
    static final String SORT_NAME = "name";
    static final String SORT_SOURCE = "source";
    static final String SORT_BRAND = "brand";
    static final String SORT_CATEGORY = "category";
    static final String SORT_ENERGY = "energy";
    static final String SORT_CREATED = "created";
    static final String SORT_MODIFIED = "modified";

    /** How many database foods a search shows. */
    static final int DATABASE_LIMIT = 200;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private NutrientEstimateService estimateService;

    @Autowired
    private SettingService settingService;

    private final FoodSection section;
    private final Map<String, String> energies = new HashMap<>();
    private final Map<String, Optional<Double>> kcals = new HashMap<>();
    private TextField search;
    // Custom foods: all, foods only or supplements only
    private Select<FoodKind> kindFilter;
    private Grid<Food> grid;
    private Span hint;
    private final Span corrected = new Span();
    private List<Food> own = List.of();
    private Div root;
    private VerticalLayout listLayout;
    private FoodItemView itemView;
    private Function<FoodSection, FoodListView> sectionOnScreen = section -> null;

    public FoodListView(FoodSection section) {
        this.section = section;
    }

    /** The view of a section when it is on screen, {@code null} when it is not: where an ingredient is opened. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "sectionOnScreen", type = Function.class)})
    public void setSectionOnScreen(Function<FoodSection, FoodListView> sectionOnScreen) {
        this.sectionOnScreen = sectionOnScreen;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = VerticalLayout.class),
                    @APILocals(name = "top", type = HorizontalLayout.class),
                    @APILocals(name = "create", type = Button.class),
                    @APILocals(name = "advanced", type = Button.class),
                    @APILocals(name = "finder", type = Button.class),
                    @APILocals(name = "supplement", type = Button.class),
                    @APILocals(name = "fromPhotos", type = Button.class),
                    @APILocals(name = "estimate", type = Button.class),
                    @APILocals(name = "estimates", type = ContextMenu.class),
                    @APILocals(name = "massChanges", type = Button.class),
                    @APILocals(name = "changes", type = ContextMenu.class),
                    @APILocals(name = "planner", type = Button.class)})
    public Component create() throws Exception {
        VerticalLayout layout = new VerticalLayout();
        listLayout = layout;
        layout.addClassName(NomdCssStyles.FOOD_LIST);
        layout.setSizeFull();
        layout.setPadding(false);
        search = new TextField();
        search.setPlaceholder(loc.getValue(L.LABEL_TOOLS_FILTER));
        search.setClearButtonVisible(true);
        search.setWidthFull();
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(event -> showSafely());
        grid = new Grid<>();
        grid.setSizeFull();
        boolean custom = section != FoodSection.FOOD_DATABASE;
        if (!custom) {
            grid.addComponentColumn(food -> {
                Component thumbnail = OffPhotos.thumbnail(offPhotos, food);
                return thumbnail == null ? new Span() : thumbnail;
            }).setFlexGrow(0).setWidth("4em");
        }
        // every column sorts; the database's results are in the order of the best match until one does
        grid.addColumn(food -> food.displayName(loc.getCurrentLanguage().code())).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(4).setResizable(true)
                .setKey(SORT_NAME).setComparator(byName());
        if (!custom) {
            grid.addColumn(Food::getSource).setHeader(loc.getValue(L.LABEL_SOURCE)).setFlexGrow(1)
                    .setKey(SORT_SOURCE).setComparator(byText(Food::getSource));
        }
        grid.addColumn(Food::getBrand).setHeader(loc.getValue(NM_L.LABEL_BRAND)).setFlexGrow(2).setResizable(true)
                .setKey(SORT_BRAND).setComparator(byText(Food::getBrand));
        grid.addColumn(Food::getCategory).setHeader(loc.getValue(NM_L.LABEL_CATEGORY)).setFlexGrow(2).setResizable(true)
                .setKey(SORT_CATEGORY).setComparator(byText(Food::getCategory));
        grid.addColumn(this::energy).setHeader(loc.getValue(NM_L.LABEL_ENERGY_PER_100_G)).setFlexGrow(0).setWidth("9em")
                .setKey(SORT_ENERGY).setComparator(Comparator.comparing(this::kcal,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        if (custom) {
            grid.addColumn(food -> date(food.getCreation())).setHeader(loc.getValue(L.LABEL_CREATED))
                    .setFlexGrow(0).setWidth("10em").setKey(SORT_CREATED)
                    .setComparator(Comparator.comparing(Food::getCreation, Comparator.nullsFirst(Comparator.naturalOrder())));
            grid.addColumn(food -> date(food.getModification())).setHeader(loc.getValue(L.LABEL_LAST_MODIFIED))
                    .setFlexGrow(0).setWidth("10em").setKey(SORT_MODIFIED)
                    .setComparator(Comparator.comparing(Food::getModification,
                            Comparator.nullsFirst(Comparator.naturalOrder())));
        }
        grid.setMultiSort(false);
        restoreSort();
        grid.addSortListener(event -> {
            if (event.isFromClient()) {
                saveSort(event.getSortOrder());
            }
        });
        grid.addItemClickListener(event -> open(event.getItem()));
        hint = new Span(loc.getValue(NM_L.MSG_FOOD_DATABASE_SEARCH_HINT));
        hint.addClassName(NomdCssStyles.FOOD_LIST_HINT);
        HorizontalLayout top = new HorizontalLayout(search);
        top.setWidthFull();
        top.setPadding(false);
        if (section != FoodSection.FOOD_DATABASE) {
            Button create = new Button(loc.getValue(section == FoodSection.RECIPES ? NM_L.LABEL_NEW_RECIPE
                    : NM_L.LABEL_NEW_FOOD), VaadinIcon.PLUS.create(), e -> open(newFood()));
            top.add(create);
            // the search of every detail (the notes too), and the language model's search from a description
            Button advanced = new Button(VaadinIcon.SEARCH_PLUS.create(),
                    e -> new FoodSearchDialog(section, this::open).open());
            advanced.setTooltipText(loc.getValue(NM_L.LABEL_ADVANCED_SEARCH));
            advanced.setAriaLabel(loc.getValue(NM_L.LABEL_ADVANCED_SEARCH));
            Button finder = new Button(loc.getValue(NM_L.LABEL_FIND_WITH_AI), VaadinIcon.COMMENTS_O.create(),
                    e -> new FoodFinderDialog(section, this::open).open());
            top.add(advanced, finder);
        }
        if (section == FoodSection.CUSTOM_FOODS) {
            kindFilter = new Select<>();
            kindFilter.setItems(FoodKind.FOOD, FoodKind.SUPPLEMENT);
            kindFilter.setEmptySelectionAllowed(true);
            kindFilter.setEmptySelectionCaption(loc.getValue(NM_L.LABEL_ALL_KINDS));
            kindFilter.setItemLabelGenerator(kind -> kind == null ? loc.getValue(NM_L.LABEL_ALL_KINDS)
                    : loc.getValue(kind.getLabel()));
            kindFilter.addValueChangeListener(e -> showSafely());
            kindFilter.addClassName(NomdCssStyles.FOOD_LIST_KIND);
            top.addComponentAtIndex(1, kindFilter);
            Button supplement = new Button(loc.getValue(NM_L.LABEL_NEW_SUPPLEMENT), VaadinIcon.PILL.create(),
                    e -> open(newSupplement()));
            top.add(supplement);
            Button fromPhotos = new Button(loc.getValue(NM_L.LABEL_FOODS_FROM_PHOTOS), VaadinIcon.CAMERA.create(),
                    e -> new PhotoLogDialog(this::showSafely, this::open).open());
            top.add(fromPhotos);
            Button estimate = new Button(loc.getValue(NM_L.LABEL_ESTIMATE_VALUES), VaadinIcon.MAGIC.create());
            ContextMenu estimates = new ContextMenu(estimate);
            estimates.setOpenOnClick(true);
            estimates.addItem(loc.getValue(NM_L.LABEL_ESTIMATE_WATER_FIBER_SUGARS), e -> estimateValues());
            estimates.addItem(loc.getValue(NM_L.LABEL_ESTIMATE_MICRO), e -> estimateMicro());
            top.add(estimate);
        }
        if (section == FoodSection.RECIPES) {
            // changes of many recipes at once: a search, its preview, then the change of all it found
            Button massChanges = new Button(loc.getValue(NM_L.LABEL_MASS_CHANGES), VaadinIcon.LIST_SELECT.create());
            ContextMenu changes = new ContextMenu(massChanges);
            changes.setOpenOnClick(true);
            changes.addItem(loc.getValue(NM_L.LABEL_EATEN_UP) + "…",
                    e -> FoodSearchDialog.massEatenUp(this::showSafely).open());
            Button planner = new Button(loc.getValue(NM_L.LABEL_COOKING_PLANNER), VaadinIcon.FIRE.create(),
                    e -> new PlannerDialog(this::open, this::showSafely).open());
            top.add(planner, massChanges);
        }
        corrected.addClassName(NomdCssStyles.FOOD_LIST_HINT);
        corrected.setVisible(false);
        layout.add(top, hint, corrected, grid);
        layout.setFlexGrow(1, grid);
        refresh();
        root = new Div(layout);
        root.addClassName(NomdCssStyles.FOOD_LIST_ROOT);
        return root;
    }

    /** Every logged food lacking most vitamins and minerals (down the recipes), to copy them from measured foods. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateMicro() {
        try {
            new MicroEstimateDialog(estimateService.microDiaryCandidates(), this::showSafely).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Every logged food lacking water, fiber or sugars (down the recipes), to estimate them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateValues() {
        try {
            new NutrientEstimateDialog(estimateService.diaryCandidates(), this::showSafely).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Shows the food in place of the list, with an arrow back to it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    public void open(Food food) {
        try {
            closeItem();
            itemView = new FoodItemView(food, this::back, this::open);
            itemView.setOnOpenIngredient(this::openIngredient);
            listLayout.setVisible(false);
            root.add(itemView.create());
            PageHistory.changed(PageHistory.Change.OPEN);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A new supplement (values per unit), not saved yet. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Food.class),
            locals = {@APILocals(name = "food", type = Food.class)})
    private Food newSupplement() {
        Food food = new Food();
        food.setName("");
        food.setKind(FoodKind.SUPPLEMENT);
        return food;
    }

    /** A new food of the section, not saved yet. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Food.class),
            locals = {@APILocals(name = "food", type = Food.class)})
    private Food newFood() {
        Food food = new Food();
        food.setName("");
        if (section == FoodSection.RECIPES) {
            food.setKind(FoodKind.RECIPE);
            food.setSource(FoodSources.RECIPE);
        }
        return food;
    }

    /**
     * An ingredient double-clicked in a recipe: shown in its section when that section is on screen beside this one
     * (a custom food in Custom foods, a database food in Food database), else the user is told to open it beside.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "target", type = FoodSection.class),
                    @APILocals(name = "view", type = FoodListView.class)})
    private void openIngredient(Food food) {
        FoodSection target = FoodSection.of(food);
        if (target == section) {
            return;
        }
        FoodListView view = sectionOnScreen.apply(target);
        if (view == null) {
            Notification.warning(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OPEN_SECTION_BESIDE),
                    loc.getValue(target.getLabel())));
        } else if (view.hasUnsavedFood()) {
            Notification.warning(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SECTION_HAS_UNSAVED),
                    loc.getValue(target.getLabel())));
        } else {
            view.open(food);
        }
    }

    /** Back from a food to the list, which shows what changed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void back() {
        try {
            closeItem();
            listLayout.setVisible(true);
            refresh();
            PageHistory.changed(PageHistory.Change.BACK);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void closeItem() {
        itemView = null;
        root.getChildren().filter(child -> child != listLayout).toList().forEach(root::remove);
    }

    /** The food shown as the address names it, {@code null} for the list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String getAddress() {
        return itemView == null ? null : itemView.getAddress();
    }

    /** Runs {@code then} when the food shown may go for the one of the address; unsaved changes are asked about first. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "address", type = String.class),
                          @APIParameter(name = "then", type = Runnable.class)})
    public void leaveFor(String address, Runnable then) {
        if (hasUnsavedFood() && !itemView.getAddress().equals(address)) {
            itemView.leave(then);
        } else {
            then.run();
        }
    }

    /** Shows the food of the address, the list when it names none the user has in this section ({@link #getAddress}). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "address", type = String.class)},
            locals = {@APILocals(name = "food", type = Food.class),
                      @APILocals(name = "e", type = Exception.class)})
    public void show(String address) {
        if (Objects.equals(address, getAddress())) {
            return;
        }
        try {
            Food food = find(address);
            if (food != null) {
                open(food);
            } else if (itemView != null) {
                back();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Food.class),
            parameters = {@APIParameter(name = "address", type = String.class)},
            locals = {@APILocals(name = "reference", type = String[].class),
                    @APILocals(name = "food", type = Food.class)})
    private Food find(String address) throws Exception {
        if (address == null) {
            return null;
        }
        // a reference database's food that is not stored is named by its source
        String[] reference = address.split(":", 2);
        Food food = reference.length == 2 ? foodService.findReference(reference[0], reference[1])
                : foodService.findVisible(address);
        return food == null || FoodSection.of(food) != section ? null : food;
    }

    /** Whether a food is shown with changes not saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean hasUnsavedFood() {
        return itemView != null && itemView.isDirty();
    }

    /** Loads the user's foods again (the database is searched as the text changes). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "foods", type = List.class),
                    @APILocals(name = "food", type = Food.class)})
    public void refresh() throws Exception {
        energies.clear();
        kcals.clear();
        if (section != FoodSection.FOOD_DATABASE) {
            List<Food> foods = new ArrayList<>();
            for (Food food : foodService.findAllForUser()) {
                if (!food.isDeleted() && food.isRecipe() == (section == FoodSection.RECIPES)) {
                    foods.add(food);
                }
            }
            foods.sort(byName());
            own = foods;
        }
        show();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void showSafely() {
        try {
            show();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "found", type = FoodService.SharedSearch.class),
                    @APILocals(name = "shown", type = List.class),
                    @APILocals(name = "kind", type = FoodKind.class),
                    @APILocals(name = "food", type = Food.class)})
    private void show() throws Exception {
        String text = search.getValue() == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        if (section == FoodSection.FOOD_DATABASE) {
            hint.setVisible(text.isEmpty());
            FoodService.SharedSearch found = text.isEmpty() ? new FoodService.SharedSearch(List.of(), null)
                    : foodService.searchSharedCorrected(text, DATABASE_LIMIT);
            corrected.setText(found.corrected() == null ? ""
                    : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SEARCH_CORRECTED), found.corrected()));
            corrected.setVisible(found.corrected() != null);
            grid.setItems(found.foods());
            return;
        }
        hint.setVisible(false);
        corrected.setVisible(false);
        List<Food> shown = new ArrayList<>();
        FoodKind kind = kindFilter == null ? null : kindFilter.getValue();
        for (Food food : own) {
            if (kind != null && food.getKind() != kind) {
                continue;
            }
            if (text.isEmpty() || contains(food.getName(), text) || contains(food.displayName(loc.getCurrentLanguage().code()), text) || contains(food.getBrand(), text)) {
                shown.add(food);
            }
        }
        grid.setItems(shown);
    }

    /** The table's sort as the user left it (Settings keep it per table). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "saved", type = String.class),
                    @APILocals(name = "column", type = Grid.Column.class)})
    private void restoreSort() {
        try {
            String saved = settingService.getOrCreate(UserSetting.class).getFoodSort(section.getId());
            int at = saved == null ? -1 : saved.lastIndexOf(':');
            Grid.Column<Food> column = at < 0 ? null : grid.getColumnByKey(saved.substring(0, at));
            if (column != null) {
                grid.sort(List.of(new GridSortOrder<>(column, "desc".equals(saved.substring(at + 1))
                        ? SortDirection.DESCENDING : SortDirection.ASCENDING)));
            }
        } catch (Exception e) {
            // the table is in its own order
        }
    }

    /** Keeps the sort the user picked (or none), on the settings as stored now. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "order", type = List.class)},
            locals = {@APILocals(name = "sort", type = String.class),
                    @APILocals(name = "first", type = GridSortOrder.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void saveSort(List<GridSortOrder<Food>> order) {
        String sort = null;
        if (!order.isEmpty()) {
            GridSortOrder<Food> first = order.getFirst();
            sort = first.getSorted().getKey() + ":"
                    + (first.getDirection() == SortDirection.DESCENDING ? "desc" : "asc");
        }
        try {
            UserSetting setting = settingService.getOrCreate(UserSetting.class);
            setting.setFoodSort(section.getId(), sort);
            settingService.save(setting);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** By a text in the user's language, empty ones last. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Comparator.class),
            parameters = {@APIParameter(name = "text", type = Function.class)},
            locals = {@APILocals(name = "collator", type = Collator.class)})
    private Comparator<Food> byText(Function<Food, String> text) {
        Collator collator = Collator.getInstance(loc.getLocale());
        collator.setStrength(Collator.SECONDARY);
        return Comparator.comparing(food -> text.apply(food) == null || text.apply(food).isBlank() ? null
                : text.apply(food), Comparator.nullsLast(collator::compare));
    }

    /** By name in the user's language: accents and case set apart only names otherwise equal. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Comparator.class),
            locals = {@APILocals(name = "collator", type = Collator.class)})
    private Comparator<Food> byName() {
        Collator collator = Collator.getInstance(loc.getLocale());
        collator.setStrength(Collator.TERTIARY);
        return Comparator.comparing(food -> food.displayName(loc.getCurrentLanguage().code()), collator);
    }

    /** A creation or modification time in the user's locale, empty when there is none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "date", type = Date.class)})
    private String date(Date date) {
        return date == null ? "" : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(loc.getLocale())
                .withZone(ZoneId.systemDefault()).format(date.toInstant());
    }

    private static boolean contains(String value, String text) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(text);
    }

    /** kcal per 100 g (per unit for a supplement), {@code null} without a value: what the energy sorts by. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "key", type = String.class)})
    private Double kcal(Food food) {
        String key = food.getId() != null ? "#" + food.getId() : food.getSource() + ":" + food.getSourceId();
        return kcals.computeIfAbsent(key, k -> {
            try {
                return Optional.ofNullable(foodService.getNutrients(food).get(Nutrient.ENERGY));
            } catch (Exception e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** kcal per 100 g (per unit for a supplement), read when the row is shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private String energy(Food food) {
        return energies.computeIfAbsent(food.getId() != null ? "#" + food.getId() : food.getSource() + ":" + food.getSourceId(), key -> {
            try {
                Double kcal = foodService.getNutrients(food).get(Nutrient.ENERGY);
                if (kcal == null) {
                    return "";
                }
                // a supplement's values are per unit, not per 100 g
                return String.format(loc.getLocale(), "%.0f", kcal) + (food.isPerUnit() ? " / "
                        + (food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName()) : "");
            } catch (Exception e) {
                return "";
            }
        });
    }
}
