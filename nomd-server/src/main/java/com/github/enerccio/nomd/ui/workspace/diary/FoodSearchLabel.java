package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;

import java.util.ArrayList;
import java.util.List;

/**
 * A food as a search of foods lists it: its name, its brand, its energy (kcal per 100 g, or per unit of a supplement),
 * then its database, or Recipe for the user's recipe. The energy tells apart foods of one name without a brand.
 */
public final class FoodSearchLabel {

    private FoodSearchLabel() {
    }

    /** The parts of the label before the database or Recipe (name, brand, energy). */
    public static List<String> parts(Food food, Localization loc, FoodService foodService) {
        List<String> parts = new ArrayList<>();
        parts.add(food.displayName(loc.getCurrentLanguage().code()));
        if (food.getBrand() != null && !food.getBrand().isBlank()) {
            parts.add(food.getBrand());
        }
        String energy = energy(food, loc, foodService);
        if (energy != null) {
            parts.add(energy);
        }
        return parts;
    }

    /** The whole label: the parts, then the database or Recipe. */
    public static String label(Food food, Localization loc, FoodService foodService) {
        List<String> parts = parts(food, loc, foodService);
        if (food.isShared()) {
            parts.add(food.getSource());
        } else if (food.isRecipe()) {
            parts.add(loc.getValue(NM_L.ENUM_FOOD_KIND_RECIPE));
        }
        return String.join(" · ", parts);
    }

    private static String energy(Food food, Localization loc, FoodService foodService) {
        try {
            Double kcal = foodService.getNutrients(food).get(Nutrient.ENERGY);
            if (kcal == null) {
                return null;
            }
            String per = food.isPerUnit()
                    ? "kcal / " + (food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName())
                    : loc.getValue(NM_L.LABEL_ENERGY_PER_100_G);
            return String.format(loc.getLocale(), "%.0f %s", kcal, per);
        } catch (Exception e) {
            return null;
        }
    }
}
