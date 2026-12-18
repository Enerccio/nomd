package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Reading and writing the JSON of nomd's API (the shapes are the schemas of {@code nomd-protocol}): bodies, numbers,
 * days, nutrient values, portions. Values are rounded to what a person reads (4 significant decimals at most).
 */
public final class ApiJson {

    static final Gson GSON = new GsonBuilder().create();

    private ApiJson() {
    }

    // --- answers ---

    /** The answer; a field without a value is left out, as the schemas' optional fields are. */
    public static ApiResponse ok(JsonElement json) {
        return ApiResponse.json(200, withoutNulls(json));
    }

    private static JsonElement withoutNulls(JsonElement json) {
        if (json.isJsonObject()) {
            JsonObject clean = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
                if (!entry.getValue().isJsonNull()) {
                    clean.add(entry.getKey(), withoutNulls(entry.getValue()));
                }
            }
            return clean;
        }
        if (json.isJsonArray()) {
            JsonArray clean = new JsonArray();
            json.getAsJsonArray().forEach(item -> clean.add(withoutNulls(item)));
            return clean;
        }
        return json;
    }

    public static ApiResponse done() {
        JsonObject json = new JsonObject();
        json.addProperty("ok", true);
        return ApiResponse.json(200, json);
    }

    public static <T> JsonArray array(Collection<T> items, ThrowingFunction<T, JsonElement> each) throws Exception {
        JsonArray array = new JsonArray();
        for (T item : items) {
            array.add(each.apply(item));
        }
        return array;
    }

    /** A function that may throw. */
    @FunctionalInterface
    public interface ThrowingFunction<T, R> {
        R apply(T t) throws Exception;
    }

    // --- reading the body ---

    /** The body as a JSON object; 400 when it is not one. */
    public static JsonObject body(ApiCall call) {
        byte[] bytes = call.request().body();
        if (bytes == null || bytes.length == 0) {
            return new JsonObject();
        }
        try {
            JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) {
                throw new ApiException(400, "The body is a JSON object");
            }
            return json.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new ApiException(400, "The body is not JSON: " + e.getMessage());
        }
    }

    public static boolean has(JsonObject json, String name) {
        return json.has(name) && !json.get(name).isJsonNull();
    }

    public static String string(JsonObject json, String name) {
        if (!has(json, name)) {
            return null;
        }
        String value = json.get(name).getAsString().strip();
        return value.isEmpty() ? null : value;
    }

    public static String requiredString(JsonObject json, String name) {
        String value = string(json, name);
        if (value == null) {
            throw new IllegalArgumentException(name + " is missing");
        }
        return value;
    }

    public static Double number(JsonObject json, String name) {
        if (!has(json, name)) {
            return null;
        }
        try {
            double value = json.get(name).getAsDouble();
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                throw new IllegalArgumentException(name + " is not a number");
            }
            return value;
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new IllegalArgumentException(name + " is not a number");
        }
    }

    public static double requiredNumber(JsonObject json, String name) {
        Double value = number(json, name);
        if (value == null) {
            throw new IllegalArgumentException(name + " is missing");
        }
        return value;
    }

    public static Integer integer(JsonObject json, String name) {
        Double value = number(json, name);
        return value == null ? null : (int) Math.round(value);
    }

    public static Boolean bool(JsonObject json, String name) {
        return has(json, name) ? json.get(name).getAsBoolean() : null;
    }

    public static List<JsonObject> objects(JsonObject json, String name) {
        List<JsonObject> list = new ArrayList<>();
        if (has(json, name)) {
            for (JsonElement element : json.getAsJsonArray(name)) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException(name + " has an item that is not an object");
                }
                list.add(element.getAsJsonObject());
            }
        }
        return list;
    }

    public static List<String> strings(JsonObject json, String name) {
        List<String> list = new ArrayList<>();
        if (has(json, name)) {
            for (JsonElement element : json.getAsJsonArray(name)) {
                if (!element.isJsonNull() && !element.getAsString().isBlank()) {
                    list.add(element.getAsString().strip());
                }
            }
        }
        return list;
    }

    /** Bytes sent as base64. */
    public static byte[] bytes(JsonObject json, String name) {
        String text = string(json, name);
        if (text == null) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(name + " is not base64");
        }
    }

    /** A list of bytes, each sent as base64 (empty when missing). */
    public static List<byte[]> bytesList(JsonObject json, String name) {
        List<byte[]> list = new ArrayList<>();
        for (String text : strings(json, name)) {
            try {
                list.add(Base64.getDecoder().decode(text));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(name + " has an item that is not base64");
            }
        }
        return list;
    }

    public static LocalDate day(String text) {
        if (text == null) {
            throw new IllegalArgumentException("A day is missing");
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a day (2026-12-04): " + text);
        }
    }

    public static LocalDate dayOrNull(JsonObject json, String name) {
        String text = string(json, name);
        return text == null ? null : day(text);
    }

    // --- values ---

    public static JsonElement value(Double value) {
        return value == null || value.isNaN() || value.isInfinite() ? JsonNull.INSTANCE : new JsonPrimitive(round(value));
    }

    /** A value as a person reads it: 4 decimals at most. */
    public static double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().doubleValue();
    }

    public static void put(JsonObject json, String name, Double value) {
        if (value != null && !value.isNaN() && !value.isInfinite()) {
            json.addProperty(name, round(value));
        }
    }

    public static void put(JsonObject json, String name, String value) {
        if (value != null) {
            json.addProperty(name, value);
        }
    }

    /** Nutrient values as {@code [{"code": "energy", "value": 120}]}, in the catalog's order, unknown ones left out. */
    public static JsonArray nutrients(Map<Nutrient, Double> values, double factor) {
        JsonArray array = new JsonArray();
        for (Nutrient nutrient : Nutrient.values()) {
            Double value = values.get(nutrient);
            if (value != null) {
                JsonObject item = new JsonObject();
                item.addProperty("code", nutrient.getCode());
                item.addProperty("value", round(value * factor));
                array.add(item);
            }
        }
        return array;
    }

    /** Adds values of own nutrients ({@code OwnNutrient}) to an array of nutrient values, in the order given. */
    public static JsonArray withOwn(JsonArray array, Map<String, Double> own, double factor) {
        own.forEach((code, value) -> {
            if (value != null) {
                JsonObject item = new JsonObject();
                item.addProperty("code", code);
                item.addProperty("value", round(value * factor));
                array.add(item);
            }
        });
        return array;
    }

    /** The values of own nutrients in a body's nutrient values (codes {@code own_…}). */
    public static Map<String, Double> ownNutrients(JsonObject json, String name) {
        Map<String, Double> values = new java.util.LinkedHashMap<>();
        for (JsonObject item : objects(json, name)) {
            String code = requiredString(item, "code");
            Double value = number(item, "value");
            if (com.github.enerccio.nomd.domain.model.impl.OwnNutrient.isOwnCode(code) && value != null) {
                if (value < 0) {
                    throw new IllegalArgumentException(code + " is less than 0");
                }
                values.put(code, value);
            }
        }
        return values;
    }

    /** The nutrient values of a body ({@code [{"code", "value"}]}); an unknown code is refused, an own nutrient's left out. */
    public static Map<Nutrient, Double> nutrients(JsonObject json, String name) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (JsonObject item : objects(json, name)) {
            String code = requiredString(item, "code");
            if (com.github.enerccio.nomd.domain.model.impl.OwnNutrient.isOwnCode(code)) {
                continue;
            }
            Nutrient nutrient = Nutrient.ofCode(code);
            if (nutrient == null) {
                throw new IllegalArgumentException("No nutrient " + code);
            }
            Double value = number(item, "value");
            if (value != null) {
                if (value < 0) {
                    throw new IllegalArgumentException(code + " is less than 0");
                }
                values.put(nutrient, value);
            }
        }
        return values;
    }

    public static JsonObject portion(Portion portion) {
        JsonObject json = new JsonObject();
        json.addProperty("key", portion.key());
        json.addProperty("name", portion.name());
        put(json, "grams", portion.grams());
        put(json, "servings", portion.servings());
        put(json, "units", portion.units());
        return json;
    }

    public static JsonArray portions(List<Portion> portions) {
        JsonArray array = new JsonArray();
        if (portions != null) {
            portions.forEach(p -> array.add(portion(p)));
        }
        return array;
    }

    /** The portions of a body: a portion without a key gets one from its name. */
    public static List<Portion> portions(JsonObject json, String name) {
        return portions(json, name, null);
    }

    /**
     * The portions of a body: a portion without a key gets one; one without a name keeps the name of the portion of
     * {@code current} with its key, else is named by its amount ({@code 150 g}, {@code 1/4}, {@code 2 units}); one
     * with neither a name nor an amount is left out.
     */
    public static List<Portion> portions(JsonObject json, String name, List<Portion> current) {
        List<Portion> list = new ArrayList<>();
        for (JsonObject item : objects(json, name)) {
            String portionName = string(item, "name");
            String key = string(item, "key");
            if (portionName == null && key != null && current != null) {
                portionName = current.stream().filter(p -> key.equals(p.key()) && p.name() != null
                        && !p.name().isBlank()).map(Portion::name).findFirst().orElse(null);
            }
            if (portionName == null) {
                portionName = nameByAmount(number(item, "grams"), number(item, "servings"), number(item, "units"));
                if (portionName == null) {
                    continue;
                }
            }
            list.add(new Portion(key == null ? "p-" + java.util.UUID.randomUUID().toString().substring(0, 8) : key, portionName,
                    number(item, "grams"), number(item, "servings"), number(item, "units")));
        }
        return list;
    }

    private static String nameByAmount(Double grams, Double servings, Double units) {
        if (servings != null && servings > 0) {
            return "1/" + plain(servings);
        }
        if (units != null && units > 0) {
            return plain(units) + " units";
        }
        if (grams != null && grams > 0) {
            return plain(grams) + " g";
        }
        return null;
    }

    private static String plain(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(Math.round(value * 10) / 10.0);
    }

    public static <E extends Enum<E>> E enumOf(Class<E> type, String value) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not a " + type.getSimpleName() + ": " + value);
        }
    }

    public static String enumName(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Unused helper kept generic for lists of strings. */
    static <T> JsonArray strings(Collection<T> items, Function<T, String> each) {
        JsonArray array = new JsonArray();
        items.forEach(item -> array.add(each.apply(item)));
        return array;
    }
}
