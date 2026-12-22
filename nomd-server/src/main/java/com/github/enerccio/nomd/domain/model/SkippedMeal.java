package com.github.enerccio.nomd.domain.model;

/**
 * A meal of a day the user skips on purpose, so that it is not taken for one they forgot to log.
 *
 * @param group   the key of the {@link MealGroup}
 * @param planned {@code true}: the user means to skip it; {@code false}: skipped
 */
public record SkippedMeal(String group, boolean planned) {
}
