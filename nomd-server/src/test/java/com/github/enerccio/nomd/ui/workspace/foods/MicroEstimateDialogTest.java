package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The dialog copying a food's vitamins and minerals: the model's proposal shown, checked rows saved. */
class MicroEstimateDialogTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private NutrientEstimateService estimateService;

    @Test
    void theCheckedValuesOfTheProposalAreSaved() throws Exception {
        loginAdmin();
        Food reference = new Food();
        reference.setName(uniqueName("lentils boiled"));
        reference.setSource("usda-test");
        reference.setSourceId(UUID.randomUUID().toString());
        reference = foodService.saveShared(reference);
        foodService.setNutrients(reference, Map.of(Nutrient.ENERGY, 116.0, Nutrient.IRON, 3.3,
                Nutrient.MAGNESIUM, 36.0), null);
        login();
        createAI();
        Food food = new Food();
        food.setName(uniqueName("lentils from a jar"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 110.0, Nutrient.PROTEIN, 9.0), null);
        llm.enqueue(MockLLMResponse.toolCall("propose_references", "{\"references\": [{\"food\": \""
                + reference.getId() + "\", \"share\": 100}]}"), MockLLMResponse.text("Boiled lentils fit."));

        MicroEstimateDialog dialog = new MicroEstimateDialog(estimateService.microCandidates(food), () -> { });
        dialog.open();
        dialog.sendForTest("Find the matching food of the databases.");
        for (int i = 0; i < 2000 && dialog.isWorking(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();

        assertThat(dialog.rowsForTest()).extracting(MicroEstimateDialog.Row::getNutrient)
                .containsExactlyInAnyOrder(Nutrient.IRON, Nutrient.MAGNESIUM);
        dialog.saveForTest();
        assertThat(foodService.getNutrients(food)).containsEntry(Nutrient.IRON, 3.3)
                .containsEntry(Nutrient.MAGNESIUM, 36.0);
        assertThat(estimateService.referenced(food)).containsKey(Nutrient.IRON);
        assertThat(dialog.rowsForTest()).isEmpty();
    }
}
