package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The diary's search window: its fields search, the results show, a click shows the day. */
class DiarySearchUITest extends PlatformUITestBase {

    private static final LocalDate TODAY = LocalDate.of(2026, 9, 10);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Test
    void theWindowFindsEntriesAndShowsTheirDay() throws Exception {
        login();
        String tag = uniqueName("lentil");
        Food lentils = new Food();
        lentils.setName("Red lentils " + tag);
        lentils = foodService.save(lentils);
        foodService.setNutrients(lentils, Map.of(Nutrient.ENERGY, 350.0, Nutrient.PROTEIN, 24.0), null);
        diaryService.add(TODAY.minusDays(5), lentils, 100, null, "Dinner", null);
        diaryService.add(TODAY.minusDays(1), lentils, 50, null, "Lunch", null);

        AtomicReference<LocalDate> shown = new AtomicReference<>();
        DiarySearchDialog dialog = new DiarySearchDialog(TODAY, MealGroup.DEFAULTS, shown::set);
        dialog.open();
        dialog.searchForTest(tag, null, null, null, null, null, false, false);
        assertThat(dialog.resultsForTest()).extracting(f -> f.entry().getDay())
                .containsExactly(TODAY.minusDays(1), TODAY.minusDays(5));
        // dinner only, at least 20 g of protein
        dialog.searchForTest(tag, null, null, "Dinner", Nutrient.PROTEIN, 20.0, false, false);
        assertThat(dialog.resultsForTest()).singleElement()
                .satisfies(f -> assertThat(f.entry().getDay()).isEqualTo(TODAY.minusDays(5)));
        dialog.openForTest(dialog.resultsForTest().get(0));
        assertThat(shown.get()).isEqualTo(TODAY.minusDays(5));
    }
}
