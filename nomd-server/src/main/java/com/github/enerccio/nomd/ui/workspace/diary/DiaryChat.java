package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.inventory.ProposedChanges;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.messages.MessageInputI18n;
import com.vaadin.flow.component.messages.MessageList;
import com.vaadin.flow.component.messages.MessageListItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;

/**
 * A chat about the diary beside the day's table: Vaadin's message list (Markdown) and message input, answered by the
 * diary's language model ({@link DiaryAssistantService#chat}) with the day shown and the rows selected in its system
 * prompt and the tools to look into foods, recipes, other days and weeks. The conversation lasts as long as the page
 * (switching days keeps it, the next question is about the day shown then); the answer is written when it is whole,
 * and while the model works the message says what it looks up.
 */
@Configurable(preConstruction = true)
@Extendable
public class DiaryChat extends Div {

    private static final Logger log = LoggerFactory.getLogger(DiaryChat.class);
    private static final int USER_COLOR = 1;
    private static final int ASSISTANT_COLOR = 2;

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private User currentUser;

    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private final MessageList list = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Span model = new Span();
    private final Button stop = new Button();
    private final Button clear = new Button();
    private final ProposedChanges proposals = new ProposedChanges();
    private Supplier<LocalDate> day = LocalDate::now;
    private Supplier<List<DiaryAssistantService.Selected>> selection = List::of;
    private volatile boolean generating;
    private volatile boolean cancelled;

