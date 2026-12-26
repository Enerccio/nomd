package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Recipes planned to cook: how much of each, for when and what is missing; cooked with one click, moved or changed, and
 * cancelled. Hidden while there are none.
 */
@Configurable(preConstruction = true)
public class PlannedRecipes extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private StockService stockService;

    private final String title;
    private final boolean named;
    private final Runnable onChanged;
    private Consumer<Food> openRecipe;

    /**
     * @param title     what is above them, {@code null} for nothing
     * @param named     whether the recipes are named (not on the page of one)
     * @param onChanged after one was cooked, changed or cancelled
     */
    public PlannedRecipes(String title, boolean named, Runnable onChanged) {
        this.title = title;
        this.named = named;
        this.onChanged = onChanged;
        addClassName(NomdCssStyles.PLANNED_RECIPES);
        setVisible(false);
    }

    /** What a click on a recipe's name does. */
    public void setOpenRecipe(Consumer<Food> openRecipe) {
        this.openRecipe = openRecipe;
    }

    /** Shows the user's planned recipes that are wanted. */
    public void show(Predicate<PlannedRecipe> wanted) throws Exception {
        removeAll();
        List<PlannedRecipe> plans = planService.open().stream().filter(wanted).toList();
        setVisible(!plans.isEmpty());
        if (plans.isEmpty()) {
            return;
        }
        if (title != null) {
            Span heading = new Span(title);
            heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
            add(heading);
        }
        Map<String, List<Ingredient>> missing = planService.missing();
        for (PlannedRecipe planned : plans) {
            add(row(planned, missing.getOrDefault(planned.getUuid(), List.of())));
        }
    }

    private Div row(PlannedRecipe planned, List<Ingredient> missing) throws Exception {
        Div about = new Div();
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        String name = planned.getRecipe().displayName(loc.getCurrentLanguage().code());
        if (named && openRecipe != null) {
            Button open = new Button(name, e -> openRecipe.accept(planned.getRecipe()));
            open.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            about.add(open);
        } else if (named) {
            about.add(new Span(name));
        }
        about.add(new Span(StockTexts.share(loc, planned)));
        boolean past = planned.isPast(stockService.today());
        Span day = new Span(planned.getDay() == null ? loc.getValue(NM_L.LABEL_SOME_DAY)
                : StockTexts.weekday(loc, planned.getDay()));
        day.addClassName(NomdCssStyles.STOCK_TAG);
        if (past) {
            day.addClassName(NomdCssStyles.STOCK_TAG_SOON);
        }
        about.add(day);
        if (past) {
            about.add(small(loc.getValue(NM_L.MSG_NOT_COOKED_THEN)));
        } else if (!missing.isEmpty()) {
            about.add(small(loc.getValue(NM_L.MSG_MISSING).formatted(missing.stream()
                    .map(one -> StockTexts.lacking(loc, one)).collect(Collectors.joining(", ")))));
        }
        String key = UUID.randomUUID().toString();
        Button cooked = new Button(loc.getValue(NM_L.LABEL_COOKED), e -> run(() -> StockNotices.cooked(loc, cookingService,
                planService.cooked(planned, key, null), onChanged)));
        cooked.addThemeVariants(ButtonVariant.LUMO_SMALL);
        Button change = new Button(loc.getValue(NM_L.LABEL_CHANGE), e -> new PlanDialog(planned, onChanged).open());
        change.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        Button cancel = new Button(loc.getValue(NM_L.LABEL_CANCEL_PLAN), e -> ConfirmDialog.show(
                loc.getValue(NM_L.MSG_CANCEL_PLAN), () -> run(() -> planService.cancel(planned)), () -> { }));
        cancel.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        Div buttons = new Div(cooked, change, cancel);
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        Div row = new Div(about, buttons);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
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
        onChanged.run();
    }

    /** For tests: what it says. */
    public String textForTest() {
        return isVisible() ? getElement().getTextRecursively() : "";
    }
}
