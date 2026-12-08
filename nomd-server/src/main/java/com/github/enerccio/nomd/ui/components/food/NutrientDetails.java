package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Map;
import java.util.Set;

/**
 * The nutrients a label does not show, collapsible: collapsed it lists those the food has a value of, expanded all of
 * them (in catalog order, parts indented under their whole). Editable, each is a field; the values are kept per
 * 100 g (per unit) in the map given.
 */
@Configurable
@Extendable
public class NutrientDetails extends Div {

    @Autowired
    private Localization loc;

    private final boolean editable;
    private final Map<Nutrient, Double> values;
    private final Button toggle = new Button();
    private final Span basisSpan = new Span();
    private final Div items = new Div();
    private boolean expanded;
    private Set<Nutrient> excluded = Set.of();
    private double factor = 1;
    private Runnable onChange = () -> { };

    /** @param values the food's values per 100 g (per unit); changed as the user types when editable */
    public NutrientDetails(boolean editable, Map<Nutrient, Double> values) {
        this.editable = editable;
        this.values = values;
        addClassName(NomdCssStyles.NUTRIENT_DETAILS);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = NutrientDetails.class),
            locals = {@APILocals(name = "header", type = Div.class)})
    public NutrientDetails create() {
        toggle.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        toggle.addClassName(NomdCssStyles.NUTRIENT_DETAILS_TOGGLE);
        toggle.addClickListener(e -> {
            expanded = !expanded;
            render();
        });
        basisSpan.addClassName(NomdCssStyles.NUTRIENT_DETAILS_BASIS);
        Div header = new Div(toggle, basisSpan);
        header.addClassName(NomdCssStyles.NUTRIENT_DETAILS_HEADER);
        items.addClassName(NomdCssStyles.NUTRIENT_DETAILS_ITEMS);
        add(header, items);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /**
     * Shows the nutrients.
     *
     * @param excluded those the label shows
     * @param factor   what the values are multiplied by for the basis
     * @param basis    what they are per ("per 100 g")
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "excluded", type = Set.class),
                    @APIParameter(name = "factor", type = double.class),
                    @APIParameter(name = "basis", type = String.class)})
    public void show(Set<Nutrient> excluded, double factor, String basis) {
        this.excluded = excluded;
        this.factor = factor;
        basisSpan.setText(basis);
        render();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "none", type = Span.class)})
    private void render() {
        items.removeAll();
        int defined = 0;
        for (Nutrient nutrient : Nutrient.values()) {
            if (excluded.contains(nutrient)) {
                continue;
            }
            boolean known = values.get(nutrient) != null;
            if (known) {
                defined++;
            }
            if (expanded || known) {
                items.add(editable ? field(nutrient) : line(nutrient));
            }
        }
        toggle.setIcon((expanded ? VaadinIcon.CHEVRON_DOWN : VaadinIcon.CHEVRON_RIGHT).create());
        toggle.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OTHER_NUTRIENTS), defined));
        if (items.getComponentCount() == 0) {
            Span none = new Span(loc.getValue(NM_L.MSG_NO_OTHER_NUTRIENTS));
            none.addClassName(NomdCssStyles.NUTRIENT_DETAILS_NONE);
            items.add(none);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "name", type = Span.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "value", type = Span.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div line(Nutrient nutrient) {
        Span name = new Span(loc.getValue(nutrient.getLabel()));
        name.addClassName(NomdCssStyles.NUTRITION_LABEL_NAME);
        Double amount = values.get(nutrient);
        Span value = new Span(NutrientFormat.format(amount == null ? null : amount * factor,
                nutrient.getUnit().getSymbol(), loc.getLocale()));
        value.addClassName(NomdCssStyles.NUTRITION_LABEL_VALUE);
        Div line = new Div(name, value);
        line.addClassNames(NomdCssStyles.NUTRIENT_DETAILS_LINE, NomdCssStyles.NUTRITION_LABEL_INDENT + depth(nutrient));
        return line;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "field", type = FormulaField.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div field(Nutrient nutrient) {
        FormulaField field = new FormulaField();
        field.addThemeName("small");
        field.setMin(0);
        field.setSuffixComponent(new Span(nutrient.getUnit().getSymbol()));
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.addClassName(NomdCssStyles.NUTRIENT_DETAILS_FIELD);
        Double amount = values.get(nutrient);
        field.setValue(amount == null ? null : NutrientFormat.round(amount * factor));
        field.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            if (e.getValue() == null) {
                values.remove(nutrient);
            } else {
                values.put(nutrient, e.getValue() / factor);
            }
            onChange.run();
        });
        Span name = new Span(loc.getValue(nutrient.getLabel()));
        name.addClassName(NomdCssStyles.NUTRITION_LABEL_NAME);
        Div line = new Div(name, field);
        line.addClassNames(NomdCssStyles.NUTRIENT_DETAILS_LINE, NomdCssStyles.NUTRITION_LABEL_INDENT + depth(nutrient));
        return line;
    }

    private static int depth(Nutrient nutrient) {
        int depth = 0;
        for (Nutrient p = nutrient.getParent(); p != null && depth < 2; p = p.getParent()) {
            depth++;
        }
        return depth;
    }
}
