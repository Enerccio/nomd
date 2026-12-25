package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.ui.workspace.PartTabs;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.RingChart;
import com.github.enerccio.nomd.ui.components.stats.LineChart;
import com.github.enerccio.nomd.ui.components.stats.RangeSelector;
import com.github.enerccio.nomd.ui.components.stats.StatRange;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.diary.BiometricNames;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The statistics in two tabs. Graphs: the diary over a range of days, the energy eaten by macronutrient (stacked), a
 * measurement, and a general graph of whatever the user picks (energy eaten, net, burned, measurements, any nutrient),
 * an axis per unit. Reviews: the language model's reviews of weeks, months or ranges of days ({@link ReviewsPanel}).
 */
@Configurable
@Extendable
public class StatisticsPart implements WorkspaceComponent {

    /** The macronutrients of the energy graph with their kcal per gram, from the bottom of the stack. */
    private static final Map<Nutrient, Double> MACRO_KCAL = new LinkedHashMap<>();

    static {
        MACRO_KCAL.put(Nutrient.PROTEIN, 4.0);
        MACRO_KCAL.put(Nutrient.CARBS, 4.0);
        MACRO_KCAL.put(Nutrient.FAT, 9.0);
        MACRO_KCAL.put(Nutrient.ALCOHOL, 7.0);
    }

    private static final Map<Nutrient, RingChart.Color> MACRO_COLORS = Map.of(Nutrient.PROTEIN, RingChart.Color.SERIES_3,
            Nutrient.CARBS, RingChart.Color.SERIES_1, Nutrient.FAT, RingChart.Color.SERIES_7,
            Nutrient.ALCOHOL, RingChart.Color.SERIES_4);

    private static final String ENERGY_EATEN = "energy-eaten";
    private static final String ENERGY_NET = "energy-net";
    private static final String BURNED = "burned";
    private static final String METRIC = "metric:";
    private static final String NUTRIENT = "nutrient:";

    /** Something the general graph can plot: its key, name and unit. */
    public record Plot(String key, String name, String unit) {
    }

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private StockService stockService;

    private final Workspace workspace;
    private final ChartJs energyChart = new ChartJs();
    private final Span energyEmpty = new Span();
    private final ComboBox<String> metric = new ComboBox<>();
    private final ChartJs metricChart = new ChartJs();
    private final Span metricEmpty = new Span();
    private final MultiSelectComboBox<Plot> plotted = new MultiSelectComboBox<>();
    private final ChartJs generalChart = new ChartJs();
    private final Span generalEmpty = new Span();
    private WeightTrendCard trendCard;
    private RangeSelector energyRange;
    private RangeSelector metricRange;
    private RangeSelector generalRange;
    private RangeSelector thrownRange;
    private final Div thrown = new Div();
    private final Span thrownSum = new Span();
    private LocalDate today;
    private LocalDate firstDay;
    private boolean loading;
    private List<Plot> allPlots = List.of();
    private Div graphs;
    private ReviewsPanel reviews;
    private Tabs tabs;
    private PartTabs partTabs;
    private Tab reviewsTab;
    private Tab nutrientsTab;
    private NutrientGapsPanel nutrients;

