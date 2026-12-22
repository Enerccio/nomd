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
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.messages.MessageList;
import com.vaadin.flow.component.messages.MessageListItem;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.NumberField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * The vitamins and minerals foods lack, copied from measured foods of the databases: a conversation with the language
 * model, which maps the food to a database food (or a mix by shares) and asks what it can't tell (fortified? drained?),
 * beside its proposal: the references and the values they give, which the user checks, corrects and saves. With several
 * foods (the day's, everything logged) a picker switches between them; each keeps its own conversation.
 */
@Configurable(preConstruction = true)
public class MicroEstimateDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(MicroEstimateDialog.class);
    private static final int USER_COLOR = 1;
    private static final int ASSISTANT_COLOR = 3;

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private NutrientEstimateService estimateService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private User currentUser;

    private final List<NutrientEstimateService.Candidate> candidates;
    private final Runnable onSaved;
    private final Map<Long, DiaryAssistantService.MicroProposal> proposals = new HashMap<>();
    private final Select<NutrientEstimateService.Candidate> picker = new Select<>();
    private final MessageList messages = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Button ask = new Button();
    private final Button stop = new Button();
    private final Span references = new Span();
    private final Grid<Row> grid = new Grid<>();
    private final Button save = new Button();
    private final Span shared = new Span();
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private NutrientEstimateService.Candidate current;
    private volatile boolean cancelled;
    private volatile boolean working;

    /** A value of the proposal: checked to be saved, the amount as the user may correct it. */
    public static final class Row {
        private final Nutrient nutrient;
        private Double amount;
        private boolean checked = true;

        Row(Nutrient nutrient, Double amount) {
            this.nutrient = nutrient;
            this.amount = amount;
        }

        public Nutrient getNutrient() {
            return nutrient;
        }

        public Double getAmount() {
            return amount;
        }

        public boolean isChecked() {
            return checked;
        }
    }

    /**
     * @param candidates the foods lacking vitamins and minerals ({@link NutrientEstimateService#microCandidates})
     * @param onSaved    runs after values were saved
     */
    public MicroEstimateDialog(List<NutrientEstimateService.Candidate> candidates, Runnable onSaved) {
        this.candidates = List.copyOf(candidates);
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_MICRO_ESTIMATE));
        addClassName(NomdCssStyles.MICRO_ESTIMATE);
        setDraggable(true);
        setResizable(true);
        setCloseOnOutsideClick(false);
        setWidth("min(60em, calc(100vw - 1em))");
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        if (this.candidates.isEmpty()) {
            add(new Span(loc.getValue(NM_L.MSG_MICRO_NONE)));
            return;
        }

        Span hint = new Span(loc.getValue(NM_L.MSG_MICRO_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        picker.setLabel(loc.getValue(NM_L.LABEL_FOOD));
        picker.setItems(this.candidates);
        picker.setItemLabelGenerator(candidate -> candidate.food().getName()
                + (candidate.food().getBrand() == null || candidate.food().getBrand().isBlank() ? ""
                : " (" + candidate.food().getBrand() + ")"));
        picker.setVisible(this.candidates.size() > 1);
        picker.addClassName(NomdCssStyles.MICRO_ESTIMATE_PICKER);
        picker.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                if (working) {
                    picker.setValue(e.getOldValue());
                    return;
                }
                show(e.getValue());
            }
        });

        messages.setMarkdown(true);
        messages.addClassName(NomdCssStyles.RECIPE_ASSISTANT_MESSAGES);
        input.setTooltipText(loc.getValue(NM_L.MSG_MICRO_PLACEHOLDER));
        input.addSubmitListener(e -> send(e.getValue()));
        input.setWidthFull();
        ask.setText(loc.getValue(NM_L.LABEL_MICRO_FIND));
        ask.setIcon(VaadinIcon.SEARCH.create());
        ask.addClickListener(e -> send(loc.getValue(NM_L.MSG_MICRO_ASK)));
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        stop.setTooltipText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div send = new Div(input, stop);
        send.addClassName(NomdCssStyles.RECIPE_ASSISTANT_SEND);
        Button clear = new Button(loc.getValue(L.LABEL_CLEAR), e -> clear());
        clear.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Div chatButtons = new Div(ask, clear);
        chatButtons.addClassName(NomdCssStyles.MICRO_ESTIMATE_BUTTONS);
        Div chat = new Div(messages, send, chatButtons);
        chat.addClassName(NomdCssStyles.MICRO_ESTIMATE_CHAT);

        references.addClassName(NomdCssStyles.MICRO_ESTIMATE_REFERENCES);
        grid.addComponentColumn(row -> {
            Checkbox box = new Checkbox(row.checked);
            box.addValueChangeListener(e -> row.checked = e.getValue());
            return box;
        }).setFlexGrow(0).setWidth("4em");
        grid.addColumn(row -> loc.getValue(row.nutrient.getLabel())).setHeader(loc.getValue(NM_L.LABEL_NUTRIENT))
                .setFlexGrow(2);
        grid.addComponentColumn(row -> {
            NumberField field = new NumberField();
            field.setValue(row.amount);
            field.setMin(0);
            field.setSuffixComponent(new Span(row.nutrient.getUnit().getSymbol()));
            field.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_FIELD);
            field.addValueChangeListener(e -> row.amount = e.getValue());
            return field;
        }).setHeader(loc.getValue(NM_L.LABEL_PER_100_G)).setFlexGrow(1);
        grid.addClassName(NomdCssStyles.MICRO_ESTIMATE_GRID);
        save.setText(loc.getValue(NM_L.LABEL_SAVE_CHECKED));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.addClickListener(e -> saveChecked());
        shared.setText(loc.getValue(NM_L.MSG_ESTIMATE_SHARED));
        shared.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div proposal = new Div(references, grid, shared, save);
        proposal.addClassName(NomdCssStyles.MICRO_ESTIMATE_PROPOSAL);

        Div body = new Div(chat, proposal);
        body.addClassName(NomdCssStyles.MICRO_ESTIMATE_BODY);
        Div content = new Div(hint, picker, body);
        content.addClassName(NomdCssStyles.RECIPE_ASSISTANT_CONTENT);
        add(content);
        picker.setValue(this.candidates.getFirst());
        show(this.candidates.getFirst());
    }

    /** Shows the food: its conversation kept, its proposal of this dialog. */
    private void show(NutrientEstimateService.Candidate candidate) {
        current = candidate;
        conversation.clear();
        List<MessageListItem> items = new ArrayList<>();
        try {
            for (RecipeChat.Message kept : recipeChatService.load(DiaryAssistantService.microChatKey(candidate.food()))) {
                String said = kept.text() == null ? "" : kept.text();
                boolean user = "user".equals(kept.role());
                conversation.add(LLMChatMessage.of(user ? LLMRole.USER : LLMRole.ASSISTANT, said));
                MessageListItem item = user ? userItem(said) : assistantItem(said.isBlank() ? "–" : said);
                item.setTime(parse(kept.at()));
                items.add(item);
            }
        } catch (Exception e) {
            log.warn("The conversation about a food's vitamins and minerals was not read", e);
        }
        messages.setItems(items);
        showProposal();
    }

    private static Instant parse(String at) {
        try {
            return at == null ? Instant.now() : Instant.parse(at);
        } catch (RuntimeException e) {
            return Instant.now();
        }
    }

    /** The current food's proposal: its references and values, or what to do to get one. */
    private void showProposal() {
        DiaryAssistantService.MicroProposal proposal = proposals.get(current.food().getId());
        List<Row> rows = new ArrayList<>();
        if (proposal == null) {
            references.setText(loc.getValue(NM_L.MSG_MICRO_NO_PROPOSAL));
        } else {
            references.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_MICRO_REFERENCES),
                    NutrientEstimateService.describe(proposal.parts())));
            proposal.values().forEach((nutrient, amount) -> rows.add(new Row(nutrient, amount)));
        }
        grid.setItems(rows);
        grid.setVisible(!rows.isEmpty());
        shared.setVisible(!current.writable());
        save.setVisible(!rows.isEmpty());
        save.setEnabled(current.writable() && !working);
    }

    /** Forgets the current food's conversation and proposal. */
    private void clear() {
        if (working) {
            return;
        }
        try {
            recipeChatService.clear(DiaryAssistantService.microChatKey(current.food()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        proposals.remove(current.food().getId());
        conversation.clear();
        messages.setItems(List.of());
        showProposal();
    }

    /** The user's message, answered in the background. */
    private void send(String text) {
        String said = text == null ? "" : text.strip();
        if (working || said.isEmpty()) {
            return;
        }
        AI ai = usableModel();
        if (ai == null) {
            return;
        }
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, said);
        conversation.add(message);
        List<MessageListItem> items = new ArrayList<>(messages.getItems());
        items.add(userItem(said));
        MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_RECIPE_ASSISTANT_WORKING) + "*");
        answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        items.add(answer);
        messages.setItems(items);
        JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
        List<LLMChatMessage> history = List.copyOf(conversation);
        NutrientEstimateService.Candidate asked = current;
        DiaryAssistantService.MicroProposal before = proposals.get(asked.food().getId());
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        Thread.ofVirtual().name("micro-estimate").start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                DiaryAssistantService.MicroAnswer result = assistantService.microTurn(ai, asked.food(), before,
                        history, (name, arguments) -> onPage(ui, () -> answer.setText("*" + loc.getValue(
                                NM_L.MSG_CHAT_LOOKING_UP).formatted(DiaryAssistantService.describeCall(name,
                                arguments)) + "*")),
                        () -> cancelled || ui.isClosing());
                onPage(ui, () -> {
                    conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                    answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                    answer.setText(result.text().isBlank() ? "–" : result.text());
                    answer.setTime(Instant.now());
                    if (result.proposal() != null) {
                        proposals.put(asked.food().getId(), result.proposal());
                    }
                    JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
                });
            } catch (CancellationException e) {
                onPage(ui, () -> takeBack(message, answer, null));
            } catch (Exception e) {
                log.warn("Mapping a food to measured foods failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> takeBack(message, answer,
                        loc.getValue(NM_L.ERROR_RECIPE_ASSISTANT_FAILED).formatted(error)));
            } finally {
                onPage(ui, () -> {
                    setWorking(false);
                    showProposal();
                });
            }
        });
    }

    /** Saves the checked values of the current food's proposal. */
    private void saveChecked() {
        DiaryAssistantService.MicroProposal proposal = proposals.get(current.food().getId());
        if (proposal == null || working) {
            return;
        }
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        grid.getListDataView().getItems().forEach(row -> {
            if (row.checked && row.amount != null && row.amount >= 0) {
                values.put(row.nutrient, row.amount);
            }
        });
        if (values.isEmpty()) {
            return;
        }
        try {
            int recipes = estimateService.saveReferenced(current.food(), values, proposal.parts());
            Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_MICRO_SAVED), values.size(),
                    recipes));
            proposals.remove(current.food().getId());
            showProposal();
            if (onSaved != null) {
                onSaved.run();
            }
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The model to ask, {@code null} (and the user told why) when there is none. */
    private AI usableModel() {
        try {
            AI ai = assistantService.model(AssistantTask.NUTRIENTS);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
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
        ask.setEnabled(!value);
        picker.setReadOnly(value);
        save.setEnabled(!value && current != null && current.writable());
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

    /** Whether the model is answering. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: sends the text as the user. */
    public void sendForTest(String text) {
        send(text);
    }

    /** For tests: the current food's proposal, as the grid shows it. */
    public List<Row> rowsForTest() {
        return grid.getListDataView().getItems().toList();
    }

    /** For tests: saves the checked rows. */
    public void saveForTest() {
        saveChecked();
    }
}
