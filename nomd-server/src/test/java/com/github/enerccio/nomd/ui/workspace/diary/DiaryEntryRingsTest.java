package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.github.mvysny.kaributesting.v10.LocatorJ._click;
import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static org.assertj.core.api.Assertions.assertThat;

/** Add food shows the macronutrients of the amount entered, in grams or a portion, once a food is picked. */
class DiaryEntryRingsTest extends PlatformUITestBase {

    @Autowired
    private SettingService settingService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Test
    void theRingsShowTheAmountEntered() throws Exception {
        login();
        Food cheese = new Food();
        cheese.setName(uniqueName("Smoked cheese"));
        cheese.setPortions(List.of(new Portion("slice", "1 slice", 20.0)));
        cheese = foodService.save(cheese);
        foodService.setNutrients(cheese, Map.of(Nutrient.ENERGY, 300.0, Nutrient.PROTEIN, 20.0, Nutrient.FAT, 24.0,
                Nutrient.CARBS, 1.0), null);
        DiaryEntryDialog dialog = new DiaryEntryDialog(LocalDate.now(), null, null, false, () -> { });
        UI.getCurrent().add(dialog);
        assertThat(dialog.ringsForTest().isVisible()).isFalse();

        dialog.enterForTest(cheese, 50, Food.GRAMS);
        String text = dialog.ringsForTest().getElement().getTextRecursively();
        assertThat(dialog.ringsForTest().isVisible()).isTrue();
        assertThat(text).contains("50 g", "Protein 10 g", "Fat 12 g", "150 kcal");

        dialog.enterForTest(cheese, 2, "slice");
        text = dialog.ringsForTest().getElement().getTextRecursively();
        assertThat(text).contains("40 g", "1 slice", "Protein 8 g", "120 kcal");
    }

    @Test
    void aDoubleClickOnSaveLogsOnce() throws Exception {
        login();
        Food oats = new Food();
        oats.setName(uniqueName("Oats"));
        oats = foodService.save(oats);
        LocalDate day = LocalDate.of(2026, 3, 4);
        DiaryEntryDialog dialog = new DiaryEntryDialog(day, null, null, false, () -> { });
        dialog.open();
        MockVaadin.clientRoundtrip();
        dialog.enterForTest(oats, 50, Food.GRAMS);
        Button save = _find(dialog, Button.class).stream()
                .filter(button -> "Save".equals(button.getText())).findFirst().orElseThrow();

        _click(save);
        // the second click of the double click comes before the browser closed the dialog: the button is off
        assertThat(save.isEnabled()).isFalse();
        assertThat(diaryService.findDay(day)).hasSize(1);
    }

    @Test
    void aFoodAddedFromOutsideTheDiaryGoesToTheMealPicked() throws Exception {
        login();
        Food oats = new Food();
        oats.setName(uniqueName("Oats"));
        oats = foodService.save(oats);
        LocalDate day = LocalDate.of(2026, 3, 5);
        String meal = settingService.getOrCreate(UserSetting.class).getMealGroups().getFirst().key();
        DiaryEntryDialog dialog = new DiaryEntryDialog(day, null, null, false, () -> { });
        UI.getCurrent().add(dialog);
        dialog.enterForTest(oats, 50, Food.GRAMS);
        dialog.pickMealForTest(meal);
        dialog.saveForTest();

        assertThat(diaryService.findDay(day)).singleElement()
                .satisfies(entry -> assertThat(entry.getMealGroup()).isEqualTo(meal));
    }
}
