package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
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
 * The water of foods without a water value: by difference for the diary's water bar (down the recipes, with their
 * cooking water), proposed by the language model, and kept as its estimate once the user confirms it.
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

        // the foods to estimate: down the recipe, each once, never the recipe itself
        List<WaterEstimateService.Candidate> candidates = waterEstimateService.candidates(List.of(bowl, side, stored));
        assertThat(candidates).extracting(c -> c.food().getId())
                .containsExactlyInAnyOrder(tomatoes.getId(), oil.getId());
        assertThat(candidates).allMatch(WaterEstimateService.Candidate::writable);
        assertThat(candidates).filteredOn(c -> c.food().getId().equals(oil.getId())).singleElement()
                .satisfies(c -> assertThat(c.byDifference()).isZero());
        assertThat(waterEstimateService.candidates(chilli)).hasSize(2);
        assertThat(waterEstimateService.diaryCandidates()).extracting(c -> c.food().getId())
                .containsExactlyInAnyOrder(tomatoes.getId(), oil.getId());

        // a recipe in a recipe is walked down too
        Food bigger = recipe("chilli with rice", null, ingredient(chilli, 300), ingredient(beans, 100));
        assertThat(waterEstimateService.candidates(bigger)).hasSize(2);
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

    @Test
    void theModelProposesTheWaterOfTheFoodsAskedOnly() throws Exception {
        login();
        AI ai = createAI();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, null);
        Food other = food("something else", 1, 1, 1, null);
        llm.enqueue(MockLLMResponse.toolCall("search_foods", "{\"query\": \"tomatoes, canned\"}"),
                MockLLMResponse.toolCall("propose_water", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"grams\": 92.5, \"reason\": \"Like canned tomatoes in the database\"}"),
                MockLLMResponse.toolCall("propose_water", "{\"food\": \"" + other.getId()
                        + "\", \"grams\": 50, \"reason\": \"not asked\"}"),
                MockLLMResponse.toolCall("propose_water", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"grams\": 140, \"reason\": \"too much\"}"),
                MockLLMResponse.text("Done."));

        Map<Long, DiaryAssistantService.WaterGuess> guesses = assistantService.estimateWater(ai, List.of(tomatoes),
                (n, a) -> { }, () -> false);

        assertThat(guesses).containsOnlyKeys(tomatoes.getId());
        assertThat(guesses.get(tomatoes.getId()).grams()).isEqualTo(92.5);
        assertThat(guesses.get(tomatoes.getId()).reason()).isEqualTo("Like canned tomatoes in the database");
        // nothing is stored before the user confirms
        assertThat(foodService.getNutrients(tomatoes)).doesNotContainKey(Nutrient.WATER);
    }

    @Test
    void aConfirmedEstimateIsKeptAsTheModelsAndTheRecipesFollow() throws Exception {
        login();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, null);
        Food chilli = recipe("chilli", null, ingredient(tomatoes, 400));
        DiaryEntry bowl = diaryService.log(DAY, chilli, 200, null, null);
        assertThat(foodService.getNutrients(chilli)).doesNotContainKey(Nutrient.WATER);

        int recipes = waterEstimateService.save(Map.of(tomatoes, 93.0));

        assertThat(recipes).isEqualTo(1);
        assertThat(foodService.getNutrients(tomatoes).get(Nutrient.WATER)).isEqualTo(93.0);
        assertThat(waterEstimateService.isEstimated(tomatoes)).isTrue();
        // the other values keep their source
        assertThat(foodService.getValueSource(tomatoes, Nutrient.PROTEIN)).isNull();
        assertThat(foodService.getNutrients(chilli).get(Nutrient.WATER)).isCloseTo(93.0, within(1e-9));
        // nothing is missing any more
        assertThat(waterEstimateService.missingWater(List.of(bowl))).isZero();
        assertThat(waterEstimateService.candidates(chilli)).isEmpty();

        // the user edits another value: the water stays an estimate; they change the water: it is theirs
        Map<Nutrient, Double> values = new EnumMap<>(foodService.getNutrients(tomatoes));
        values.put(Nutrient.FIBER, 1.2);
        foodEditService.save(foodService.find(tomatoes.getId()), values);
        assertThat(waterEstimateService.isEstimated(tomatoes)).isTrue();
        values.put(Nutrient.WATER, 91.0);
        foodEditService.save(foodService.find(tomatoes.getId()), values);
        assertThat(waterEstimateService.isEstimated(tomatoes)).isFalse();
    }

    @Test
    void aSharedFoodIsAnAdministratorsToEstimate() throws Exception {
        loginAdmin();
        Food shared = new Food();
        shared.setName(uniqueName("database cracker"));
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.PROTEIN, 10.0, Nutrient.FAT, 10.0, Nutrient.CARBS, 70.0), null);
        assertThat(waterEstimateService.candidates(shared)).singleElement()
                .satisfies(c -> assertThat(c.writable()).isTrue());

        login();
        assertThat(waterEstimateService.candidates(shared)).singleElement()
                .satisfies(c -> assertThat(c.writable()).isFalse());
    }
}
