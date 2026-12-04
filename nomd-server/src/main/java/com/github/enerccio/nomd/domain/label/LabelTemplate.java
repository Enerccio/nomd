package com.github.enerccio.nomd.domain.label;

import java.util.ArrayList;
import java.util.List;

/**
 * A nutrition label the user sees foods with and enters them by: the lines it has, in order, and how it is drawn. The
 * built-in ones ({@link LabelTemplates#USA}, {@link LabelTemplates#EUROPE}) can be changed and reset; the user adds
 * labels of their own.
 *
 * @param key   stable id: a built-in key or {@code custom-...}
 * @param name  the user's name of the label, {@code null} for a built-in one (its name is localized)
 * @param style how it is drawn
 * @param rows  the lines in order
 */
public record LabelTemplate(String key, String name, LabelStyle style, List<LabelRow> rows) {

    public LabelTemplate {
        rows = rows == null ? new ArrayList<>() : new ArrayList<>(rows);
    }

    public boolean isBuiltIn() {
        return LabelTemplates.isBuiltIn(key);
    }

    public LabelTemplate withRows(List<LabelRow> newRows) {
        return new LabelTemplate(key, name, style, newRows);
    }

    public LabelTemplate withName(String newName) {
        return new LabelTemplate(key, newName, style, rows);
    }

    public LabelTemplate withStyle(LabelStyle newStyle) {
        return new LabelTemplate(key, name, newStyle, rows);
    }
}
