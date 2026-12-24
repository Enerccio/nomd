package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.github.enerccio.nomd.ui.components.CookwarePhotos;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.TreeData;
import com.vaadin.flow.data.provider.hierarchy.TreeDataProvider;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * A recipe's ingredients in a table, in their order: each a food with its amount in one of the food's portions or
 * grams (units for a supplement), what it weighs and its energy. Editable, a food is added by searching for it, the
 * amount and unit are typed in the row and the arrows move it up or down. An ingredient that is a recipe itself opens
 * into its own ingredients, as much of each as the share of it used (half of a fried cabbage shows half of its cabbage,
 * half of its oil). Under the table, the final weight: what the finished dish weighs, the values being divided by it.
 */
@Configurable
@Extendable
public class RecipeIngredients extends Div {

    /** How deep recipes in recipes are opened. */
    static final int MAX_DEPTH = 6;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private CookwareService cookwareService;

    private final CookwarePhotos photos = new CookwarePhotos();

    /** An ingredient as edited: the food and its amount in a portion (its key) or grams. */
    public static final class Line {
        private final Food food;
        private double amount;
        private String portion;

        public Line(Food food, double amount, String portion) {
            this.food = food;
            this.amount = amount;
            this.portion = portion;
        }

        public Food getFood() {
            return food;
        }

        public double getAmount() {
            return amount;
        }

        public String getPortion() {
            return portion;
        }
    }

    /** A row of the table: an ingredient of the recipe ({@code line}), or one of an ingredient recipe's, scaled. */
    public static final class Row {
        private final Line line;
        private final Food food;
        private final Double grams;
        private final String amountText;

        Row(Line line, Food food, Double grams, String amountText) {
            this.line = line;
            this.food = food;
            this.grams = grams;
            this.amountText = amountText;
        }

        public Food getFood() {
            return food;
        }
    }

    private final boolean editable;
    private final List<Line> lines = new ArrayList<>();
    private final TreeGrid<Row> grid = new TreeGrid<>();
    private final Map<Food, Map<Nutrient, Double>> nutrients = new HashMap<>();
    private ComboBox<Food> search;
    private FormulaField finalWeight;
    // the piece the dish is weighed in: its weight is taken off the final weight (not saved with the recipe)
    private ComboBox<Cookware> container;
    private Checkbox withLid;
    private Span rawWeightText;
    private Food self;
    private boolean portionsFirst;
    private String loaded = "";
    private Runnable onChange = () -> { };
    private Consumer<Food> onOpen = food -> { };

