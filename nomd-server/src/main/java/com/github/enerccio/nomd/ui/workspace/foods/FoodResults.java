package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.function.Function;

/** The columns of a list of the user's foods found: name with brand, category, values per 100 g, the note. */
final class FoodResults {

    private FoodResults() {
    }

    static void addColumns(Grid<Food> grid, Localization loc, Function<Food, Map<Nutrient, Double>> values) {
        grid.addColumn(food -> {
            String name = food.displayName(loc.getCurrentLanguage().code());
            return food.getBrand() == null || food.getBrand().isBlank() ? name : name + " · " + food.getBrand();
        }).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(2).setResizable(true);
        grid.addColumn(Food::getCategory).setHeader(loc.getValue(NM_L.LABEL_CATEGORY)).setFlexGrow(1)
                .setResizable(true);
        grid.addColumn(food -> value(values.apply(food), Nutrient.ENERGY, loc)).setHeader("kcal").setAutoWidth(true)
                .setFlexGrow(0);
        grid.addColumn(food -> {
            Map<Nutrient, Double> of = values.apply(food);
            return value(of, Nutrient.PROTEIN, loc) + " · " + value(of, Nutrient.CARBS, loc) + " · "
                    + value(of, Nutrient.FAT, loc);
        }).setHeader(loc.getValue(NM_L.LABEL_MAIN_MACROS)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(food -> food.getNotes() == null ? "" : StringUtils.abbreviate(
                        food.getNotes().strip().replace('\n', ' '), 80)).setHeader(loc.getValue(NM_L.LABEL_NOTE))
                .setFlexGrow(2).setResizable(true);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.addClassName(NomdCssStyles.DIARY_SEARCH_RESULTS);
    }

    private static String value(Map<Nutrient, Double> values, Nutrient nutrient, Localization loc) {
        Double value = values.get(nutrient);
        return value == null ? "–" : NutrientFormat.format(value, loc.getLocale());
    }
}
