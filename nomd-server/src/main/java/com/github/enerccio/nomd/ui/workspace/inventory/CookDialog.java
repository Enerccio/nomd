package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.RecipeMatch;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * "What can I cook?": the user's recipes against the food at home, the best match first, with what is missing; the
 * language model picks from them after an optional wish and names what covers what is missing
 * ({@link DiaryAssistantService#suggestCooking}). A click on a recipe opens it.
 */
@Configurable(preConstruction = true)
public class CookDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(CookDialog.class);
    private static final int SHOWN = 60;

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private StockLinkService linkService;

    private final Consumer<Food> openRecipe;
    private final TextField wish = new TextField();
    private final Button pick = new Button();
    private final Button stop = new Button();
    private final Span status = new Span();
    private final Div ideas = new Div();
    private final Div recipes = new Div();
    private List<RecipeMatch> matches = List.of();
    private volatile boolean working;
    private volatile boolean cancelled;

    /** @param openRecipe opens a recipe, {@code null} where there is nowhere to */
    public CookDialog(Consumer<Food> openRecipe) {
        this.openRecipe = openRecipe;
        setHeaderTitle(loc.getValue(NM_L.LABEL_WHAT_TO_COOK));
        setWidth("38em");
        wish.setPlaceholder(loc.getValue(NM_L.MSG_WISH_PLACEHOLDER));
        wish.setAriaLabel(loc.getValue(NM_L.MSG_WISH_PLACEHOLDER));
        wish.setMaxLength(DiaryAssistantService.MAX_WISH);
        wish.addKeyPressListener(Key.ENTER, e -> ask());
        pick.setText(loc.getValue(NM_L.LABEL_PICK_RECIPES));
        pick.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        pick.addClickListener(e -> ask());
        Div asking = new Div(wish, pick);
        asking.addClassName(NomdCssStyles.SUGGEST_ASK);
        status.addClassName(NomdCssStyles.SUGGEST_STATUS);
        ideas.addClassName(NomdCssStyles.SUGGEST_IDEAS);
        recipes.addClassName(NomdCssStyles.STOCK_ROWS);
        stop.setText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div content = new Div(asking, status, ideas, recipes);
        content.addClassName(NomdCssStyles.SUGGEST_CONTENT);
        add(content);
        getFooter().add(stop, new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        try {
            StockState state = advisorService.state(stockService.today());
            matches = advisorService.cookable(stockService.today());
            asking.setVisible(!matches.isEmpty());
            if (matches.isEmpty()) {
                status.setText(state == StockState.FOOD ? loc.getValue(NM_L.MSG_NO_RECIPE_FITS)
                        : StockTexts.state(loc, state));
            }
            showOthers(Set.of());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Asks in a thread of its own, in the page's request scope. */
    private void ask() {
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
            Thread.ofVirtual().name("suggest-cooking").start(() -> {
                try (ThreadCopyRequestAttributes.InRequestScope _ =
                             new ThreadCopyRequestAttributes.InRequestScope(request)) {
                    DiaryAssistantService.CookAnswer answer = assistantService.suggestCooking(ai, wished,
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
        pick.setEnabled(!value);
    }

    private void show(DiaryAssistantService.CookAnswer answer) {
        ideas.removeAll();
        String text = answer.text() == null ? "" : answer.text().strip();
        status.setText(!text.isEmpty() ? text : answer.ideas().isEmpty() ? loc.getValue(NM_L.MSG_NO_SUGGESTION) : "");
        for (DiaryAssistantService.CookIdea idea : answer.ideas()) {
            Div card = row(idea.match(), idea.why(), idea.covers());
            card.setClassName(NomdCssStyles.STOCK_GROUP);
            ideas.add(card);
        }
        showOthers(answer.ideas().stream().map(idea -> idea.match().recipe().getUuid()).collect(Collectors.toSet()));
    }

    /** The recipes the model did not pick. */
    private void showOthers(Set<String> picked) {
        recipes.removeAll();
        matches.stream().filter(match -> !picked.contains(match.recipe().getUuid())).limit(SHOWN)
                .forEach(match -> recipes.add(row(match, null, List.of())));
    }

    /** A recipe: how much of it is at home, what is missing, and what the model says covers it. */
    private Div row(RecipeMatch match, String why, List<DiaryAssistantService.Cover> covers) {
        Div row = new Div();
        row.addClassName(NomdCssStyles.SUGGEST_RECIPE);
        String name = match.recipe().displayName(loc.getCurrentLanguage().code());
        Div about = new Div();
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (openRecipe == null) {
            about.add(new Span(name));
        } else {
            Button open = new Button(name, e -> {
                close();
                openRecipe.accept(match.recipe());
            });
            open.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            about.add(open);
        }
        Span at = new Span(loc.getValue(NM_L.MSG_INGREDIENTS_AT_HOME)
                .formatted(match.count(Have.HAVE), match.ingredients().size()));
        at.addClassName(NomdCssStyles.STOCK_TAG);
        about.add(at);
        if (match.stored()) {
            Span stored = new Span(loc.getValue(NM_L.LABEL_LEFTOVER));
            stored.addClassNames(NomdCssStyles.STOCK_TAG, NomdCssStyles.STOCK_TAG_COLD);
            about.add(stored);
        }
        Button plan = new Button(loc.getValue(NM_L.LABEL_PLAN_COOKING),
                e -> new PlanDialog(match.recipe(), 1.0, null, () -> { }).open());
        plan.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        about.add(plan);
        row.add(about);
        if (why != null) {
            row.add(new Span(why));
        }
        needs(row, match, Have.PARTLY, NM_L.MSG_PARTLY_THERE);
        needs(row, match, Have.MISSING, NM_L.MSG_MISSING);
        if (!match.held().isEmpty()) {
            row.add(small(loc.getValue(NM_L.MSG_PLANNED_FOR).formatted(match.held().stream()
                    .map(held -> StockTexts.heldBy(loc, held)).distinct().collect(Collectors.joining(", ")))));
        }
        for (DiaryAssistantService.Cover cover : covers) {
            Div line = new Div(small(StockTexts.cover(loc, cover)));
            line.addClassName(NomdCssStyles.STOCK_ABOUT);
            if (cover.guess() && cover.item() != null) {
                line.add(remember(NM_L.LABEL_REMEMBER, cover.ingredient(), cover.item()));
            }
            row.add(line);
        }
        for (StockAdvisorService.Ingredient one : match.ingredients()) {
            for (StockService.Lot named : one.named()) {
                Div line = new Div(small(one.food().displayName(loc.getCurrentLanguage().code())),
                        remember(NM_L.MSG_IS_IT_THIS, one.food(), named));
                line.addClassName(NomdCssStyles.STOCK_ABOUT);
                row.add(line);
            }
        }
        if (match.until() != null) {
            row.add(small(loc.getValue(NM_L.MSG_USES_ENDING).formatted(StockTexts.day(loc, match.until()))));
        }
        return row;
    }

    /** A button by which the food at home is the ingredient from now on: what is only a name becomes the food. */
    private Button remember(NM_L text, Food ingredient, StockService.Lot lot) {
        Button button = new Button(loc.getValue(text).formatted(StockTexts.name(loc, lot.item())));
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        button.addClickListener(e -> {
            try {
                if (lot.item().getFood() == null) {
                    scanService.setFood(lot.item(), ingredient);
                } else {
                    linkService.standFor(ingredient, lot.item().getFood());
                }
                button.setEnabled(false);
                Notification.success(loc.getValue(NM_L.MSG_STAND_IN_REMEMBERED));
            } catch (IllegalArgumentException ex) {
                Notification.warning(ex.getMessage());
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        return button;
    }

    private void needs(Div row, RecipeMatch match, Have have, NM_L label) {
        String names = match.ingredients().stream().filter(one -> one.have() == have)
                .map(one -> one.food().displayName(loc.getCurrentLanguage().code())).collect(Collectors.joining(", "));
        if (!names.isEmpty()) {
            row.add(small(loc.getValue(label).formatted(names)));
        }
    }

    private static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        super.onDetach(detachEvent);
        cancelled = true;
    }

    /** For tests: asks with the wish. */
    public void askForTest(String text) {
        wish.setValue(text);
        ask();
    }

    /** For tests: whether the model works. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: what it says above the recipes. */
    public String statusForTest() {
        return status.getText();
    }

    /** For tests: the recipes picked, and all that match. */
    public List<Div> listsForTest() {
        return List.of(ideas, recipes);
    }
}
