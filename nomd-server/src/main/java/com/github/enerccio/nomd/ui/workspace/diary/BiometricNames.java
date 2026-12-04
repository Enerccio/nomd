package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The names and the usual units of the metrics of {@link Biometric}, for the diary. */
public final class BiometricNames {

    /** A metric's name and the unit it is entered in. */
    public record Metric(NM_L label, String unit) {
    }

    /** The known metrics in the order they are offered. */
    public static final Map<String, Metric> METRICS = new LinkedHashMap<>();

    static {
        METRICS.put(Biometric.WEIGHT, new Metric(NM_L.ENUM_METRIC_WEIGHT, "kg"));
        METRICS.put(Biometric.BODY_FAT, new Metric(NM_L.ENUM_METRIC_BODY_FAT, "%"));
        METRICS.put(Biometric.WAIST, new Metric(NM_L.ENUM_METRIC_WAIST, "cm"));
        METRICS.put(Biometric.BODY_PHOTO, new Metric(NM_L.ENUM_METRIC_BODY_PHOTO, null));
        METRICS.put(Biometric.MUSCLE_MASS, new Metric(NM_L.ENUM_METRIC_MUSCLE_MASS, "kg"));
        METRICS.put(Biometric.MUSCLE_MASS_PERCENT, new Metric(NM_L.ENUM_METRIC_MUSCLE_MASS_PERCENT, "%"));
        METRICS.put(Biometric.BODY_WATER, new Metric(NM_L.ENUM_METRIC_BODY_WATER, "L"));
        METRICS.put(Biometric.HEIGHT, new Metric(NM_L.ENUM_METRIC_HEIGHT, "cm"));
        METRICS.put(Biometric.BLOOD_PRESSURE_SYSTOLIC, new Metric(NM_L.ENUM_METRIC_BP_SYSTOLIC, "mmHg"));
        METRICS.put(Biometric.BLOOD_PRESSURE_DIASTOLIC, new Metric(NM_L.ENUM_METRIC_BP_DIASTOLIC, "mmHg"));
        METRICS.put(Biometric.HEART_RATE, new Metric(NM_L.ENUM_METRIC_HEART_RATE, "bpm"));
        METRICS.put(Biometric.RESTING_HEART_RATE, new Metric(NM_L.ENUM_METRIC_RESTING_HR, "bpm"));
        METRICS.put(Biometric.MINIMUM_HEART_RATE, new Metric(NM_L.ENUM_METRIC_HR_MIN, "bpm"));
        METRICS.put(Biometric.AVERAGE_HEART_RATE, new Metric(NM_L.ENUM_METRIC_HR_AVG, "bpm"));
        METRICS.put(Biometric.MAXIMUM_HEART_RATE, new Metric(NM_L.ENUM_METRIC_HR_MAX, "bpm"));
        METRICS.put(Biometric.HEART_RATE_VARIABILITY, new Metric(NM_L.ENUM_METRIC_HRV, "ms"));
        METRICS.put(Biometric.AVERAGE_SPO2, new Metric(NM_L.ENUM_METRIC_SPO2_AVG, "%"));
        METRICS.put(Biometric.MINIMUM_SPO2, new Metric(NM_L.ENUM_METRIC_SPO2_MIN, "%"));
        METRICS.put(Biometric.AVERAGE_RESPIRATION, new Metric(NM_L.ENUM_METRIC_RESPIRATION_AVG, "brpm"));
        METRICS.put(Biometric.SLEEP, new Metric(NM_L.ENUM_METRIC_SLEEP, "h"));
        METRICS.put(Biometric.SLEEP_SCORE, new Metric(NM_L.ENUM_METRIC_SLEEP_SCORE, "%"));
        METRICS.put(Biometric.RECOVERY, new Metric(NM_L.ENUM_METRIC_RECOVERY, "%"));
    }

    /**
     * What is entered by hand, in the order offered: the rest (heart rate, sleep, SpO2...) comes from devices (Garmin
     * through the phone app) and an import.
     */
    public static final List<String> MANUAL = List.of(Biometric.WEIGHT, Biometric.BODY_PHOTO, Biometric.BODY_FAT,
            Biometric.WAIST);

    private BiometricNames() {
    }

    /** The metric's name, its code when it is not a known one (a source's own). */
    public static String name(Localization loc, String metric) {
        Metric known = METRICS.get(metric);
        return known == null ? metric : loc.getValue(known.label());
    }

    /** The unit a metric is entered in, {@code null} when it is not a known one. */
    public static String unit(String metric) {
        Metric known = METRICS.get(metric);
        return known == null ? null : known.unit();
    }

    /** "70.2 kg", sleep as "7 h 30 min". */
    public static String valueText(Localization loc, Biometric biometric) {
        if (Biometric.BODY_PHOTO.equals(biometric.getMetric())) {
            return "";
        }
        String unit = biometric.getUnit() == null ? unit(biometric.getMetric()) : biometric.getUnit();
        if (Biometric.SLEEP.equals(biometric.getMetric()) && "h".equals(unit)) {
            long minutes = Math.round(biometric.getValue() * 60);
            return minutes / 60 + " h " + minutes % 60 + " min";
        }
        return NutrientFormat.format(biometric.getValue(), unit == null ? "" : unit, loc.getLocale()).trim();
    }
}
