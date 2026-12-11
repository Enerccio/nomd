package com.github.enerccio.nomd.ui.components.stats;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Chart.js configuration of a line graph over days: one label a day, a series a line (or a stacked area), a value
 * axis per unit. Hovering shows every series of the day.
 */
public final class LineChart {

    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * A line: its values by day ({@code null} for a gap), drawn in the color, on the axis of its unit; a bridging line
     * goes on over its gaps; a series of points has no line, only a dot each value.
     */
    public record Series(String name, String unit, String color, List<Double> values, boolean bridge,
                         boolean pointsOnly) {
    }

    private final List<LocalDate> days;
    private final Locale locale;
    private final List<Series> series = new ArrayList<>();
    private boolean stacked;
    private boolean fromZero;
    private boolean bridgeGaps;

    /** A graph of the days from and to (both included). */
    public LineChart(LocalDate from, LocalDate to, Locale locale) {
        this.locale = locale;
        this.days = from.datesUntil(to.plusDays(1)).toList();
    }

    public List<LocalDate> getDays() {
        return days;
    }

    /** The series are areas stacked on one another (one unit), from zero. */
    public LineChart stacked() {
        this.stacked = true;
        this.fromZero = true;
        return this;
    }

    /** The value axes start at zero. */
    public LineChart fromZero() {
        this.fromZero = true;
        return this;
    }

    /** The lines added from now on go on over days without a value (measurements are not taken every day). */
    public LineChart bridgeGaps() {
        this.bridgeGaps = true;
        return this;
    }

    /** Adds a line of the values by day; days missing from the map are gaps. */
    public LineChart add(String name, String unit, String color, Map<LocalDate, Double> byDay) {
        return add(name, unit, color, byDay, bridgeGaps);
    }

    /** Adds a line of the values by day that goes on over its gaps or not. */
    public LineChart add(String name, String unit, String color, Map<LocalDate, Double> byDay, boolean bridge) {
        series.add(new Series(name, unit, color, values(byDay, 10), bridge, false));
        return this;
    }

    /** Adds the values by day as dots without a line (readings next to their trend), to two decimals. */
    public LineChart addPoints(String name, String unit, String color, Map<LocalDate, Double> byDay) {
        series.add(new Series(name, unit, color, values(byDay, 100), false, true));
        return this;
    }

    /** Adds a line of the values by day to two decimals (a trend of kilograms). */
    public LineChart addFine(String name, String unit, String color, Map<LocalDate, Double> byDay) {
        series.add(new Series(name, unit, color, values(byDay, 100), true, false));
        return this;
    }

    private List<Double> values(Map<LocalDate, Double> byDay, double scale) {
        List<Double> values = new ArrayList<>(days.size());
        for (LocalDate day : days) {
            Double value = byDay.get(day);
            values.add(value == null ? null : Math.round(value * scale) / scale);
        }
        return values;
    }

    public List<Series> getSeries() {
        return series;
    }

    /** Whether any series has a value. */
    public boolean hasData() {
        return series.stream().anyMatch(s -> s.values().stream().anyMatch(v -> v != null));
    }

    /** The configuration as JSON for {@code ChartJs#setChartConfig}. */
    public String toJson() {
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        List<String> labels = days.stream().map(format::format).toList();
        List<String> units = new ArrayList<>();
        for (Series s : series) {
            if (!units.contains(s.unit())) {
                units.add(s.unit());
            }
        }
        boolean dots = days.size() <= 62;
        List<Map<String, Object>> datasets = new ArrayList<>();
        for (int i = 0; i < series.size(); i++) {
            Series s = series.get(i);
            Map<String, Object> set = new LinkedHashMap<>();
            set.put("label", s.unit() == null || s.unit().isEmpty() || stacked ? s.name() : s.name() + " (" + s.unit() + ")");
            set.put("data", s.values());
            set.put("borderColor", s.color());
            set.put("backgroundColor", stacked ? s.color() + "B3" : s.color());
            set.put("borderWidth", stacked ? 1 : 2);
            set.put("pointRadius", s.pointsOnly() ? 2.5 : dots && !stacked ? 3 : 0);
            if (s.pointsOnly()) {
                set.put("showLine", false);
                set.put("backgroundColor", s.color() + "99");
                set.put("borderWidth", 0);
            }
            set.put("pointHoverRadius", 4);
            set.put("tension", 0.2);
            set.put("spanGaps", s.bridge());
            set.put("yAxisID", axisId(units.indexOf(s.unit())));
            if (stacked) {
                set.put("fill", i == 0 ? "origin" : "-1");
            }
            datasets.add(set);
        }
        Map<String, Object> scales = new LinkedHashMap<>();
        scales.put("x", Map.of("ticks", Map.of("autoSkip", true, "maxTicksLimit", 10, "maxRotation", 0),
                "grid", Map.of("display", false)));
        for (int i = 0; i < units.size(); i++) {
            Map<String, Object> axis = new LinkedHashMap<>();
            axis.put("type", "linear");
            axis.put("position", i % 2 == 0 ? "left" : "right");
            axis.put("stacked", stacked);
            axis.put("beginAtZero", fromZero);
            if (i > 0) {
                axis.put("grid", Map.of("drawOnChartArea", false));
            }
            String unit = units.get(i);
            if (unit != null && !unit.isEmpty() && units.size() > 1) {
                axis.put("title", Map.of("display", true, "text", unit));
            }
            scales.put(axisId(i), axis);
        }
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("animation", false);
        options.put("interaction", Map.of("mode", "index", "intersect", false));
        options.put("plugins", Map.of("legend", Map.of("position", "bottom", "labels", Map.of("usePointStyle", true,
                "boxHeight", 8)), "tooltip", Map.of("mode", "index", "intersect", false)));
        options.put("scales", scales);
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("type", "line");
        config.put("data", Map.of("labels", labels, "datasets", datasets));
        config.put("options", options);
        try {
            return JSON.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String axisId(int index) {
        return index == 0 ? "y" : "y" + index;
    }
}
