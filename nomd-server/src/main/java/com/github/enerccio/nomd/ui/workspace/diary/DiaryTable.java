package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.grid.contextmenu.GridContextMenu;
import com.vaadin.flow.component.grid.contextmenu.GridMenuItem;
import com.vaadin.flow.component.grid.dnd.GridDropLocation;
import com.vaadin.flow.component.grid.dnd.GridDropMode;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.TreeData;
import com.vaadin.flow.data.provider.hierarchy.TreeDataProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The day's diary as a table: Biometrics first (photos of the body as small pictures), Exercise, the user's groups in
 * their order, Other, then Supplements (the stacks planned for the day or taken on it, each with a Taken box); under
 * each group its
 * entries in their order, under a recipe's entry its ingredients in the share eaten (recipes in recipes too). Rows are
 * selected (several with Ctrl or ⌘), moved up and down, dragged to another place or group, copied, pasted, deleted
 * and broken down from the right-click menu. A completed day is read only.
 */
@Configurable
@Extendable
public class DiaryTable extends Div {

    /** How deep recipes in recipes are opened. */
    static final int MAX_DEPTH = 6;

    /** What a row is. */
    public enum Kind {
        /** One of the user's groups, or Other. */
        GROUP,
        /** The group of the day's measurements. */
        BIOMETRICS,
        /** Something eaten. */
        ENTRY,
        /** An ingredient of a recipe eaten, in the share eaten. */
        INGREDIENT,
        /** A measurement. */
        BIOMETRIC,
        /** The group of the day's exercise. */
        EXERCISES,
        /** Exercise done. */
        EXERCISE,
        /** The group of the day's supplement stacks. */
        SUPPLEMENTS,
        /** A supplement stack planned for the day or taken on it; its entries under it. */
        STACK
    }

    /** A row of the table, with the amounts of the nutrients it stands for (a group's are its entries'). */
    public static final class Row {
        private final Kind kind;
        private final String group;
        private final String name;
        private final DiaryEntry entry;
        private final Food food;
        private final Double grams;
        private final String amountText;
        private final Biometric biometric;
        private Exercise exercise;
        private SupplementStack stack;
        private final Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        private final List<Row> children = new ArrayList<>();
        private Row parent;

        Row(Kind kind, String group, String name, DiaryEntry entry, Food food, Double grams, String amountText,
            Biometric biometric) {
            this.kind = kind;
            this.group = group;
            this.name = name;
            this.entry = entry;
            this.food = food;
            this.grams = grams;
            this.amountText = amountText;
            this.biometric = biometric;
        }

        public Kind getKind() {
            return kind;
        }

        /** The key of the group (of a group row, an entry, an ingredient), {@code null} for Other. */
        public String getGroup() {
            return group;
        }

        /** A group's name, a food's name. */
        public String getName() {
            return name;
        }

        public DiaryEntry getEntry() {
            return entry;
        }

        public Food getFood() {
            return food;
        }

        public Double getGrams() {
            return grams;
        }

        /** The amount as the table shows it ("250 g", "2 × slice", "30 min"), may be null. */
        public String getAmountText() {
            return amountText;
        }

        public Biometric getBiometric() {
            return biometric;
        }

        public Exercise getExercise() {
            return exercise;
        }

        /** The stack of a stack's row. */
        public SupplementStack getStack() {
            return stack;
        }

        /** The amounts of the nutrients eaten (absolute, not per 100 g); unknown ones are missing. */
        public Map<Nutrient, Double> getValues() {
            return values;
        }

        public List<Row> getChildren() {
            return children;
        }

        public Row getParent() {
            return parent;
        }

