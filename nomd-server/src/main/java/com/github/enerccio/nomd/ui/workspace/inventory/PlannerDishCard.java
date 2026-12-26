package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.planner.DishLine;
import com.github.enerccio.nomd.domain.planner.DishOrigin;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.service.CookingPlannerService;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A dish of the cooking planner: how much and when, what is at home and what is to be bought, what replaces what and what a
 * portion has. One click saves the recipe, plans it and fills the shopping list; each of the last two can be left out.
 */
@Configurable(preConstruction = true)
public class PlannerDishCard extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private CookingPlannerService plannerService;

    @Autowired
    private DishService dishService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private StockLinkService linkService;

    private final PlannerDialog planner;
    private final PlannedDish dish;
    private final Checkbox plan = new Checkbox();
    private final Checkbox shopping = new Checkbox();
    private final Button confirm = new Button();

    PlannerDishCard(PlannerDialog planner, PlannedDish dish) {
        this.planner = planner;
        this.dish = dish;
        addClassNames(NomdCssStyles.STOCK_GROUP, NomdCssStyles.PLANNER_DISH);
        try {
            if (dish.state() == DishState.CONFIRMED) {
                showConfirmed();
            } else {
                showProposed();
            }
        } catch (IllegalArgumentException e) {
            // a food of it was deleted since: only dropping it is left
            add(PlannerDialog.small(e.getMessage()), drop());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private String name(Food food) {
        return food.displayName(loc.getCurrentLanguage().code());
    }

    private Div title() {
        Span title = new Span(dish.name());
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div about = new Div(title);
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        return about;
    }

    private void showConfirmed() throws Exception {
        Food saved = dishService.food(dish.saved());
        Div title = title();
        title.add(PlannerDialog.small(loc.getValue(dish.planned() == null ? NM_L.MSG_DISH_CONFIRMED
                : NM_L.MSG_COOKING_PLANNED)));
        Div buttons = new Div();
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (saved != null && planner.openRecipe() != null) {
            buttons.add(new Button(loc.getValue(NM_L.LABEL_OPEN_RECIPE), e -> planner.openRecipe().accept(saved)));
        }
        if (dish.planned() != null) {
            buttons.add(new Button(loc.getValue(NM_L.LABEL_SHOPPING_LIST),
                    e -> new ShoppingListDialog(planner.openRecipe(), planner::changed).open()));
        }
        buttons.getChildren().forEach(button -> ((Button) button).addThemeVariants(ButtonVariant.LUMO_SMALL));
        add(title, buttons);
    }

    private void showProposed() throws Exception {
        DishService.Card card = dishService.card(dish);
        add(title(), origin(card), amounts(card));
        add(PlannerDialog.small(nutrients(card)));
        if (!card.unknown().isEmpty()) {
            Div unknown = new Div(loc.getValue(NM_L.MSG_NO_VALUES_FOR).formatted(card.unknown().stream().map(this::name)
                    .collect(Collectors.joining(", "))));
            unknown.addClassName(NomdCssStyles.RECEIPT_WARNING);
            add(unknown);
        }
        Map<String, DishLine> replaced = new HashMap<>();
        for (int i = 0; dish.ingredients() != null && i < dish.ingredients().size(); i++) {
            if (dish.ingredients().get(i).insteadOf() != null) {
                replaced.put(card.rows().get(i).getFood().sameUuid(), dish.ingredients().get(i));
            }
        }
        section(NM_L.LABEL_AT_HOME, card, replaced, true);
        section(NM_L.LABEL_TO_BUY, card, replaced, false);
        for (DishService.StandIn one : card.standIns()) {
            if (one.lot() != null && one.ingredient() != null) {
                add(standIn(one));
            }
        }
        String steps = dish.steps() != null ? dish.steps() : card.recipe() == null ? null : card.recipe().getNotes();
        if (steps != null && !steps.isBlank()) {
            Div text = new Div(steps);
            text.addClassName(NomdCssStyles.PLANNER_STEPS);
            add(new Details(loc.getValue(NM_L.LABEL_STEPS), text));
        }
        plan.setLabel(loc.getValue(NM_L.LABEL_PLAN_COOKING));
        plan.setValue(true);
        shopping.setLabel(loc.getValue(NM_L.MSG_MISSING_TO_LIST));
        shopping.setValue(true);
        plan.addValueChangeListener(e -> {
            shopping.setEnabled(e.getValue());
            confirm.setEnabled(e.getValue() || !dish.isAsItIs());
        });
        confirm.setText(loc.getValue(NM_L.LABEL_CONFIRM_PRODUCT));
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        confirm.setDisableOnClick(true);
        confirm.addClickListener(e -> {
            planner.confirm(dish, plan.getValue(), plan.getValue() && shopping.getValue());
            confirm.setEnabled(true);
        });
        Div choices = new Div(plan, shopping);
        choices.addClassName(NomdCssStyles.STOCK_ABOUT);
        Div buttons = new Div(confirm, drop());
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        add(choices, buttons);
    }

    private Button drop() {
        Button drop = new Button(loc.getValue(NM_L.LABEL_DISCARD),
                e -> planner.change(id -> plannerService.drop(id, dish.number())));
        drop.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        return drop;
    }

    /** Where the recipe comes from. */
    private Div origin(DishService.Card card) {
        Div origin = new Div();
        origin.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (dish.origin() == DishOrigin.MODEL) {
            Span written = new Span(loc.getValue(NM_L.MSG_RECIPE_BY_MODEL));
            written.addClassName(NomdCssStyles.RECEIPT_WARNING);
            origin.add(written);
        } else if (card.recipe() != null) {
            origin.add(PlannerDialog.small(dish.isAsItIs() ? loc.getValue(NM_L.MSG_YOUR_RECIPE)
                    : loc.getValue(NM_L.MSG_COPY_OF).formatted(name(card.recipe()))));
        }
        if (dish.source() != null) {
            origin.add(PlannerDialog.small(loc.getValue(NM_L.LABEL_RECIPE_PAGE) + ":"), PlannerDialog.page(dish.source()));
        }
        return origin;
    }

    private Div amounts(DishService.Card card) throws Exception {
        FormulaField portions = new FormulaField();
        portions.setLabel(loc.getValue(dish.servings() == null ? NM_L.LABEL_HOW_MUCH_COOKED : NM_L.LABEL_PORTIONS));
        portions.setMin(0);
        portions.setValue(dish.portions());
        portions.addClassName(NomdCssStyles.STOCK_AMOUNT);
        DatePicker day = new DatePicker(loc.getValue(NM_L.LABEL_SEARCH_DAY));
        day.setPlaceholder(loc.getValue(NM_L.LABEL_SOME_DAY));
        day.setLocale(loc.getLocale());
        day.setClearButtonVisible(true);
        LocalDate today = stockService.today();
        day.setMin(today);
        day.setMax(today.plusDays(RecipePlanService.MAX_AHEAD));
        day.setValue(card.day());
        portions.addValueChangeListener(e -> {
            if (portions.getValue() == null || !(portions.getValue() > 0)) {
                portions.setInvalid(true);
            } else {
                change(portions.getValue(), day.getValue());
            }
        });
        day.addValueChangeListener(e -> {
            if (!day.isInvalid()) {
                change(dish.portions(), day.getValue());
            }
        });
        Div amounts = new Div(portions, day);
        amounts.addClassName(NomdCssStyles.COOKING_SHARE);
        return amounts;
    }

    private void change(Double portions, LocalDate day) {
        planner.change(id -> plannerService.change(id, dish.number(), portions, day, null));
    }

    private String nutrients(DishService.Card card) {
        StringBuilder text = new StringBuilder(loc.getValue(dish.servings() == null ? NM_L.LABEL_WHOLE_RECIPE
                : NM_L.LABEL_ONE_PORTION)).append(": ").append(NutrientFormat.format(
                card.portion().getOrDefault(Nutrient.ENERGY, 0.0), "kcal", loc.getLocale()));
        for (Nutrient nutrient : List.of(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBER)) {
            text.append(" · ").append(loc.getValue(nutrient.getLabel())).append(' ').append(NutrientFormat.format(
                    card.portion().getOrDefault(nutrient, 0.0), "g", loc.getLocale()));
        }
        if (card.left() != null) {
            text.append(" · ").append(loc.getValue(card.left() >= 0 ? NM_L.MSG_LEFT_OF_DAY : NM_L.MSG_OVER_DAY).formatted(
                    NutrientFormat.format(Math.abs(card.left()), "kcal", loc.getLocale())));
        }
        return text.toString();
    }

    // --- the ingredients ---

    private void section(NM_L title, DishService.Card card, Map<String, DishLine> replaced, boolean home) {
        List<Ingredient> wanted = card.stock().stream()
                .filter(one -> home ? one.have() != Have.MISSING : one.have() != Have.HAVE).toList();
        if (wanted.isEmpty()) {
            return;
        }
        Span heading = new Span(loc.getValue(title));
        heading.addClassName(NomdCssStyles.PLANNER_QUESTION);
        Div rows = new Div();
        rows.addClassName(NomdCssStyles.STOCK_ROWS);
        for (Ingredient one : wanted) {
            // what is there only in part is in both: its replacement is told once
            boolean first = home || one.have() == Have.MISSING;
            rows.add(row(one, first ? replaced.get(one.food().sameUuid()) : null, home));
        }
        add(heading, rows);
    }

    private Div row(Ingredient one, DishLine replaced, boolean home) {
        Div about = new Div(new Span(home ? name(one.food()) + (one.needed() == null ? "" : " " + StockTexts.measure(loc,
                one.food(), one.have() == Have.HAVE || one.available() == null ? one.needed() : one.available()))
                : StockTexts.lacking(loc, one)));
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (home && one.standsFor() != null) {
            about.add(PlannerDialog.small(loc.getValue(NM_L.MSG_STANDS_FOR).formatted(name(one.standsFor()), name(one.food()))));
        }
        if (!home && !one.spoiled().isEmpty()) {
            about.add(PlannerDialog.small(loc.getValue(NM_L.MSG_SPOILED_NOT_TAKEN).formatted(one.spoiled().stream()
                    .map(lot -> StockTexts.amount(loc, lot)).collect(Collectors.joining(", ")))));
        }
        Div buttons = new Div();
        buttons.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (replaced != null) {
            about.add(PlannerDialog.small(loc.getValue(NM_L.MSG_INSTEAD_OF).formatted(name(one.food()), replaced.insteadOf())
                    + (replaced.effect() == null ? "" : ": " + replaced.effect())));
            Button keep = new Button(loc.getValue(NM_L.LABEL_KEEP_ORIGINAL), e -> planner.say(
                    loc.getValue(NM_L.MSG_KEEP_ORIGINAL).formatted(replaced.insteadOf(), name(one.food()))));
            keep.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            keep.setEnabled(!planner.isWorking());
            buttons.add(keep);
        }
        for (StockService.Lot named : home ? List.<StockService.Lot>of() : one.named()) {
            Button is = new Button(loc.getValue(NM_L.MSG_IS_IT_THIS).formatted(StockTexts.name(loc, named.item())),
                    e -> itIs(one.food(), named));
            is.addThemeVariants(ButtonVariant.LUMO_SMALL);
            // a food nobody has saved yet can't be what is at home
            is.setVisible(one.food().getId() != null || one.food().getSourceId() != null);
            buttons.add(is);
        }
        Div row = new Div(about, buttons);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private void itIs(Food named, StockService.Lot lot) {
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
        planner.changed();
    }

    /** Food at home the model takes for an ingredient: remembered with the confirmation, unless the user refuses it. */
    private Checkbox standIn(DishService.StandIn one) {
        Checkbox stands = new Checkbox(loc.getValue(NM_L.MSG_STANDS_FOR).formatted(StockTexts.name(loc, one.lot().item()),
                name(one.ingredient())), one.standIn().accepted());
        stands.addValueChangeListener(e -> {
            Set<String> accepted = new HashSet<>();
            for (var other : dish.standIns()) {
                if (other.item().equals(one.standIn().item()) ? e.getValue() : other.accepted()) {
                    accepted.add(other.item());
                }
            }
            planner.change(id -> plannerService.change(id, dish.number(), null,
                    dish.day() == null ? null : LocalDate.parse(dish.day()), accepted));
        });
        return stands;
    }

    /** For tests: what it says. */
    public String textForTest() {
        return getElement().getTextRecursively();
    }

    /** For tests: the parts that are confirmed, then Confirm. */
    public void confirmForTest(boolean planned, boolean list) {
        plan.setValue(planned);
        shopping.setValue(list);
        planner.confirm(dish, planned, planned && list);
    }
}
