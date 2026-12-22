package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The diary's table marks a meal skipped or planned to be. */
class SkippedMealUITest extends PlatformUITestBase {

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private SettingService settingService;

    @Test
    void theTableMarksTheMeal() throws Exception {
        login();
        LocalDate today = settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
        diaryDayService.skipMeal(today, "Dinner", true);
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);
        table.show(today, false, MealGroup.DEFAULTS, false, List.of(), List.of(), List.of(), List.of());
        assertThat(table.getRoots()).filteredOn(row -> row.getSkipped() != null).singleElement().satisfies(row -> {
            assertThat(row.getGroup()).isEqualTo("Dinner");
            assertThat(row.getSkipped().planned()).isTrue();
        });
    }
}
