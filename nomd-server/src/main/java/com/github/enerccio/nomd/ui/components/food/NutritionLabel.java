package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelRow;
import com.github.enerccio.nomd.domain.label.LabelStyle;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A food's nutrition label, read only, drawn as the label template says: the US "Nutrition Facts" box or the European
 * table with kJ and kcal. Used by the food view and by anything else that shows a food's values (recipes).
 */
@Configurable
@Extendable
public class NutritionLabel extends Div {

    @Autowired
    private Localization loc;

    /** Opens where a nutrient comes from (double-click on its line), {@code null} when the lines do not open. */
    private Consumer<Nutrient> onOpen;

    public NutritionLabel() {
        addClassName(NomdCssStyles.NUTRITION_LABEL);
    }

    /**
     * Makes the lines of nutrients open where the nutrient comes from on a double-click (salt opens sodium), as the
     * other nutrients' lines do; takes effect at the next {@link #show}.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpen", type = Consumer.class)})
    public void setOnOpen(Consumer<Nutrient> onOpen) {
        this.onOpen = onOpen;
    }

    /**
     * Draws the label.
     *
     * @param values per 100 g (per unit)
     * @param factor what they are multiplied by for the basis (1, or a portion's grams / 100)
     * @param basis  what the values are per ("per 100 g", "per 1 piece (50 g)")
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "template", type = LabelTemplate.class),
                    @APIParameter(name = "values", type = Map.class),
                    @APIParameter(name = "factor", type = double.class),
                    @APIParameter(name = "basis", type = String.class)},
            locals = {@APILocals(name = "title", type = Div.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "row", type = LabelRow.class),
                    @APILocals(name = "line", type = Div.class)})
    public void show(LabelTemplate template, Map<Nutrient, Double> values, double factor, String basis) {
        removeAll();
        boolean usa = template.style() == LabelStyle.USA;
        removeClassNames(NomdCssStyles.NUTRITION_LABEL_USA, NomdCssStyles.NUTRITION_LABEL_EUROPE);
        addClassName(usa ? NomdCssStyles.NUTRITION_LABEL_USA : NomdCssStyles.NUTRITION_LABEL_EUROPE);
        if (usa) {
            Div title = new Div(loc.getValue(NM_L.LABEL_NUTRITION_FACTS));
            title.addClassName(NomdCssStyles.NUTRITION_LABEL_TITLE);
            Div header = new Div(basis);
            header.addClassName(NomdCssStyles.NUTRITION_LABEL_BASIS);
            add(title, header);
        } else {
            Div header = line(loc.getValue(NM_L.LABEL_NUTRITION_DECLARATION), basis, 0);
            header.addClassName(NomdCssStyles.NUTRITION_LABEL_HEADER);
            add(header);
        }
        for (LabelRow row : template.rows()) {
            Div line;
            if (Nutrient.ENERGY.getCode().equals(row.item())) {
                line = energyLine(values, factor, usa);
            } else {
                line = line(name(row, usa), value(row.item(), values, factor, usa), row.indent());
            }
            opens(line, row.item());
            add(line);
        }
    }

    /** A line of a nutrient opens where it comes from, when the label's lines open. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "line", type = Div.class),
                    @APIParameter(name = "item", type = String.class)},
            locals = {@APILocals(name = "nutrient", type = Nutrient.class)})
    private void opens(Div line, String item) {
        Nutrient nutrient = LabelItems.SALT.equals(item) ? Nutrient.SODIUM : Nutrient.ofCode(item);
        if (onOpen == null || nutrient == null) {
            return;
        }
        line.addClassName(NomdCssStyles.NUTRIENT_DETAILS_OPENS);
        line.getElement().setAttribute("title", loc.getValue(NM_L.MSG_NUTRIENT_SOURCES_HINT));
        line.addClickListener(e -> {
            if (e.getClickCount() == 2) {
                onOpen.accept(nutrient);
            }
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "values", type = Map.class),
                    @APIParameter(name = "factor", type = double.class),
                    @APIParameter(name = "usa", type = boolean.class)},
            locals = {@APILocals(name = "kcal", type = Double.class),
                    @APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div energyLine(Map<Nutrient, Double> values, double factor, boolean usa) {
        Double kcal = LabelItems.value(Nutrient.ENERGY.getCode(), values, factor);
        Locale locale = loc.getLocale();
        String text;
        if (kcal == null) {
            text = "–";
        } else if (usa) {
            text = String.valueOf(Math.round(kcal));
        } else {
            text = Math.round(kcal * LabelItems.KJ_PER_KCAL) + " kJ / " + Math.round(kcal) + " kcal";
        }
        Div line = line(loc.getValue(usa ? NM_L.LABEL_CALORIES : NM_L.LABEL_ENERGY), text, 0);
        line.addClassName(NomdCssStyles.NUTRITION_LABEL_ENERGY);
        return line;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "row", type = LabelRow.class),
                    @APIParameter(name = "usa", type = boolean.class)},
            locals = {@APILocals(name = "name", type = String.class)})
    private String name(LabelRow row, boolean usa) {
        String name = NutrientFormat.itemName(loc, row.item());
        if (!usa && row.indent() > 0) {
            return String.format(loc.getLocale(), loc.getValue(NM_L.MSG_LABEL_OF_WHICH), name.toLowerCase(loc.getLocale()));
        }
        return name;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "item", type = String.class),
                    @APIParameter(name = "values", type = Map.class),
                    @APIParameter(name = "factor", type = double.class),
                    @APIParameter(name = "usa", type = boolean.class)},
            locals = {@APILocals(name = "value", type = Double.class)})
    private String value(String item, Map<Nutrient, Double> values, double factor, boolean usa) {
        // a European label's carbohydrates are without fiber; nomd's are the total (Carbs)
        Double value = !usa && Nutrient.CARBS.getCode().equals(item)
                ? (Carbs.available(values) == null ? null : Carbs.available(values) * factor)
                : LabelItems.value(item, values, factor);
        return NutrientFormat.format(value, LabelItems.unitOf(item), loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "value", type = String.class),
                    @APIParameter(name = "indent", type = int.class)},
            locals = {@APILocals(name = "nameSpan", type = Span.class),
                    @APILocals(name = "valueSpan", type = Span.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div line(String name, String value, int indent) {
        Span nameSpan = new Span(name);
        nameSpan.addClassName(NomdCssStyles.NUTRITION_LABEL_NAME);
        Span valueSpan = new Span(value);
        valueSpan.addClassName(NomdCssStyles.NUTRITION_LABEL_VALUE);
        Div line = new Div(nameSpan, valueSpan);
        line.addClassNames(NomdCssStyles.NUTRITION_LABEL_LINE, NomdCssStyles.NUTRITION_LABEL_INDENT + indent);
        return line;
    }
}