        public double energy() {
            return values.getOrDefault(Nutrient.ENERGY, 0.0);
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private DiaryDayService diaryDayService;

    private final TreeGrid<Row> grid = new TreeGrid<>();
    private final List<Row> roots = new ArrayList<>();
    private final Map<Long, Map<Nutrient, Double>> foodValues = new HashMap<>();
    private final Map<Long, List<RecipeIngredient>> ingredients = new HashMap<>();
    // the recipes' entries the user opened, kept open when the day is shown again
    private final Set<Long> expanded = new HashSet<>();
    private List<DiaryEntry> clipboard = List.of();
    private List<Row> dragged = List.of();
    private List<MealGroup> groups = List.of();
    private LocalDate day;
    private boolean completed;
    /** The day is after the user's today: its entries are planned and can't be eaten yet. */
    private boolean ahead;
    private boolean portionsFirst;
    private Runnable onChanged = () -> { };
    private Consumer<List<Row>> onSelection = rows -> { };
    private Consumer<Food> onOpenFood;

    public DiaryTable() {
        addClassName(NomdCssStyles.DIARY_TABLE);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryTable.class))
    public DiaryTable create() {
        grid.addClassName(NomdCssStyles.DIARY_TABLE_GRID);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.addComponentHierarchyColumn(this::nameCell).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1)
                .setWidth("12em");
        grid.addColumn(this::timeText).setHeader(loc.getValue(NM_L.LABEL_TIME)).setFlexGrow(0).setWidth("4.5em");
        grid.addColumn(this::energyText).setHeader(loc.getValue(NM_L.LABEL_CALORIES)).setFlexGrow(0).setWidth("5.5em")
                .setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
        grid.addColumn(this::macrosText).setHeader(loc.getValue(NM_L.LABEL_MAIN_MACROS)).setFlexGrow(0)
                .setWidth("10.5em");
        grid.addComponentColumn(this::actions).setFlexGrow(0).setWidth("5.5em");
        grid.setPartNameGenerator(row -> isGroup(row) ? NomdCssStyles.DIARY_GROUP_ROW
                : planned(row) ? (row.kind == Kind.INGREDIENT ? NomdCssStyles.DIARY_INGREDIENT_ROW + " " : "")
                        + NomdCssStyles.DIARY_PLANNED_ROW
                : row.kind == Kind.INGREDIENT ? NomdCssStyles.DIARY_INGREDIENT_ROW : null);
        grid.addSelectionListener(e -> onSelection.accept(selected()));
        // a click selects the row alone, with Ctrl or ⌘ it is added or taken away; the checkboxes select several too
        grid.addItemClickListener(e -> {
            if (e.isCtrlKey() || e.isMetaKey()) {
                toggle(e.getItem());
            } else if (!(grid.getSelectedItems().size() == 1 && grid.getSelectedItems().contains(e.getItem()))) {
                grid.deselectAll();
                grid.select(e.getItem());
            }
        });
        grid.addItemDoubleClickListener(e -> {
            if (editable(e.getItem())) {
                edit(e.getItem());
            }
        });
        grid.addExpandListener(e -> e.getItems().forEach(row -> {
            if (row.kind == Kind.ENTRY) {
                expanded.add(row.entry.getId());
            }
        }));
        grid.addCollapseListener(e -> e.getItems().forEach(row -> {
            if (row.kind == Kind.ENTRY) {
                expanded.remove(row.entry.getId());
            }
        }));
        grid.setDragFilter(row -> !completed && row.kind == Kind.ENTRY && row.entry.getStack() == null);
        grid.setDropFilter(row -> !completed && (row.kind == Kind.GROUP || row.kind == Kind.ENTRY
                && row.entry.getStack() == null || row.kind == Kind.INGREDIENT && row.entry.getStack() == null));
        grid.addDragStartListener(e -> dragged = e.getDraggedItems().stream()
                .filter(row -> row.kind == Kind.ENTRY && row.entry.getStack() == null).toList());
        grid.addDragEndListener(e -> dragged = List.of());
        grid.addDropListener(e -> e.getDropTargetItem().ifPresent(target -> drop(target, e.getDropLocation())));
        createMenu();
        add(grid);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChanged", type = Runnable.class)})
    public void setOnChanged(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    /** Called with the selected rows (none: the whole day) whenever the selection changes. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onSelection", type = Consumer.class)})
    public void setOnSelection(Consumer<List<Row>> onSelection) {
        this.onSelection = onSelection;
    }

    /** Opens a food or recipe on its page (the right-click menu's Open); without it the menu has no Open. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpenFood", type = Consumer.class)})
    public void setOnOpenFood(Consumer<Food> onOpenFood) {
        this.onOpenFood = onOpenFood;
    }

    /** The group rows (Biometrics, Exercise, the user's groups, Other, Supplements) with everything under them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Row> getRoots() {
        return roots;
    }

    /**
     * Shows the day.
     *
     * @param completed     whether the day is completed: nothing can be changed
     * @param groups        the user's groups in their order
     * @param portionsFirst the user's default unit of a food without one of its own
     * @param stacks        the supplement stacks planned for the day
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class),
                    @APIParameter(name = "completed", type = boolean.class),
                    @APIParameter(name = "groups", type = List.class),
                    @APIParameter(name = "portionsFirst", type = boolean.class),
                    @APIParameter(name = "entries", type = List.class),
                    @APIParameter(name = "biometrics", type = List.class),
                    @APIParameter(name = "exercises", type = List.class),
                    @APIParameter(name = "stacks", type = List.class)},
            locals = {@APILocals(name = "byGroup", type = Map.class),
                    @APILocals(name = "taken", type = List.class),
                    @APILocals(name = "entry", type = DiaryEntry.class),
                    @APILocals(name = "biometricsRow", type = DiaryTable.Row.class),
                    @APILocals(name = "biometric", type = Biometric.class),
                    @APILocals(name = "exercisesRow", type = DiaryTable.Row.class),
                    @APILocals(name = "ordered", type = List.class),
                    @APILocals(name = "exercise", type = Exercise.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "group", type = MealGroup.class),
                    @APILocals(name = "other", type = DiaryTable.Row.class),
                    @APILocals(name = "data", type = TreeData.class),
                    @APILocals(name = "root", type = DiaryTable.Row.class)})
    public void show(LocalDate day, boolean completed, List<MealGroup> groups, boolean portionsFirst,
                     List<DiaryEntry> entries, List<Biometric> biometrics, List<Exercise> exercises,
                     List<SupplementStack> stacks) throws Exception {
        this.day = day;
        this.completed = completed;
        this.ahead = diaryService.isAhead(day);
        this.groups = groups;
        this.portionsFirst = portionsFirst;
        foodValues.clear();
        ingredients.clear();
        roots.clear();
        Map<String, List<DiaryEntry>> byGroup = new HashMap<>();
        List<DiaryEntry> taken = new ArrayList<>();
        for (DiaryEntry entry : entries) {
            if (entry.getStack() != null) {
                taken.add(entry);
                continue;
            }
            byGroup.computeIfAbsent(MealGroup.resolve(groups, entry.getMealGroup()), key -> new ArrayList<>()).add(entry);
        }
        Row biometricsRow = new Row(Kind.BIOMETRICS, null, loc.getValue(NM_L.LABEL_BIOMETRICS), null, null, null, null,
                null);
        for (Biometric biometric : biometrics) {
            addChild(biometricsRow, new Row(Kind.BIOMETRIC, null, BiometricNames.name(loc, biometric.getMetric()), null,
                    null, null, BiometricNames.valueText(loc, biometric), biometric));
        }
        roots.add(biometricsRow);
        Row exercisesRow = new Row(Kind.EXERCISES, null, loc.getValue(NM_L.LABEL_EXERCISE), null, null, null, null,
                null);
        List<Exercise> ordered = new ArrayList<>(exercises);
        ordered.sort(Comparator.comparing((Exercise e) -> e.getPosition() == null ? Integer.MAX_VALUE : e.getPosition())
                .thenComparing(e -> e.getTime() == null ? "" : e.getTime()));
        for (Exercise exercise : ordered) {
            Row row = new Row(Kind.EXERCISE, null, exercise.getName() == null ? "" : exercise.getName(), null, null,
                    null, exercise.getMinutes() == null ? null
                    : NutrientFormat.format(exercise.getMinutes(), "min", loc.getLocale()), null);
            row.exercise = exercise;
            addChild(exercisesRow, row);
        }
        roots.add(exercisesRow);
        for (MealGroup group : groups) {
            roots.add(groupRow(group.key(), group.name(), byGroup.getOrDefault(group.key(), List.of())));
        }
        Row other = groupRow(null, loc.getValue(NM_L.LABEL_OTHER), byGroup.getOrDefault(null, List.of()));
        roots.add(other);
        if (!stacks.isEmpty() || !taken.isEmpty()) {
            roots.add(supplementsRow(stacks, taken));
        }
        TreeData<Row> data = new TreeData<>();
        for (Row root : roots) {
            data.addItem(null, root);
            addTree(data, root);
        }
        grid.setDataProvider(new TreeDataProvider<>(data));
        grid.expand(roots);
        // a stack's items show under it
        grid.expand(roots.stream().filter(root -> root.kind == Kind.SUPPLEMENTS)
                .flatMap(root -> root.children.stream()).filter(row -> row.kind == Kind.STACK).toList());
        grid.expandRecursively(rowsToExpand(roots), 0);
        grid.setRowsDraggable(!completed);
        grid.setDropMode(completed ? null : GridDropMode.ON_TOP_OR_BETWEEN);
        onSelection.accept(List.of());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryTable.Row.class),
            parameters = {@APIParameter(name = "key", type = String.class),
                    @APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "entries", type = List.class)},
            locals = {@APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "entry", type = DiaryEntry.class),
                    @APILocals(name = "child", type = DiaryTable.Row.class)})
    private Row groupRow(String key, String name, List<DiaryEntry> entries) throws Exception {
        Row row = new Row(Kind.GROUP, key, name, null, null, null, null, null);
        for (DiaryEntry entry : DiaryOrder.sort(entries)) {
            Row child = new Row(Kind.ENTRY, key, entry.getFood().displayName(loc.getCurrentLanguage().code()), entry, entry.getFood(), entry.getGrams(),
                    amountText(entry), null);
            scaled(child, entry.getFood(), entry.getFactor());
            addChild(row, child);
            addIngredients(child, 1);
        }
        for (Row child : row.children) {
            child.values.forEach((nutrient, amount) -> row.values.merge(nutrient, amount, Double::sum));
        }
        return row;
    }

    /**
     * Supplements: a row of each stack planned for the day, then of each other stack taken on it, with the entries it
     * logged under it; an entry of a stack that is gone stands under Supplements itself.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryTable.Row.class),
            parameters = {@APIParameter(name = "planned", type = List.class),
                    @APIParameter(name = "taken", type = List.class)},
            locals = {@APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "byStack", type = Map.class),
                    @APILocals(name = "entry", type = DiaryEntry.class),
                    @APILocals(name = "shown", type = List.class),
                    @APILocals(name = "stack", type = SupplementStack.class),
                    @APILocals(name = "logged", type = List.class),
                    @APILocals(name = "stackRow", type = DiaryTable.Row.class),
                    @APILocals(name = "orphans", type = List.class)})
    private Row supplementsRow(List<SupplementStack> planned, List<DiaryEntry> taken) throws Exception {
        Row row = new Row(Kind.SUPPLEMENTS, null, loc.getValue(NM_L.LABEL_SUPPLEMENTS), null, null, null, null, null);
        Map<Long, List<DiaryEntry>> byStack = new HashMap<>();
        for (DiaryEntry entry : taken) {
            byStack.computeIfAbsent(entry.getStack(), key -> new ArrayList<>()).add(entry);
        }
        List<SupplementStack> shown = new ArrayList<>(planned);
        if (shown.stream().map(SupplementStack::getId).collect(java.util.stream.Collectors.toSet())
                .containsAll(byStack.keySet())) {
            // every stack taken is planned
        } else {
            for (SupplementStack stack : stackService.findStacks()) {
                if (byStack.containsKey(stack.getId()) && !shown.contains(stack)) {
                    shown.add(stack);
                }
            }
        }
        for (SupplementStack stack : shown) {
            List<DiaryEntry> logged = byStack.remove(stack.getId());
            Row stackRow = new Row(Kind.STACK, null, stack.getName(), null, null, null, logged == null
                    ? loc.getValue(NM_L.MSG_STACK_NOT_TAKEN) : null, null);
            stackRow.stack = stack;
            for (DiaryEntry entry : logged == null ? List.<DiaryEntry>of() : DiaryOrder.sort(logged)) {
                addChild(stackRow, entryRow(entry));
            }
            sumChildren(stackRow);
            addChild(row, stackRow);
        }
        for (List<DiaryEntry> orphans : byStack.values()) {
            for (DiaryEntry entry : DiaryOrder.sort(orphans)) {
                addChild(row, entryRow(entry));
            }
        }
        sumChildren(row);
        return row;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryTable.Row.class),
            parameters = {@APIParameter(name = "entry", type = DiaryEntry.class)},
            locals = {@APILocals(name = "child", type = DiaryTable.Row.class)})
    private Row entryRow(DiaryEntry entry) throws Exception {
        Row child = new Row(Kind.ENTRY, null, entry.getFood().displayName(loc.getCurrentLanguage().code()), entry, entry.getFood(), entry.getGrams(),
                amountText(entry), null);
        scaled(child, entry.getFood(), entry.getFactor());
        addIngredients(child, 1);
        return child;
    }

    private static void sumChildren(Row row) {
        for (Row child : row.children) {
            child.values.forEach((nutrient, amount) -> row.values.merge(nutrient, amount, Double::sum));
        }
    }

    /** Under a recipe's row, its ingredients scaled to the share of it the row stands for. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "parent", type = DiaryTable.Row.class),
                    @APIParameter(name = "depth", type = int.class)},
            locals = {@APILocals(name = "recipe", type = Food.class),
                    @APILocals(name = "weight", type = Double.class),
                    @APILocals(name = "ingredient", type = RecipeIngredient.class),
                    @APILocals(name = "food", type = Food.class),
                    @APILocals(name = "grams", type = Double.class),
                    @APILocals(name = "units", type = Double.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class)})
    private void addIngredients(Row parent, int depth) throws Exception {
        Food recipe = parent.food;
        if (!recipe.isRecipe() || recipe.getId() == null || depth > MAX_DEPTH || parent.grams == null) {
            return;
        }
        Double weight = recipe.getFinalWeight();
        if (weight == null || weight <= 0) {
            return;
        }
        double share = parent.grams / weight;
        for (RecipeIngredient ingredient : ingredientsOf(recipe)) {
            Food food = ingredient.getFood();
            Double grams = ingredient.getGrams() == null ? null : ingredient.getGrams() * share;
            Double units = ingredient.getAmount() == null ? null : ingredient.getAmount() * share;
            Row row = new Row(Kind.INGREDIENT, parent.group, food.displayName(loc.getCurrentLanguage().code()), parent.entry, food, grams,
                    ingredientText(food, ingredient, share), null);
            if (food.isPerUnit()) {
                scaled(row, food, units == null ? 0 : units);
            } else {
                scaled(row, food, grams == null ? 0 : grams / 100.0);
            }
            addChild(parent, row);
            addIngredients(row, depth + 1);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "recipe", type = Food.class)},
            locals = {@APILocals(name = "list", type = List.class)})
    private List<RecipeIngredient> ingredientsOf(Food recipe) throws Exception {
        List<RecipeIngredient> list = ingredients.get(recipe.getId());
        if (list == null) {
            list = foodService.getIngredients(recipe);
            ingredients.put(recipe.getId(), list);
        }
        return list;
    }

    /** Sets the row's amounts: the food's values times the factor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class),
                    @APIParameter(name = "food", type = Food.class),
                    @APIParameter(name = "factor", type = double.class)},
            locals = {@APILocals(name = "values", type = Map.class)})
    private void scaled(Row row, Food food, double factor) throws Exception {
        // an entry that kept its values when it was logged (a supplement's) shows those
        Map<Nutrient, Double> values = row.kind == Kind.ENTRY && row.entry != null ? row.entry.getKeptValues() : null;
        if (values == null) {
            values = foodValues.get(food.getId());
        }
        if (values == null) {
            values = foodService.getNutrients(food);
            foodValues.put(food.getId(), values);
        }
        values.forEach((nutrient, amount) -> row.values.put(nutrient, amount * factor));
    }

    private static void addChild(Row parent, Row child) {
        child.parent = parent;
        parent.children.add(child);
    }

    private static void addTree(TreeData<Row> data, Row parent) {
        for (Row child : parent.children) {
            data.addItem(parent, child);
            addTree(data, child);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "rows", type = List.class)},
            locals = {@APILocals(name = "open", type = List.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class)})
    private List<Row> rowsToExpand(List<Row> rows) {
        List<Row> open = new ArrayList<>();
        for (Row row : rows) {
            if (row.kind == Kind.ENTRY && expanded.contains(row.entry.getId())) {
                open.add(row);
            }
            open.addAll(rowsToExpand(row.children));
        }
        return open;
    }

    // --- cells ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "name", type = Span.class),
                    @APILocals(name = "cell", type = Div.class),
                    @APILocals(name = "hidden", type = Icon.class),
                    @APILocals(name = "thumbnail", type = Image.class),
                    @APILocals(name = "badge", type = Span.class),
                    @APILocals(name = "amount", type = Span.class)})
    private Component nameCell(Row row) {
        Span name = new Span(isGroup(row) ? row.name + " (" + row.children.size() + ")" : row.name);
        name.addClassName(NomdCssStyles.DIARY_ROW_NAME);
        Div cell = new Div(name);
        cell.addClassName(NomdCssStyles.DIARY_NAME_CELL);
        if (row.kind == Kind.BIOMETRIC && row.biometric.getPhoto() != null && row.biometric.isPhotoPrivate()) {
            // no thumbnail: someone may be looking at the screen; the photo shows after a warning
            Icon hidden = VaadinIcon.EYE_SLASH.create();
            hidden.addClassName(NomdCssStyles.DIARY_PHOTO_PRIVATE);
            hidden.setTooltipText(loc.getValue(NM_L.LABEL_SHOW_PRIVATE_PHOTO));
            hidden.addClickListener(e -> ConfirmDialog.show(loc.getValue(NM_L.MSG_SHOW_PRIVATE_PHOTO), () -> showPhoto(row.biometric)));
            cell.add(hidden);
        } else if (row.kind == Kind.BIOMETRIC && row.biometric.getPhoto() != null) {
            Image thumbnail = photo(row.biometric);
            if (thumbnail != null) {
                thumbnail.addClassName(NomdCssStyles.DIARY_PHOTO_THUMBNAIL);
                thumbnail.addClickListener(e -> showPhoto(row.biometric));
                cell.add(thumbnail);
            }
        }
        if (row.kind == Kind.ENTRY && row.entry.isPlanned()) {
            Span badge = new Span(loc.getValue(NM_L.LABEL_PLANNED));
            badge.addClassName(NomdCssStyles.DIARY_PLANNED_BADGE);
            cell.add(badge);
        }
        if (row.amountText != null && !row.amountText.isEmpty()) {
            Span amount = new Span(row.amountText);
            amount.addClassName(NomdCssStyles.DIARY_ROW_AMOUNT);
            cell.add(amount);
        }
        cell.getElement().setAttribute("title", row.amountText == null ? row.name : row.name + ", " + row.amountText);
        return cell;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "time", type = LocalTime.class)})
    private String timeText(Row row) {
        if (row.kind == Kind.ENTRY) {
            return row.entry.getTime() == null ? "" : row.entry.getTime();
        }
        if (row.kind == Kind.EXERCISE) {
            return row.exercise.getTime() == null ? "" : row.exercise.getTime();
        }
        if (row.kind == Kind.STACK) {
            return row.stack.getTime() == null ? "" : row.stack.getTime();
        }
        if (row.kind == Kind.BIOMETRIC) {
            LocalTime time = row.biometric.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalTime();
            // a daily value (the night's sleep) is dated at midnight: it has no time of its own
            return LocalTime.MIDNIGHT.equals(time) ? "" : time.format(DateTimeFormatter.ofPattern("HH:mm"));
        }
        return "";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)})
    private String energyText(Row row) {
        if (row.kind == Kind.EXERCISE || row.kind == Kind.EXERCISES) {
            double burned = row.kind == Kind.EXERCISE ? row.exercise.getEnergy()
                    : row.children.stream().mapToDouble(child -> child.exercise.getEnergy()).sum();
            return burned == 0 && row.kind == Kind.EXERCISES ? ""
                    : "−" + NutrientFormat.format((double) Math.round(burned), loc.getLocale());
        }
        if (row.kind == Kind.BIOMETRICS || row.kind == Kind.BIOMETRIC || row.values.get(Nutrient.ENERGY) == null
                && row.kind != Kind.GROUP && row.kind != Kind.SUPPLEMENTS) {
            return "";
        }
        return NutrientFormat.format((double) Math.round(row.energy()), loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)})
    private String macrosText(Row row) {
        if (row.kind != Kind.GROUP && row.kind != Kind.ENTRY && row.kind != Kind.INGREDIENT
                && row.kind != Kind.STACK && row.kind != Kind.SUPPLEMENTS
                || row.kind != Kind.GROUP && row.values.isEmpty()) {
            return "";
        }
        return macro(row, Nutrient.PROTEIN) + " · " + macro(row, Nutrient.CARBS) + " · " + macro(row, Nutrient.FAT)
                + " g";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class),
                    @APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "amount", type = Double.class)})
    private String macro(Row row, Nutrient nutrient) {
        Double amount = row.values.get(nutrient);
        if (amount == null && row.kind == Kind.GROUP) {
            amount = 0.0;
        }
        return amount == null ? "–" : NutrientFormat.format((double) Math.round(amount), loc.getLocale());
    }

    /** "1.5 × slice (45 g)", "126 g", "2 tablet". */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "entry", type = DiaryEntry.class)},
            locals = {@APILocals(name = "food", type = Food.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "text", type = String.class)})
    private String amountText(DiaryEntry entry) {
        Food food = entry.getFood();
        Portion portion = food.getPortion(entry.getPortion());
        Double amount = entry.getAmount();
        if (portion != null && amount != null) {
            String text = NutrientFormat.format(amount, loc.getLocale()) + " × " + portion.name();
            return entry.getGrams() == null ? text
                    : text + " (" + NutrientFormat.format(entry.getGrams(), "g", loc.getLocale()) + ")";
        }
        if (food.isPerUnit()) {
            return NutrientFormat.format(amount == null ? entry.getFactor() : amount, unitOf(food), loc.getLocale());
        }
        return entry.getGrams() == null ? "" : NutrientFormat.format(entry.getGrams(), "g", loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class),
                    @APIParameter(name = "ingredient", type = RecipeIngredient.class),
                    @APIParameter(name = "share", type = double.class)},
            locals = {@APILocals(name = "portion", type = Portion.class)})
    private String ingredientText(Food food, RecipeIngredient ingredient, double share) {
        Portion portion = food.getPortion(ingredient.getPortion());
        if (portion != null && ingredient.getAmount() != null) {
            return NutrientFormat.format(ingredient.getAmount() * share, loc.getLocale()) + " × " + portion.name();
        }
        if (food.isPerUnit()) {
            return ingredient.getAmount() == null ? ""
                    : NutrientFormat.format(ingredient.getAmount() * share, unitOf(food), loc.getLocale());
        }
        return ingredient.getGrams() == null ? ""
                : NutrientFormat.format(ingredient.getGrams() * share, "g", loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private String unitOf(Food food) {
        return food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "add", type = Button.class),
                    @APILocals(name = "photo", type = Button.class),
                    @APILocals(name = "siblings", type = List.class),
                    @APILocals(name = "up", type = Button.class),
                    @APILocals(name = "down", type = Button.class),
                    @APILocals(name = "eaten", type = Button.class)})
    private Component actions(Row row) {
        if (row.kind == Kind.SUPPLEMENTS) {
            return new Span();
        }
        if (row.kind == Kind.STACK) {
            return takenBox(row);
        }
        if (isGroup(row)) {
            Button add = smallButton(VaadinIcon.PLUS, row.kind == Kind.BIOMETRICS ? NM_L.LABEL_ADD_BIOMETRIC
                    : row.kind == Kind.EXERCISES ? NM_L.LABEL_ADD_EXERCISE : NM_L.LABEL_ADD_FOOD, () -> {
                if (row.kind == Kind.BIOMETRICS) {
                    new BiometricDialog(day, null, onChanged).open();
                } else if (row.kind == Kind.EXERCISES) {
                    new ExerciseDialog(day, null, onChanged).open();
                } else {
                    new DiaryEntryDialog(day, row.group, null, portionsFirst, onChanged).open();
                }
            });
            add.setEnabled(!completed);
            if (row.kind != Kind.GROUP) {
                return add;
            }
            Button photo = smallButton(VaadinIcon.CAMERA, NM_L.LABEL_ADD_FROM_PHOTO,
                    () -> new PhotoLogDialog(day, row.group, onChanged).open());
            photo.setEnabled(!completed);
            return new Div(add, photo);
        }
        if (row.kind != Kind.ENTRY || row.entry.getStack() != null) {
            return new Span();
        }
        List<Row> siblings = row.parent.children;
        int index = siblings.indexOf(row);
        Button up = smallButton(VaadinIcon.ARROW_UP, null, () -> move(row, -1));
        up.setTooltipText(loc.getValue(L.LABEL_MOVE_UP));
        up.setEnabled(!completed && index > 0);
        Button down = smallButton(VaadinIcon.ARROW_DOWN, null, () -> move(row, 1));
        down.setTooltipText(loc.getValue(L.LABEL_MOVE_DOWN));
        down.setEnabled(!completed && index < siblings.size() - 1);
        if (row.entry.isPlanned() && !completed && !ahead) {
            Button eaten = smallButton(VaadinIcon.CHECK, NM_L.LABEL_MARK_EATEN, () -> run(() -> diaryService.eaten(row.entry)));
            return new Div(eaten, up, down);
        }
        return new Div(up, down);
    }

    /** Whether the stack was taken: ticked logs its items into the day, unticked removes them and keeps them off. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "box", type = Checkbox.class)})
    private Component takenBox(Row row) {
        Checkbox box = new Checkbox(!row.children.isEmpty());
        box.setTooltipText(loc.getValue(NM_L.LABEL_TAKEN));
        box.setAriaLabel(loc.getValue(NM_L.LABEL_TAKEN));
        box.setEnabled(!completed);
        box.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            run(() -> {
                if (e.getValue()) {
                    stackService.take(row.stack, day);
                } else {
                    stackService.untake(row.stack, day);
                }
            });
        });
        return box;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "icon", type = VaadinIcon.class),
                    @APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "action", type = Runnable.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button smallButton(VaadinIcon icon, NM_L label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        if (label != null) {
            button.setTooltipText(loc.getValue(label));
            button.setAriaLabel(loc.getValue(label));
        }
        return button;
    }

    // --- selection ---

    /** The rows selected, in the table's order. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "rows", type = List.class)})
    public List<Row> selected() {
        List<Row> rows = new ArrayList<>();
        collect(roots, grid.getSelectedItems(), rows);
        return rows;
    }

    private static void collect(List<Row> rows, Set<Row> selected, List<Row> into) {
        for (Row row : rows) {
            if (selected.contains(row)) {
                into.add(row);
            }
            collect(row.children, selected, into);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)})
    private void toggle(Row row) {
        if (grid.getSelectedItems().contains(row)) {
            grid.deselect(row);
        } else {
            grid.select(row);
        }
    }

    /** The entries selected (an ingredient's is its recipe's entry), else the row's own. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "entries", type = List.class),
                    @APILocals(name = "selected", type = DiaryTable.Row.class)})
    private List<DiaryEntry> selectedEntries(Row row) {
        List<DiaryEntry> entries = new ArrayList<>();
        for (Row selected : selected()) {
            if (selected.kind == Kind.ENTRY) {
                entries.add(selected.entry);
            } else if (selected.kind == Kind.GROUP || selected.kind == Kind.STACK) {
                selected.children.forEach(child -> entries.add(child.entry));
            } else if (selected.kind == Kind.SUPPLEMENTS) {
                selected.children.forEach(child -> {
                    if (child.kind == Kind.ENTRY) {
                        entries.add(child.entry);
                    } else {
                        child.children.forEach(entry -> entries.add(entry.entry));
                    }
                });
            }
        }
        if (entries.isEmpty() && row != null && row.kind == Kind.ENTRY) {
            entries.add(row.entry);
        }
        return entries.stream().distinct().toList();
    }

    // --- the right-click menu ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "menu", type = GridContextMenu.class)})
    private void createMenu() {
        GridContextMenu<Row> menu = grid.addContextMenu();
        menu.setDynamicContentHandler(row -> {
            menu.removeAll();
            if (row != null && !grid.getSelectedItems().contains(row)) {
                grid.deselectAll();
                grid.select(row);
            }
            fillMenu(menu, row);
            return true;
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "menu", type = GridContextMenu.class),
                    @APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "entries", type = List.class),
                    @APILocals(name = "biometrics", type = List.class),
                    @APILocals(name = "exercises", type = List.class),
                    @APILocals(name = "edit", type = GridMenuItem.class),
                    @APILocals(name = "planned", type = List.class),
                    @APILocals(name = "eaten", type = GridMenuItem.class),
                    @APILocals(name = "copy", type = GridMenuItem.class),
                    @APILocals(name = "group", type = String.class),
                    @APILocals(name = "paste", type = GridMenuItem.class),
                    @APILocals(name = "pastePlanned", type = GridMenuItem.class),
                    @APILocals(name = "breakDown", type = GridMenuItem.class),
                    @APILocals(name = "delete", type = GridMenuItem.class)})
    private void fillMenu(GridContextMenu<Row> menu, Row row) {
        List<DiaryEntry> entries = selectedEntries(row);
        List<Biometric> biometrics = selected().stream().filter(r -> r.kind == Kind.BIOMETRIC)
                .map(r -> r.biometric).toList();
        List<Exercise> exercises = selected().stream()
                .flatMap(r -> r.kind == Kind.EXERCISE ? Stream.of(r)
                        : r.kind == Kind.EXERCISES ? r.children.stream() : Stream.<Row>empty())
                .map(r -> r.exercise).distinct().toList();
        // the food of an entry or of a recipe's ingredient, also on a finished day
        if (onOpenFood != null && row != null && (row.kind == Kind.ENTRY || row.kind == Kind.INGREDIENT)
                && row.food != null && row.food.getId() != null) {
            menu.addItem(String.format(loc.getValue(NM_L.LABEL_OPEN_FOOD),
                    row.food.displayName(loc.getCurrentLanguage().code())), e -> onOpenFood.accept(row.food));
        }
        GridMenuItem<Row> edit = menu.addItem(loc.getValue(L.LABEL_EDIT), e -> edit(row));
        edit.setEnabled(row != null && editable(row) && !completed);
        List<DiaryEntry> planned = entries.stream().filter(DiaryEntry::isPlanned).toList();
        GridMenuItem<Row> eaten = menu.addItem(loc.getValue(NM_L.LABEL_MARK_EATEN), e -> run(() -> {
            for (DiaryEntry entry : planned) {
                diaryService.eaten(entry);
            }
        }));
        eaten.setVisible(!planned.isEmpty());
        eaten.setEnabled(!completed && !ahead);
        GridMenuItem<Row> copy = menu.addItem(loc.getValue(L.LABEL_COPY), e -> {
            clipboard = entries;
            Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_DIARY_COPIED), entries.size()));
        });
        copy.setEnabled(!entries.isEmpty());
        String group = row == null || row.kind != Kind.GROUP && row.kind != Kind.ENTRY && row.kind != Kind.INGREDIENT
                ? null : row.group;
        GridMenuItem<Row> paste = menu.addItem(loc.getValue(NM_L.LABEL_PASTE), e -> paste(group, false));
        paste.setEnabled(!clipboard.isEmpty() && !completed);
        // a day ahead plans what is pasted anyway
        GridMenuItem<Row> pastePlanned = menu.addItem(loc.getValue(NM_L.LABEL_PASTE_PLANNED), e -> paste(group, true));
        pastePlanned.setEnabled(!clipboard.isEmpty() && !completed);
        pastePlanned.setVisible(!ahead);
        GridMenuItem<Row> breakDown = menu.addItem(loc.getValue(NM_L.LABEL_BREAK_DOWN), e -> breakDown(row));
        breakDown.setEnabled(row != null && row.kind == Kind.ENTRY && row.food.isRecipe() && row.grams != null
                && !completed);
        GridMenuItem<Row> delete = menu.addItem(loc.getValue(L.LABEL_DELETE_SELECTED),
                e -> delete(entries, biometrics, exercises));
        delete.setEnabled(!completed && (!entries.isEmpty() || !biometrics.isEmpty() || !exercises.isEmpty()));
    }

    // --- changes ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)})
    private void edit(Row row) {
        if (completed) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
            return;
        }
        switch (row.kind) {
            case EXERCISE -> new ExerciseDialog(day, row.exercise, onChanged).open();
            case BIOMETRIC -> new BiometricDialog(day, row.biometric, onChanged).open();
            default -> new DiaryEntryDialog(day, row.group, row.entry, portionsFirst, onChanged).open();
        }
    }

    /** An entry planned, or an ingredient of one. */
    private static boolean planned(Row row) {
        return (row.kind == Kind.ENTRY || row.kind == Kind.INGREDIENT) && row.entry != null && row.entry.isPlanned();
    }

    private static boolean isGroup(Row row) {
        return row.kind == Kind.GROUP || row.kind == Kind.BIOMETRICS || row.kind == Kind.EXERCISES
                || row.kind == Kind.SUPPLEMENTS;
    }

    private static boolean editable(Row row) {
        return row.kind == Kind.ENTRY || row.kind == Kind.EXERCISE || row.kind == Kind.BIOMETRIC;
    }

    /** The photo of a body photo's measurement; {@code null} when its image is gone. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Image.class),
            parameters = {@APIParameter(name = "biometric", type = Biometric.class)},
            locals = {@APILocals(name = "resource", type = Resource.class),
                    @APILocals(name = "stream", type = StreamResource.class),
                    @APILocals(name = "e", type = Exception.class)})
    private Image photo(Biometric biometric) {
        try {
            Resource resource = resourceService.findImage(biometric.getPhoto());
            if (resource == null) {
                return null;
            }
            StreamResource stream = new StreamResource(resource.getUuid() + "." + resource.getMimeType()
                    .substring(resource.getMimeType().indexOf('/') + 1), () -> {
                try {
                    return new ByteArrayInputStream(resourceService.getResourceData(resource));
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            });
            stream.setContentType(resource.getMimeType());
            return new Image(stream, loc.getValue(NM_L.ENUM_METRIC_BODY_PHOTO));
        } catch (Exception e) {
            return null;
        }
    }

    /** The photo large, in a dialog. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "biometric", type = Biometric.class)},
            locals = {@APILocals(name = "image", type = Image.class),
                    @APILocals(name = "dialog", type = Dialog.class),
                    @APILocals(name = "close", type = Button.class)})
    private void showPhoto(Biometric biometric) {
        Image image = photo(biometric);
        if (image == null) {
            return;
        }
        image.addClassName(NomdCssStyles.DIARY_PHOTO_LARGE);
        Dialog dialog = new Dialog(image);
        dialog.setHeaderTitle(loc.getValue(NM_L.ENUM_METRIC_BODY_PHOTO));
        dialog.addClassName(NomdCssStyles.DIARY_PHOTO_DIALOG);
        Button close = new Button(VaadinIcon.CLOSE.create(), e -> dialog.close());
        close.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        close.setAriaLabel(loc.getValue(L.LABEL_CLOSE));
        dialog.getHeader().add(close);
        dialog.open();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "group", type = String.class),
                    @APIParameter(name = "planned", type = boolean.class)})
    private void paste(String group, boolean planned) {
        run(() -> diaryService.copy(clipboard, day, group, planned));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)})
    private void breakDown(Row row) {
        ConfirmDialog.show(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_CONFIRM_BREAK_DOWN), row.name),
                () -> run(() -> diaryService.breakDown(row.entry)));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "entries", type = List.class),
                    @APIParameter(name = "biometrics", type = List.class),
                    @APIParameter(name = "exercises", type = List.class)})
    private void delete(List<DiaryEntry> entries, List<Biometric> biometrics, List<Exercise> exercises) {
        ConfirmDialog.show(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_CONFIRM_DELETE_DIARY),
                entries.size() + biometrics.size() + exercises.size()), () -> run(() -> {
            diaryService.remove(entries);
            // a stack's items deleted: it is not logged by itself again that day
            for (Long stack : entries.stream().map(DiaryEntry::getStack).filter(java.util.Objects::nonNull)
                    .distinct().toList()) {
                diaryDayService.setStackSkipped(day, stack, true);
            }
            exerciseService.remove(exercises);
            for (Biometric biometric : biometrics) {
                Biometric own = biometricService.findForUser(biometric.getUuid());
                if (own != null) {
                    biometricService.delete(own, false);
                }
            }
        }));
    }

    /** Moves the entry one place up or down in its group. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class),
                    @APIParameter(name = "by", type = int.class)},
            locals = {@APILocals(name = "order", type = List.class)})
    private void move(Row row, int by) {
        List<DiaryEntry> order = new ArrayList<>(row.parent.children.stream().map(child -> child.entry).toList());
        int index = order.indexOf(row.entry);
        int target = index + by;
        if (index < 0 || target < 0 || target >= order.size()) {
            return;
        }
        order.add(target, order.remove(index));
        run(() -> diaryService.arrange(day, row.group, order));
    }

    /**
     * The dragged entries dropped on a row: on a group they go to its end (just under its row: to its start), above or
     * below an entry before or after it, onto an entry in its place (an entry of the same group dragged down after it,
     * else before it), on an ingredient after its recipe's entry.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "target", type = DiaryTable.Row.class),
                    @APIParameter(name = "location", type = GridDropLocation.class)},
            locals = {@APILocals(name = "moving", type = List.class),
                    @APILocals(name = "anchor", type = DiaryTable.Row.class),
                    @APILocals(name = "groupRow", type = DiaryTable.Row.class),
                    @APILocals(name = "order", type = List.class),
                    @APILocals(name = "child", type = DiaryTable.Row.class),
                    @APILocals(name = "current", type = List.class)})
    private void drop(Row target, GridDropLocation location) {
        List<DiaryEntry> moving = dragged.stream().map(row -> row.entry).toList();
        dragged = List.of();
        if (moving.isEmpty() || completed) {
            return;
        }
        Row anchor = target;
        while (anchor.kind == Kind.INGREDIENT) {
            anchor = anchor.parent;
        }
        Row groupRow = anchor.kind == Kind.GROUP ? anchor : anchor.parent;
        if (groupRow == null || groupRow.kind != Kind.GROUP) {
            return;
        }
        List<DiaryEntry> order = new ArrayList<>();
        for (Row child : groupRow.children) {
            if (!moving.contains(child.entry)) {
                order.add(child.entry);
            }
        }
        int index;
        if (anchor == groupRow) {
            index = location == GridDropLocation.BELOW ? 0 : order.size();
        } else if (moving.contains(anchor.entry)) {
            return;
        } else if (location == GridDropLocation.ON_TOP && target == anchor) {
            // on an entry: its place, so in its own group an entry dragged up goes before it and one dragged down after
            List<DiaryEntry> current = groupRow.children.stream().map(child -> child.entry).toList();
            int from = current.indexOf(moving.getFirst());
            index = order.indexOf(anchor.entry) + (from >= 0 && from < current.indexOf(anchor.entry) ? 1 : 0);
        } else {
            index = order.indexOf(anchor.entry) + (location == GridDropLocation.ABOVE ? 0 : 1);
        }
        order.addAll(Math.max(0, Math.min(index, order.size())), moving);
        run(() -> diaryService.arrange(day, groupRow.group, order));
    }

    /** A change of the diary, then the day shown again; a completed day is said to be so. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "change", type = DiaryTable.Change.class)},
            locals = {@APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void run(Change change) {
        try {
            change.run();
            onChanged.run();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A change that may fail. */
    @FunctionalInterface
    interface Change {
        void run() throws Exception;
    }
}
