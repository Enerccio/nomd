package com.github.enerccio.nomd.domain.model;

/**
 * One line of a blood test report: the marker, the value as measured and the lab's reference range for it. The unit and
 * the range are the lab's, kept with each result, since labs differ in both.
 *
 * @param marker the marker's code: one of {@code LabMarker} or of the user's {@link OwnLabMarker}
 * @param name   the name the report prints ("S_Natrium"), {@code null} when typed by hand
 * @param value  the number, {@code null} for a result that is only text
 * @param text   a result that is not a plain number ("&lt;0.5", "negative"), else {@code null}
 * @param unit   the unit the value is in
 * @param low    the lower end of the reference range, {@code null} for none
 * @param high   the upper end of the reference range, {@code null} for none
 */
public record LabResult(String marker, String name, Double value, String text, String unit, Double low, Double high) {

    /** Where the value lies against the reference range. */
    public enum Flag {
        LOW, NORMAL, HIGH, UNKNOWN
    }

    public Flag flag() {
        if (value == null || low == null && high == null) {
            return Flag.UNKNOWN;
        }
        if (low != null && value < low) {
            return Flag.LOW;
        }
        if (high != null && value > high) {
            return Flag.HIGH;
        }
        return Flag.NORMAL;
    }

    /** Whether the value is outside its reference range. */
    public boolean outOfRange() {
        Flag flag = flag();
        return flag == Flag.LOW || flag == Flag.HIGH;
    }

    public LabResult withMarker(String code) {
        return new LabResult(code, name, value, text, unit, low, high);
    }
}
