package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService.Found;
import com.github.enerccio.nomd.domain.service.DiaryEntryService.Search;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Searching the diary: by words, days, meal and a nutrient's amount, back or forward from a day, by day or by name. */
class DiarySearchTest extends NomdTestBase {

    private static final LocalDate TODAY = LocalDate.of(2026, 8, 20);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, String brand, double protein) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setBrand(brand);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0, Nutrient.PROTEIN, protein), null);
        return food;
    }

    private static Search search(String text, LocalDate from, LocalDate to, String group, Nutrient nutrient, Double min,
                                 boolean forward, boolean byName) {
        return new Search(text, from, to, group, nutrient, min, null, forward, byName, 0, TODAY);
    }

    private static List<String> days(List<Found> found) {
        return found.stream().map(f -> f.entry().getDay().toString()).toList();
    }

    @Test
    void entriesAreFoundByWordsDaysMealAndNutrient() throws Exception {
        login();
        String tag = uniqueName("srch");
        Food yogurt = food("Greek yogurt " + tag, "Olympos", 10);
        Food bread = food("Rye bread " + tag, null, 8);
        diaryService.add(TODAY, yogurt, 200, null, "Breakfast", null);
        diaryService.add(TODAY.minusDays(3), yogurt, 100, null, "Snacks", null);
        diaryService.add(TODAY.minusDays(40), bread, 100, null, "Breakfast", null);
        diaryService.add(TODAY.plusDays(2), yogurt, 150, null, "Breakfast", null);

        // back from today: the planned day ahead is not searched; the closest day first
        assertThat(days(diaryService.search(search(tag, null, null, null, null, null, false, false))))
                .containsExactly("2026-08-20", "2026-08-17", "2026-07-11");
        // the brand and words in any order, diacritics aside
        assertThat(days(diaryService.search(search("olympós YOGURT " + tag, null, null, null, null, null, false, false))))
                .containsExactly("2026-08-20", "2026-08-17");
        // forward from today
        assertThat(days(diaryService.search(search(tag, null, null, null, null, null, true, false))))
                .containsExactly("2026-08-20", "2026-08-22");
        // a range, a meal by its name, and at least 15 g of protein eaten
        assertThat(days(diaryService.search(search(tag, TODAY.minusDays(60), TODAY.minusDays(1), "breakfast", null,
                null, false, false)))).containsExactly("2026-07-11");
        List<Found> protein = diaryService.search(search(tag, null, null, null, Nutrient.PROTEIN, 15.0, false, false));
        assertThat(days(protein)).containsExactly("2026-08-20");
        assertThat(protein.get(0).values().get(Nutrient.PROTEIN)).isCloseTo(20, within(1e-9));
        // by name: the yogurt (the closest day first) before the bread
        assertThat(diaryService.search(search(tag, null, null, null, null, null, false, true)))
                .extracting(f -> f.entry().getFood().getId())
                .containsExactly(yogurt.getId(), yogurt.getId(), bread.getId());
    }
}
