package com.github.enerccio.nomd.domain.exercise;

/**
 * One activity of the Compendium of Physical Activities: its code ("01015"), major heading ("Bicycling"), MET value
 * (the energy of the activity as a multiple of the resting rate) and description ("Bicycling, self-selected easy
 * pace").
 */
public record Activity(String code, String heading, double met, String description) {

    /**
     * The activity's family: the description up to its first comma ("Bicycling, stationary, 50 watts" and "Bicycling,
     * stationary, 90-100 watts" are both "Bicycling"), the variants of which are its efforts.
     */
    public String family() {
        int comma = description.indexOf(',');
        return (comma < 0 ? description : description.substring(0, comma)).trim();
    }

    /** What the variant adds to its family ("self-selected easy pace"), the whole description when nothing. */
    public String variant() {
        int comma = description.indexOf(',');
        String rest = comma < 0 ? "" : description.substring(comma + 1).trim();
        return rest.isEmpty() ? description : rest;
    }

    /**
     * The energy burned on top of resting (net: (MET − 1) × kg × hours), in kcal: the diary's budget already counts the
     * resting energy of the whole day, so the gross value would count the exercise's own minutes twice.
     */
    public static double netEnergy(double met, double weightKg, double minutes) {
        return Math.max(0, met - 1) * weightKg * minutes / 60.0;
    }
}
