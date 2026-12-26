package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.CookingService.Line;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.function.Consumer;

/**
 * What of a recipe is at home, on its page: for so much of it, each ingredient as there, there in part or missing with how
 * much; says which food at home an ingredient is, plans the recipe ({@link PlanDialog}), cooks it ({@link CookedDialog})
 * and takes a cooking back. Not
 * shown to a user who keeps no inventory.
 */
@Configurable(preConstruction = true)
public class RecipeAtHome extends Div {

    private static final int LATEST = 3;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private StockLinkService linkService;

    private final Consumer<Runnable> guard;
    private final Runnable onCooked;
    private final RecipeShare share;
    private final Div lines = new Div();
    private final Div cookings = new Div();
    private final Button cooked;
    private final Button plan;
    private final Button shopping;
    private final PlannedRecipes plans = new PlannedRecipes(null, false, this::changed);
    private Food recipe;
    private Registration dataChanges;

    /**
     * @param guard    runs what it is given once the page has nothing unsaved
     * @param onCooked after a cooking or its undo: what is stored changed
     */
    public RecipeAtHome(Food recipe, Consumer<Runnable> guard, Runnable onCooked) {
        this.recipe = recipe;
        this.guard = guard;
        this.onCooked = onCooked;
        addClassName(NomdCssStyles.RECIPE_STORAGE);
        Span title = new Span(loc.getValue(NM_L.LABEL_AT_HOME));
        title.addClassName(NomdCssStyles.RECIPE_STORAGE_TITLE);
        share = new RecipeShare(recipe, this::show);
        cooked = new Button(loc.getValue(NM_L.LABEL_COOKED), VaadinIcon.CHECK.create(), e -> guard.accept(this::openCooked));
        plan = new Button(loc.getValue(NM_L.LABEL_PLAN_COOKING), VaadinIcon.CALENDAR_CLOCK.create(),
                e -> guard.accept(this::openPlan));
        shopping = new Button(loc.getValue(NM_L.LABEL_SHOPPING_LIST), VaadinIcon.CART.create(),
                e -> guard.accept(() -> new ShoppingListDialog(null, this::changed).open()));
        shopping.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Div header = new Div(title, share, cooked, plan, shopping);
        header.addClassName(NomdCssStyles.RECIPE_STORAGE_HEADER);
        lines.addClassName(NomdCssStyles.STOCK_ROWS);
        cookings.addClassName(NomdCssStyles.STOCK_ROWS);
        add(header, lines, plans, cookings);
        addAttachListener(e -> {
            stopListening();
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::show);
        });
        addDetachListener(e -> stopListening());
        show();
    }

    private void stopListening() {
        if (dataChanges != null) {
            dataChanges.remove();
            dataChanges = null;
        }
    }

    /** The recipe as it was saved just now. */
    public void reload(Food saved) {
        recipe = saved;
        share.setRecipe(saved);
        show();
    }

    private void openCooked() {
        new CookedDialog(recipe, share.getAmount(), share.getPortion(), this::changed).open();
    }

    private void openPlan() {
        new PlanDialog(recipe, share.getAmount(), share.getPortion(), this::changed).open();
    }

    private void changed() {
        show();
        onCooked.run();
    }

    private void show() {
        try {
            plans.show(planned -> planned.getRecipe().getId().equals(recipe.getId()));
            shopping.setVisible(plans.isVisible());
            boolean used = plans.isVisible() || advisorService.state(stockService.today()) != StockState.UNUSED;
            setVisible(used);
            Double part = share.share();
            share.setInvalid(part == null);
            cooked.setEnabled(part != null);
            plan.setEnabled(part != null);
            if (!used || part == null) {
                return;
            }
            lines.removeAll();
            for (Line line : cookingService.plan(recipe, part, null).lines()) {
                lines.add(row(line.ingredient()));
            }
            cookings.removeAll();
            for (Cooking cooking : cookingService.latest(recipe, LATEST)) {
                cookings.add(row(cooking));
            }
        } catch (IllegalArgumentException e) {
            // the recipe is gone: in the trash since the page opened
            setVisible(false);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(Ingredient one) {
        Div about = new Div(new Span(StockTexts.ingredient(loc, one)), StockTexts.haveTag(loc, one));
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (one.standsFor() != null) {
            about.add(small(loc.getValue(NM_L.MSG_STANDS_FOR).formatted(
                    one.standsFor().displayName(loc.getCurrentLanguage().code()),
                    one.food().displayName(loc.getCurrentLanguage().code()))));
        }
        if (!one.spoiled().isEmpty()) {
            about.add(small(loc.getValue(NM_L.MSG_SPOILED_NOT_TAKEN).formatted(String.join(", ",
                    one.spoiled().stream().map(lot -> StockTexts.amount(loc, lot)).toList()))));
        }
        Div buttons = new Div();
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        for (Lot named : one.named()) {
            Button is = new Button(loc.getValue(NM_L.MSG_IS_IT_THIS).formatted(StockTexts.name(loc, named.item())),
                    e -> itIs(one.food(), named));
            is.addThemeVariants(ButtonVariant.LUMO_SMALL);
            buttons.add(is);
        }
        if (one.have() != Have.HAVE && one.stored() == null) {
            Button there = new Button(loc.getValue(NM_L.LABEL_IT_IS_AT_HOME),
                    e -> new AtHomePicker(one.food(), lot -> itIs(one.food(), lot)).open());
            there.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            buttons.add(there);
        }
        Div row = new Div(about, buttons);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private Div row(Cooking cooking) throws Exception {
        String text = StockTexts.cooking(loc, cookingService.of(cooking));
        Button undo = new Button(loc.getValue(NM_L.LABEL_UNDO), e -> ConfirmDialog.show(
                loc.getValue(NM_L.MSG_UNDO_COOKING), () -> undo(cooking), () -> { }));
        undo.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div row = new Div(small(text), undo);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private void undo(Cooking cooking) {
        try {
            cookingService.undo(cooking);
            Notification.success(loc.getValue(NM_L.MSG_COOKING_UNDONE));
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        changed();
    }

    /** The lot is the ingredient: what was only a name becomes the food, another food stands for it from now on. */
    private void itIs(Food named, Lot lot) {
        try {
            if (lot.item().getFood() == null) {
                scanService.setFood(lot.item(), named);
            } else {
                linkService.standFor(named, lot.item().getFood());
            }
            Notification.success(loc.getValue(NM_L.MSG_STAND_IN_REMEMBERED));
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        show();
    }

    private static Span small(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.SUGGEST_TOTAL);
        return span;
    }

    /** For tests: what it says of the ingredients, and of the cookings. */
    public List<String> linesForTest() {
        return List.of(lines.getElement().getTextRecursively(), cookings.getElement().getTextRecursively());
    }

    /** For tests: what it says of the plans. */
    public String plansForTest() {
        return plans.textForTest();
    }

    /** For tests: how much of the recipe it is about. */
    public void shareForTest(Double amount, String portion) {
        share.set(amount, portion);
    }

    /** For tests: the lot is the ingredient. */
    public void itIsForTest(Food named, Lot lot) {
        itIs(named, lot);
    }

    /** For tests: takes the latest cooking back. */
    public void undoForTest() throws Exception {
        undo(cookingService.latest(recipe, 1).getFirst());
    }
}
