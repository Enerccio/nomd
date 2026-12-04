package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Add food shows the macronutrients of the amount entered, in grams or a portion, once a food is picked. */
class DiaryEntryRingsTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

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
}
