package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.List;

/**
 * A small doughnut with a number in its hole and a legend under it, for shares: the macronutrients of a food, a
 * portion's part of the daily limit.
 */
@Extendable
public class RingChart extends Div {

    /**
     * One slice.
     *
     * @param label  the legend's text (and the tooltip's)
     * @param value  its size
     * @param color  its fill
     * @param legend whether it is in the legend (a track that only fills the ring is not)
     */
    public record Slice(String label, double value, Color color, boolean legend) {
    }

    /**
     * The fills: the categorical slots in their fixed order (blue, orange, aqua, yellow, magenta, green, violet, red),
     * a neutral gray for what is folded together ("other"), the critical status and the track of an empty part. The
     * legend's swatch has the class of the same name.
     */
    public enum Color {
        SERIES_1("#3987e5", NomdCssStyles.RING_CHART_SERIES_1),
        SERIES_2("#d95926", NomdCssStyles.RING_CHART_SERIES_2),
        SERIES_3("#199e70", NomdCssStyles.RING_CHART_SERIES_3),
        SERIES_4("#c98500", NomdCssStyles.RING_CHART_SERIES_4),
        SERIES_5("#d55181", NomdCssStyles.RING_CHART_SERIES_5),
        SERIES_6("#0ca30c", NomdCssStyles.RING_CHART_SERIES_6),
        SERIES_7("#9085e9", NomdCssStyles.RING_CHART_SERIES_7),
        SERIES_8("#e66767", NomdCssStyles.RING_CHART_SERIES_8),
        NEUTRAL("#8a8986", NomdCssStyles.RING_CHART_NEUTRAL),
        CRITICAL("#d03b3b", NomdCssStyles.RING_CHART_CRITICAL),
        TRACK("rgba(138, 137, 134, 0.25)", NomdCssStyles.RING_CHART_TRACK);

        private final String fill;
        private final String cssClass;

        Color(String fill, String cssClass) {
            this.fill = fill;
            this.cssClass = cssClass;
        }

        public String getFill() {
            return fill;
        }

        public String getCssClass() {
            return cssClass;
        }

        /** The categorical slot of an index, in the fixed order (0: the first); past the eighth, the neutral gray. */
        public static Color series(int index) {
            Color[] series = {SERIES_1, SERIES_2, SERIES_3, SERIES_4, SERIES_5, SERIES_6, SERIES_7, SERIES_8};
            return index >= 0 && index < series.length ? series[index] : NEUTRAL;
        }
    }

    private final ChartJs chart = new ChartJs();
    private final Span center = new Span();
    private final Span caption = new Span();
    private final Div legend = new Div();

    public RingChart() {
        addClassName(NomdCssStyles.RING_CHART);
        chart.setHeight("8.5em");
        Div hole = new Div(center, caption);
        hole.addClassName(NomdCssStyles.RING_CHART_HOLE);
        center.addClassName(NomdCssStyles.RING_CHART_CENTER);
        caption.addClassName(NomdCssStyles.RING_CHART_CAPTION);
        Div ring = new Div(chart, hole);
        ring.addClassName(NomdCssStyles.RING_CHART_RING);
        legend.addClassName(NomdCssStyles.RING_CHART_LEGEND);
        add(ring, legend);
    }

    /**
     * Draws the ring; with nothing to show (all slices 0) it is an empty track.
     *
     * @param centerText  the number in the hole
     * @param captionText under it, small
     * @param legendTexts the legend's line of each slice in the legend (its value and share, say), same order
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "slices", type = List.class),
                    @APIParameter(name = "centerText", type = String.class),
                    @APIParameter(name = "captionText", type = String.class),
                    @APIParameter(name = "legendTexts", type = List.class)},
            locals = {@APILocals(name = "labels", type = JsonArray.class),
                    @APILocals(name = "data", type = JsonArray.class),
                    @APILocals(name = "colors", type = JsonArray.class),
                    @APILocals(name = "slice", type = RingChart.Slice.class),
                    @APILocals(name = "swatch", type = Span.class),
                    @APILocals(name = "line", type = Div.class),
                    @APILocals(name = "dataset", type = JsonObject.class),
                    @APILocals(name = "datasets", type = JsonArray.class),
                    @APILocals(name = "chartData", type = JsonObject.class),
                    @APILocals(name = "plugins", type = JsonObject.class),
                    @APILocals(name = "hidden", type = JsonObject.class),
                    @APILocals(name = "noTooltip", type = JsonObject.class),
                    @APILocals(name = "options", type = JsonObject.class),
                    @APILocals(name = "config", type = JsonObject.class)})
    public void show(List<Slice> slices, String centerText, String captionText, List<String> legendTexts) {
        center.setText(centerText == null ? "" : centerText);
        caption.setText(captionText == null ? "" : captionText);
        JsonArray labels = new JsonArray();
        JsonArray data = new JsonArray();
        JsonArray colors = new JsonArray();
        double total = 0;
        legend.removeAll();
        int i = 0;
        for (Slice slice : slices) {
            total += Math.max(0, slice.value());
            labels.add(slice.label());
            data.add(Math.round(Math.max(0, slice.value()) * 10) / 10.0);
            colors.add(slice.color().getFill());
            if (slice.legend()) {
                Span swatch = new Span();
                swatch.addClassNames(NomdCssStyles.RING_CHART_SWATCH, slice.color().getCssClass());
                Div line = new Div(swatch, new Span(i < legendTexts.size() ? legendTexts.get(i) : slice.label()));
                line.addClassName(NomdCssStyles.RING_CHART_LEGEND_LINE);
                legend.add(line);
                i++;
            }
        }
        if (total <= 0) {
            labels = new JsonArray();
            labels.add("");
            data = new JsonArray();
            data.add(1);
            colors = new JsonArray();
            colors.add(Color.TRACK.getFill());
        }
        JsonObject dataset = new JsonObject();
        dataset.add("data", data);
        dataset.add("backgroundColor", colors);
        dataset.addProperty("borderWidth", 0);
        dataset.addProperty("spacing", total <= 0 ? 0 : 2);
        JsonArray datasets = new JsonArray();
        datasets.add(dataset);
        JsonObject chartData = new JsonObject();
        chartData.add("labels", labels);
        chartData.add("datasets", datasets);
        JsonObject plugins = new JsonObject();
        JsonObject hidden = new JsonObject();
        hidden.addProperty("display", false);
        plugins.add("legend", hidden);
        if (total <= 0) {
            JsonObject noTooltip = new JsonObject();
            noTooltip.addProperty("enabled", false);
            plugins.add("tooltip", noTooltip);
        }
        JsonObject options = new JsonObject();
        options.addProperty("cutout", "72%");
        options.addProperty("maintainAspectRatio", false);
        options.add("plugins", plugins);
        JsonObject config = new JsonObject();
        config.addProperty("type", "doughnut");
        config.add("data", chartData);
        config.add("options", options);
        chart.setChartConfig(config.toString());
    }
}
