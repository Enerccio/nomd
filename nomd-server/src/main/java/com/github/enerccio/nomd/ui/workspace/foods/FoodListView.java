package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * One section of the foods: the user's recipes or custom foods (all of them, filtered by the text), or the shared food
 * databases (searched, read only), with their energy.
 */
@Configurable
@Extendable
public class FoodListView {

    /** How many database foods a search shows. */
    static final int DATABASE_LIMIT = 200;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    private final FoodSection section;
    private final Map<String, String> energies = new HashMap<>();
    private TextField search;
    private Grid<Food> grid;
    private Span hint;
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
                    @APILocals(name = "create", type = Button.class)})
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
        grid.addColumn(Food::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(4).setResizable(true);
        if (section == FoodSection.FOOD_DATABASE) {
            grid.addColumn(Food::getSource).setHeader(loc.getValue(L.LABEL_SOURCE)).setFlexGrow(1);
        }
        grid.addColumn(Food::getBrand).setHeader(loc.getValue(NM_L.LABEL_BRAND)).setFlexGrow(2).setResizable(true);
        grid.addColumn(Food::getCategory).setHeader(loc.getValue(NM_L.LABEL_CATEGORY)).setFlexGrow(2).setResizable(true);
        grid.addColumn(this::energy).setHeader(loc.getValue(NM_L.LABEL_ENERGY_PER_100_G)).setFlexGrow(0).setWidth("9em");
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
        }
        layout.add(top, hint, grid);
        layout.setFlexGrow(1, grid);
        refresh();
        root = new Div(layout);
        root.addClassName(NomdCssStyles.FOOD_LIST_ROOT);
        return root;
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
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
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
        if (section != FoodSection.FOOD_DATABASE) {
            List<Food> foods = new ArrayList<>();
            for (Food food : foodService.findAllForUser()) {
                if (!food.isDeleted() && food.isRecipe() == (section == FoodSection.RECIPES)) {
                    foods.add(food);
                }
            }
            foods.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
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
                    @APILocals(name = "shown", type = List.class),
                    @APILocals(name = "food", type = Food.class)})
    private void show() throws Exception {
        String text = search.getValue() == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        if (section == FoodSection.FOOD_DATABASE) {
            hint.setVisible(text.isEmpty());
            grid.setItems(text.isEmpty() ? List.of() : foodService.searchShared(text, DATABASE_LIMIT));
            return;
        }
        hint.setVisible(false);
        List<Food> shown = new ArrayList<>();
        for (Food food : own) {
            if (text.isEmpty() || contains(food.getName(), text) || contains(food.getBrand(), text)) {
                shown.add(food);
            }
        }
        grid.setItems(shown);
    }

    private static boolean contains(String value, String text) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(text);
    }

    /** kcal per 100 g (per unit for a supplement), read when the row is shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private String energy(Food food) {
        return energies.computeIfAbsent(food.getId() != null ? "#" + food.getId() : food.getSource() + ":" + food.getSourceId(), key -> {
            try {
                Double kcal = foodService.getNutrients(food).get(Nutrient.ENERGY);
                return kcal == null ? "" : String.format(loc.getLocale(), "%.0f", kcal);
            } catch (Exception e) {
                return "";
            }
        });
    }
}
