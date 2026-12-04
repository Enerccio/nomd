package com.github.enerccio.nomd.domain.label;

/**
 * One line of a nutrition label.
 *
 * @param item   what the line shows: a nutrient's code ({@code Nutrient.getCode()}) or {@link LabelItems#SALT}
 * @param indent 0 for a main line, 1 and 2 for a part of the line above ("of which sugars")
 */
public record LabelRow(String item, int indent) {

    /** The deepest indent a line may have. */
    public static final int MAX_INDENT = 2;
}
