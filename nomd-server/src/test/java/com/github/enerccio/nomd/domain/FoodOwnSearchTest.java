package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodService.OwnSearch;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The search of the user's own foods: words (notes too), kinds, category, notes, a nutrient, days created, order. */
class FoodOwnSearchTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    private Food food(String name, FoodKind kind, String category, String notes, LocalDate created, double kcal)
            throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setKind(kind);
        food.setCategory(category);
        food.setNotes(notes);
        food = foodService.save(food);
        food.setCreation(Date.from(created.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        return food;
    }

    private static OwnSearch search(String text, Set<FoodKind> kinds) {
        return new OwnSearch(text, kinds, null, null, null, null, null, null, false, false, false, 0);
    }

    @Test
    void findsTheUsersFoodsByWordsNotesKindsAmountsAndDays() throws Exception {
        login();
        String tag = uniqueName("tag").replaceAll("[^A-Za-z0-9]", "");
        Food stew = food("Goulash " + tag, FoodKind.RECIPE, "Stews", "Grandma's, for Christmas", LocalDate.of(2025, 12, 20), 140);
        Food cake = food("Gingerbread " + tag, FoodKind.RECIPE, "Baking", null, LocalDate.of(2025, 12, 22), 420);
        Food pickles = food("Pickled cucumber " + tag, FoodKind.FOOD, "Vegetables", "from the market", LocalDate.of(2026, 3, 1), 20);
        Food zinc = food("Zinc " + tag, FoodKind.SUPPLEMENT, null, null, LocalDate.of(2026, 4, 1), 0);

        // words in the notes, without diacritics and case; every word must be there
        assertThat(foodService.searchOwn(search(tag + " CHRÍSTMAS", null))).containsExactly(stew);
        assertThat(foodService.searchOwn(search(tag + " christmas market", null))).isEmpty();
        // the kinds: recipes, or the custom foods (foods and supplements); the newest first
        assertThat(foodService.searchOwn(search(tag, Set.of(FoodKind.RECIPE)))).containsExactly(cake, stew);
        assertThat(foodService.searchOwn(search(tag, Set.of(FoodKind.FOOD, FoodKind.SUPPLEMENT))))
                .containsExactly(zinc, pickles);
        // the category, with notes, a nutrient's amount
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, "baking", null, null, null, null, null, false, false,
                false, 0))).containsExactly(cake);
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, null, null, null, null, null, null, true, false,
                false, 0))).containsExactly(pickles, stew);
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, null, null, null, Nutrient.ENERGY, 100.0, 200.0,
                false, false, false, 0))).containsExactly(stew);
        // the days created; forward from the first day, the limit counted from there; by name
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, null, LocalDate.of(2025, 12, 1),
                LocalDate.of(2025, 12, 31), null, null, null, false, false, false, 0))).containsExactly(cake, stew);
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, null, LocalDate.of(2025, 12, 21), null, null, null,
                null, false, true, true, 2))).containsExactly(cake, pickles);
        assertThat(foodService.searchOwn(new OwnSearch(tag, null, null, null, null, null, null, null, false, false,
                false, 1))).containsExactly(zinc);
        assertThatThrownBy(() -> foodService.searchOwn(new OwnSearch(tag, null, null, LocalDate.of(2026, 1, 2),
                LocalDate.of(2026, 1, 1), null, null, null, false, false, false, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(List.of(stew, cake, pickles, zinc)).allMatch(food -> food.getId() != null);
    }
}
