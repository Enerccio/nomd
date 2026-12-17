package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Copy to today: entries of another day copied into a meal of today, twice in a row, the day shown staying. */
class DiaryCopyToTodayUITest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private SettingService settingService;

    @Test
    void entriesAreCopiedIntoAMealOfToday() throws Exception {
        login();
        LocalDate today = settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
        Food oats = new Food();
        oats.setName(uniqueName("oats"));
        oats = foodService.save(oats);
        foodService.setNutrients(oats, Map.of(Nutrient.ENERGY, 380.0), null);
        DiaryEntry entry = diaryService.add(today.minusDays(3), oats, 60, null, "Breakfast", "07:30");

        DiaryTable table = new DiaryTable();
        table.copyToToday(List.of(entry), "Breakfast", "Breakfast", false);
        table.copyToToday(List.of(entry), null, "Other", false);
        table.copyToToday(List.of(entry), "Dinner", "Dinner", true);

        Long id = oats.getId();
        List<DiaryEntry> copies = diaryService.findDay(today).stream()
                .filter(e -> e.getFood().getId().equals(id)).toList();
        assertThat(copies).hasSize(3);
        assertThat(copies).extracting(DiaryEntry::getMealGroup).containsExactlyInAnyOrder("Breakfast", null, "Dinner");
        // the planned copy only
        assertThat(copies).filteredOn(DiaryEntry::isPlanned).extracting(DiaryEntry::getMealGroup)
                .containsExactly("Dinner");
        assertThat(copies).allSatisfy(copy -> assertThat(copy.getGrams()).isEqualTo(60.0));
        // the day copied from keeps its entry
        assertThat(diaryService.findDay(today.minusDays(3))).hasSize(1);
    }
}
