package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.loc.NM_L;

/**
 * The sections of the user's foods, each a tab of the same dock: shown alone when the user picks it, or beside the
 * others. The id names the tab in the dock's layout and must not change.
 */
public enum FoodSection {
    RECIPES("recipes", NM_L.LABEL_RECIPES),
    CUSTOM_FOODS("custom-foods", NM_L.LABEL_CUSTOM_FOODS),
    FOOD_DATABASE("food-database", NM_L.LABEL_FOOD_DATABASE);

    private final String id;
    private final NM_L label;

    FoodSection(String id, NM_L label) {
        this.id = id;
        this.label = label;
    }

    public String getId() {
        return id;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The section a food is shown in: recipes, the user's own foods, or the food databases. */
    public static FoodSection of(Food food) {
        if (food.isRecipe()) {
            return RECIPES;
        }
        return food.isShared() || food.isTransient() ? FOOD_DATABASE : CUSTOM_FOODS;
    }
}
