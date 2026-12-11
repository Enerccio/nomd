package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.nomd.domain.collections.WeightUnit;
import com.github.enerccio.nomd.domain.energy.WeightTrend;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.RingChart;
import com.github.enerccio.nomd.ui.components.stats.LineChart;
import com.github.enerccio.nomd.ui.components.stats.RangeSelector;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The weight trend of the statistics: the trend today, the change per week, the energy the user really spends (from
 * the trend and the finished days) next to the one the equation gives, the readings and their trend over a range of
 * days, and the weeks of the range, the latest first.
 */
@Configurable(preConstruction = true)
@Extendable
public class WeightTrendCard extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private EnergyProfileService energyProfileService;

    private final RangeSelector range;
    private final Div summary = new Div();
    private final Paragraph advice = new Paragraph();
    private final ChartJs chart = new ChartJs();
    private final Span empty = new Span();
    private final Grid<WeightTrend.Week> weeks = new Grid<>();
    private WeightTrend.Result result;
    private WeightUnit unit = WeightUnit.KG;

    public WeightTrendCard(RangeSelector range) {
        this.range = range;
        addClassName(NomdCssStyles.STAT_CARD);
        Span heading = new Span(loc.getValue(NM_L.LABEL_WEIGHT_TREND));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div header = new Div(heading, range);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_WEIGHT_TREND_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        summary.addClassName(NomdCssStyles.TREND_SUMMARY);
        advice.addClassName(NomdCssStyles.DASHBOARD_HINT);
        chart.addClassName(NomdCssStyles.STAT_CHART);
        chart.setHeight("320px");
        empty.setText(loc.getValue(NM_L.MSG_NO_WEIGHT_TREND));
        empty.addClassName(NomdCssStyles.STAT_EMPTY);
        weeks.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        weeks.addClassName(NomdCssStyles.TREND_WEEKS);
        weeks.setAllRowsVisible(true);
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
        weeks.addColumn(week -> format.format(week.start())).setHeader(loc.getValue(NM_L.LABEL_WEEK_OF))
                .setAutoWidth(true).setFlexGrow(0);
        weeks.addColumn(week -> week.finishedDays() + " / 7").setHeader(loc.getValue(NM_L.LABEL_FINISHED_DAYS))
                .setAutoWidth(true);
        weeks.addColumn(week -> kcal(week.averageEaten())).setHeader(loc.getValue(NM_L.LABEL_AVERAGE_EATEN))
                .setAutoWidth(true);
        weeks.addColumn(week -> weight(week.trend(), false)).setHeader(loc.getValue(NM_L.LABEL_TREND))
                .setAutoWidth(true);
        weeks.addColumn(week -> weight(week.change(), true)).setHeader(loc.getValue(NM_L.LABEL_CHANGE))
                .setAutoWidth(true);
        weeks.addColumn(week -> week.estimate() == null ? "–" : kcal(week.estimate().dailyEnergy()))
                .setHeader(loc.getValue(NM_L.LABEL_REAL_DAILY_ENERGY)).setAutoWidth(true);
        add(header, hint, summary, advice, chart, empty, weeks);
    }

    /** Shows the analysis, the weights in the unit, over the range picked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "result", type = WeightTrend.Result.class),
                    @APIParameter(name = "unit", type = WeightUnit.class)})
    public void show(WeightTrend.Result result, WeightUnit unit) throws Exception {
        this.result = result;
        this.unit = unit == null ? WeightUnit.KG : unit;
        showSummary();
        showRange();
    }

    /** The tiles: the trend, the change per week, the real daily energy, the equation's; then what the limit does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "profile", type = EnergyProfileService.Profile.class),
                    @APILocals(name = "estimate", type = WeightTrend.Estimate.class),
                    @APILocals(name = "format", type = DateTimeFormatter.class),
                    @APILocals(name = "change", type = Double.class)})
    protected void showSummary() throws Exception {
        summary.removeAll();
        EnergyProfileService.Profile profile = energyProfileService.profile();
        WeightTrend.Estimate estimate = result.estimate();
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
        summary.add(tile(NM_L.LABEL_TREND, weight(result.trend(), false), result.lastReading() == null ? null
                : loc.getValue(NM_L.MSG_LAST_WEIGH_IN).formatted(format.format(result.lastReading()))));
        summary.add(tile(NM_L.LABEL_CHANGE_PER_WEEK, weight(result.weeklyChange(), true),
                result.weeklyChange() == null ? loc.getValue(NM_L.MSG_TREND_TOO_SHORT) : null));
        summary.add(tile(NM_L.LABEL_REAL_DAILY_ENERGY, estimate == null ? "–" : kcal(estimate.dailyEnergy()),
                estimate == null ? loc.getValue(NM_L.MSG_ENERGY_ESTIMATE_NEEDS).formatted(WeightTrend.MIN_FINISHED_DAYS,
                        WeightTrend.WINDOW_DAYS)
                        : loc.getValue(NM_L.MSG_ENERGY_ESTIMATE_FROM).formatted(estimate.finishedDays(),
                        format.format(estimate.from()), format.format(estimate.to()), kcal(estimate.averageEaten()))));
        summary.add(tile(NM_L.LABEL_EQUATION_DAILY_ENERGY, profile.dailyEnergy() == null ? "–"
                : kcal(profile.dailyEnergy()), null));
        Double change = profile.limit() == null ? null : result.weeklyChangeEating(profile.limit());
        advice.setVisible(change != null);
        if (change != null) {
            advice.setText(loc.getValue(NM_L.MSG_LIMIT_BY_TREND).formatted(kcal(profile.limit()), weight(change, true)));
        }
    }

    /** A tile: what it is, its value and a line under it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "value", type = String.class),
                    @APIParameter(name = "note", type = String.class)},
            locals = {@APILocals(name = "name", type = Span.class),
                    @APILocals(name = "shown", type = Span.class),
                    @APILocals(name = "tile", type = Div.class),
                    @APILocals(name = "line", type = Span.class)})
    protected Div tile(NM_L label, String value, String note) {
        Span name = new Span(loc.getValue(label));
        name.addClassName(NomdCssStyles.TREND_TILE_NAME);
        Span shown = new Span(value);
        shown.addClassName(NomdCssStyles.TREND_TILE_VALUE);
        Div tile = new Div(name, shown);
        tile.addClassName(NomdCssStyles.TREND_TILE);
        if (note != null) {
            Span line = new Span(note);
            line.addClassName(NomdCssStyles.TREND_TILE_NOTE);
            tile.add(line);
        }
        return tile;
    }

    /** The readings and the trend over the range, and the weeks that end in it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "from", type = LocalDate.class),
                    @APILocals(name = "to", type = LocalDate.class),
                    @APILocals(name = "readings", type = Map.class),
                    @APILocals(name = "trend", type = Map.class),
                    @APILocals(name = "point", type = WeightTrend.Point.class),
                    @APILocals(name = "symbol", type = String.class),
                    @APILocals(name = "line", type = LineChart.class),
                    @APILocals(name = "shown", type = List.class)})
    public void showRange() {
        if (result == null) {
            return;
        }
        LocalDate from = range.getFrom();
        LocalDate to = range.getTo();
        Map<LocalDate, Double> readings = new TreeMap<>();
        Map<LocalDate, Double> trend = new TreeMap<>();
        for (WeightTrend.Point point : result.points()) {
            if (!point.day().isBefore(from) && !point.day().isAfter(to)) {
                if (point.reading() != null) {
                    readings.put(point.day(), unit.fromKilograms(point.reading()));
                }
                trend.put(point.day(), unit.fromKilograms(point.trend()));
            }
        }
        String symbol = loc.getValue(unit.getLabel());
        LineChart line = new LineChart(from, to, loc.getLocale())
                .addPoints(loc.getValue(NM_L.LABEL_WEIGH_INS), symbol, RingChart.Color.SERIES_1.getFill(), readings)
                .addFine(loc.getValue(NM_L.LABEL_TREND), symbol, RingChart.Color.SERIES_3.getFill(), trend);
        boolean data = !readings.isEmpty();
        chart.setVisible(data);
        empty.setVisible(!data);
        if (data) {
            chart.setChartConfig(line.toJson());
        }
        List<WeightTrend.Week> shown = result.weeks().stream()
                .filter(week -> !week.start().plusDays(6).isBefore(from) && !week.start().isAfter(to)).toList();
        weeks.setItems(shown);
        weeks.setVisible(!shown.isEmpty());
    }

    /** A weight in the unit, one decimal; with its sign and two decimals for a change. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "kg", type = Double.class),
                    @APIParameter(name = "change", type = boolean.class)},
            locals = {@APILocals(name = "format", type = NumberFormat.class),
                    @APILocals(name = "text", type = String.class)})
    protected String weight(Double kg, boolean change) {
        if (kg == null) {
            return "–";
        }
        NumberFormat format = NumberFormat.getNumberInstance(loc.getLocale());
        format.setMinimumFractionDigits(change ? 2 : 1);
        format.setMaximumFractionDigits(change ? 2 : 1);
        double value = unit.fromKilograms(kg);
        String text = format.format(value) + " " + loc.getValue(unit.getLabel());
        return change && value > 0.005 ? "+" + text : text;
    }

    /** Whole kcal with grouping. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = Double.class)},
            locals = {@APILocals(name = "format", type = NumberFormat.class)})
    protected String kcal(Double value) {
        if (value == null) {
            return "–";
        }
        NumberFormat format = NumberFormat.getIntegerInstance(loc.getLocale());
        return format.format(Math.round(value)) + " kcal";
    }

    /** For tests: the tiles and the weeks. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class))
    public Div getSummary() {
        return summary;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Grid.class))
    public Grid<WeightTrend.Week> getWeeks() {
        return weeks;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Paragraph.class))
    public Paragraph getAdvice() {
        return advice;
    }
}
