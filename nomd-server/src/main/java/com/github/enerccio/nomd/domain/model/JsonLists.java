package com.github.enerccio.nomd.domain.model;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

/**
 * Lists kept in an extended attribute as a JSON array string (extended attributes are plain values).
 */
public final class JsonLists {

    private static final Gson GSON = new Gson();

    private JsonLists() {
    }

    /** The list in the string, never {@code null}. */
    public static <T> List<T> read(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        List<T> list = GSON.fromJson(json, TypeToken.getParameterized(List.class, type).getType());
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    /** The string of the list, {@code null} for an empty one. */
    public static String write(List<?> list) {
        return list == null || list.isEmpty() ? null : GSON.toJson(list);
    }
}
