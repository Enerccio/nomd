package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.assistant.LabelTools;
import com.google.gson.Gson;

import java.util.Map;

/**
 * What the language model read from the photos of a product nobody knew, kept with the lot until the user confirms it:
 * a known food, or a new one with the values of its label, or only a name; and the date, when a photo shows it.
 *
 * @param food     the uuid of the known food, {@code null} for a new one
 * @param name     the name of the food, the known or the new one
 * @param brand    its brand, {@code null} for none
 * @param label    the new food as the label gives it; {@code null} for a known one, and when no label was readable
 * @param values   its values as nomd will store them (code → per 100 g, or per unit of a supplement), empty for a known
 * @param size     grams (units of a supplement) of the package, {@code null} when it is not printed
 * @param until    the date printed ({@code yyyy-MM-dd}), {@code null} when no photo shows it
 * @param dateKind {@code USE_BY} or {@code BEST_BEFORE}
 * @param openDays how many days it keeps opened, as printed
 * @param place    {@code FRIDGE}, {@code FREEZER} or {@code ROOM}, as printed
 * @param text     what the model says about it
 */
public record ProductDraft(String food, String name, String brand, LabelTools.NewFood label, Map<String, Double> values,
                           Double size, String until, String dateKind, Integer openDays, String place, String text) {

    private static final Gson GSON = new Gson();

    public ProductDraft {
        values = values == null ? Map.of() : values;
    }

    /** Whether confirming gives the lot a food: a known one, or a new one from its label. */
    public boolean hasFood() {
        return food != null || label != null;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** The draft of the JSON, {@code null} for none. */
    public static ProductDraft of(String json) {
        return json == null || json.isBlank() ? null : GSON.fromJson(json, ProductDraft.class);
    }
}
