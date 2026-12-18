package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.workspace.foods.FryingEstimateDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * A recipe's deep frying, under its ingredients: whether it was deep fried, in which oil, and what the oil weighed
 * before and after frying (without the fryer), with the crumbs of the food left in it and the oil lost otherwise. The
 * food took in what the oil lost, plus the crumbs (they weigh on the oil after), less the loss; that much oil counts as
 * an ingredient. The language model may estimate the crumbs and the loss from photos and the recipe.
 */
@Configurable(preConstruction = true)
public class RecipeFrying extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    private final boolean editable;
    private final Checkbox fried = new Checkbox();
    private final Div fields = new Div();
    private final ComboBox<Food> oil = new ComboBox<>();
    private final FormulaField before = new FormulaField();
    private final FormulaField after = new FormulaField();
    private final FormulaField crumbs = new FormulaField();
    private final FormulaField loss = new FormulaField();
    private final Span uptake = new Span();
    private final Div note = new Div();
    private final Button estimate = new Button();
    private Runnable onChange = () -> { };
    private Supplier<DiaryAssistantService.RecipeDraft> draft = () -> null;
    private String noteText;
    private String loaded = "";

    public RecipeFrying(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.RECIPE_FRYING);
        create();
    }

    private void create() {
        fried.setLabel(loc.getValue(NM_L.LABEL_DEEP_FRIED));
        fried.setReadOnly(!editable);
        fried.addValueChangeListener(e -> {
            fields.setVisible(e.getValue());
            if (e.isFromClient()) {
                changed();
            }
        });
        oil.setLabel(loc.getValue(NM_L.LABEL_FRYING_OIL));
        oil.setItemLabelGenerator(food -> food.displayName(loc.getCurrentLanguage().code())
                + (food.getBrand() == null ? "" : " · " + food.getBrand()));
        oil.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
        oil.setReadOnly(!editable);
        oil.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                changed();
            }
        });
        oil.addClassName(NomdCssStyles.RECIPE_FRYING_OIL);
        weight(before, NM_L.LABEL_OIL_BEFORE, null);
        weight(after, NM_L.LABEL_OIL_AFTER, null);
        weight(crumbs, NM_L.LABEL_FRYING_CRUMBS, NM_L.MSG_FRYING_CRUMBS_HINT);
        weight(loss, NM_L.LABEL_FRYING_LOSS, NM_L.MSG_FRYING_LOSS_HINT);
        Div weights = new Div(oil, before, after, crumbs, loss);
        weights.addClassName(NomdCssStyles.RECIPE_WEIGHT_ROW);
        uptake.addClassName(NomdCssStyles.RECIPE_RAW_WEIGHT);
        note.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div hint = new Div(loc.getValue(NM_L.MSG_FRYING_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        estimate.setText(loc.getValue(NM_L.LABEL_ESTIMATE_WITH_AI));
        estimate.setIcon(VaadinIcon.MAGIC.create());
        estimate.addThemeVariants(ButtonVariant.LUMO_SMALL);
        estimate.setVisible(editable);
        estimate.addClickListener(e -> openEstimate());
        Div result = new Div(uptake, estimate);
        result.addClassName(NomdCssStyles.RECIPE_FRYING_RESULT);
        fields.add(hint, weights, result, note);
        fields.setVisible(false);
        add(fried, fields);
    }

    private void weight(FormulaField field, NM_L label, NM_L hint) {
        field.setLabel(loc.getValue(label));
        field.setMin(0);
        field.setSuffixComponent(new Span("g"));
        field.setClearButtonVisible(editable);
        field.setReadOnly(!editable);
        field.setValueChangeMode(ValueChangeMode.LAZY);
        if (hint != null) {
            field.setHelperText(loc.getValue(hint));
        }
        field.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                changed();
            }
        });
    }

    private Stream<Food> find(String text, int offset, int limit) {
        try {
            return foodService.search(text, offset + limit).stream()
                    .filter(food -> !food.isDeleted() && !food.isRecipe() && !food.isPerUnit())
                    .skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    private void changed() {
        showUptake();
        onChange.run();
    }

    /** Called after the user changed the frying. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** The recipe as it stands in the editor, for the estimate. */
    public void setDraft(Supplier<DiaryAssistantService.RecipeDraft> draft) {
        this.draft = draft;
    }

    /** Shows the recipe's frying as saved: {@code oilRow} is its ingredient marked frying, {@code null} when not fried. */
    public void show(Food recipe, RecipeIngredient oilRow) {
        boolean isFried = oilRow != null;
        fried.setValue(isFried);
        fields.setVisible(isFried);
        oil.setValue(isFried ? oilRow.getFood() : null);
        before.setValue(recipe.getFryingBefore());
        after.setValue(recipe.getFryingAfter());
        crumbs.setValue(recipe.getFryingCrumbs());
        loss.setValue(recipe.getFryingLoss());
        noteText = recipe.getFryingNote();
        showUptake();
        loaded = state();
        setVisible(editable || isFried);
    }

    private void showUptake() {
        double grams = Food.fryingUptake(before.getValue(), after.getValue(), crumbs.getValue(), loss.getValue());
        Food food = oil.getValue();
        String energy = "";
        if (food != null) {
            try {
                Double kcal = foodService.getNutrients(food).get(Nutrient.ENERGY);
                energy = kcal == null ? "" : NutrientFormat.format(kcal * grams / 100.0, "kcal", loc.getLocale());
            } catch (Exception e) {
                energy = "";
            }
        }
        uptake.setText(before.getValue() == null || after.getValue() == null ? loc.getValue(NM_L.MSG_FRYING_WEIGH)
                : loc.getValue(NM_L.MSG_FRYING_UPTAKE).formatted(NutrientFormat.format(grams, "g", loc.getLocale()),
                energy));
        note.setText(noteText == null ? "" : noteText);
        note.setVisible(noteText != null && !noteText.isBlank());
    }

    /** The oil as the recipe's ingredient marked frying (its grams what the food took in), {@code null} when not fried. */
    public RecipeIngredient getRow() {
        if (!fried.getValue() || oil.getValue() == null) {
            return null;
        }
        double grams = Food.fryingUptake(before.getValue(), after.getValue(), crumbs.getValue(), loss.getValue());
        RecipeIngredient row = new RecipeIngredient();
        row.setFood(oil.getValue());
        row.setAmount(grams);
        row.setGrams(grams);
        row.setFrying(true);
        return row;
    }

    /** Sets the frying weights on the recipe before it is saved (cleared when it is not fried). */
    public void applyTo(Food recipe) {
        boolean on = getRow() != null;
        recipe.setFryingBefore(on ? before.getValue() : null);
        recipe.setFryingAfter(on ? after.getValue() : null);
        recipe.setFryingCrumbs(on ? crumbs.getValue() : null);
        recipe.setFryingLoss(on ? loss.getValue() : null);
        recipe.setFryingNote(on ? noteText : null);
    }

    /** Whether the user changed the frying since it was shown. */
    public boolean isChanged() {
        return !loaded.equals(state());
    }

    private String state() {
        return fried.getValue() + "|" + (oil.getValue() == null ? null : oil.getValue().getId()) + "|" + before.getValue()
                + "|" + after.getValue() + "|" + crumbs.getValue() + "|" + loss.getValue() + "|" + noteText;
    }

    private void openEstimate() {
        new FryingEstimateDialog(draft.get(), new DiaryAssistantService.FryingDraft(oil.getValue(), before.getValue(),
                after.getValue(), crumbs.getValue(), loss.getValue()), this::estimated).open();
    }

    /** The model's estimate: the crumbs, the loss and why. */
    private void estimated(DiaryAssistantService.FryingEstimate estimate) {
        if (estimate.crumbs() != null) {
            crumbs.setValue(estimate.crumbs());
        }
        if (estimate.loss() != null) {
            loss.setValue(estimate.loss());
        }
        noteText = estimate.reason();
        changed();
    }

    /** For tests: sets the frying as the user would. */
    public void setForTest(Food oilFood, Double oilBefore, Double oilAfter, Double crumbGrams, Double lossGrams) {
        fried.setValue(oilFood != null);
        oil.setValue(oilFood);
        before.setValue(oilBefore);
        after.setValue(oilAfter);
        crumbs.setValue(crumbGrams);
        loss.setValue(lossGrams);
        changed();
    }

    /** For tests: the text of what the food took in. */
    public String uptakeForTest() {
        return uptake.getText();
    }

    /** For tests: the crumbs field. */
    public Double crumbsForTest() {
        return crumbs.getValue();
    }

    /** For tests: opens the estimate as the button does. */
    public FryingEstimateDialog estimateForTest() {
        FryingEstimateDialog dialog = new FryingEstimateDialog(draft.get(), new DiaryAssistantService.FryingDraft(
                oil.getValue(), before.getValue(), after.getValue(), crumbs.getValue(), loss.getValue()), this::estimated);
        dialog.open();
        return dialog;
    }
}
