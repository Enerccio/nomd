package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/**
 * Finds the user's own foods and supplements (Custom foods) or recipes from a description: a conversation with the
 * language model, which searches them with its tools, asks when the description is unclear, and shows the foods that
 * answer it in a list under the conversation; a click opens one.
 */
@Configurable(preConstruction = true)
public class FoodFinderDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(FoodFinderDialog.class);
    private static final int USER_COLOR = 1;
    private static final int ASSISTANT_COLOR = 3;

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private User currentUser;

    private final Set<FoodKind> kinds;
    private final Consumer<Food> onOpen;
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private final MessageList messages = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Button stop = new Button();
    private final Span none = new Span();
    private final Grid<Food> results = new Grid<>();
    private final Map<Long, Map<Nutrient, Double>> values = new HashMap<>();
    private volatile boolean cancelled;
    private boolean working;

    /**
     * @param section Custom foods (foods and supplements) or Recipes
     * @param onOpen  opens a food (the dialog closes)
     */
    public FoodFinderDialog(FoodSection section, Consumer<Food> onOpen) {
        this.kinds = section == FoodSection.RECIPES ? EnumSet.of(FoodKind.RECIPE)
                : EnumSet.of(FoodKind.FOOD, FoodKind.SUPPLEMENT);
        this.onOpen = onOpen;
        setHeaderTitle(loc.getValue(NM_L.LABEL_FIND_WITH_AI) + " · " + loc.getValue(section.getLabel()));
        addClassName(NomdCssStyles.FOOD_FINDER_DIALOG);
        setWidth("min(60em, 96vw)");

        messages.setMarkdown(true);
        messages.addClassName(NomdCssStyles.FOOD_FINDER_MESSAGES);
        MessageInputI18n i18n = new MessageInputI18n();
        i18n.setMessage(loc.getValue(NM_L.MSG_FOOD_FINDER_HINT));
        i18n.setSend(loc.getValue(NM_L.LABEL_SEND));
        input.setI18n(i18n);
        input.setWidthFull();
        input.addSubmitListener(e -> ask(e.getValue()));
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        stop.setTooltipText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div talk = new Div(input, stop);
        talk.addClassName(NomdCssStyles.FOOD_FINDER_INPUT);

        Span title = new Span(loc.getValue(NM_L.LABEL_FOUND_FOODS));
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        none.setText(loc.getValue(NM_L.MSG_FOOD_FINDER_NONE));
        none.addClassName(NomdCssStyles.DIARY_SEARCH_SUMMARY);
        FoodResults.addColumns(results, loc, this::valuesOf);
        results.addClassName(NomdCssStyles.FOOD_FINDER_RESULTS);
        results.addItemClickListener(e -> open(e.getItem()));
        add(messages, talk, title, none, results);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        addDialogCloseActionListener(e -> {
            cancelled = true;
            close();
        });
        input.focus();
    }

    /** Sends the user's message; the model answers on a thread of its own, in the page's request scope. */
    void ask(String text) {
        if (working || text == null || text.isBlank()) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.FOOD_FINDER);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return;
            }
            LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text.strip());
            conversation.add(message);
            List<MessageListItem> items = new ArrayList<>(messages.getItems());
            items.add(userItem(text.strip()));
            MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_CHAT_THINKING) + "*");
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
            items.add(answer);
            messages.setItems(items);
            JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
            List<LLMChatMessage> history = List.copyOf(conversation);
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setWorking(true);
            Thread.ofVirtual().name("food-finder").start(() -> answer(ai, history, message, answer, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void answer(AI ai, List<LLMChatMessage> history, LLMChatMessage message, MessageListItem answer, UI ui,
                        RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.Progress progress = (name, arguments) -> onPage(ui, () -> answer.setText(
                    "*" + loc.getValue(NM_L.MSG_CHAT_LOOKING_UP)
                            .formatted(DiaryAssistantService.describeCall(name, arguments)) + "*"));
            DiaryAssistantService.FindAnswer result = assistantService.findFoods(ai, kinds, history, progress,
                    () -> cancelled || ui.isClosing());
            onPage(ui, () -> {
                conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.setText(result.text().isBlank() ? "–" : result.text());
                answer.setTime(Instant.now());
                // a turn that shows nothing keeps the list (the model asked a question)
                if (!result.foods().isEmpty()) {
                    show(result.foods());
                }
                JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
            });
        } catch (CancellationException e) {
            onPage(ui, () -> takeBack(message, answer, null));
        } catch (Exception e) {
            log.warn("Finding foods failed", e);
            String error = InferenceErrors.messageOf(loc, e);
            onPage(ui, () -> takeBack(message, answer, loc.getValue(NM_L.ERROR_FIND_FAILED).formatted(error)));
        } finally {
            onPage(ui, () -> setWorking(false));
        }
    }

    private void show(List<Food> foods) {
        values.clear();
        results.setItems(foods);
        none.setVisible(foods.isEmpty());
    }

    /** A message without an answer leaves the conversation; the error, if any, shows in its place. */
    private void takeBack(LLMChatMessage message, MessageListItem answer, String error) {
        conversation.remove(message);
        answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        if (error != null) {
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_ERROR);
            answer.setText(error);
        } else {
            List<MessageListItem> items = new ArrayList<>(messages.getItems());
            items.remove(answer);
            messages.setItems(items);
        }
    }

    private void setWorking(boolean value) {
        working = value;
        if (value) {
            cancelled = false;
        }
        stop.setVisible(value);
        input.setEnabled(!value);
    }

    private MessageListItem userItem(String text) {
        String fullName = currentUser.getFullName();
        MessageListItem item = new MessageListItem(text, Instant.now(),
                fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        item.setUserColorIndex(USER_COLOR);
        return item;
    }

    private MessageListItem assistantItem(String text) {
        MessageListItem item = new MessageListItem(text, Instant.now(), loc.getValue(NM_L.LABEL_ASSISTANT));
        item.setUserColorIndex(ASSISTANT_COLOR);
        item.setUserAbbreviation("AI");
        return item;
    }

    private Map<Nutrient, Double> valuesOf(Food food) {
        return values.computeIfAbsent(food.getId(), id -> {
            try {
                return foodService.getNutrients(food);
            } catch (Exception e) {
                return Map.of();
            }
        });
    }

    private void open(Food food) {
        cancelled = true;
        close();
        onOpen.accept(food);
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

    /** For tests: the foods shown, in their order. */
    List<Food> resultsForTest() {
        return results.getListDataView().getItems().toList();
    }

    /** For tests: the texts of the conversation. */
    List<String> messagesForTest() {
        return messages.getItems().stream().map(MessageListItem::getText).toList();
    }

    /** For tests: whether a turn is running. */
    boolean workingForTest() {
        return working;
    }

    /** For tests: a click on a food found. */
    void openForTest(Food food) {
        open(food);
    }
}