    public DiaryChat() {
        addClassName(NomdCssStyles.DIARY_CHAT);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryChat.class),
            locals = {@APILocals(name = "title", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "i18n", type = MessageInputI18n.class)})
    public DiaryChat create() {
        Span title = new Span(loc.getValue(NM_L.LABEL_DIARY_CHAT));
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        model.addClassName(NomdCssStyles.DIARY_CHAT_MODEL);
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        stop.setTooltipText(loc.getValue(L.LABEL_STOP));
        stop.setAriaLabel(loc.getValue(L.LABEL_STOP));
        stop.addClickListener(e -> cancelled = true);
        stop.setVisible(false);
        clear.setIcon(VaadinIcon.ERASER.create());
        clear.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        clear.setTooltipText(loc.getValue(L.LABEL_CLEAR));
        clear.setAriaLabel(loc.getValue(L.LABEL_CLEAR));
        clear.addClickListener(e -> clearChat());
        Div header = new Div(title, model, stop, clear);
        header.addClassName(NomdCssStyles.DIARY_CHAT_HEADER);

        list.setMarkdown(true);
        list.setAnnounceMessages(true);
        list.addClassName(NomdCssStyles.DIARY_CHAT_MESSAGES);
        MessageInputI18n i18n = new MessageInputI18n();
        i18n.setMessage(loc.getValue(NM_L.MSG_CHAT_PLACEHOLDER));
        i18n.setSend(loc.getValue(NM_L.LABEL_SEND));
        input.setI18n(i18n);
        input.addSubmitListener(e -> ask(e.getValue()));
        input.addClassName(NomdCssStyles.DIARY_CHAT_INPUT);
        add(header, list, proposals, input);
        showConversation();
        return this;
    }

    /** What the questions are about: the day shown and the rows selected, asked at each question. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "day", type = Supplier.class),
                    @APIParameter(name = "selection", type = Supplier.class)})
    public void setContext(Supplier<LocalDate> day, Supplier<List<DiaryAssistantService.Selected>> selection) {
        this.day = day;
        this.selection = selection;
    }

    /** Says which model answers, or that there is none (the input waits then). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    public void refreshModel() {
        try {
            AI ai = assistantService.model(AssistantTask.CHAT);
            model.setText(ai == null ? loc.getValue(NM_L.ERROR_NO_MODEL)
                    : loc.getValue(NM_L.MSG_CHAT_ANSWERING_WITH).formatted(ai.getName()));
            input.setEnabled(ai != null && !generating);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "items", type = List.class),
                    @APILocals(name = "message", type = LLMChatMessage.class)})
    private void showConversation() {
        List<MessageListItem> items = new ArrayList<>();
        if (conversation.isEmpty()) {
            items.add(assistantItem(loc.getValue(NM_L.MSG_CHAT_WELCOME)));
        }
        for (LLMChatMessage message : conversation) {
            items.add(message.getRole() == LLMRole.USER ? userItem(message.getContent())
                    : assistantItem(message.getContent()));
        }
        list.setItems(items);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MessageListItem.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "fullName", type = String.class),
                    @APILocals(name = "item", type = MessageListItem.class)})
    private MessageListItem userItem(String text) {
        String fullName = currentUser.getFullName();
        MessageListItem item = new MessageListItem(text, Instant.now(),
                fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        item.setUserColorIndex(USER_COLOR);
        return item;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MessageListItem.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "item", type = MessageListItem.class)})
    private MessageListItem assistantItem(String text) {
        MessageListItem item = new MessageListItem(text, Instant.now(), loc.getValue(NM_L.LABEL_ASSISTANT));
        item.setUserColorIndex(ASSISTANT_COLOR);
        item.setUserAbbreviation("AI");
        return item;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void clearChat() {
        cancelled = true;
        conversation.clear();
        proposals.clear();
        showConversation();
    }

    /** Sends the question; the answer comes from a thread of its own, in the page's request scope. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "question", type = String.class),
                    @APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "asked", type = LLMChatMessage.class),
                    @APILocals(name = "answer", type = MessageListItem.class),
                    @APILocals(name = "items", type = List.class),
                    @APILocals(name = "history", type = List.class),
                    @APILocals(name = "shownDay", type = LocalDate.class),
                    @APILocals(name = "selected", type = List.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void ask(String text) {
        String question = text == null ? "" : text.strip();
        if (question.isEmpty() || generating) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.CHAT);
            if (ai == null) {
                refreshModel();
                return;
            }
            LLMChatMessage asked = LLMChatMessage.of(LLMRole.USER, question);
            conversation.add(asked);
            MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_CHAT_THINKING) + "*");
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
            List<MessageListItem> items = new ArrayList<>(conversation.size() == 1 ? List.of() : list.getItems());
            items.add(userItem(question));
            items.add(answer);
            list.setItems(items);
            List<LLMChatMessage> history = List.copyOf(conversation);
            LocalDate shownDay = day.get();
            List<DiaryAssistantService.Selected> selected = selection.get();
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setGenerating(true);
            Thread.ofVirtual().name("diary-chat")
                    .start(() -> answer(ai, shownDay, selected, history, asked, answer, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class),
                    @APIParameter(name = "shownDay", type = LocalDate.class),
                    @APIParameter(name = "selected", type = List.class),
                    @APIParameter(name = "history", type = List.class),
                    @APIParameter(name = "asked", type = LLMChatMessage.class),
                    @APIParameter(name = "answer", type = MessageListItem.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "result", type = DiaryAssistantService.ChatAnswer.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "e", type = CancellationException.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "message", type = String.class)})
    private void answer(AI ai, LocalDate shownDay, List<DiaryAssistantService.Selected> selected,
                        List<LLMChatMessage> history, LLMChatMessage asked, MessageListItem answer, UI ui,
                        RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.ChatAnswer result = assistantService.chat(ai, shownDay, selected, history,
                    (name, arguments) -> onPage(ui, () -> answer.setText("*" + loc.getValue(NM_L.MSG_CHAT_LOOKING_UP)
                            .formatted(DiaryAssistantService.describeCall(name, arguments)) + "*")),
                    () -> cancelled || ui.isClosing());
            String text = result.text();
            onPage(ui, () -> {
                if (!conversation.contains(asked)) {
                    // cleared while it was answered
                    return;
                }
                conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, text));
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.setText(text.isBlank() ? "–" : text);
                answer.setTime(Instant.now());
                proposals.propose(result.changes());
            });
        } catch (CancellationException e) {
            onPage(ui, () -> takeBack(asked, answer, null));
        } catch (Exception e) {
            log.warn("The diary chat failed", e);
            String message = InferenceErrors.messageOf(loc, e);
            onPage(ui, () -> takeBack(asked, answer, loc.getValue(NM_L.ERROR_CHAT_FAILED).formatted(message)));
        } finally {
            onPage(ui, () -> setGenerating(false));
        }
    }

    /** A question without an answer leaves the conversation; the error, if any, stays in the list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "asked", type = LLMChatMessage.class),
                    @APIParameter(name = "answer", type = MessageListItem.class),
                    @APIParameter(name = "error", type = String.class)})
    private void takeBack(LLMChatMessage asked, MessageListItem answer, String error) {
        if (!conversation.remove(asked)) {
            return;
        }
        answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        if (error == null) {
            showConversation();
        } else {
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_ERROR);
            answer.setText(error);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "value", type = boolean.class)})
    private void setGenerating(boolean value) {
        generating = value;
        if (value) {
            cancelled = false;
        }
        stop.setVisible(value);
        input.setEnabled(!value);
        if (!value) {
            input.focus();
        }
    }

    /** Runs the change on the page while it is open. */
    private static void onPage(UI ui, Runnable change) {
        try {
            ui.access(() -> {
                change.run();
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "detachEvent", type = DetachEvent.class)})
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        super.onDetach(detachEvent);
        cancelled = true;
    }

    /** Only for the tests: the conversation as it stands. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    List<LLMChatMessage> conversationForTest() {
        return List.copyOf(conversation);
    }

    /** Only for the tests: the changes of the inventory that wait to be confirmed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = ProposedChanges.class))
    ProposedChanges proposalsForTest() {
        return proposals;
    }

    /** Only for the tests: the messages shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    List<MessageListItem> itemsForTest() {
        return list.getItems();
    }

    /** Only for the tests: asks as the input would. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)})
    void askForTest(String text) {
        ask(text);
    }
}
