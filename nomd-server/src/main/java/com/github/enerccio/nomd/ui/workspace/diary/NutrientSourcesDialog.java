package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.TreeData;
import com.vaadin.flow.data.provider.hierarchy.TreeDataProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where a nutrient of the diary comes from: the foods eaten (of the whole day or of the rows selected), each with its
 * amount of the nutrient and its share of the total, the largest first. A recipe opens into its ingredients in the share
 * eaten (and a recipe in it into its own), an ingredient without a value for the nutrient shown as such; what the
 * recipe has that its ingredients do not account for (its values imported with it, an ingredient without a value) is a
 * line of its own. The foods eaten without a value for the nutrient are counted under the list.
 */
@Configurable(preConstruction = true)
@Extendable
public class NutrientSourcesDialog extends Dialog {

    /** Below this share of a recipe's amount, the rest beyond its ingredients is rounding, not shown. */
    private static final double REST_SHARE = 0.005;

    /** The largest amount first, those without a value last. */
    private static final Comparator<Source> LARGEST_FIRST = Comparator.comparing(Source::value,
            Comparator.nullsLast(Comparator.<Double>reverseOrder()));

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    private final Nutrient nutrient;
    private final List<DiaryTable.Row> rows;
    private final TreeGrid<Source> grid = new TreeGrid<>();
    private final Span unknown = new Span();
    private final List<Source> top = new ArrayList<>();
    private InputUnit unit;
    private double total;

    /**
     * A line of the dialog: a food eaten (an entry or an ingredient) with its amount of the nutrient (stored unit;
     * {@code null} for an ingredient without a value), or the rest of a recipe's amount that its ingredients do not
     * account for ({@code row} {@code null}).
     */
    public record Source(String name, String amount, Double value, DiaryTable.Row row, List<Source> children) {
    }

