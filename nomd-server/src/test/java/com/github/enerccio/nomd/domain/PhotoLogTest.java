package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Logging from photos: the photos go to the model, its proposal is checked against the foods, then logged. */
class PhotoLogTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food bread() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("rye bread"));
        food.setPortions(List.of(new Portion("slice", "slice", 30.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 250.0, Nutrient.PROTEIN, 8.0), null);
        return food;
    }

    private static LLMChatMessage photo(String text) {
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text);
        message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "plate.jpg", new byte[]{1, 2, 3}));
        return message;
    }

    private static String propose(String entries) {
        return "{\"entries\": [" + entries + "]}";
    }

    @Test
    void thePhotosGoToTheModelAndItsProposalIsTheFoodsValuesForTheAmount() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("search_foods", "{\"query\": \"rye bread\"}"),
                MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 2, \"portion\": \"slice\", \"note\": \"two slices on the plate\"}")),
                MockLLMResponse.text("Two slices of **rye bread**."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY,
                List.of(photo("breakfast")), List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.text()).isEqualTo("Two slices of **rye bread**.");
        assertThat(answer.proposal()).singleElement().satisfies(entry -> {
            assertThat(entry.food().getId()).isEqualTo(bread.getId());
            assertThat(entry.amountText()).isEqualTo("2 × slice (60 g)");
            assertThat(entry.value(Nutrient.ENERGY)).isCloseTo(150, within(0.01));
            assertThat(entry.note()).isEqualTo("two slices on the plate");
        });
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("data:image/jpeg;base64,AQID");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("propose_entries").doesNotContain("{{");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .contains("Proposed to the user").contains("150 kcal").contains("Total: 150 kcal");
    }

    @Test
    void aWrongEntryProposesNothingAndTheNextTurnSeesTheProposal() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 1, \"portion\": \"loaf\"}, {\"food\": \"999999999\", \"amount\": 10}")),
                MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 80}")),
                MockLLMResponse.text("Bread."));
        List<LLMChatMessage> conversation = new ArrayList<>(List.of(photo("lunch")));

        DiaryAssistantService.PhotoAnswer first = assistantService.logFromPhotos(ai, DAY, conversation, List.of(),
                (n, a) -> { }, () -> false);

        String refused = llm.getCompletionRequests().get(1).getLastMessage().content();
        assertThat(refused).contains("Nothing was proposed").contains("has no portion \"loaf\"; its portions: slice")
                .contains("Entry 2: there is no food 999999999");
        assertThat(first.proposal()).singleElement().satisfies(entry -> assertThat(entry.amountText()).isEqualTo("80 g"));

        // the user answers: the proposal is in the system prompt, a turn without a new proposal keeps it
        conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, first.text()));
        conversation.add(LLMChatMessage.of(LLMRole.USER, "Is that right?"));
        llm.reply("Yes.");
        DiaryAssistantService.PhotoAnswer second = assistantService.logFromPhotos(ai, DAY, conversation,
                first.proposal(), (n, a) -> { }, () -> false);
        assertThat(second.proposal()).isEqualTo(first.proposal());
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst()).contains("## Proposed so far")
                .contains("80 g").contains("Total: 200 kcal");
        // the photos are sent again with the conversation
        assertThat(llm.lastCompletionRequest().getRawBody()).contains("data:image/jpeg;base64,AQID");
    }

    @Test
    void anAcceptedProposalIsLoggedInTheGroupAsMatchedByTheModel() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                + "\", \"amount\": 1, \"portion\": \"Slice\"}")), MockLLMResponse.text("Done."));
        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        assistantService.logProposal(DAY, "Breakfast", answer.proposal());

        List<DiaryEntry> logged = diaryService.findDay(DAY);
        assertThat(logged).singleElement().satisfies(entry -> {
            assertThat(entry.getFood().getId()).isEqualTo(bread.getId());
            assertThat(entry.getPortion()).isEqualTo("slice");
            assertThat(entry.getGrams()).isEqualTo(30.0);
            assertThat(entry.getMealGroup()).isEqualTo("Breakfast");
            assertThat(entry.getMatchMethod()).isEqualTo(MatchMethod.LLM);
        });
    }
}
