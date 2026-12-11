package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService.ReferencePart;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The vitamins and minerals a food lacks, copied from measured foods of the databases: the model proposes references
 * (never numbers), nomd mixes their values by shares, and the confirmed ones are stored marked with the references.
 */
class MicroEstimateTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private NutrientEstimateService estimateService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private RecipeChatService recipeChatService;

    private Food shared(String name, Map<Nutrient, Double> values) throws Exception {
        loginAdmin();
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setSource("usda-test");
        food.setSourceId(UUID.randomUUID().toString());
        food = foodService.saveShared(food);
        foodService.setNutrients(food, values, null);
        return food;
    }

    private Food own(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 250.0, Nutrient.FAT, 20.0, Nutrient.PROTEIN, 17.0,
                Nutrient.CARBS, 0.0, Nutrient.SODIUM, 70.0), null);
        return food;
    }

    @Test
    void valuesAreMixedFromTheReferencesAndKeptMarked() throws Exception {
        Food lean = shared("beef lean raw", Map.of(Nutrient.ENERGY, 150.0, Nutrient.IRON, 2.0, Nutrient.ZINC, 4.0,
                Nutrient.VITAMIN_B12, 2.0));
        Food fat = shared("beef fat raw", Map.of(Nutrient.ENERGY, 800.0, Nutrient.IRON, 0.5, Nutrient.ZINC, 1.0));
        login();
        Food mince = own("minced beef");

        // a food lacking most vitamins and minerals is a candidate; what it has (sodium from the label) is not missing
        assertThat(estimateService.microCandidates(mince)).singleElement()
                .satisfies(candidate -> assertThat(candidate.writable()).isTrue());
        // caffeine is copied with them (a drink from a drink)
        assertThat(estimateService.microMissing(mince)).contains(Nutrient.IRON, Nutrient.ZINC, Nutrient.CAFFEINE)
                .doesNotContain(Nutrient.SODIUM, Nutrient.ENERGY, Nutrient.WATER);

        // 80 % lean + 20 % fat; vitamin B12 is unknown in the fat, so it is left out (unknown is not zero)
        List<ReferencePart> parts = List.of(new ReferencePart(lean, 80), new ReferencePart(fat, 20));
        Map<Nutrient, Double> values = estimateService.referenceValues(mince, parts, Set.of());
        assertThat(values).containsOnlyKeys(Nutrient.IRON, Nutrient.ZINC);
        assertThat(values.get(Nutrient.IRON)).isEqualTo(1.7);
        assertThat(values.get(Nutrient.ZINC)).isEqualTo(3.4);
        assertThat(estimateService.referenceValues(mince, parts, Set.of(Nutrient.ZINC)))
                .containsOnlyKeys(Nutrient.IRON);

        // shares must sum to 100, references are database foods only
        assertThatThrownBy(() -> estimateService.referenceValues(mince, List.of(new ReferencePart(lean, 60)),
                Set.of())).hasMessageContaining("100 %");
        Food other = own("other mince");
        assertThatThrownBy(() -> estimateService.referenceValues(mince, List.of(new ReferencePart(other, 100)),
                Set.of())).hasMessageContaining("not a measured food of the databases");

        estimateService.saveReferenced(mince, values, parts);
        assertThat(foodService.getNutrients(mince)).containsEntry(Nutrient.IRON, 1.7).containsEntry(Nutrient.SODIUM, 70.0);
        assertThat(estimateService.referenced(mince)).containsOnlyKeys(Nutrient.IRON, Nutrient.ZINC)
                .containsEntry(Nutrient.IRON, lean.getName() + " (80 %), " + fat.getName() + " (20 %)");
        assertThat(estimateService.estimatedPer100g(mince, new HashMap<>())).containsEntry(Nutrient.IRON, 1.7);
        // copied values may be copied again; the food's own values never
        assertThat(estimateService.microMissing(mince)).contains(Nutrient.IRON);
        assertThatThrownBy(() -> estimateService.saveReferenced(mince, Map.of(Nutrient.SODIUM, 10.0), parts))
                .hasMessageContaining("own sodium");
    }

    @Test
    void theModelProposesReferencesNeverNumbers() throws Exception {
        Food beans = shared("beans kidney canned drained", Map.of(Nutrient.ENERGY, 120.0, Nutrient.IRON, 1.9,
                Nutrient.POTASSIUM, 400.0, Nutrient.FOLATE, 80.0));
        login();
        AI ai = createAI();
        Food canned = own("canned beans");
        llm.enqueue(MockLLMResponse.toolCall("propose_references", "{\"references\": [{\"food\": \""
                        + beans.getId() + "\", \"share\": 120}]}"),
                MockLLMResponse.toolCall("propose_references", "{\"references\": [{\"food\": \""
                        + beans.getId() + "\"}], \"skip\": [\"folate\"]}"),
                MockLLMResponse.text("These are kidney beans, canned and drained."));

        List<LLMChatMessage> conversation = List.of(LLMChatMessage.of(LLMRole.USER, "Find the matching food."));
        DiaryAssistantService.MicroAnswer answer = assistantService.microTurn(ai, canned, null, conversation,
                (n, a) -> { }, () -> false);

        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).startsWith("Nothing proposed")
                .contains("100 %");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content()).startsWith("Proposed")
                .contains("iron: 1.9 mg");
        assertThat(answer.proposal().parts()).singleElement()
                .satisfies(part -> assertThat(part.share()).isEqualTo(100.0));
        assertThat(answer.proposal().values()).containsOnlyKeys(Nutrient.IRON, Nutrient.POTASSIUM);
        String system = llm.getCompletionRequests().getFirst().getMessages("system").getFirst();
        assertThat(system).contains("You never give a number").contains("It lacks (codes): ").contains("iron")
                .contains(canned.getName()).doesNotContain("{{");
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("propose_references")
                .doesNotContain("create_food");
        // nothing is stored but the conversation
        assertThat(foodService.getNutrients(canned)).doesNotContainKey(Nutrient.IRON);
        assertThat(recipeChatService.load(DiaryAssistantService.microChatKey(canned))).hasSize(2);
    }
}
