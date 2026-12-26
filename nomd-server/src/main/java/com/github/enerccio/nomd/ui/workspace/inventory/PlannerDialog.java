package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.planner.PlannerQuestion;
import com.github.enerccio.nomd.domain.service.CookingPlannerService;
import com.github.enerccio.nomd.domain.service.CookingPlannerService.State;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.messages.MessageInputI18n;
import com.vaadin.flow.component.messages.MessageList;
import com.vaadin.flow.component.messages.MessageListItem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The cooking planner: the user says what they want to cook, the model asks what it has to know with answers to tap, finds a
 * real recipe and puts the dish on a card ({@link PlannerDishCard}) the user confirms. The conversation is kept, and the model
 * answers on the server, so the dialog may be closed meanwhile.
 */
@Configurable(preConstruction = true)
public class PlannerDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private CookingPlannerService plannerService;

    @Autowired
    private DishService dishService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private WebSearchService webSearchService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private User currentUser;

    private final Consumer<Food> openRecipe;
    private final Runnable onChanged;
    private final Div country = new Div();
    private final Span welcome = new Span();
    private final Span noWeb = new Span();
    private final MessageList messages = new MessageList();
    private final Div cards = new Div();
    private final Div questions = new Div();
    private final Div unanswered = new Div();
    private final Div scroll = new Div();
    private final Span progress = new Span();
    private final Button stop = new Button();
    private final Div status = new Div(progress, stop);
    private final MessageInput input = new MessageInput();
    private final Button earlier = new Button();
    private final Button fresh = new Button();
    private ContextMenu chats;
    /** The conversation shown, {@code null} for one not begun. */
    private String id;
    private boolean working;
    private boolean model;
    private Runnable watching;

    /**
     * @param openRecipe opens a recipe, {@code null} where there is nowhere to
     * @param onChanged  after a dish was confirmed
     */
    public PlannerDialog(Consumer<Food> openRecipe, Runnable onChanged) {
        this.openRecipe = openRecipe;
        this.onChanged = onChanged;
        setHeaderTitle(loc.getValue(NM_L.LABEL_COOKING_PLANNER));
        addClassName(NomdCssStyles.PLANNER);
        setWidth("44em");
        setHeight("min(56em, 94vh)");
        setResizable(true);
        fresh.setText(loc.getValue(NM_L.LABEL_NEW_CONVERSATION));
        fresh.setIcon(VaadinIcon.PLUS.create());
        fresh.addClickListener(e -> show((String) null));
        earlier.setIcon(VaadinIcon.TIME_BACKWARD.create());
        earlier.setAriaLabel(loc.getValue(NM_L.LABEL_EARLIER_CONVERSATIONS));
        earlier.setTooltipText(loc.getValue(NM_L.LABEL_EARLIER_CONVERSATIONS));
        for (Button button : List.of(earlier, fresh)) {
            button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        }
        getHeader().add(earlier, fresh);
        welcome.setText(loc.getValue(NM_L.MSG_PLANNER_WELCOME));
        welcome.addClassName(NomdCssStyles.PLANNER_WELCOME);
        noWeb.setText(loc.getValue(NM_L.MSG_PLANNER_NO_WEB));
        noWeb.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        messages.setMarkdown(true);
        messages.setAnnounceMessages(true);
        messages.addClassName(NomdCssStyles.PLANNER_MESSAGES);
        cards.addClassName(NomdCssStyles.SUGGEST_IDEAS);
        questions.addClassName(NomdCssStyles.PLANNER_QUESTIONS);
        unanswered.addClassName(NomdCssStyles.PLANNER_QUESTIONS);
        country.addClassName(NomdCssStyles.PLANNER_COUNTRY);
        scroll.add(country, welcome, noWeb, messages, cards, questions, unanswered);
        scroll.addClassName(NomdCssStyles.PLANNER_SCROLL);
        stop.setText(loc.getValue(L.LABEL_STOP));
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        stop.addClickListener(e -> run(() -> show(plannerService.stop(id))));
        status.addClassName(NomdCssStyles.PLANNER_STATUS);
        MessageInputI18n i18n = new MessageInputI18n();
        i18n.setMessage(loc.getValue(NM_L.MSG_PLANNER_PLACEHOLDER));
        i18n.setSend(loc.getValue(NM_L.LABEL_SEND));
        input.setI18n(i18n);
        input.addClassName(NomdCssStyles.DIARY_CHAT_INPUT);
        input.addSubmitListener(e -> say(e.getValue()));
        Div content = new Div(scroll, status, input);
        content.addClassName(NomdCssStyles.PLANNER_CONTENT);
        add(content);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        addDetachListener(e -> stopWatching());
        addAttachListener(e -> watch(e.getUI()));
        try {
            AI ai = assistantService.model(AssistantTask.PLANNER);
            model = ai != null;
            if (!model) {
                welcome.setText(loc.getValue(NM_L.ERROR_NO_MODEL));
            }
            noWeb.setVisible(!(webSearchService.allowed() && webSearchService.searchable()));
            askCountry();
            // what is going on is shown again: an answer that came while the dialog was closed, a question
            List<State> all = plannerService.chats();
            State last = all.isEmpty() ? null : all.getFirst();
            show(last != null && (last.working() || isOpen(last)) ? last.id() : null);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Whether the conversation waits for the user: a question, a dish that is not confirmed, a message without an answer. */
    private static boolean isOpen(State state) {
        return state.isUnanswered() || !state.chat().getQuestions().isEmpty()
                || state.chat().getDishes().stream().anyMatch(PlannedDish::isProposed);
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- the country ---

    /** Asks once where the user shops, proposing the country of their language; it is their setting. */
    private void askCountry() throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        country.removeAll();
        country.setVisible(model && setting.getCountry() == null);
        if (!country.isVisible()) {
            return;
        }
        ComboBox<String> which = new ComboBox<>(loc.getValue(NM_L.LABEL_SHOP_COUNTRY), Countries.codes(loc.getLocale()));
        which.setItemLabelGenerator(code -> Countries.name(code, loc.getLocale()));
        which.setHelperText(loc.getValue(NM_L.MSG_SHOP_COUNTRY_HINT));
        which.setValue(Countries.proposed(loc.getLocale()));
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> run(() -> {
            if (which.getValue() != null) {
                UserSetting now = settingService.getOrCreate(UserSetting.class);
                now.setCountry(which.getValue());
                settingService.save(now);
                askCountry();
            }
        }));
        country.add(which, save);
    }

    // --- the conversations ---

    private void listChats() throws Exception {
        if (chats != null) {
            chats.setTarget(null);
        }
        chats = new ContextMenu(earlier);
        chats.setOpenOnClick(true);
        List<State> all = plannerService.chats();
        earlier.setVisible(!all.isEmpty() && !(all.size() == 1 && all.getFirst().id().equals(id)));
        fresh.setVisible(id != null);
        for (State state : all) {
            Instant at = Instant.parse(state.chat().getMessages().getLast().at());
            Span day = new Span(StockTexts.day(loc, at.atZone(ZoneId.systemDefault()).toLocalDate()));
            day.addClassName(NomdCssStyles.SUGGEST_TOTAL);
            Button remove = new Button(VaadinIcon.TRASH.create(), e -> ConfirmDialog.show(
                    loc.getValue(NM_L.MSG_DELETE_CONVERSATION), () -> run(() -> {
                        plannerService.remove(state.id());
                        show(state.id().equals(id) ? null : id);
                    }), () -> { }));
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
            remove.setAriaLabel(loc.getValue(L.LABEL_DELETE));
            remove.setTooltipText(loc.getValue(L.LABEL_DELETE));
            Div row = new Div(new Span(state.chat().getTitle()), day, remove);
            row.addClassName(NomdCssStyles.PLANNER_CHAT);
            chats.addItem(row, e -> show(state.id()));
        }
    }

    private void stopWatching() {
        if (watching != null) {
            watching.run();
            watching = null;
        }
    }

    private void watch(UI ui) {
        stopWatching();
        if (id != null) {
            String watched = id;
            watching = plannerService.watch(id, () -> KeepingDialog.onPage(ui, () -> {
                if (watched.equals(id)) {
                    refresh();
                }
            }));
        }
    }

    /** What the model does now, or its answer. */
    private void refresh() {
        run(() -> {
            State state = plannerService.chat(id);
            if (state.working() && working) {
                progress.setText(state.progress());
            } else {
                show(state);
            }
        });
    }

    private void show(String wanted) {
        run(() -> {
            if (wanted == null) {
                show((State) null);
            } else {
                show(plannerService.chat(wanted));
            }
        });
    }

    private void show(State state) throws Exception {
        String before = id;
        id = state == null ? null : state.id();
        if (id == null || !id.equals(before)) {
            getUI().ifPresentOrElse(this::watch, this::stopWatching);
        }
        working = state != null && state.working();
        status.setVisible(working);
        progress.setText(working ? state.progress() : "");
        input.setEnabled(model && !working);
        welcome.setVisible(state == null);
        messages.setItems(state == null ? List.of() : state.chat().getMessages().stream().map(this::item).toList());
        messages.setVisible(state != null);
        showCards(state);
        showQuestions(state);
        showUnanswered(state);
        listChats();
        if (state != null) {
            JavascriptLibrary.scrollToBottomAfterLayout(scroll.getElement());
        }
    }

    private MessageListItem item(RecipeChat.Message message) {
        boolean user = "user".equals(message.role());
        String fullName = currentUser.getFullName();
        MessageListItem item = new MessageListItem(message.text().isBlank() ? "–" : message.text(), Instant.parse(message.at()),
                !user ? loc.getValue(NM_L.LABEL_ASSISTANT) : fullName == null || fullName.isBlank() ? currentUser.getLogin()
                        : fullName);
        item.setUserColorIndex(user ? 1 : 3);
        if (!user) {
            item.setUserAbbreviation("AI");
        }
        return item;
    }

    private void showCards(State state) throws Exception {
        cards.removeAll();
        if (state == null) {
            return;
        }
        for (PlannedDish dish : state.chat().getDishes()) {
            if (dish.state() != DishState.DROPPED) {
                cards.add(new PlannerDishCard(this, dish));
            }
        }
    }

    // --- the questions ---

    private void showQuestions(State state) {
        questions.removeAll();
        List<PlannerQuestion> asked = state == null || state.working() || state.isUnanswered() ? List.of()
                : state.chat().getQuestions();
        questions.setVisible(!asked.isEmpty());
        if (asked.isEmpty()) {
            return;
        }
        // one answer to one question is sent as it is tapped; more of them go together
        boolean atOnce = asked.size() == 1 && !asked.getFirst().several();
        List<Set<String>> picked = new ArrayList<>();
        Button send = new Button(loc.getValue(NM_L.LABEL_SEND));
        send.setEnabled(false);
        send.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        for (PlannerQuestion question : asked) {
            Set<String> answers = new LinkedHashSet<>();
            picked.add(answers);
            Span text = new Span(question.question());
            text.addClassName(NomdCssStyles.PLANNER_QUESTION);
            questions.add(text);
            Div choices = new Div();
            choices.addClassName(NomdCssStyles.PLANNER_CHOICES);
            List<Button> buttons = new ArrayList<>();
            for (PlannerQuestion.Choice choice : question.choices()) {
                String answer = choice.url() == null ? choice.text() : choice.text() + " (" + choice.url() + ")";
                Button button = new Button(choice.text());
                buttons.add(button);
                button.addClickListener(e -> {
                    if (atOnce) {
                        say(answer);
                        return;
                    }
                    boolean on = !answers.contains(answer);
                    if (!question.several()) {
                        answers.clear();
                        buttons.forEach(one -> one.removeThemeVariants(ButtonVariant.LUMO_PRIMARY));
                    }
                    if (on) {
                        answers.add(answer);
                        button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                    } else {
                        answers.remove(answer);
                        button.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
                    }
                    send.setEnabled(picked.stream().anyMatch(one -> !one.isEmpty()));
                });
                Div one = new Div(button);
                one.addClassName(NomdCssStyles.PLANNER_CHOICE);
                if (choice.detail() != null) {
                    one.add(small(choice.detail()));
                }
                if (choice.url() != null) {
                    one.add(page(choice.url()));
                }
                choices.add(one);
            }
            questions.add(choices);
        }
        if (!atOnce) {
            send.addClickListener(e -> {
                List<String> lines = new ArrayList<>();
                for (int i = 0; i < asked.size(); i++) {
                    if (!picked.get(i).isEmpty()) {
                        String answers = String.join(", ", picked.get(i));
                        lines.add(asked.size() == 1 ? answers : asked.get(i).question() + " " + answers);
                    }
                }
                // an empty line, so that each answer stays on its own
                say(String.join("\n\n", lines));
            });
            questions.add(send);
        }
    }

    private void showUnanswered(State state) {
        unanswered.removeAll();
        unanswered.setVisible(state != null && state.isUnanswered());
        if (!unanswered.isVisible()) {
            return;
        }
        String error = state.chat().getError();
        Span text = new Span(error == null ? loc.getValue(NM_L.MSG_NO_ANSWER) : error);
        text.addClassName(error == null ? NomdCssStyles.SUGGEST_TOTAL : NomdCssStyles.DIARY_CHAT_ERROR);
        Button again = new Button(loc.getValue(NM_L.LABEL_ASK_AGAIN), VaadinIcon.REFRESH.create(),
                e -> run(() -> show(plannerService.say(id, null))));
        again.setEnabled(model);
        unanswered.add(text, again);
    }

    /** Says it in the conversation shown, which begins with it. */
    void say(String text) {
        if (text != null && !text.isBlank() && !working) {
            run(() -> show(plannerService.say(id, text)));
        }
    }

    // --- for the cards ---

    void change(DishChange action) {
        run(() -> {
            State state = action.run(id);
            showCards(state);
        });
    }

    /** A change of a dish of the conversation of the id. */
    interface DishChange {
        State run(String id) throws Exception;
    }

    void confirm(PlannedDish dish, boolean plan, boolean shopping) {
        run(() -> {
            PlannedDish confirmed = plannerService.confirm(id, dish.number(), plan, shopping);
            Food recipe = dishService.food(confirmed.saved());
            Notification.success(loc.getValue(plan ? NM_L.MSG_COOKING_PLANNED : NM_L.MSG_DISH_CONFIRMED));
            onChanged.run();
            if (openRecipe != null && recipe != null && !working) {
                close();
                openRecipe.accept(recipe);
            } else {
                showCards(plannerService.chat(id));
            }
        });
    }

    /** {@code null} where there is nowhere to open a recipe. */
    Consumer<Food> openRecipe() {
        return openRecipe == null ? null : recipe -> {
            close();
            openRecipe.accept(recipe);
        };
    }

    void changed() {
        onChanged.run();
        run(() -> showCards(plannerService.chat(id)));
    }

    /** A link to a page, called by its site. */
    public static Anchor page(String url) {
        String host = null;
        try {
            host = URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            // shown as it is
        }
        Anchor link = new Anchor(url, host == null ? url : host.replaceFirst("^www\\.", ""));
        link.setTarget(AnchorTarget.BLANK);
        link.getElement().setAttribute("rel", "noopener noreferrer");
        link.addClassName(NomdCssStyles.PLANNER_PAGE);
        return link;
    }

    static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
    }

    /** For tests: says it. */
    public void sayForTest(String text) {
        say(text);
    }

    /** For tests: whether the model answers. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: the cards of the dishes. */
    public List<PlannerDishCard> cardsForTest() {
        return cards.getChildren().map(PlannerDishCard.class::cast).toList();
    }

    /** For tests: the questions with their answers, and the message without one. */
    public List<Div> askedForTest() {
        return List.of(questions, unanswered);
    }

    /** For tests: the conversation's id. */
    public String idForTest() {
        return id;
    }
}
