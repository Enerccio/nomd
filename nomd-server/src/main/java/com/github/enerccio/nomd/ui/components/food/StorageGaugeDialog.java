package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.domain.traits.APIParameter;
import com.github.enerccio.llm.commons.domain.traits.APILocals;
import com.github.enerccio.llm.commons.domain.traits.APIReturn;
import com.github.enerccio.llm.commons.domain.traits.PublicAPI;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.Extendable;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * Gauges with the language model how long a stored recipe keeps: a chat in which the model may ask how it was cooked
 * and kept and the user may say it went into the freezer; the model sets the days (and the place) of the storage
 * ({@link DiaryAssistantService#gaugeStorage}). It opens asking how long the recipe keeps; each answer that changed the
 * storage runs {@code onChanged}.
 */
@Configurable(preConstruction = true)
@Extendable
public class StorageGaugeDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(StorageGaugeDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private User currentUser;

    private final Food recipe;
    private final Runnable onChanged;
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private final MessageList list = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Span model = new Span();
    private volatile boolean generating;
    private volatile boolean cancelled;

    public StorageGaugeDialog(Food recipe, Runnable onChanged) {
        this.recipe = recipe;
        this.onChanged = onChanged;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "i18n", type = MessageInputI18n.class),
                    @APILocals(name = "close", type = Button.class),
                    @APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_GAUGE_WITH_AI) + " · " + recipe.displayName(loc.getCurrentLanguage().code()));
        addClassName(NomdCssStyles.STORAGE_GAUGE);
        model.addClassName(NomdCssStyles.DIARY_CHAT_MODEL);
        list.setMarkdown(true);
        list.setAnnounceMessages(true);
        list.addClassName(NomdCssStyles.DIARY_CHAT_MESSAGES);
        MessageInputI18n i18n = new MessageInputI18n();
        i18n.setMessage(loc.getValue(NM_L.MSG_GAUGE_PLACEHOLDER));
        i18n.setSend(loc.getValue(NM_L.LABEL_SEND));
        input.setI18n(i18n);
        input.addSubmitListener(e -> ask(e.getValue()));
        input.addClassName(NomdCssStyles.DIARY_CHAT_INPUT);
        add(model, list, input);
        Button close = new Button(loc.getValue(L.LABEL_CLOSE), e -> close());
        getFooter().add(close);
        setWidth("36em");
        try {
            AI ai = assistantService.model(AssistantTask.STORAGE);
            model.setText(ai == null ? loc.getValue(NM_L.ERROR_NO_MODEL)
                    : loc.getValue(NM_L.MSG_CHAT_ANSWERING_WITH).formatted(ai.getName()));
            input.setEnabled(ai != null);
            if (ai != null) {
                // it starts by gauging; the model asks what it needs
                ask(loc.getValue(NM_L.MSG_GAUGE_FIRST));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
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
        item.setUserColorIndex(1);
        return item;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MessageListItem.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "item", type = MessageListItem.class)})
    private MessageListItem assistantItem(String text) {
        MessageListItem item = new MessageListItem(text, Instant.now(), loc.getValue(NM_L.LABEL_ASSISTANT));
        item.setUserColorIndex(2);
        item.setUserAbbreviation("AI");
        return item;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "question", type = String.class),
                    @APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "asked", type = LLMChatMessage.class),
                    @APILocals(name = "answer", type = MessageListItem.class),
                    @APILocals(name = "items", type = List.class),
                    @APILocals(name = "history", type = List.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void ask(String text) {
        String question = text == null ? "" : text.strip();
        if (question.isEmpty() || generating) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.STORAGE);
            if (ai == null) {
                return;
            }
            LLMChatMessage asked = LLMChatMessage.of(LLMRole.USER, question);
            conversation.add(asked);
            MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_CHAT_THINKING) + "*");
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
            List<MessageListItem> items = new ArrayList<>(list.getItems());
            items.add(userItem(question));
            items.add(answer);
            list.setItems(items);
            List<LLMChatMessage> history = List.copyOf(conversation);
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setGenerating(true);
            Thread.ofVirtual().name("storage-gauge").start(() -> answer(ai, history, asked, answer, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class),
                    @APIParameter(name = "history", type = List.class),
                    @APIParameter(name = "asked", type = LLMChatMessage.class),
                    @APIParameter(name = "answer", type = MessageListItem.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "result", type = DiaryAssistantService.StorageAnswer.class),
                    @APILocals(name = "e", type = CancellationException.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "message", type = String.class)})
    private void answer(AI ai, List<LLMChatMessage> history, LLMChatMessage asked, MessageListItem answer, UI ui,
                        RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.StorageAnswer result = assistantService.gaugeStorage(ai, recipe, history,
                    (name, arguments) -> { }, () -> cancelled || ui.isClosing());
            onPage(ui, () -> {
                conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.setText(result.text().isBlank() ? "–" : result.text());
                answer.setTime(Instant.now());
                onChanged.run();
            });
        } catch (CancellationException e) {
            onPage(ui, () -> takeBack(asked, answer, null));
        } catch (Exception e) {
            log.warn("The storage gauge failed", e);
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
                    @APIParameter(name = "error", type = String.class)},
            locals = {@APILocals(name = "items", type = List.class)})
    private void takeBack(LLMChatMessage asked, MessageListItem answer, String error) {
        conversation.remove(asked);
        answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        if (error == null) {
            List<MessageListItem> items = new ArrayList<>(list.getItems());
            items.remove(answer);
            list.setItems(items);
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
        input.setEnabled(!value);
        if (!value) {
            input.focus();
        }
    }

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

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "detachEvent", type = DetachEvent.class)})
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

    /** Only for the tests: asks as the input would. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)})
    void askForTest(String text) {
        ask(text);
    }
}
