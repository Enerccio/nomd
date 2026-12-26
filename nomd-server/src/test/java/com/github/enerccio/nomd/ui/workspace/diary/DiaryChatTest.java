package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.messages.MessageListItem;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The diary's chat: questions answered by the model with the conversation, errors shown, the question taken back. */
class DiaryChatTest extends PlatformUITestBase {

    @org.springframework.beans.factory.annotation.Autowired
    private com.github.enerccio.nomd.domain.service.StockService stockService;

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    private DiaryChat chat() {
        DiaryChat chat = new DiaryChat().create();
        chat.setContext(() -> DAY, List::of);
        UI.getCurrent().add(chat);
        chat.refreshModel();
        return chat;
    }

    /** Lets the answer's thread finish and its changes reach the page (the pending answer is in italics). */
    private void awaitAnswer(DiaryChat chat, int requests) throws Exception {
        llm.awaitCompletionRequests(requests, Duration.ofSeconds(20));
        for (int i = 0; i < 1000 && texts(chat).getLast().startsWith("*"); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
    }

    private static List<String> texts(DiaryChat chat) {
        return chat.itemsForTest().stream().map(MessageListItem::getText).toList();
    }

    @Test
    void theAnswerFollowsTheQuestionAndTheNextQuestionCarriesTheConversation() throws Exception {
        login();
        createAI();
        DiaryChat chat = chat();
        // the welcome until the first question
        assertThat(chat.itemsForTest()).hasSize(1);
        llm.enqueue(MockLLMResponse.toolCall("day", "{\"date\": \"2026-07-13\"}"), MockLLMResponse.text("**Fine.**"));

        chat.askForTest("How was yesterday?");
        awaitAnswer(chat, 2);
        assertThat(texts(chat)).containsExactly("How was yesterday?", "**Fine.**");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("Tuesday 2026-07-14");

        llm.reply("Less salt.");
        chat.askForTest("And today?");
        awaitAnswer(chat, 3);
        assertThat(texts(chat)).containsExactly("How was yesterday?", "**Fine.**", "And today?", "Less salt.");
        assertThat(llm.lastCompletionRequest().getMessages("user")).containsExactly("How was yesterday?", "And today?");
        assertThat(llm.lastCompletionRequest().getMessages("assistant")).contains("**Fine.**");
        assertThat(chat.conversationForTest()).extracting(m -> m.getRole())
                .containsExactly(LLMRole.USER, LLMRole.ASSISTANT, LLMRole.USER, LLMRole.ASSISTANT);
    }

    @Test
    void aChangeOfTheInventoryWaitsForTheUser() throws Exception {
        login();
        createAI();
        DiaryChat chat = chat();
        assertThat(chat.proposalsForTest().isVisible()).isFalse();
        llm.enqueue(MockLLMResponse.toolCall("inventory_add", "{\"name\": \"Honey\", \"amount\": 2}"),
                MockLLMResponse.text("Two honeys."), MockLLMResponse.toolCall("inventory_add",
                        "{\"name\": \"Honey\", \"amount\": 3}"), MockLLMResponse.text("Three."));
        chat.askForTest("I bought two honeys");
        awaitAnswer(chat, 2);
        assertThat(chat.proposalsForTest().linesForTest()).singleElement().asString().contains("Honey").contains("2");
        assertThat(stockService.stock()).isEmpty();
        // said again, it takes the place of the first
        chat.askForTest("Three, sorry");
        awaitAnswer(chat, 4);
        assertThat(chat.proposalsForTest().linesForTest()).singleElement().asString().contains("3");
        chat.proposalsForTest().confirmForTest();
        assertThat(stockService.stock()).singleElement().satisfies(lot -> assertThat(lot.left()).isEqualTo(3));
        assertThat(chat.proposalsForTest().isVisible()).isFalse();
    }

    @Test
    void aFailedAnswerTakesTheQuestionBackAndSaysWhy() throws Exception {
        login();
        createAI();
        DiaryChat chat = chat();
        llm.fallback(MockLLMResponse.error(400, "bad request"));

        chat.askForTest("Hello?");
        awaitAnswer(chat, 1);
        assertThat(chat.conversationForTest()).isEmpty();
        assertThat(texts(chat)).hasSize(2);
        assertThat(texts(chat).getLast()).startsWith("No answer:");
    }
}
