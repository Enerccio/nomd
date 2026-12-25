package com.github.enerccio.nomd.domain.importer.off;

import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads one product as Open Food Facts' API answers it ({@code /api/v2/product/<code>}) into the same food the import of
 * its export makes: the values have the names of the export's columns.
 */
public final class OpenFoodFactsProduct {

    /** The fields asked for. */
    public static final String FIELDS = "code,product_name,generic_name,brands,quantity,product_quantity,serving_size,"
            + "serving_quantity,categories_tags,image_front_url,image_nutrition_url,nutriments";

    private OpenFoodFactsProduct() {
    }

    /** The product, {@code null} when it lacks what a food needs (a name, its energy). */
    public static ImportedFood read(JsonObject product) {
        List<String> names = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (String field : List.of("code", "product_name", "generic_name", "brands", "quantity", "product_quantity",
                "serving_size", "serving_quantity", "image_nutrition_url")) {
            names.add(field);
            values.add(text(product.get(field)));
        }
        names.add("image_url");
        values.add(text(product.get("image_front_url")));
        names.add("main_category_en");
        values.add(category(product.get("categories_tags")));
        if (product.get("nutriments") instanceof JsonObject nutriments) {
            for (Map.Entry<String, JsonElement> value : nutriments.entrySet()) {
                names.add(value.getKey());
                values.add(text(value.getValue()));
            }
        }
        return OpenFoodFactsReader.food(new OpenFoodFactsReader.Columns(names.toArray(new String[0])),
                values.toArray(new String[0]));
    }

    private static String text(JsonElement value) {
        return value == null || !value.isJsonPrimitive() ? "" : value.getAsString().replaceAll("\\s+", " ").strip();
    }

    /** The most specific category that has an English name ({@code en:fruit-yogurts}: Fruit yogurts). */
    private static String category(JsonElement tags) {
        if (!(tags instanceof JsonArray list)) {
            return "";
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            String tag = text(list.get(i));
            if (tag.startsWith("en:") && tag.length() > 3) {
                String name = tag.substring(3).replace('-', ' ');
                return Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        }
        return "";
    }
}
