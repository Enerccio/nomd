package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.JsonLists;

import java.util.ArrayList;
import java.util.List;

/**
 * The built-in labels and the user's list of labels (kept in the user's settings as JSON). The built-in ones are
 * always in the list, first; a user's changed copy of one replaces it.
 */
public final class LabelTemplates {

    public static final String USA = "usa";
    public static final String EUROPE = "europe";

    private LabelTemplates() {
    }

    public static boolean isBuiltIn(String key) {
        return USA.equals(key) || EUROPE.equals(key);
    }

    /** The built-in label of the key as it ships. */
    public static LabelTemplate defaultOf(String key) {
        if (USA.equals(key)) {
            return new LabelTemplate(USA, null, LabelStyle.USA, List.of(
                    row(Nutrient.ENERGY, 0),
                    row(Nutrient.FAT, 0),
                    row(Nutrient.SATURATED, 1),
                    row(Nutrient.TRANS, 1),
                    row(Nutrient.CHOLESTEROL, 0),
                    row(Nutrient.SODIUM, 0),
                    row(Nutrient.CARBS, 0),
                    row(Nutrient.FIBER, 1),
                    row(Nutrient.SUGARS, 1),
                    row(Nutrient.ADDED_SUGARS, 2),
                    row(Nutrient.PROTEIN, 0),
                    row(Nutrient.VITAMIN_D, 0),
                    row(Nutrient.CALCIUM, 0),
                    row(Nutrient.IRON, 0),
                    row(Nutrient.POTASSIUM, 0)));
        }
        if (EUROPE.equals(key)) {
            // fibre is voluntary on an EU label, but most show it
            return new LabelTemplate(EUROPE, null, LabelStyle.EUROPE, List.of(
                    row(Nutrient.ENERGY, 0),
                    row(Nutrient.FAT, 0),
                    row(Nutrient.SATURATED, 1),
                    row(Nutrient.CARBS, 0),
                    row(Nutrient.SUGARS, 1),
                    row(Nutrient.FIBER, 0),
                    row(Nutrient.PROTEIN, 0),
                    new LabelRow(LabelItems.SALT, 0)));
        }
        return null;
    }

    private static LabelRow row(Nutrient nutrient, int indent) {
        return new LabelRow(nutrient.getCode(), indent);
    }

    /** The user's labels: the built-in ones (as the user changed them) first, then their own. */
    public static List<LabelTemplate> read(String json) {
        List<LabelTemplate> stored = JsonLists.read(json, LabelTemplate.class);
        List<LabelTemplate> all = new ArrayList<>();
        for (String key : List.of(EUROPE, USA)) {
            LabelTemplate own = find(stored, key);
            all.add(own == null ? defaultOf(key) : clean(own));
        }
        for (LabelTemplate template : stored) {
            if (template != null && template.key() != null && !isBuiltIn(template.key())) {
                all.add(clean(template));
            }
        }
        return all;
    }

    /** The JSON of the user's labels; built-in ones left as they ship are not stored. */
    public static String write(List<LabelTemplate> templates) {
        List<LabelTemplate> stored = new ArrayList<>();
        for (LabelTemplate template : templates) {
            if (!template.isBuiltIn() || !template.equals(defaultOf(template.key()))) {
                stored.add(template);
            }
        }
        return JsonLists.write(stored);
    }

    /** The label of the key, else the first one. */
    public static LabelTemplate pick(List<LabelTemplate> templates, String key) {
        LabelTemplate found = find(templates, key);
        return found != null ? found : templates.getFirst();
    }

    private static LabelTemplate find(List<LabelTemplate> templates, String key) {
        if (key == null) {
            return null;
        }
        for (LabelTemplate template : templates) {
            if (template != null && key.equals(template.key())) {
                return template;
            }
        }
        return null;
    }

    /** Drops the lines of items this version does not know, keeps the indents in range. */
    private static LabelTemplate clean(LabelTemplate template) {
        List<LabelRow> rows = new ArrayList<>();
        for (LabelRow row : template.rows()) {
            if (row != null && LabelItems.isKnown(row.item())) {
                rows.add(new LabelRow(row.item(), Math.max(0, Math.min(LabelRow.MAX_INDENT, row.indent()))));
            }
        }
        LabelStyle style = template.style() == null ? LabelStyle.EUROPE : template.style();
        return new LabelTemplate(template.key(), template.name(), style, rows);
    }
}
