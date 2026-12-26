package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * "What should I eat?": the language model suggests meals of the food at home for a day, after an optional wish
 * ({@link DiaryAssistantService#suggestMeals}); a button puts one into the diary, planned or eaten. Without food at home it
 * says so and asks no model.
 */
@Configurable(preConstruction = true)
public class EatDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(EatDialog.class);
    private static final String OTHER = "";

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockService stockService;

    @Autowired
    private SettingService settingService;

    private final LocalDate day;
    private final boolean future;
    private final Runnable onLogged;
    private final List<String> seen = new ArrayList<>();
    private final TextField wish = new TextField();
    private final Button suggest = new Button();
    private final Button another = new Button();
    private final Button stop = new Button();
    private final Span status = new Span();
    private final Div ideas = new Div();
    private List<MealGroup> groups = List.of();
    private Double left;
    private volatile boolean working;
    private volatile boolean cancelled;

    /**
     * @param shown    the day it is for; a past one, or {@code null}: today
     * @param onLogged after a suggestion was put into the diary
     */
    public EatDialog(LocalDate shown, Runnable onLogged) {
        this.onLogged = onLogged;
        LocalDate today = today();
        future = shown != null && shown.isAfter(today);
        day = future ? shown : today;
        setHeaderTitle(loc.getValue(NM_L.LABEL_WHAT_TO_EAT) + (future ? " · " + StockTexts.day(loc, day) : ""));
        setWidth("38em");
        wish.setPlaceholder(loc.getValue(NM_L.MSG_WISH_PLACEHOLDER));
        wish.setAriaLabel(loc.getValue(NM_L.MSG_WISH_PLACEHOLDER));
        wish.setMaxLength(DiaryAssistantService.MAX_WISH);
        wish.addKeyPressListener(Key.ENTER, e -> askAnew());
        suggest.setText(loc.getValue(NM_L.LABEL_SUGGEST));
        suggest.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        suggest.addClickListener(e -> askAnew());
        Div asking = new Div(wish, suggest);
        asking.addClassName(NomdCssStyles.SUGGEST_ASK);
        status.addClassName(NomdCssStyles.SUGGEST_STATUS);
        ideas.addClassName(NomdCssStyles.SUGGEST_IDEAS);
        another.setText(loc.getValue(NM_L.LABEL_SOMETHING_ELSE));
        another.setVisible(false);
        another.addClickListener(e -> ask(List.copyOf(seen)));
        stop.setText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div content = new Div(asking, status, ideas);
        content.addClassName(NomdCssStyles.SUGGEST_CONTENT);
        add(content);
        getFooter().add(stop, another, new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        try {
            groups = settingService.getOrCreate(UserSetting.class).getMealGroups();
            StockState state = advisorService.state(day);
            if (state != StockState.FOOD) {
                status.setText(StockTexts.state(loc, state));
                asking.setVisible(false);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private LocalDate today() {
        try {
            return stockService.today();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return LocalDate.now();
        }
    }

    private void askAnew() {
        seen.clear();
        ask(List.of());
    }

    /** Asks in a thread of its own, in the page's request scope. */
    private void ask(List<String> without) {
        if (working) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.SUGGESTIONS);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return;
            }
            String wished = wish.getValue().isBlank() ? null : wish.getValue().strip();
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setWorking(true);
            status.setText(loc.getValue(NM_L.MSG_CHAT_THINKING));
            Thread.ofVirtual().name("suggest-meals").start(() -> {
                try (ThreadCopyRequestAttributes.InRequestScope _ =
                             new ThreadCopyRequestAttributes.InRequestScope(request)) {
                    DiaryAssistantService.MealsAnswer answer = assistantService.suggestMeals(ai, day, wished, without,
                            (name, arguments) -> { }, () -> cancelled || ui.isClosing());
                    KeepingDialog.onPage(ui, () -> show(answer));
                } catch (CancellationException e) {
                    KeepingDialog.onPage(ui, () -> status.setText(""));
                } catch (Exception e) {
                    log.warn("The suggestions failed", e);
                    String message = InferenceErrors.messageOf(loc, e);
                    KeepingDialog.onPage(ui, () -> status.setText(
                            loc.getValue(NM_L.ERROR_CHAT_FAILED).formatted(message)));
                } finally {
                    KeepingDialog.onPage(ui, () -> setWorking(false));
                }
            });
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void setWorking(boolean value) {
        working = value;
        if (value) {
            cancelled = false;
        }
        stop.setVisible(value);
        suggest.setEnabled(!value);
        another.setVisible(!value && !seen.isEmpty());
    }

    private void show(DiaryAssistantService.MealsAnswer answer) {
        left = answer.left();
        ideas.removeAll();
        if (answer.state() != StockState.FOOD) {
            status.setText(StockTexts.state(loc, answer.state()));
            return;
        }
        String text = answer.text() == null ? "" : answer.text().strip();
        status.setText(text.isEmpty() && answer.ideas().isEmpty() ? loc.getValue(NM_L.MSG_NO_SUGGESTION) : text);
        for (DiaryAssistantService.MealIdea idea : answer.ideas()) {
            seen.add(idea.title());
            ideas.add(card(idea));
        }
    }

    private Div card(DiaryAssistantService.MealIdea idea) {
        Div card = new Div();
        card.addClassName(NomdCssStyles.STOCK_GROUP);
        Span title = new Span(idea.title());
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        card.add(title);
        if (idea.why() != null) {
            card.add(new Span(idea.why()));
        }
        for (DiaryAssistantService.MealFood food : idea.foods()) {
            card.add(row(food));
        }
        StringBuilder sum = new StringBuilder(NutrientFormat.format(idea.value(Nutrient.ENERGY), "kcal",
                loc.getLocale()));
        for (Nutrient nutrient : List.of(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT)) {
            sum.append(" · ").append(loc.getValue(nutrient.getLabel())).append(' ')
                    .append(NutrientFormat.format(idea.value(nutrient), "g", loc.getLocale()));
        }
        if (left != null) {
            double after = left - idea.value(Nutrient.ENERGY);
            sum.append(" · ").append(loc.getValue(after >= 0 ? NM_L.MSG_LEFT_AFTER : NM_L.MSG_OVER_AFTER)
                    .formatted(NutrientFormat.format(Math.abs(after), "kcal", loc.getLocale())));
        }
        Span total = new Span(sum.toString());
        total.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        Select<String> group = new Select<>();
        List<String> keys = new ArrayList<>(groups.stream().map(MealGroup::key).toList());
        keys.add(OTHER);
        group.setItems(keys);
        group.setItemLabelGenerator(key -> groups.stream().filter(one -> one.key().equals(key)).map(MealGroup::name)
                .findFirst().orElse(loc.getValue(NM_L.LABEL_OTHER)));
        group.setValue(idea.mealGroup() == null ? OTHER : idea.mealGroup());
        group.setAriaLabel(loc.getValue(NM_L.LABEL_GROUP));
        Div buttons = new Div(group);
        buttons.addClassName(NomdCssStyles.STOCK_PUT);
        Button plan = new Button(loc.getValue(NM_L.LABEL_PLAN_MEAL), e -> put(idea, group.getValue(), true, buttons));
        plan.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        buttons.add(plan);
        if (!future) {
            Button eaten = new Button(loc.getValue(NM_L.LABEL_EATEN),
                    e -> put(idea, group.getValue(), false, buttons));
            eaten.addThemeVariants(ButtonVariant.LUMO_SMALL);
            buttons.add(eaten);
        }
        card.add(total, buttons);
        return card;
    }

    /** A food of a suggestion: what and how much, where it is and when it ends. */
    private Div row(DiaryAssistantService.MealFood food) {
        Div about = new Div(new Span(food.entry().food().displayName(loc.getCurrentLanguage().code())));
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (food.leftover() != null) {
            about.add(tag(loc.getValue(NM_L.LABEL_LEFTOVER), NomdCssStyles.STOCK_TAG_COLD));
        } else if (food.lot() != null) {
            about.add(tag(StockTexts.place(loc, food.lot().item().getPlace()), null));
        }
        if (food.until() != null) {
            String until = food.lot() == null ? StockTexts.day(loc, food.until())
                    : StockTexts.until(loc, food.lot().item());
            about.add(tag(until, food.past() ? NomdCssStyles.STOCK_TAG_SPOILED : null));
        }
        Span amount = new Span(food.entry().amountText());
        amount.addClassName(NomdCssStyles.STOCK_LEFT);
        Div row = new Div(about, amount);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private Span tag(String text, String kind) {
        Span tag = new Span(text);
        tag.addClassName(NomdCssStyles.STOCK_TAG);
        if (kind != null) {
            tag.addClassName(kind);
        }
        return tag;
    }

    private void put(DiaryAssistantService.MealIdea idea, String group, boolean planned, Div buttons) {
        try {
            List<DiaryEntry> entries = assistantService.logProposal(day, OTHER.equals(group) ? null : group,
                    idea.entries(), planned, null);
            Notification.success(loc.getValue(NM_L.MSG_MEAL_LOGGED).formatted(idea.title()));
            StockNotices.last(loc, stockService, entries);
            buttons.setEnabled(false);
            onLogged.run();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        super.onDetach(detachEvent);
        cancelled = true;
    }

    /** For tests: asks with the wish. */
    public void askForTest(String text) {
        wish.setValue(text);
        askAnew();
    }

    /** For tests: whether the model works. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: what it says above the suggestions. */
    public String statusForTest() {
        return status.getText();
    }

    /** For tests: the suggestions shown. */
    public Div ideasForTest() {
        return ideas;
    }
}