    public RecipeIngredients(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.RECIPE_INGREDIENTS);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RecipeIngredients.class),
            locals = {@APILocals(name = "title", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "weightRow", type = Div.class)})
    public RecipeIngredients create() {
        Span title = new Span(loc.getValue(NM_L.LABEL_INGREDIENTS));
        title.addClassName(NomdCssStyles.PORTION_TABLE_TITLE);
        Div header = new Div(title);
        header.addClassName(NomdCssStyles.RECIPE_INGREDIENTS_HEADER);
        if (editable) {
            search = createSearch();
            header.add(search);
        }
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
        grid.addClassName(NomdCssStyles.RECIPE_INGREDIENTS_GRID);
        grid.addHierarchyColumn(row -> row.food.displayName(loc.getCurrentLanguage().code())).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(4)
                .setWidth("14em").setSortable(false).setResizable(true);
        grid.addComponentColumn(this::amountCell).setHeader(loc.getValue(NM_L.LABEL_AMOUNT)).setFlexGrow(0)
                .setWidth(editable ? "13em" : "9em");
        grid.addColumn(row -> row.grams == null ? "" : NutrientFormat.format(row.grams, unitOf(row.food),
                loc.getLocale())).setHeader(loc.getValue(NM_L.LABEL_WEIGHT)).setFlexGrow(0).setWidth("7em");
        grid.addColumn(this::energyText).setHeader(loc.getValue(NM_L.LABEL_ENERGY)).setFlexGrow(0).setWidth("7em");
        if (editable) {
            grid.addComponentColumn(this::actions).setFlexGrow(0).setWidth("8.5em");
        }
        grid.addItemDoubleClickListener(e -> onOpen.accept(e.getItem().food));
        grid.getElement().setAttribute("title", loc.getValue(NM_L.MSG_INGREDIENT_OPEN_HINT));

        finalWeight = new FormulaField(loc.getValue(NM_L.LABEL_FINAL_WEIGHT));
        finalWeight.setMin(0);
        finalWeight.setSuffixComponent(new Span("g"));
        finalWeight.setClearButtonVisible(editable);
        finalWeight.setReadOnly(!editable);
        finalWeight.setValueChangeMode(ValueChangeMode.LAZY);
        finalWeight.setHelperText(loc.getValue(NM_L.MSG_FINAL_WEIGHT_HINT));
        finalWeight.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        finalWeight.addClassName(NomdCssStyles.RECIPE_FINAL_WEIGHT);
        rawWeightText = new Span();
        rawWeightText.addClassName(NomdCssStyles.RECIPE_RAW_WEIGHT);
        Div weightRow = new Div(finalWeight, rawWeightText);
        if (editable) {
            container = new ComboBox<>(loc.getValue(NM_L.LABEL_CONTAINER));
            container.setClearButtonVisible(true);
            container.setItemLabelGenerator(piece -> piece.getEmptyWeight() == null ? piece.getName()
                    : piece.getName() + " · " + NutrientFormat.format(piece.getEmptyWeight(), "g", loc.getLocale()));
            container.setItems(query -> pieces(query.getFilter().orElse("")).skip(query.getOffset())
                    .limit(query.getLimit()));
            container.addValueChangeListener(e -> {
                container.setPrefixComponent(e.getValue() == null ? null : photos.thumbnail(e.getValue(), true));
                showContainer();
                if (e.isFromClient()) {
                    onChange.run();
                }
            });
            container.addClassName(NomdCssStyles.RECIPE_CONTAINER);
            // the pieces' photos in the list, the picked one's in the field (a click shows it large)
            container.setRenderer(new ComponentRenderer<>(piece -> {
                Div item = new Div(photos.thumbnail(piece, false), new Span(container.getItemLabelGenerator().apply(piece)));
                item.addClassName(NomdCssStyles.RECIPE_CONTAINER_ITEM);
                return item;
            }));
            withLid = new Checkbox(loc.getValue(NM_L.LABEL_WITH_LID));
            withLid.setVisible(false);
            withLid.addValueChangeListener(e -> {
                showContainer();
                if (e.isFromClient()) {
                    onChange.run();
                }
            });
            finalWeight.addValueChangeListener(e -> showContainer());
            weightRow.add(container, withLid);
        }
        weightRow.addClassName(NomdCssStyles.RECIPE_WEIGHT_ROW);
        add(header, grid, weightRow);
        return this;
    }

    /** Called after the user changed an ingredient or the final weight. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Called with a row's food when it is double-clicked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpen", type = Consumer.class)})
    public void setOnOpen(Consumer<Food> onOpen) {
        this.onOpen = onOpen;
    }

    /**
     * Shows the recipe's ingredients and final weight as saved.
     *
     * @param self          the recipe, which can't be its own ingredient
     * @param portionsFirst the user's default unit: a food added is offered in its first portion rather than grams
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "self", type = Food.class),
                    @APIParameter(name = "ingredients", type = List.class),
                    @APIParameter(name = "cookedWeight", type = Double.class),
                    @APIParameter(name = "portionsFirst", type = boolean.class)},
            locals = {@APILocals(name = "ingredient", type = RecipeIngredient.class)})
    public void show(Food self, List<RecipeIngredient> ingredients, Double cookedWeight, boolean portionsFirst) {
        this.self = self;
        this.portionsFirst = portionsFirst;
        nutrients.clear();
        lines.clear();
        for (RecipeIngredient ingredient : ingredients) {
            double amount = ingredient.getAmount() != null ? ingredient.getAmount()
                    : ingredient.getGrams() != null ? ingredient.getGrams() : 0;
            lines.add(new Line(ingredient.getFood(), amount, ingredient.getPortion()));
        }
        finalWeight.setValue(cookedWeight);
        if (container != null) {
            container.clear();
        }
        loaded = snapshot();
        rebuild();
    }

    /**
     * Puts ingredients and a final weight in place of the ones edited, as a change of the user's (the recipe
     * assistant's): what was shown as saved stays, so the recipe is changed.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ingredients", type = List.class),
                    @APIParameter(name = "cookedWeight", type = Double.class)},
            locals = {@APILocals(name = "ingredient", type = RecipeIngredient.class)})
    public void apply(List<RecipeIngredient> ingredients, Double cookedWeight) {
        lines.clear();
        for (RecipeIngredient ingredient : ingredients) {
            lines.add(new Line(ingredient.getFood(), ingredient.getAmount() == null ? 0 : ingredient.getAmount(),
                    ingredient.getPortion()));
        }
        if (container != null) {
            container.clear();
        }
        finalWeight.setValue(cookedWeight);
        rebuild();
        onChange.run();
    }

    /** The ingredients as edited, in their order: food, amount and portion (grams are resolved on saving). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "line", type = Line.class),
                    @APILocals(name = "ingredient", type = RecipeIngredient.class)})
    public List<RecipeIngredient> getIngredients() {
        List<RecipeIngredient> list = new ArrayList<>();
        for (Line line : lines) {
            RecipeIngredient ingredient = new RecipeIngredient();
            ingredient.setFood(line.food);
            ingredient.setAmount(line.amount);
            ingredient.setPortion(line.portion);
            ingredient.setPosition(list.size());
            list.add(ingredient);
        }
        return list;
    }

    /** The final weight as typed, {@code null} when the dish was not weighed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            locals = {@APILocals(name = "value", type = Double.class)})
    public Double getCookedWeight() {
        Double value = finalWeight.getValue();
        if (value != null && container != null && container.getValue() != null) {
            value = container.getValue().netWeight(value, withLid.getValue());
        }
        return value != null && value > 0 ? value : null;
    }

    /** The user's kitchenware whose name has the text. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Stream.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "lower", type = String.class),
                    @APILocals(name = "e", type = Exception.class)})
    private Stream<Cookware> pieces(String text) {
        try {
            String lower = text.strip().toLowerCase(java.util.Locale.ROOT);
            return cookwareService.findPieces().stream()
                    .filter(piece -> piece.getName().toLowerCase(java.util.Locale.ROOT).contains(lower));
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    /**
     * With a container picked the final weight is what the scale shows, and the food's weight (what is saved) is told
     * under it; the lid's box shows when the piece has a lid weighed apart.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "piece", type = Cookware.class),
                    @APILocals(name = "net", type = Double.class)})
    private void showContainer() {
        Cookware piece = container.getValue();
        withLid.setVisible(piece != null && piece.getLidWeight() != null);
        if (piece == null) {
            finalWeight.setLabel(loc.getValue(NM_L.LABEL_FINAL_WEIGHT));
            finalWeight.setHelperText(loc.getValue(NM_L.MSG_FINAL_WEIGHT_HINT));
            return;
        }
        finalWeight.setLabel(loc.getValue(NM_L.LABEL_WEIGHT_ON_SCALE));
        Double net = getCookedWeight();
        finalWeight.setHelperText(finalWeight.getValue() == null ? null
                : String.format(loc.getValue(NM_L.MSG_CONTAINER_NET),
                NutrientFormat.format(net == null ? 0 : net, "g", loc.getLocale()),
                NutrientFormat.format(finalWeight.getValue(), "g", loc.getLocale())));
    }

    /** For tests: weighs the dish in the piece, with its lid or not. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class),
                    @APIParameter(name = "onScale", type = double.class),
                    @APIParameter(name = "lid", type = boolean.class)})
    public void weighInForTest(Cookware piece, double onScale, boolean lid) {
        container.setValue(piece);
        withLid.setValue(lid);
        finalWeight.setValue(onScale);
    }

    /** Whether the ingredients or the final weight differ from what was shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isChanged() {
        return !loaded.equals(snapshot());
    }

    /** Tells what the ingredients weigh (the final weight's placeholder when it was not weighed). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "raw", type = double.class)},
            locals = {@APILocals(name = "text", type = String.class)})
    public void setRawWeight(double raw) {
        String text = NutrientFormat.format(raw, loc.getLocale());
        rawWeightText.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_RAW_WEIGHT), text));
        finalWeight.setPlaceholder(text);
    }

    // --- the table ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "expanded", type = Set.class),
                    @APILocals(name = "provider", type = TreeDataProvider.class),
                    @APILocals(name = "row", type = RecipeIngredients.Row.class),
                    @APILocals(name = "data", type = TreeData.class),
                    @APILocals(name = "reopen", type = List.class),
                    @APILocals(name = "line", type = RecipeIngredients.Line.class),
                    @APILocals(name = "grams", type = Double.class)})
    private void rebuild() {
        // which ingredients were open, by their line (the rows are made anew)
        Set<Line> expanded = new HashSet<>();
        if (grid.getDataProvider() instanceof TreeDataProvider<Row> provider) {
            for (Row row : provider.getTreeData().getRootItems()) {
                if (grid.isExpanded(row)) {
                    expanded.add(row.line);
                }
            }
        }
        TreeData<Row> data = new TreeData<>();
        List<Row> reopen = new ArrayList<>();
        for (Line line : lines) {
            Double grams = amountOf(line.food, line.amount, line.portion);
            Row row = new Row(line, line.food, grams, null);
            data.addItem(null, row);
            addChildren(data, row, 1);
            if (expanded.contains(line)) {
                reopen.add(row);
            }
        }
        grid.setDataProvider(new TreeDataProvider<>(data));
        grid.expand(reopen);
    }

    /** Under a recipe's row, its ingredients scaled to the share of it the row uses. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "data", type = TreeData.class),
                    @APIParameter(name = "parent", type = RecipeIngredients.Row.class),
                    @APIParameter(name = "depth", type = int.class)},
            locals = {@APILocals(name = "recipe", type = Food.class),
                    @APILocals(name = "weight", type = Double.class),
                    @APILocals(name = "ingredient", type = RecipeIngredient.class),
                    @APILocals(name = "food", type = Food.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "row", type = RecipeIngredients.Row.class)})
    private void addChildren(TreeData<Row> data, Row parent, int depth) {
        Food recipe = parent.food;
        if (!recipe.isRecipe() || recipe.getId() == null || depth > MAX_DEPTH || parent.grams == null) {
            return;
        }
        try {
            Double weight = recipe.getFinalWeight();
            if (weight == null || weight <= 0) {
                return;
            }
            double share = parent.grams / weight;
            for (RecipeIngredient ingredient : foodService.getIngredients(recipe)) {
                Food food = ingredient.getFood();
                Double amount = ingredient.getGrams() == null ? null : ingredient.getGrams() * share;
                Row row = new Row(null, food, amount, childAmountText(food, ingredient, share));
                data.addItem(parent, row);
                addChildren(data, row, depth + 1);
            }
        } catch (Exception e) {
            // the subrecipe can't be read: shown without its ingredients
        }
    }

    /** "1.5 × cup" for an ingredient in a portion, else nothing (its weight is in the next column). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class),
                    @APIParameter(name = "ingredient", type = RecipeIngredient.class),
                    @APIParameter(name = "share", type = double.class)},
            locals = {@APILocals(name = "portion", type = Portion.class)})
    private String childAmountText(Food food, RecipeIngredient ingredient, double share) {
        Portion portion = food.getPortion(ingredient.getPortion());
        if (portion == null || ingredient.getAmount() == null) {
            return "";
        }
        return NutrientFormat.format(ingredient.getAmount() * share, loc.getLocale()) + " × " + portion.name();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "row", type = RecipeIngredients.Row.class)},
            locals = {@APILocals(name = "line", type = RecipeIngredients.Line.class),
                    @APILocals(name = "amount", type = FormulaField.class),
                    @APILocals(name = "unit", type = Select.class),
                    @APILocals(name = "keys", type = List.class),
                    @APILocals(name = "portion", type = Portion.class),
                    @APILocals(name = "cell", type = Div.class)})
    private Component amountCell(Row row) {
        Line line = row.line;
        if (line == null || !editable) {
            return new Span(line == null ? row.amountText : amountText(line));
        }
        FormulaField amount = new FormulaField();
        amount.setMin(0);
        amount.setValue(line.amount);
        amount.setValueChangeMode(ValueChangeMode.ON_CHANGE);
        amount.addThemeName("small");
        amount.addClassName(NomdCssStyles.RECIPE_AMOUNT);
        amount.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                line.amount = e.getValue() == null || e.getValue() < 0 ? 0 : e.getValue();
                changed();
            }
        });
        Select<String> unit = new Select<>();
        unit.addThemeName("small");
        unit.addClassName(NomdCssStyles.RECIPE_UNIT);
        List<String> keys = new ArrayList<>();
        keys.add(Food.GRAMS);
        for (Portion portion : line.food.getPortions()) {
            if (portion.grams() != null || line.food.isPerUnit()) {
                keys.add(portion.key());
            }
        }
        unit.setItems(keys);
        unit.setItemLabelGenerator(key -> Food.GRAMS.equals(key) ? unitOf(line.food)
                : Objects.requireNonNullElse(line.food.getPortion(key), new Portion(key, key, null)).name());
        unit.setValue(line.portion == null ? Food.GRAMS : line.portion);
        unit.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                changeUnit(line, Food.GRAMS.equals(e.getValue()) ? null : e.getValue());
            }
        });
        Div cell = new Div(amount, unit);
        cell.addClassName(NomdCssStyles.RECIPE_AMOUNT_CELL);
        return cell;
    }

    /** The unit changed: the amount is converted so that the ingredient weighs the same. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "line", type = Line.class),
                    @APIParameter(name = "portionKey", type = String.class)},
            locals = {@APILocals(name = "grams", type = Double.class),
                    @APILocals(name = "portion", type = Portion.class)})
    private void changeUnit(Line line, String portionKey) {
        Double grams = amountOf(line.food, line.amount, line.portion);
        line.portion = portionKey;
        Portion portion = line.food.getPortion(portionKey);
        if (grams != null && !line.food.isPerUnit()) {
            if (portion == null) {
                line.amount = NutrientFormat.round(grams);
            } else if (portion.grams() != null && portion.grams() > 0) {
                line.amount = NutrientFormat.round(grams / portion.grams());
            }
        }
        changed();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "row", type = RecipeIngredients.Row.class)},
            locals = {@APILocals(name = "up", type = Button.class),
                    @APILocals(name = "down", type = Button.class),
                    @APILocals(name = "remove", type = Button.class)})
    private Component actions(Row row) {
        if (row.line == null) {
            return new Span();
        }
        int index = lines.indexOf(row.line);
        Button up = smallButton(VaadinIcon.ARROW_UP, L.LABEL_MOVE_UP, () -> move(row.line, -1));
        up.setEnabled(index > 0);
        Button down = smallButton(VaadinIcon.ARROW_DOWN, L.LABEL_MOVE_DOWN, () -> move(row.line, 1));
        down.setEnabled(index < lines.size() - 1);
        Button remove = smallButton(VaadinIcon.TRASH, L.LABEL_REMOVE, () -> {
            lines.remove(row.line);
            changed();
        });
        remove.addThemeVariants(ButtonVariant.LUMO_ERROR);
        return new Div(up, down, remove);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "icon", type = VaadinIcon.class),
                    @APIParameter(name = "label", type = L.class),
                    @APIParameter(name = "action", type = Runnable.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button smallButton(VaadinIcon icon, L label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "line", type = RecipeIngredients.Line.class),
                    @APIParameter(name = "by", type = int.class)})
    private void move(Line line, int by) {
        int index = lines.indexOf(line);
        int target = index + by;
        if (index < 0 || target < 0 || target >= lines.size()) {
            return;
        }
        lines.remove(index);
        lines.add(target, line);
        changed();
    }

    // --- adding ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = ComboBox.class),
            locals = {@APILocals(name = "box", type = ComboBox.class)})
    private ComboBox<Food> createSearch() {
        ComboBox<Food> box = new ComboBox<>();
        box.setPlaceholder(loc.getValue(NM_L.LABEL_ADD_INGREDIENT));
        box.setPrefixComponent(VaadinIcon.PLUS.create());
        box.addClassName(NomdCssStyles.RECIPE_INGREDIENT_SEARCH);
        box.setItemLabelGenerator(this::searchLabel);
        box.setRenderer(OffPhotos.renderer(offPhotos, this::searchLabel));
        box.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
        box.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                addFood(e.getValue());
                box.clear();
            }
        });
        return box;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Stream.class),
            parameters = {@APIParameter(name = "text", type = String.class),
                    @APIParameter(name = "offset", type = int.class),
                    @APIParameter(name = "limit", type = int.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private Stream<Food> find(String text, int offset, int limit) {
        try {
            return foodService.search(text, offset + limit).stream().filter(food -> !food.isDeleted())
                    .skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "parts", type = List.class)})
    private String searchLabel(Food food) {
        List<String> parts = new ArrayList<>();
        parts.add(food.displayName(loc.getCurrentLanguage().code()));
        if (food.getBrand() != null) {
            parts.add(food.getBrand());
        }
        if (food.isShared()) {
            parts.add(food.getSource());
        } else if (food.isRecipe()) {
            parts.add(loc.getValue(NM_L.ENUM_FOOD_KIND_RECIPE));
        }
        return String.join(" · ", parts);
    }

    /** Adds the food at the end: one of the portion it is offered in, else 100 g (one unit of a supplement). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "portion", type = String.class)})
    private void addFood(Food food) {
        if (self != null && self.getId() != null && Objects.equals(self.getId(), food.getId())) {
            Notification.error(loc.getValue(NM_L.ERROR_RECIPE_IN_ITSELF));
            return;
        }
        String portion = food.offeredPortion(portionsFirst);
        if (portion != null && food.getPortion(portion).grams() == null && !food.isPerUnit()) {
            portion = null;
        }
        lines.add(new Line(food, portion != null || food.isPerUnit() ? 1 : 100, portion));
        changed();
    }

    // --- helpers ---

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void changed() {
        rebuild();
        onChange.run();
    }

    /** Grams of the amount (units for a supplement), {@code null} when they can't be known. */
    private static Double amountOf(Food food, double amount, String portion) {
        try {
            Amounts.Resolved resolved = Amounts.resolve(food, amount, portion);
            return food.isPerUnit() ? resolved.factor() : resolved.grams();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "line", type = RecipeIngredients.Line.class)},
            locals = {@APILocals(name = "portion", type = Portion.class)})
    private String amountText(Line line) {
        Portion portion = line.food.getPortion(line.portion);
        return NutrientFormat.format(line.amount, loc.getLocale()) + " "
                + (portion == null ? unitOf(line.food) : "× " + portion.name());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private String unitOf(Food food) {
        if (!food.isPerUnit()) {
            return "g";
        }
        return food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = RecipeIngredients.Row.class)},
            locals = {@APILocals(name = "energy", type = Double.class),
                    @APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "e", type = Exception.class)})
    private String energyText(Row row) {
        if (row.grams == null) {
            return "";
        }
        try {
            Double energy = nutrients.computeIfAbsent(row.food, food -> {
                try {
                    return foodService.getNutrients(food);
                } catch (Exception e) {
                    return Map.of();
                }
            }).get(Nutrient.ENERGY);
            if (energy == null) {
                return "–";
            }
            Locale locale = loc.getLocale();
            return NutrientFormat.format(energy * (row.food.isPerUnit() ? row.grams : row.grams / 100.0), locale)
                    + " kcal";
        } catch (Exception e) {
            return "";
        }
    }

    /** What is edited, to tell a change. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            locals = {@APILocals(name = "text", type = StringBuilder.class),
                    @APILocals(name = "line", type = RecipeIngredients.Line.class),
                    @APILocals(name = "food", type = Food.class)})
    private String snapshot() {
        StringBuilder text = new StringBuilder();
        for (Line line : lines) {
            Food food = line.food;
            text.append(food.getId() != null ? "#" + food.getId() : food.getSource() + ":" + food.getSourceId())
                    .append('|').append(line.amount).append('|').append(line.portion).append('\n');
        }
        return text.append(getCookedWeight()).toString();
    }
}
