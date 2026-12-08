package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The nutrient targets (Settings → Nutrient targets): for each nutrient but energy (whose budget is the profile's) a
 * minimum, a maximum and the tolerable upper intake level, which the diary warns about when food and supplements pass
 * it. Shown all or only those set, filtered by name.
 */
@Configurable
@Extendable
public class TargetsSection {

    /** A nutrient's target as edited. */
    public static final class Line {
        private final Nutrient nutrient;
        private Double minimum;
        private Double maximum;
        private Double upperLimit;

        Line(Nutrient nutrient) {
            this.nutrient = nutrient;
        }

        public Nutrient getNutrient() {
            return nutrient;
        }

        public Double getMinimum() {
            return minimum;
        }

        public Double getMaximum() {
            return maximum;
        }

        public Double getUpperLimit() {
            return upperLimit;
        }

        boolean isSet() {
            return minimum != null || maximum != null || upperLimit != null;
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private NutrientTargetService targetService;

    private final Map<Nutrient, Line> lines = new EnumMap<>(Nutrient.class);
    private final Map<Nutrient, Line> saved = new EnumMap<>(Nutrient.class);
    private final Grid<Line> grid = new Grid<>();
    private final Checkbox onlySet = new Checkbox();
    private final TextField filter = new TextField();
    private Runnable onChange = () -> { };

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "tools", type = Div.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() {
        Span hint = new Span(loc.getValue(NM_L.MSG_TARGETS_HINT));
        hint.addClassName(NomdCssStyles.PROFILE_HINT);
        filter.setPlaceholder(loc.getValue(NM_L.LABEL_NUTRIENT));
        filter.setClearButtonVisible(true);
        filter.setValueChangeMode(ValueChangeMode.LAZY);
        filter.addValueChangeListener(e -> show());
        onlySet.setLabel(loc.getValue(NM_L.LABEL_ONLY_SET_TARGETS));
        onlySet.addValueChangeListener(e -> show());
        Div tools = new Div(filter, onlySet);
        tools.addClassName(NomdCssStyles.TARGETS_TOOLS);

        grid.addColumn(this::nameText).setHeader(loc.getValue(NM_L.LABEL_NUTRIENT)).setFlexGrow(1);
        grid.addComponentColumn(line -> field(line, line.minimum, value -> line.minimum = value))
                .setHeader(loc.getValue(NM_L.LABEL_MINIMUM)).setWidth("9em").setFlexGrow(0);
        grid.addComponentColumn(line -> field(line, line.maximum, value -> line.maximum = value))
                .setHeader(loc.getValue(NM_L.LABEL_MAXIMUM)).setWidth("9em").setFlexGrow(0);
        grid.addComponentColumn(line -> field(line, line.upperLimit, value -> line.upperLimit = value))
                .setHeader(loc.getValue(NM_L.LABEL_UPPER_LIMIT)).setWidth("9em").setFlexGrow(0);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.addClassName(NomdCssStyles.TARGETS_GRID);

        Div layout = new Div(new OwnNutrientsView().create(), hint, tools, grid);
        layout.addClassName(NomdCssStyles.TARGETS_SECTION);
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** The user's targets into the fields. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "targets", type = Map.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "line", type = TargetsSection.Line.class),
                    @APILocals(name = "target", type = NutrientTarget.class),
                    @APILocals(name = "copy", type = TargetsSection.Line.class)})
    public void load() throws Exception {
        Map<Nutrient, NutrientTarget> targets = targetService.findTargets();
        lines.clear();
        saved.clear();
        for (Nutrient nutrient : editable()) {
            Line line = new Line(nutrient);
            NutrientTarget target = targets.get(nutrient);
            if (target != null) {
                line.minimum = target.getMinimum();
                line.maximum = target.getMaximum();
                line.upperLimit = target.getUpperLimit();
            }
            lines.put(nutrient, line);
            Line copy = new Line(nutrient);
            copy.minimum = line.minimum;
            copy.maximum = line.maximum;
            copy.upperLimit = line.upperLimit;
            saved.put(nutrient, copy);
        }
        show();
    }

    /** Saves the targets changed since they were loaded. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "line", type = TargetsSection.Line.class),
                    @APILocals(name = "before", type = TargetsSection.Line.class)})
    public void apply() throws Exception {
        for (Line line : lines.values()) {
            Line before = saved.get(line.nutrient);
            if (before != null && Objects.equals(before.minimum, line.minimum)
                    && Objects.equals(before.maximum, line.maximum)
                    && Objects.equals(before.upperLimit, line.upperLimit)) {
                continue;
            }
            targetService.setTarget(line.nutrient, line.minimum, line.maximum, line.upperLimit);
        }
        load();
    }

    /** Every nutrient but energy, whose budget comes from the profile. */
    private static List<Nutrient> editable() {
        return Arrays.stream(Nutrient.values()).filter(nutrient -> nutrient != Nutrient.ENERGY).toList();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class)})
    private void show() {
        String text = filter.getValue() == null ? "" : filter.getValue().strip().toLowerCase(Locale.ROOT);
        grid.setItems(lines.values().stream()
                .filter(line -> !onlySet.getValue() || line.isSet())
                .filter(line -> text.isEmpty() || nameText(line).toLowerCase(Locale.ROOT).contains(text))
                .toList());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "line", type = TargetsSection.Line.class)})
    private String nameText(Line line) {
        return loc.getValue(line.nutrient.getLabel()) + " (" + line.nutrient.getUnit().getSymbol() + ")";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "line", type = TargetsSection.Line.class),
                    @APIParameter(name = "value", type = Double.class),
                    @APIParameter(name = "set", type = Consumer.class)},
            locals = {@APILocals(name = "field", type = FormulaField.class)})
    private Component field(Line line, Double value, Consumer<Double> set) {
        FormulaField field = new FormulaField();
        field.setValue(value);
        field.setMin(0);
        field.setClearButtonVisible(true);
        field.setWidthFull();
        field.addValueChangeListener(e -> {
            set.accept(e.getValue());
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        return field;
    }

    /** For tests: sets a nutrient's target in the fields. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class),
                    @APIParameter(name = "minimum", type = Double.class),
                    @APIParameter(name = "maximum", type = Double.class),
                    @APIParameter(name = "upperLimit", type = Double.class)},
            locals = {@APILocals(name = "line", type = TargetsSection.Line.class)})
    public void setForTest(Nutrient nutrient, Double minimum, Double maximum, Double upperLimit) {
        Line line = lines.get(nutrient);
        line.minimum = minimum;
        line.maximum = maximum;
        line.upperLimit = upperLimit;
    }

    /** For tests: the nutrients listed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Nutrient> shownForTest() {
        return grid.getGenericDataView().getItems().map(Line::getNutrient).toList();
    }

    /** For tests: shows only the targets set. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "only", type = boolean.class)})
    public void onlySetForTest(boolean only) {
        onlySet.setValue(only);
    }
}
