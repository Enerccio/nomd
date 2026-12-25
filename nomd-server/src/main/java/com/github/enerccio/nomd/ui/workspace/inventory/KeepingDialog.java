package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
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
 * Estimates with the language model how long food at home keeps where it is: a chat in which the model may ask what it is
 * and how it is kept; it sets the lot's date, marked as an estimate
 * ({@link DiaryAssistantService#estimateKeeping}). It opens asking how long the food keeps.
 */
@Configurable(preConstruction = true)
public class KeepingDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(KeepingDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private User currentUser;

    private final StockItem item;
    private final Runnable onChanged;
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private final MessageList list = new MessageList();
    private final MessageInput input = new MessageInput();
    private volatile boolean generating;
    private volatile boolean cancelled;

    public KeepingDialog(StockItem item, Runnable onChanged) {
        this.item = item;
        this.onChanged = onChanged;
        setHeaderTitle(loc.getValue(NM_L.LABEL_ESTIMATE_WITH_AI) + " · " + StockTexts.name(loc, item));
        addClassName(NomdCssStyles.STORAGE_GAUGE);
        Span model = new Span();
        model.addClassName(NomdCssStyles.DIARY_CHAT_MODEL);
        list.setMarkdown(true);
        list.setAnnounceMessages(true);
        list.addClassName(NomdCssStyles.DIARY_CHAT_MESSAGES);
        MessageInputI18n i18n = new MessageInputI18n();
        i18n.setMessage(loc.getValue(NM_L.MSG_KEEPING_PLACEHOLDER));
        i18n.setSend(loc.getValue(NM_L.LABEL_SEND));
        input.setI18n(i18n);
        input.addSubmitListener(e -> ask(e.getValue()));
        input.addClassName(NomdCssStyles.DIARY_CHAT_INPUT);
        add(model, list, input);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        setWidth("36em");
        try {
            AI ai = assistantService.model(AssistantTask.STORAGE);
            model.setText(ai == null ? loc.getValue(NM_L.ERROR_NO_MODEL)
                    : loc.getValue(NM_L.MSG_CHAT_ANSWERING_WITH).formatted(ai.getName()));
            input.setEnabled(ai != null);
            if (ai != null) {
                ask(loc.getValue(NM_L.MSG_GAUGE_FIRST));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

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
            String fullName = currentUser.getFullName();
            MessageListItem mine = new MessageListItem(question, Instant.now(),
                    fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
            mine.setUserColorIndex(1);
            MessageListItem answer = new MessageListItem("*" + loc.getValue(NM_L.MSG_CHAT_THINKING) + "*", Instant.now(),
                    loc.getValue(NM_L.LABEL_ASSISTANT));
            answer.setUserColorIndex(2);
            answer.setUserAbbreviation("AI");
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
            List<MessageListItem> items = new ArrayList<>(list.getItems());
            items.add(mine);
            items.add(answer);
            list.setItems(items);
            List<LLMChatMessage> history = List.copyOf(conversation);
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setGenerating(true);
            Thread.ofVirtual().name("stock-keeping").start(() -> answer(ai, history, asked, answer, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void answer(AI ai, List<LLMChatMessage> history, LLMChatMessage asked, MessageListItem answer, UI ui,
                        RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.KeepingAnswer result = assistantService.estimateKeeping(ai, item, history,
                    (name, arguments) -> { }, () -> cancelled || ui.isClosing());
            onPage(ui, () -> {
                conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.setText(result.text().isBlank() ? StockTexts.until(loc, result.lot().item()) : result.text());
                answer.setTime(Instant.now());
                onChanged.run();
            });
        } catch (CancellationException e) {
            onPage(ui, () -> conversation.remove(asked));
        } catch (Exception e) {
            log.warn("The estimate of how long food keeps failed", e);
            String message = InferenceErrors.messageOf(loc, e);
            onPage(ui, () -> {
                conversation.remove(asked);
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.addClassNames(NomdCssStyles.DIARY_CHAT_ERROR);
                answer.setText(loc.getValue(NM_L.ERROR_CHAT_FAILED).formatted(message));
            });
        } finally {
            onPage(ui, () -> setGenerating(false));
        }
    }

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

    static void onPage(UI ui, Runnable change) {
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
    protected void onDetach(DetachEvent detachEvent) {
        super.onDetach(detachEvent);
        cancelled = true;
    }
}
