package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * A user's own version of a database's food takes the original's place for them, with their past entries; going back
 * moves them back. A supplement's changed values count on the days it was logged, as a food's.
 */
class FoodVersionTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 4);

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private SupplementStackService stackService;

    private Food shared(String name, String barcode) throws Exception {
        loginAdmin();
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setSource("off-test");
        food.setSourceId(UUID.randomUUID().toString());
        food.setBarcodes(barcode == null ? List.of() : List.of(barcode));
        food.setPortions(List.of(new Portion("can", "can", 250.0)));
        food = foodService.saveShared(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 2.0, Nutrient.CARBS, 0.5), null);
        return food;
    }

    @Test
    void aVersionTakesTheOriginalsPlaceWithThePastEntriesAndGoingBackMovesThemBack() throws Exception {
        String barcode = "590" + (System.nanoTime() % 10_000_000_000L);
        Food drink = shared("zero drink", barcode);
        login();
        DiaryEntry before = diaryService.log(DAY, drink, 1, "can", "Lunch");
        Food recipe = new Food();
        recipe.setName(uniqueName("drink mix"));
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(drink);
        ingredient.setAmount(500.0);
        ingredient.setGrams(500.0);
        recipe = foodEditService.saveRecipe(recipe, List.of(ingredient)).food();

        Food version = foodEditService.personalize(drink);
        assertThat(version.isShared()).isFalse();
        assertThat(version.getBasedOn()).isEqualTo(drink.getUuid());
        assertThat(version.getName()).isEqualTo(drink.getName());
        assertThat(foodService.getNutrients(version)).containsEntry(Nutrient.ENERGY, 2.0);
        assertThat(foodService.versionOf(drink).getId()).isEqualTo(version.getId());
        assertThat(foodService.original(version).getId()).isEqualTo(drink.getId());
        // once only
        assertThat(foodEditService.personalize(drink).getId()).isEqualTo(version.getId());

        // the past entry and the recipe moved to it
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(e -> assertThat(e.getFood().getId()).isEqualTo(version.getId()));
        assertThat(foodService.getIngredients(recipe)).singleElement()
                .satisfies(i -> assertThat(i.getFood().getId()).isEqualTo(version.getId()));

        // it is found instead of the original: search, barcode; logging the original logs it
        assertThat(foodService.search(drink.getName(), 20)).extracting(Food::getId)
                .contains(version.getId()).doesNotContain(drink.getId());
        assertThat(foodService.findByBarcode(barcode)).extracting(Food::getId)
                .containsExactly(version.getId());
        DiaryEntry later = diaryService.log(DAY.plusDays(1), drink, 2, "can", "Lunch");
        assertThat(later.getFood().getId()).isEqualTo(version.getId());

        // the user adds what the database lacked: the past days count it
        Map<Nutrient, Double> values = new EnumMap<>(foodService.getNutrients(version));
        values.put(Nutrient.VITAMIN_B6, 0.42);
        foodEditService.save(foodService.find(version.getId()), values);
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.VITAMIN_B6)).isCloseTo(0.42 * 2.5, within(0.0001));
        assertThat(foodService.getNutrients(foodService.find(recipe.getId())).get(Nutrient.VITAMIN_B6)).isNotNull();

        // a wrong portion of the database is corrected and a missing one added: the entries in it follow
        Food fixed = foodService.find(version.getId());
        fixed.setPortions(List.of(new Portion("can", "can", 330.0), new Portion("bottle", "bottle", 500.0)));
        foodEditService.save(fixed, null);
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(e -> assertThat(e.getGrams()).isCloseTo(330, within(0.001)));
        assertThat(diaryService.log(DAY.plusDays(3), drink, 1, "bottle", "Lunch").getGrams()).isCloseTo(500, within(0.001));

        // another user still sees the original
        login();
        assertThat(foodService.versionOf(drink)).isNull();
        assertThat(foodService.findByBarcode(barcode)).extracting(Food::getId).containsExactly(drink.getId());
    }

    @Test
    void goingBackMovesTheEntriesToTheOriginalAndTrashesTheVersion() throws Exception {
        Food drink = shared("cola", null);
        login();
        Food version = foodEditService.personalize(drink);
        diaryService.log(DAY, version, 1, "can", "Lunch");
        Map<Nutrient, Double> values = new EnumMap<>(foodService.getNutrients(version));
        values.put(Nutrient.CAFFEINE, 10.0);
        foodEditService.save(foodService.find(version.getId()), values);
        assertThat(diaryService.totals(DAY, DAY)).containsKey(Nutrient.CAFFEINE);

        Food original = foodEditService.revert(version);
        assertThat(original.getId()).isEqualTo(drink.getId());
        assertThat(foodService.find(version.getId()).isDeleted()).isTrue();
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(e -> assertThat(e.getFood().getId()).isEqualTo(drink.getId()));
        assertThat(diaryService.totals(DAY, DAY)).doesNotContainKey(Nutrient.CAFFEINE);
        assertThat(foodService.versionOf(drink)).isNull();

        assertThatThrownBy(() -> foodEditService.revert(drink)).isInstanceOf(IllegalArgumentException.class);
        Food own = new Food();
        own.setName(uniqueName("own"));
        Food saved = foodEditService.save(own, Map.of(Nutrient.ENERGY, 1.0)).food();
        assertThatThrownBy(() -> foodEditService.personalize(saved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSupplementsChangedValuesCountOnTheDaysLogged() throws Exception {
        login();
        Food zinc = new Food();
        zinc.setName(uniqueName("zinc"));
        zinc.setKind(FoodKind.SUPPLEMENT);
        zinc.setUnitName("tablet");
        zinc = foodEditService.save(zinc, Map.of(Nutrient.ZINC, 15.0)).food();
        diaryService.log(DAY, zinc, 2, null, null);
        assertThat(diaryService.findDay(DAY)).singleElement().satisfies(e -> assertThat(e.getKeptValues()).isNotNull());

        // the values were wrong: corrected, the day logged counts the new ones (as a food's)
        foodEditService.save(foodService.find(zinc.getId()), Map.of(Nutrient.ZINC, 25.0));
        diaryService.log(DAY.plusDays(1), zinc, 1, null, null);
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.ZINC)).isCloseTo(50, within(0.001));
        assertThat(diaryService.totals(DAY.plusDays(1), DAY.plusDays(1)).get(Nutrient.ZINC)).isCloseTo(25, within(0.001));
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(e -> assertThat(foodService.getEntryNutrients(e)).containsEntry(Nutrient.ZINC, 25.0));

        // a stack's taking follows a change of one value too
        SupplementStack stack = new SupplementStack();
        stack.setName("Morning");
        stack.setDays(Set.of());
        stack = stackService.saveStack(stack, List.of(new SupplementStackService.Item(foodService.find(zinc.getId()), 1, null)));
        stackService.take(stack, DAY.plusDays(2));
        foodEditService.setValue(foodService.find(zinc.getId()), Nutrient.ZINC, 50.0, null);
        assertThat(diaryService.totals(DAY.plusDays(2), DAY.plusDays(2)).get(Nutrient.ZINC)).isCloseTo(50, within(0.001));
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.ZINC)).isCloseTo(100, within(0.001));
    }

    @Test
    void aDuplicateIsMergedIntoTheFoodItRepeatsWithItsEntriesRecipesAndStacks() throws Exception {
        login();
        Food made = new Food();
        made.setName(uniqueName("vitamin D3"));
        made.setKind(FoodKind.SUPPLEMENT);
        made.setUnitName("tablet");
        Food kept = foodEditService.save(made, Map.of(Nutrient.VITAMIN_D, 50.0)).food();
        Food duplicate = new Food();
        duplicate.setName(uniqueName("vitamin D3 2000 IU"));
        duplicate.setKind(FoodKind.SUPPLEMENT);
        duplicate.setUnitName("tablet");
        duplicate.setBarcodes(List.of("8594001234567"));
        duplicate = foodEditService.save(duplicate, Map.of(Nutrient.VITAMIN_D, 50.0)).food();
        diaryService.log(DAY, duplicate, 1, null, null);
        SupplementStack stack = new SupplementStack();
        stack.setName("Morning");
        stack.setDays(Set.of());
        stack = stackService.saveStack(stack, List.of(new SupplementStackService.Item(duplicate, 1, null)));

        Food into = foodEditService.merge(duplicate, kept);
        assertThat(into.getId()).isEqualTo(kept.getId());
        assertThat(into.getBarcodes()).contains("8594001234567");
        assertThat(foodService.find(duplicate.getId()).isDeleted()).isTrue();
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(e -> assertThat(e.getFood().getId()).isEqualTo(kept.getId()));
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.VITAMIN_D)).isCloseTo(50, within(0.001));
        assertThat(stackService.items(stackService.find(stack.getId()))).singleElement()
                .satisfies(i -> assertThat(i.food().getId()).isEqualTo(kept.getId()));

        // a supplement does not go into a food, nor a food into itself
        Food bread = new Food();
        bread.setName(uniqueName("bread"));
        Food savedBread = foodEditService.save(bread, Map.of(Nutrient.ENERGY, 250.0)).food();
        assertThatThrownBy(() -> foodEditService.merge(kept, savedBread)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> foodEditService.merge(kept, kept)).isInstanceOf(IllegalArgumentException.class);
    }
}