    /**
     * @param rows the rows whose foods are listed: the day's roots, or the rows selected (none under another one)
     * @param basis what they are ("Whole day", a food's name), in the title
     */
    public NutrientSourcesDialog(Nutrient nutrient, List<DiaryTable.Row> rows, String basis) {
        this.nutrient = nutrient;
        this.rows = rows;
        create(basis);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "basis", type = String.class)},
            locals = {@APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "data", type = TreeData.class),
                    @APILocals(name = "source", type = NutrientSourcesDialog.Source.class),
                    @APILocals(name = "totalLine", type = Div.class),
                    @APILocals(name = "empty", type = Span.class),
                    @APILocals(name = "close", type = Button.class)})
    private void create(String basis) {
        setHeaderTitle(loc.getValue(nutrient.getLabel()) + " · " + basis);
        addClassName(NomdCssStyles.NUTRIENT_SOURCES_DIALOG);
        UserSetting setting = null;
        try {
            setting = settingService.getOrCreate(UserSetting.class);
        } catch (Exception e) {
            // the unit stored
        }
        unit = InputUnit.findShown(nutrient.getCode(), nutrient.getUnit(),
                setting == null ? null : setting.getInputUnit(nutrient.getCode()));
        int unknownFoods = 0;
        for (DiaryTable.Row row : rows) {
            unknownFoods += collect(row);
        }
        top.sort(LARGEST_FIRST);
        total = top.stream().mapToDouble(Source::value).sum();

        grid.addHierarchyColumn(Source::name).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1)
                .setResizable(true).setSortable(false);
        grid.addColumn(Source::amount).setHeader(loc.getValue(NM_L.LABEL_AMOUNT)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(source -> source.value() == null ? "—" : value(source.value())).setHeader(loc.getValue(nutrient.getLabel()))
                .setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
        grid.addColumn(source -> source.value() == null ? "" : share(source.value())).setHeader(loc.getValue(NM_L.LABEL_SHARE_OF_TOTAL))
                .setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
        TreeData<Source> data = new TreeData<>();
        for (Source source : top) {
            add(data, null, source);
        }
        grid.setDataProvider(new TreeDataProvider<>(data));

        Div totalLine = new Div(new Span(loc.getValue(NM_L.LABEL_TOTAL)), new Span(value(total)));
        totalLine.addClassName(NomdCssStyles.NUTRIENT_SOURCES_TOTAL);
        unknown.addClassName(NomdCssStyles.DASHBOARD_HINT);
        unknown.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_FOODS_WITHOUT_VALUE), unknownFoods));
        unknown.setVisible(unknownFoods > 0);
        Span empty = new Span(loc.getValue(NM_L.MSG_NO_SOURCES));
        empty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        empty.setVisible(top.isEmpty());
        grid.setVisible(!top.isEmpty());
        add(grid, empty, totalLine, unknown);
        Button close = new Button(loc.getValue(L.LABEL_CLOSE), e -> close());
        getFooter().add(close);
    }

    /**
     * Gathers the foods eaten under the row (an entry is one; a group, a group of foods or a supplement stack holds
     * them) into {@link #top}; returns how many have no value for the nutrient.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = int.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "value", type = Double.class),
                    @APILocals(name = "child", type = DiaryTable.Row.class)})
    private int collect(DiaryTable.Row row) {
        if (row.getKind() == DiaryTable.Kind.ENTRY || row.getKind() == DiaryTable.Kind.INGREDIENT) {
            Double value = row.getValues().get(nutrient);
            if (value == null) {
                return 1;
            }
            if (value > 0) {
                top.add(source(row));
            }
            return 0;
        }
        int missing = 0;
        for (DiaryTable.Row child : row.getChildren()) {
            missing += collect(child);
        }
        return missing;
    }

    /** The row's line, with its ingredients that have some of the nutrient and the rest of the recipe beyond them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = NutrientSourcesDialog.Source.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class)},
            locals = {@APILocals(name = "children", type = List.class),
                    @APILocals(name = "child", type = DiaryTable.Row.class),
                    @APILocals(name = "amount", type = Double.class)})
    private Source source(DiaryTable.Row row) {
        double value = row.getValues().getOrDefault(nutrient, 0.0);
        List<Source> children = new ArrayList<>();
        double fromIngredients = 0;
        boolean ingredients = false;
        for (DiaryTable.Row child : row.getChildren()) {
            if (child.getKind() != DiaryTable.Kind.INGREDIENT) {
                continue;
            }
            ingredients = true;
            Double amount = child.getValues().get(nutrient);
            if (amount == null) {
                children.add(new Source(child.getName(), child.getAmountText() == null ? "" : child.getAmountText(),
                        null, child, List.of()));
            } else {
                fromIngredients += amount;
                if (amount > 0) {
                    children.add(source(child));
                }
            }
        }
        children.sort(LARGEST_FIRST);
        double rest = value - fromIngredients;
        if (ingredients && Math.abs(rest) > Math.max(REST_SHARE * Math.abs(value), 1e-9)) {
            children.add(new Source(loc.getValue(NM_L.LABEL_NOT_ACCOUNTED_FOR), "", rest, null, List.of()));
        }
        return new Source(row.getName(), row.getAmountText() == null ? "" : row.getAmountText(), value, row,
                children);
    }

    private static void add(TreeData<Source> data, Source parent, Source source) {
        data.addItem(parent, source);
        for (Source child : source.children()) {
            add(data, source, child);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "amount", type = double.class)})
    private String value(double amount) {
        return NutrientFormat.format(unit.fromStored(amount), unit.symbol(), loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "amount", type = double.class)})
    private String share(double amount) {
        if (total <= 0) {
            return "";
        }
        return String.format(loc.getLocale(), "%.1f %%", amount / total * 100);
    }

    /** For tests: the foods listed, the largest first. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Source> sourcesForTest() {
        return top;
    }

    /** For tests: the total. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = double.class))
    public double totalForTest() {
        return total;
    }

    /** For tests: what the line under the list says, {@code null} when it is hidden. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String unknownForTest() {
        return unknown.isVisible() ? unknown.getText() : null;
    }
}
