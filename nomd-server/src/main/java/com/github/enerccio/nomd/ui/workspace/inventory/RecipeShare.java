package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;

/** How much of a recipe is cooked: a number of the whole recipe, or of one of its portions; half, one and two at a click. */
@Configurable(preConstruction = true)
class RecipeShare extends Div {

    /** The item of the whole recipe. */
    private static final String WHOLE = "";

    @Autowired
    private Localization loc;

    @Autowired
    private CookingService cookingService;

    private final FormulaField amount = new FormulaField();
    private final Select<String> of = new Select<>();
    private final Runnable onChange;
    private Food recipe;
    private boolean loading;

    RecipeShare(Food recipe, Runnable onChange) {
        this.onChange = onChange;
        addClassName(NomdCssStyles.COOKING_SHARE);
        amount.setLabel(loc.getValue(NM_L.LABEL_HOW_MUCH_COOKED));
        amount.setMin(0);
        amount.addClassName(NomdCssStyles.STOCK_AMOUNT);
        amount.setValue(1.0);
        amount.addValueChangeListener(e -> changed());
        of.setAriaLabel(loc.getValue(NM_L.LABEL_HOW_MUCH_COOKED));
        of.addValueChangeListener(e -> changed());
        add(amount, of, quick("½", 0.5), quick("1", 1), quick("2", 2));
        setRecipe(recipe);
    }

    private Button quick(String text, double value) {
        Button button = new Button(text, e -> set(value, null));
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        String label = StockTexts.share(loc, value, null);
        button.setAriaLabel(label);
        button.setTooltipText(label);
        return button;
    }

    /** The recipe as it is now: its portions may have changed. */
    void setRecipe(Food recipe) {
        this.recipe = recipe;
        String before = of.getValue();
        List<Portion> portions = cookingService.portions(recipe);
        List<String> items = new ArrayList<>();
        items.add(WHOLE);
        portions.forEach(portion -> items.add(portion.key()));
        loading = true;
        try {
            of.setItemLabelGenerator(key -> portions.stream().filter(portion -> portion.key().equals(key)).findFirst()
                    .map(Portion::name).orElse(loc.getValue(NM_L.LABEL_WHOLE_RECIPE)));
            of.setItems(items);
            of.setValue(before != null && items.contains(before) ? before : WHOLE);
        } finally {
            loading = false;
        }
    }

    void set(Double value, String portion) {
        loading = true;
        try {
            amount.setValue(value);
            of.setValue(portion == null ? WHOLE : portion);
        } finally {
            loading = false;
        }
        changed();
    }

    private void changed() {
        if (!loading) {
            onChange.run();
        }
    }

    Double getAmount() {
        return amount.getValue();
    }

    /** The portion's key, {@code null} for the whole recipe. */
    String getPortion() {
        return of.getValue() == null || WHOLE.equals(of.getValue()) ? null : of.getValue();
    }

    /** How much of the whole recipe, {@code null} when it is no amount to cook. */
    Double share() {
        if (amount.getValue() == null) {
            return null;
        }
        try {
            return cookingService.share(recipe, amount.getValue(), getPortion());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    void setInvalid(boolean invalid) {
        amount.setInvalid(invalid);
    }
}