    public StatisticsPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = Div.class)})
    @Override
    public Component create() throws Exception {
        graphs = createGraphs();
        reviews = new ReviewsPanel();
        reviews.setVisible(false);
        nutrients = new NutrientGapsPanel();
        nutrients.addClassName(CssStyles.OVERFLOW_AUTO);
        nutrients.setVisible(false);
        reviewsTab = new Tab(loc.getValue(NM_L.LABEL_REVIEWS));
        nutrientsTab = new Tab(loc.getValue(NM_L.LABEL_NUTRIENTS));
        tabs = new Tabs(new Tab(loc.getValue(NM_L.LABEL_GRAPHS)), nutrientsTab, reviewsTab);
        tabs.addSelectedChangeListener(e -> {
            graphs.setVisible(e.getSelectedTab() != reviewsTab && e.getSelectedTab() != nutrientsTab);
            reviews.setVisible(e.getSelectedTab() == reviewsTab);
            nutrients.setVisible(e.getSelectedTab() == nutrientsTab);
            showSelected();
            PageHistory.changed(PageHistory.Change.OPEN);
        });
        partTabs = new PartTabs(List.of("graphs", "nutrients", "reviews"), tabs::getSelectedIndex, tabs::setSelectedIndex);
        // the graphs are drawn when the tab is opened; each panel scrolls by itself under the tabs
        Div layout = new Div(tabs, graphs, nutrients, reviews);
        layout.addClassName(NomdCssStyles.STATISTICS_TABS);
        return layout;
    }

    /** Shows what the tab selected shows when it is not the graphs: the reviews or the nutrients. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    protected void showSelected() {
        if (tabs.getSelectedTab() == reviewsTab) {
            showReviews();
        } else if (tabs.getSelectedTab() == nutrientsTab && today != null) {
            nutrients.load(today);
        }
    }

    /** Shows the reviews, the latest in full. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    protected void showReviews() {
        try {
            reviews.load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The graphs' tab. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            locals = {@APILocals(name = "layout", type = Div.class),
                    @APILocals(name = "trendRange", type = RangeSelector.class)})
    protected Div createGraphs() {
        Div layout = new Div();
        layout.addClassNames(NomdCssStyles.STATISTICS_PART, CssStyles.OVERFLOW_AUTO);
        energyRange = range();
        energyRange.setOnChange(this::showEnergy);
        metricRange = range();
        metricRange.setOnChange(this::showMetric);
        generalRange = range();
        generalRange.setOnChange(this::showGeneral);
        RangeSelector trendRange = new RangeSelector(loc, List.of(StatRange.THIS_MONTH, StatRange.LAST_TWO_MONTHS,
                StatRange.LAST_THREE_MONTHS, StatRange.LAST_YEAR, StatRange.ALL, StatRange.CUSTOM),
                StatRange.LAST_THREE_MONTHS, () -> today, () -> firstDay);
        trendCard = new WeightTrendCard(trendRange);
        trendRange.setOnChange(trendCard::showRange);
        metric.setItemLabelGenerator(code -> BiometricNames.name(loc, code));
        metric.setAriaLabel(loc.getValue(NM_L.LABEL_MEASUREMENT));
        metric.addValueChangeListener(e -> {
            if (!loading) {
                showMetric();
            }
        });
        plotted.setItemLabelGenerator(plot -> plot.unit() == null || plot.unit().isEmpty() ? plot.name()
                : plot.name() + " (" + plot.unit() + ")");
        plotted.setLabel(loc.getValue(NM_L.LABEL_PLOTTED));
        plotted.addClassName(NomdCssStyles.STAT_SERIES);
        plotted.addValueChangeListener(e -> {
            if (!loading) {
                showGeneral();
            }
        });
        layout.add(trendCard, card(NM_L.LABEL_ENERGY_CONSUMED, energyRange, null, energyChart, energyEmpty),
                card(NM_L.LABEL_BIOMETRICS, metricRange, metric, metricChart, metricEmpty),
                card(NM_L.LABEL_GENERAL_GRAPH, generalRange, plotted, generalChart, generalEmpty), thrownCard());
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RangeSelector.class))
    protected RangeSelector range() {
        return new RangeSelector(loc, List.of(StatRange.values()), StatRange.ALL, () -> today, () -> firstDay);
    }

    /** The food thrown away on the days picked: what, how much, and together. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "card", type = Div.class)})
    protected Div thrownCard() {
        thrownRange = range();
        thrownRange.setOnChange(this::showThrown);
        Span heading = new Span(loc.getValue(NM_L.ENUM_STOCK_MOVE_THROWN_AWAY));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div header = new Div(heading, thrownRange);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        thrown.addClassName(NomdCssStyles.STOCK_VALUES);
        Div card = new Div(header, thrownSum, thrown);
        card.addClassName(NomdCssStyles.STAT_CARD);
        return card;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "items", type = List.class),
                    @APILocals(name = "prices", type = Map.class),
                    @APILocals(name = "one", type = StockService.Thrown.class),
                    @APILocals(name = "sums", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showThrown() {
        thrown.removeAll();
        try {
            List<StockService.Thrown> items = stockService.thrownAway(thrownRange.getFrom(), thrownRange.getTo()).reversed();
            double grams = 0;
            Map<String, Double> prices = new java.util.TreeMap<>();
            for (StockService.Thrown one : items) {
                thrown.add(new Span(StockTexts.day(loc, one.day()) + " · " + StockTexts.name(loc, one.item())),
                        new Span(StockTexts.amount(loc, one.item(), one.amount())));
                grams += one.grams() == null ? 0 : one.grams();
                if (one.price() != null && one.currency() != null) {
                    prices.merge(one.currency(), one.price(), Double::sum);
                }
            }
            List<String> sums = new ArrayList<>();
            if (grams > 0) {
                sums.add(NutrientFormat.format(grams, "g", loc.getLocale()));
            }
            prices.forEach((currency, sum) -> sums.add(NutrientFormat.format(sum, currency, loc.getLocale())));
            thrownSum.setText(items.isEmpty() ? loc.getValue(NM_L.MSG_NOTHING_THROWN_AWAY)
                    : sums.isEmpty() ? "" : loc.getValue(NM_L.MSG_THROWN_AWAY_SUM).formatted(String.join(", ", sums)));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A graph's box: the heading, what to plot and the range above the graph, a line when there is nothing. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "title", type = NM_L.class),
                    @APIParameter(name = "range", type = RangeSelector.class),
                    @APIParameter(name = "choice", type = Component.class),
                    @APIParameter(name = "chart", type = ChartJs.class),
                    @APIParameter(name = "empty", type = Span.class)},
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "card", type = Div.class),
                    @APILocals(name = "hint", type = Paragraph.class)})
    protected Div card(NM_L title, RangeSelector range, Component choice, ChartJs chart, Span empty) {
        Span heading = new Span(loc.getValue(title));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div header = new Div(heading);
        if (choice != null) {
            header.add(choice);
        }
        header.add(range);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        chart.addClassName(NomdCssStyles.STAT_CHART);
        chart.setHeight("360px");
        empty.setText(loc.getValue(NM_L.MSG_NO_DATA_IN_RANGE));
        empty.addClassName(NomdCssStyles.STAT_EMPTY);
        Div card = new Div(header, chart, empty);
        card.addClassName(NomdCssStyles.STAT_CARD);
        if (title == NM_L.LABEL_GENERAL_GRAPH) {
            Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_GENERAL_GRAPH_HINT));
            hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
            card.addComponentAtIndex(1, hint);
        }
        return card;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "metrics", type = List.class),
                    @APILocals(name = "chosen", type = String.class),
                    @APILocals(name = "plots", type = List.class),
                    @APILocals(name = "selected", type = Set.class),
                    @APILocals(name = "plot", type = StatisticsPart.Plot.class)})
    private void load() throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        today = setting.dayOf(LocalDateTime.now());
        firstDay = statisticsService.firstDay();
        loading = true;
        try {
            List<String> metrics = statisticsService.metrics();
            if (!metrics.contains(Biometric.WEIGHT)) {
                metrics.addFirst(Biometric.WEIGHT);
            }
            String chosen = metric.getValue() != null && metrics.contains(metric.getValue()) ? metric.getValue()
                    : Biometric.WEIGHT;
            metric.setItems(metrics);
            metric.setValue(chosen);
            List<Plot> plots = plots(metrics);
            Set<Plot> selected = new LinkedHashSet<>(plotted.getValue());
            selected.retainAll(plots);
            if (selected.isEmpty()) {
                // at first the energy eaten and the weight
                for (Plot plot : plots) {
                    if (plot.key().equals(ENERGY_EATEN) || plot.key().equals(METRIC + Biometric.WEIGHT)) {
                        selected.add(plot);
                    }
                }
            }
            allPlots = plots;
            plotted.setItems(plots);
            plotted.setValue(selected);
        } finally {
            loading = false;
        }
        trendCard.show(statisticsService.trend(today), setting.getWeightUnit());
        showEnergy();
        showMetric();
        showGeneral();
        showThrown();
    }

    /** Energy eaten, net and burned, the measurements, then the nutrients in the catalog's order. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            parameters = {@APIParameter(name = "metrics", type = List.class)},
            locals = {@APILocals(name = "plots", type = List.class),
                    @APILocals(name = "code", type = String.class),
                    @APILocals(name = "unit", type = String.class),
                    @APILocals(name = "nutrient", type = Nutrient.class)})
    protected List<Plot> plots(List<String> metrics) {
        List<Plot> plots = new ArrayList<>();
        plots.add(new Plot(ENERGY_EATEN, loc.getValue(NM_L.LABEL_ENERGY_EATEN), "kcal"));
        plots.add(new Plot(ENERGY_NET, loc.getValue(NM_L.LABEL_ENERGY_NET), "kcal"));
        plots.add(new Plot(BURNED, loc.getValue(NM_L.LABEL_BURNED), "kcal"));
        for (String code : metrics) {
            String unit = BiometricNames.unit(code);
            plots.add(new Plot(METRIC + code, BiometricNames.name(loc, code), unit == null ? "" : unit));
        }
        for (Nutrient nutrient : Nutrient.values()) {
            if (nutrient != Nutrient.ENERGY) {
                plots.add(new Plot(NUTRIENT + nutrient.getCode(), loc.getValue(nutrient.getLabel()),
                        nutrient.getUnit().getSymbol()));
            }
        }
        return plots;
    }

    /** The kcal of each macronutrient eaten each day, stacked: protein at the bottom, alcohol on top. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "from", type = LocalDate.class),
                    @APILocals(name = "to", type = LocalDate.class),
                    @APILocals(name = "days", type = Map.class),
                    @APILocals(name = "chart", type = LineChart.class),
                    @APILocals(name = "macro", type = Map.Entry.class),
                    @APILocals(name = "kcal", type = Map.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showEnergy() {
        try {
            LocalDate from = energyRange.getFrom();
            LocalDate to = energyRange.getTo();
            Map<LocalDate, Map<Nutrient, Double>> days = statisticsService.nutrientsByDay(from, to, MACRO_KCAL.keySet());
            LineChart chart = new LineChart(from, to, loc.getLocale()).stacked();
            for (Map.Entry<Nutrient, Double> macro : MACRO_KCAL.entrySet()) {
                Map<LocalDate, Double> kcal = new TreeMap<>();
                days.forEach((day, values) -> kcal.put(day, values.getOrDefault(macro.getKey(), 0.0) * macro.getValue()));
                chart.add(loc.getValue(macro.getKey().getLabel()), "kcal", MACRO_COLORS.get(macro.getKey()).getFill(), kcal);
            }
            show(energyChart, energyEmpty, chart);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "code", type = String.class),
                    @APILocals(name = "unit", type = String.class),
                    @APILocals(name = "chart", type = LineChart.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showMetric() {
        try {
            String code = metric.getValue() == null ? Biometric.WEIGHT : metric.getValue();
            String unit = BiometricNames.unit(code);
            LineChart chart = new LineChart(metricRange.getFrom(), metricRange.getTo(), loc.getLocale()).bridgeGaps()
                    .add(BiometricNames.name(loc, code), unit == null ? "" : unit, RingChart.Color.SERIES_1.getFill(),
                            statisticsService.metricByDay(code, metricRange.getFrom(), metricRange.getTo()));
            show(metricChart, metricEmpty, chart);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The picked series, each in the color of its place among them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "from", type = LocalDate.class),
                    @APILocals(name = "to", type = LocalDate.class),
                    @APILocals(name = "plots", type = List.class),
                    @APILocals(name = "nutrients", type = Set.class),
                    @APILocals(name = "plot", type = StatisticsPart.Plot.class),
                    @APILocals(name = "days", type = Map.class),
                    @APILocals(name = "burned", type = Map.class),
                    @APILocals(name = "chart", type = LineChart.class),
                    @APILocals(name = "values", type = Map.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showGeneral() {
        try {
            LocalDate from = generalRange.getFrom();
            LocalDate to = generalRange.getTo();
            // in the order offered, so a series keeps its color while others are picked
            List<Plot> plots = allPlots.stream().filter(plotted.getValue()::contains).toList();
            Set<Nutrient> nutrients = EnumSet.of(Nutrient.ENERGY);
            for (Plot plot : plots) {
                if (plot.key().startsWith(NUTRIENT)) {
                    nutrients.add(Nutrient.ofCode(plot.key().substring(NUTRIENT.length())));
                }
            }
            Map<LocalDate, Map<Nutrient, Double>> days = statisticsService.nutrientsByDay(from, to, nutrients);
            Map<LocalDate, Double> burned = statisticsService.burnedByDay(from, to);
            LineChart chart = new LineChart(from, to, loc.getLocale());
            for (int i = 0; i < plots.size(); i++) {
                Plot plot = plots.get(i);
                Map<LocalDate, Double> values = new TreeMap<>();
                if (plot.key().equals(ENERGY_EATEN)) {
                    days.forEach((day, v) -> values.put(day, v.getOrDefault(Nutrient.ENERGY, 0.0)));
                } else if (plot.key().equals(ENERGY_NET)) {
                    days.forEach((day, v) -> values.put(day, v.getOrDefault(Nutrient.ENERGY, 0.0)
                            - burned.getOrDefault(day, 0.0)));
                } else if (plot.key().equals(BURNED)) {
                    values.putAll(burned);
                } else if (plot.key().startsWith(METRIC)) {
                    values.putAll(statisticsService.metricByDay(plot.key().substring(METRIC.length()), from, to));
                } else {
                    Nutrient nutrient = Nutrient.ofCode(plot.key().substring(NUTRIENT.length()));
                    days.forEach((day, v) -> values.put(day, v.getOrDefault(nutrient, 0.0)));
                }
                // measurements are not taken every day: their line goes on between them, the diary's has gaps
                chart.add(plot.name(), plot.unit(), RingChart.Color.series(i).getFill(), values,
                        plot.key().startsWith(METRIC));
            }
            show(generalChart, generalEmpty, chart);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "target", type = ChartJs.class),
                    @APIParameter(name = "empty", type = Span.class),
                    @APIParameter(name = "chart", type = LineChart.class)})
    private void show(ChartJs target, Span empty, LineChart chart) {
        target.setVisible(chart.hasData());
        empty.setVisible(!chart.hasData());
        if (chart.hasData()) {
            target.setChartConfig(chart.toJson());
        }
    }

    /** For tests: the weight trend. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = WeightTrendCard.class))
    public WeightTrendCard getTrendCard() {
        return trendCard;
    }

    /** For tests: the ranges of the energy graph, the measurement graph and the general graph. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<RangeSelector> getRanges() {
        return List.of(energyRange, metricRange, generalRange);
    }

    /** For tests: the tabs, the graphs and the reviews. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Tabs.class))
    public Tabs getTabs() {
        return tabs;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class))
    public Div getGraphs() {
        return graphs;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = NutrientGapsPanel.class))
    public NutrientGapsPanel getNutrients() {
        return nutrients;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Tab.class))
    public Tab getNutrientsTab() {
        return nutrientsTab;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = ReviewsPanel.class))
    public ReviewsPanel getReviews() {
        return reviews;
    }

    /** For tests: what the general graph plots. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MultiSelectComboBox.class))
    public MultiSelectComboBox<Plot> getPlotted() {
        return plotted;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void refresh() throws Exception {
        if (today != null) {
            load();
        }
        if (tabs != null) {
            showSelected();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
        load();
        showSelected();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {
    }

    /** The tab shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Map.class))
    @Override
    public Map<String, String> location() {
        return partTabs.location();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "location", type = Map.class)})
    @Override
    public void show(Map<String, String> location) {
        partTabs.show(location);
    }

}
