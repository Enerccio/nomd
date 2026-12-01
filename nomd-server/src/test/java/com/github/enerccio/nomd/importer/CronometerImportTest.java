package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.CronometerImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of the files read from Cronometer's web app, on made-up foods.
 */
class CronometerImportTest extends NomdTestBase {

    private static final String FOODS = """
            {"exportedAt": "2026-01-01T00:00:00Z", "total": 3, "count": 3, "foods": [
              {"idLine": "Food #101, Data Source: Custom", "name": "Test Yogurt", "notes": "from the label",
               "servings": [{"measure": "Serving", "grams": "200"}],
               "nutrients": {"Energy (kcal)": "200.00", "Protein (g)": "8.00", "Net Carbs (g)": "9.00",
                             "Kilojoules (kJ)": "836.80", "Sodium (mg)": "<0.01", "Mystery (g)": "1.00"},
               "nutrientsIn": "Serving — 200g"},
              {"idLine": "Food #102, Data Source: Custom", "name": "Test Bread", "notes": "",
               "servings": [{"measure": "Serving", "grams": "500"}, {"measure": "slice", "grams": "40"}],
               "nutrients": {"Energy (kcal)": "2.50", "Fiber (g)": "0.06"},
               "nutrientsIn": "g"},
              {"idLine": "Food #103, Data Source: Custom", "name": "Test Odd", "notes": "",
               "servings": [{"measure": "Tablet", "grams": "n/a"}],
               "nutrients": {"Vitamin D (IU)": "1000.00"},
               "nutrientsIn": "Tablet"}
            ]}""";

    private static final String RECIPES = """
            {"exportedAt": "2026-01-01T00:00:00Z", "total": 1, "count": 1, "recipes": [
              {"idLine": "Recipe #201, Data Source: Custom", "name": "Test Porridge 260101", "notes": "",
               "servingInputs": ["1", "g", "400", "1", "full recipe", "1", "1", "Serving", "2", "1"],
               "ingredients": [
                 {"name": "Test Yogurt", "db": "Custom", "amount": "150", "unit": "g", "kcal": "150.0", "weight": "150.0 g"},
                 {"name": "Oats, rolled", "db": "NCCDB", "amount": "0.5", "unit": "cup", "kcal": "190.0", "weight": "50.0 g"}
               ],
               "nutrients": {"Energy (kcal)": "170.00", "Protein (g)": "9.00"},
               "nutrientsIn": "Serving — 200g"}
            ]}""";

    @Autowired
    private CronometerImportService importService;

    @Autowired
    private FoodService foodService;

    @Test
    void foodsArePer100g() throws Exception {
        login();
        CronometerImportService.Result result = importService.importFile(FOODS);

        assertThat(result.foods()).isEqualTo(3);
        Food yogurt = foodService.findBySource(FoodSources.CRONOMETER, "food-101");
        assertThat(yogurt.getName()).isEqualTo("Test Yogurt");
        assertThat(yogurt.getNotes()).isEqualTo("from the label");
        assertThat(yogurt.getPortions()).extracting(p -> p.name() + "=" + p.grams()).containsExactly("Serving=200.0");
        Map<Nutrient, Double> values = foodService.getNutrients(yogurt);
        assertThat(values).containsOnlyKeys(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.SODIUM);
        assertThat(values.get(Nutrient.ENERGY)).isCloseTo(100, within(1e-9));
        assertThat(values.get(Nutrient.PROTEIN)).isCloseTo(4, within(1e-9));
        assertThat(values.get(Nutrient.SODIUM)).isZero();

        Food bread = foodService.findBySource(FoodSources.CRONOMETER, "food-102");
        assertThat(foodService.getNutrients(bread).get(Nutrient.ENERGY)).isCloseTo(250, within(1e-9));
        assertThat(bread.getPortions()).hasSize(2);

        Food odd = foodService.findBySource(FoodSources.CRONOMETER, "food-103");
        assertThat(foodService.getNutrients(odd)).isEmpty();
        assertThat(result.warnings()).anyMatch(w -> w.contains("Test Odd")).anyMatch(w -> w.contains("Mystery"));
    }

    @Test
    void recipesKeepCronometersValuesAndLinkIngredients() throws Exception {
        login();
        importService.importFile(FOODS);
        CronometerImportService.Result result = importService.importFile(RECIPES);

        assertThat(result.recipes()).isEqualTo(1);
        assertThat(result.placeholders()).isEqualTo(1);
        Food recipe = foodService.findBySource(FoodSources.CRONOMETER, "recipe-201");
        assertThat(recipe.getKind()).isEqualTo(FoodKind.RECIPE);
        assertThat(recipe.getRawWeight()).isEqualTo(200.0);
        assertThat(recipe.getCookedWeight()).isEqualTo(400.0);
        assertThat(recipe.getServings()).isEqualTo(2.0);
        // shown: half the recipe (170 of 340 kcal); the whole weighs 400 g
        Map<Nutrient, Double> values = foodService.getNutrients(recipe);
        assertThat(values.get(Nutrient.ENERGY)).isCloseTo(340 * 100.0 / 400, within(1e-9));
        assertThat(values.get(Nutrient.PROTEIN)).isCloseTo(18 * 100.0 / 400, within(1e-9));

        List<RecipeIngredient> ingredients = foodService.getIngredients(recipe);
        assertThat(ingredients).extracting(RecipeIngredient::getGrams).containsExactly(150.0, 50.0);
        assertThat(ingredients.get(0).getFood().getId())
                .isEqualTo(foodService.findBySource(FoodSources.CRONOMETER, "food-101").getId());
        assertThat(ingredients.get(1).getNote()).isEqualTo("0.5 cup");
        Food oats = foodService.findBySource("cronometer-nccdb", "Oats, rolled");
        assertThat(oats.getId()).isEqualTo(ingredients.get(1).getFood().getId());
        assertThat(foodService.getNutrients(oats).get(Nutrient.ENERGY)).isCloseTo(380, within(1e-9));
    }

    @Test
    void importingAgainUpdates() throws Exception {
        login();
        importService.importFile(FOODS);
        importService.importFile(RECIPES);
        int before = foodService.findAllForUser().size();

        importService.importFile(FOODS.replace("\"200.00\"", "\"220.00\""));
        importService.importFile(RECIPES);

        assertThat(foodService.findAllForUser()).hasSize(before);
        Food yogurt = foodService.findBySource(FoodSources.CRONOMETER, "food-101");
        assertThat(foodService.getNutrients(yogurt).get(Nutrient.ENERGY)).isCloseTo(110, within(1e-9));
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        login();
        assertThatThrownBy(() -> importService.importFile("{\"something\": []}")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> importService.importFile("not json")).isInstanceOf(IllegalArgumentException.class);
    }
}
