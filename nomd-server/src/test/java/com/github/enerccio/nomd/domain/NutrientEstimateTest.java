package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The missing water, fiber and sugars of foods: which foods lack them (down the recipes), what the language model
 * proposes (only the values asked, checked), and how a confirmed estimate is kept, followed by the recipes and counted
 * in the diary.
 */
class NutrientEstimateTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 8, 3);

    @Autowired
    private NutrientEstimateService estimateService;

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

    /** A food with protein, fat and carbs, and the other values given. */
    private Food food(String name, double protein, double fat, double carbs, Map<Nutrient, Double> more)
            throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.ENERGY, protein * 4 + fat * 9 + carbs * 4);
        values.put(Nutrient.PROTEIN, protein);
        values.put(Nutrient.FAT, fat);
        values.put(Nutrient.CARBS, carbs);
        values.putAll(more);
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
    void theFoodsLackingAValueAreFoundDownTheRecipesWithWhatTheyLack() throws Exception {
        login();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, Map.of(Nutrient.SUGARS, 4.0));
        Food oil = food("olive oil", 0, 100, 0, Map.of());
        Food beans = food("beans", 6.0, 0.5, 15.0,
                Map.of(Nutrient.WATER, 77.0, Nutrient.FIBER, 6.0, Nutrient.SUGARS, 0.5));
        Food chilli = recipe("chilli", 500.0, ingredient(tomatoes, 400), ingredient(oil, 10), ingredient(beans, 200));
        DiaryEntry bowl = diaryService.log(DAY, chilli, 250, null, null);
        DiaryEntry side = diaryService.log(DAY, tomatoes, 100, null, null);
        DiaryEntry stored = diaryService.log(DAY, beans, 100, null, null);

        // down the recipe, each once, never the recipe itself; the beans have everything
        List<NutrientEstimateService.Candidate> candidates = estimateService.candidates(List.of(bowl, side, stored));
        assertThat(candidates).extracting(c -> c.food().getId())
                .containsExactlyInAnyOrder(tomatoes.getId(), oil.getId());
        assertThat(candidates).allMatch(NutrientEstimateService.Candidate::writable);
        assertThat(candidates).filteredOn(c -> c.food().getId().equals(tomatoes.getId())).singleElement()
                .satisfies(c -> {
                    assertThat(c.missing()).containsExactly(Nutrient.WATER, Nutrient.FIBER);
                    assertThat(c.waterByDifference()).isCloseTo(92.0, within(1e-9));
                });
        assertThat(candidates).filteredOn(c -> c.food().getId().equals(oil.getId())).singleElement()
                .satisfies(c -> {
                    assertThat(c.missing()).containsExactly(Nutrient.WATER, Nutrient.FIBER, Nutrient.SUGARS);
                    assertThat(c.waterByDifference()).isZero();
                });
        assertThat(estimateService.candidates(chilli)).hasSize(2);
        assertThat(estimateService.diaryCandidates()).extracting(c -> c.food().getId())
                .containsExactlyInAnyOrder(tomatoes.getId(), oil.getId());
        // a recipe in a recipe is walked down too
        Food bigger = recipe("chilli with rice", null, ingredient(chilli, 300), ingredient(beans, 100));
        assertThat(estimateService.candidates(bigger)).hasSize(2);
    }

    @Test
    void aValueIsCheckedAgainstTheFoodsOtherValues() {
        Map<Nutrient, Double> cracker = Map.of(Nutrient.PROTEIN, 10.0, Nutrient.FAT, 20.0, Nutrient.CARBS, 60.0);
        assertThat(NutrientEstimateService.check(Nutrient.FIBER, 5.0, cracker)).isNull();
        // carbohydrates may be available ones (a European label): fiber is held against 100 - protein - fat only
        assertThat(NutrientEstimateService.check(Nutrient.FIBER, 65.0, cracker)).isNull();
        assertThat(NutrientEstimateService.check(Nutrient.FIBER, 75.0, cracker)).contains("70");
        assertThat(NutrientEstimateService.check(Nutrient.SUGARS, 60.0, cracker)).isNull();
        assertThat(NutrientEstimateService.check(Nutrient.SUGARS, 61.0, cracker)).contains("carbohydrates");
        assertThat(NutrientEstimateService.check(Nutrient.WATER, 101.0, cracker)).isNotNull();
        assertThat(NutrientEstimateService.check(Nutrient.WATER, -1.0, cracker)).isNotNull();
        // never a value that is not estimable
        assertThat(NutrientEstimateService.check(Nutrient.PROTEIN, 5.0, cracker)).isNotNull();
    }

    @Test
    void theModelProposesOnlyTheMissingValuesOfTheFoodsAskedAndWithinTheChecks() throws Exception {
        login();
        AI ai = createAI();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, Map.of(Nutrient.SUGARS, 4.0));
        Food other = food("something else", 1, 1, 1, Map.of());
        NutrientEstimateService.Candidate asked = estimateService.candidates(tomatoes).getFirst();
        llm.enqueue(MockLLMResponse.toolCall("search_foods", "{\"query\": \"tomatoes, canned\"}"),
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"water\", \"grams\": 92.5, \"reason\": \"Like canned tomatoes\"}"),
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"Fiber\", \"grams\": 1.3, \"reason\": \"Tomatoes have 1.2-1.5 g\"}"),
                // the food has its sugars; not a food asked; over the check
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"sugars\", \"grams\": 3, \"reason\": \"no\"}"),
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + other.getId()
                        + "\", \"nutrient\": \"water\", \"grams\": 50, \"reason\": \"not asked\"}"),
                MockLLMResponse.toolCall("propose_value", "{\"food\": \"" + tomatoes.getId()
                        + "\", \"nutrient\": \"fiber\", \"grams\": 99, \"reason\": \"too much\"}"),
                MockLLMResponse.text("Done."));

        Map<Long, Map<Nutrient, DiaryAssistantService.Guess>> guesses = assistantService.estimateNutrients(ai,
                List.of(asked), Map.of(), (n, a) -> { }, () -> false);

        assertThat(guesses).containsOnlyKeys(tomatoes.getId());
        assertThat(guesses.get(tomatoes.getId())).containsOnlyKeys(Nutrient.WATER, Nutrient.FIBER);
        assertThat(guesses.get(tomatoes.getId()).get(Nutrient.WATER).grams()).isEqualTo(92.5);
        assertThat(guesses.get(tomatoes.getId()).get(Nutrient.FIBER).grams()).isEqualTo(1.3);
        assertThat(guesses.get(tomatoes.getId()).get(Nutrient.FIBER).reason()).isEqualTo("Tomatoes have 1.2-1.5 g");
        // nothing is stored before the user confirms
        assertThat(foodService.getNutrients(tomatoes)).doesNotContainKeys(Nutrient.WATER, Nutrient.FIBER);
    }

    @Test
    void aConfirmedEstimateIsKeptAsTheModelsTheRecipesFollowAndTheDiaryCountsIt() throws Exception {
        login();
        Food tomatoes = food("canned tomatoes", 1.5, 0.5, 6.0, Map.of());
        Food onion = food("onion", 1.1, 0.1, 9.3, Map.of(Nutrient.FIBER, 1.7));
        Food sauce = recipe("sauce", 250.0, ingredient(tomatoes, 400), ingredient(onion, 100));
        DiaryEntry bowl = diaryService.log(DAY, sauce, 125, null, null);
        double missingBefore = waterEstimateService.missingWater(List.of(bowl));
        assertThat(missingBefore).isPositive();

        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.WATER, 93.0);
        values.put(Nutrient.FIBER, 1.4);
        values.put(Nutrient.SUGARS, 3.5);
        int recipes = estimateService.save(Map.of(tomatoes, values));

        // one recipe computed, once for the three values
        assertThat(recipes).isEqualTo(1);
        assertThat(foodService.getNutrients(tomatoes)).containsEntry(Nutrient.FIBER, 1.4)
                .containsEntry(Nutrient.SUGARS, 3.5).containsEntry(Nutrient.WATER, 93.0);
        assertThat(estimateService.estimated(tomatoes)).containsExactlyInAnyOrder(Nutrient.WATER, Nutrient.FIBER,
                Nutrient.SUGARS);
        // the other values keep their source
        assertThat(foodService.getValueSource(tomatoes, Nutrient.PROTEIN)).isNull();
        // the sauce: 400 g of tomatoes at 1.4 g fiber and 100 g of onion at 1.7 g, in 250 g
        assertThat(foodService.getNutrients(sauce).get(Nutrient.FIBER)).isCloseTo((5.6 + 1.7) * 100 / 250, within(1e-9));
        // the onion still lacks its water
        assertThat(waterEstimateService.missingWater(List.of(bowl))).isPositive().isLessThan(missingBefore);

        // what of the sauce is estimated: only the tomatoes' share, per 100 g of the sauce
        Map<Nutrient, Double> estimated = estimateService.estimatedPer100g(sauce, new HashMap<>());
        assertThat(estimated.get(Nutrient.FIBER)).isCloseTo(5.6 * 100 / 250, within(1e-9));
        assertThat(estimated.get(Nutrient.SUGARS)).isCloseTo(14.0 * 100 / 250, within(1e-9));
        // the water: 372 g in 250 g would be more than the boiled-down sauce has, so its own water
        assertThat(estimated.get(Nutrient.WATER)).isCloseTo(foodService.getNutrients(sauce).get(Nutrient.WATER),
                within(1e-9)).isLessThan(100.0);
        assertThat(estimateService.estimatedPer100g(onion, new HashMap<>())).isEmpty();
        assertThat(estimateService.candidates(sauce)).extracting(c -> c.food().getId()).containsExactly(onion.getId());

        // the user edits another value: the estimates stay; they change the fiber: it is theirs
        Map<Nutrient, Double> edited = new EnumMap<>(foodService.getNutrients(tomatoes));
        edited.put(Nutrient.SODIUM, 200.0);
        foodEditService.save(foodService.find(tomatoes.getId()), edited);
        assertThat(estimateService.estimated(tomatoes)).contains(Nutrient.FIBER);
        edited.put(Nutrient.FIBER, 1.1);
        foodEditService.save(foodService.find(tomatoes.getId()), edited);
        assertThat(estimateService.estimated(tomatoes)).doesNotContain(Nutrient.FIBER).contains(Nutrient.SUGARS);
    }

    @Test
    void aValueTheFoodHasIsNotOverwrittenAndAWrongOneIsRefused() throws Exception {
        login();
        Food onion = food("onion", 1.1, 0.1, 9.3, Map.of(Nutrient.FIBER, 1.7));
        assertThatThrownBy(() -> estimateService.save(Map.of(onion, Map.of(Nutrient.FIBER, 2.0))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> estimateService.save(Map.of(onion, Map.of(Nutrient.SUGARS, 20.0))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(foodService.getNutrients(onion)).containsEntry(Nutrient.FIBER, 1.7).doesNotContainKey(Nutrient.SUGARS);

        // an estimate made before can be estimated again
        estimateService.save(Map.of(onion, Map.of(Nutrient.SUGARS, 4.0)));
        estimateService.save(Map.of(onion, Map.of(Nutrient.SUGARS, 4.2)));
        assertThat(foodService.getNutrients(onion)).containsEntry(Nutrient.SUGARS, 4.2);
        assertThat(estimateService.estimated(onion)).isEqualTo(Set.of(Nutrient.SUGARS));
    }

    @Test
    void aSharedFoodIsAnAdministratorsToEstimate() throws Exception {
        loginAdmin();
        Food shared = new Food();
        shared.setName(uniqueName("database cracker"));
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.PROTEIN, 10.0, Nutrient.FAT, 10.0, Nutrient.CARBS, 70.0), null);
        assertThat(estimateService.candidates(shared)).singleElement()
                .satisfies(c -> assertThat(c.writable()).isTrue());

        login();
        assertThat(estimateService.candidates(shared)).singleElement()
                .satisfies(c -> assertThat(c.writable()).isFalse());
    }
}
