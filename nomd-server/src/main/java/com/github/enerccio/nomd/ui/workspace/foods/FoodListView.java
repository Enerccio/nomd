package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.Grid;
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

    public FoodListView(FoodSection section) {
        this.section = section;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = VerticalLayout.class)})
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
        layout.add(search, hint, grid);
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
            listLayout.setVisible(false);
            root.add(itemView.create());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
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
