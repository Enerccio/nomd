package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Plans a recipe to be cooked, or changes such a plan: how much of it, on which day (none: some day), and whether what is
 * missing for it goes on the shopping list.
 */
@Configurable(preConstruction = true)
public class PlanDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private StockService stockService;

    private final Food recipe;
    private final PlannedRecipe planned;
    private final Runnable onDone;
    /** The same key when the button is pressed twice: it is planned once. */
    private final String key = UUID.randomUUID().toString();
    private final RecipeShare share;
    private final DatePicker day = new DatePicker();
    private final Checkbox shopping = new Checkbox();

    /**
     * @param amount  how many of the portion, or of the whole recipe
     * @param portion the portion's key, {@code null} for the whole recipe
     */
    public PlanDialog(Food recipe, Double amount, String portion, Runnable onDone) {
        this(recipe, null, amount, portion, onDone);
    }

    public PlanDialog(PlannedRecipe planned, Runnable onDone) {
        this(planned.getRecipe(), planned, planned.getAmount(), planned.getPortion(), onDone);
    }

    private PlanDialog(Food recipe, PlannedRecipe planned, Double amount, String portion, Runnable onDone) {
        this.recipe = recipe;
        this.planned = planned;
        this.onDone = onDone;
        setHeaderTitle(loc.getValue(NM_L.LABEL_PLAN_COOKING) + ": "
                + recipe.displayName(loc.getCurrentLanguage().code()));
        setWidth("34em");
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        share = new RecipeShare(recipe, () -> { });
        day.setLabel(loc.getValue(NM_L.LABEL_SEARCH_DAY));
        day.setPlaceholder(loc.getValue(NM_L.LABEL_SOME_DAY));
        day.setLocale(loc.getLocale());
        day.setClearButtonVisible(true);
        shopping.setLabel(loc.getValue(NM_L.MSG_MISSING_TO_LIST));
        shopping.setValue(planned == null || planned.isShopping());
        Span hint = new Span(loc.getValue(NM_L.MSG_PLAN_HINT));
        hint.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        Div content = new Div(share, day, shopping, hint);
        content.addClassName(NomdCssStyles.SUGGEST_CONTENT);
        add(content);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
        try {
            LocalDate today = stockService.today();
            day.setMin(today);
            day.setMax(today.plusDays(RecipePlanService.MAX_AHEAD));
            day.setValue(planned == null ? today : planned.getDay() == null || planned.isPast(today) ? null : planned.getDay());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        boolean known = portion == null || recipe.getPortion(portion) != null;
        share.set(amount == null ? 1.0 : known ? amount : Double.valueOf(planService.share(planned)), known ? portion : null);
    }

    private void save() {
        boolean invalid = share.share() == null;
        share.setInvalid(invalid);
        if (invalid || day.isInvalid()) {
            return;
        }
        RecipePlanService.Wish wish = new RecipePlanService.Wish(share.getAmount(), share.getPortion(), day.getValue(),
                shopping.getValue());
        try {
            if (planned == null) {
                planService.plan(recipe, wish, key);
                Notification.success(loc.getValue(NM_L.MSG_COOKING_PLANNED));
            } else {
                planService.change(planned, wish);
            }
            close();
            onDone.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: fills the fields and saves. */
    public void saveForTest(Double amount, String portion, LocalDate on, boolean list) {
        share.set(amount, portion);
        day.setValue(on);
        shopping.setValue(list);
        save();
    }
}
