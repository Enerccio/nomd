package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The water of foods without a water value by difference, for the diary's water bar (down the recipes, with their
 * cooking water) and the language model's day. Estimating it with the model is {@code NutrientEstimateTest}.
 */
class WaterEstimateTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 8, 3);

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    /** A food with protein, fat and carbs (and water when given). */
    private Food food(String name, double protein, double fat, double carbs, Double water) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.ENERGY, protein * 4 + fat * 9 + carbs * 4);
        values.put(Nutrient.PROTEIN, protein);
        values.put(Nutrient.FAT, fat);
        values.put(Nutrient.CARBS, carbs);
        if (water != null) {
            values.put(Nutrient.WATER, water);
        }
        foodService.setNutrients(food, values, null);
        return food;
    }

    private static RecipeIngredient ingredient(Food food, double grams) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(grams);
        return ingredient;
    }

    private Food recipe(String name, Double cookedWeight, RecipeIngredient... ingredients) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(cookedWeight);
        return foodEditService.saveRecipe(recipe, List.of(ingredients)).food();
    }

    @Test
    void byDifferenceIsWhatTheMacrosAshAndAlcoholLeave() {
        assertThat(WaterEstimateService.byDifference(Map.of(Nutrient.PROTEIN, 2.0, Nutrient.FAT, 1.0,
                Nutrient.CARBS, 5.0, Nutrient.ASH, 1.0))).isCloseTo(91.0, within(1e-9));
        // salt (sodium × 2.5) stands in for the ash
        assertThat(WaterEstimateService.byDifference(Map.of(Nutrient.PROTEIN, 2.0, Nutrient.FAT, 1.0,
                Nutrient.CARBS, 5.0, Nutrient.SODIUM, 400.0))).isCloseTo(91.0, within(1e-9));
        assertThat(WaterEstimateService.byDifference(Map.of(Nutrient.PROTEIN, 0.0, Nutrient.FAT, 0.0,
                Nutrient.CARBS, 3.0, Nutrient.ALCOHOL, 4.0))).isCloseTo(93.0, within(1e-9));
        // never below zero; unknown without the three macros
        assertThat(WaterEstimateService.byDifference(Map.of(Nutrient.PROTEIN, 0.0, Nutrient.FAT, 100.0,
                Nutrient.CARBS, 2.0))).isZero();
        assertThat(WaterEstimateService.byDifference(Map.of(Nutrient.ENERGY, 120.0, Nutrient.FAT, 1.0))).isNull();
    }

    @Test
    void theDayMissesTheWaterOfFoodsWithoutOneDownTheRecipesWithTheirCookingWater() throws Exception {
        login();
        // 92 g of water by difference, none stored
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, null);
        Food oil = food("olive oil", 0, 100, 0, null);
        Food beans = food("beans", 6.0, 0.5, 15.0, 77.0);
        // 400 g tomatoes (368 g water estimated) + 10 g oil (0) + 200 g beans (154 g stored), boiled down to 500 g:
        // 110 g of water gone; the stored water clamps at 0 + 154 - 110 = 44 g, the estimate is 368 + 154 - 110 = 412 g
        Food chilli = recipe("chilli", 500.0, ingredient(tomatoes, 400), ingredient(oil, 10), ingredient(beans, 200));
        assertThat(foodService.getNutrients(chilli).get(Nutrient.WATER)).isCloseTo(8.8, within(1e-9));

        DiaryEntry bowl = diaryService.log(DAY, chilli, 250, null, null);
        DiaryEntry side = diaryService.log(DAY, tomatoes, 100, null, null);
        DiaryEntry stored = diaryService.log(DAY, beans, 100, null, null);
        // half the recipe: (412 - 44) / 2 = 184 g; the tomatoes 92 g; the beans have theirs
        assertThat(waterEstimateService.missingWater(List.of(bowl))).isCloseTo(184.0, within(1e-6));
        assertThat(waterEstimateService.missingWater(List.of(bowl, side, stored))).isCloseTo(276.0, within(1e-6));
    }

    @Test
    void theLanguageModelSeesTheWaterAsTheBarCountsIt() throws Exception {
        login();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, null);
        Food beans = food("beans", 6.0, 0.5, 15.0, 77.0);
        diaryService.log(DAY, tomatoes, 100, null, null);
        diaryService.log(DAY, beans, 100, null, null);
        diaryDayService.setWater(DAY, 500);

        // 500 ml drunk + 77 ml of the beans + 92 ml of the tomatoes by difference
        assertThat(assistantService.data(DAY, List.of()).getWater())
                .contains("669 ml in all", "500 ml drunk as water", "169 ml in food and drinks",
                        "92 ml of it estimated by difference");
    }
}
