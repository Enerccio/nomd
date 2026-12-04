package com.github.enerccio.nomd.domain.model;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A group of the diary (Breakfast, Lunch...): the user names, orders, adds and removes them in the settings. A diary
 * entry stores the group's {@code key}, which never changes, so renaming a group keeps its entries. Entries of a group
 * that is gone, or of none, are in Other, which is always there and is not one of these.
 *
 * @param key  stable: the English name for the default groups (what the Cronometer import writes), else generated
 * @param name what the user calls it
 */
public record MealGroup(String key, String name) {

    /** The groups of a user who has not changed them. */
    public static final List<MealGroup> DEFAULTS = List.of(
            new MealGroup("Breakfast", "Breakfast"),
            new MealGroup("Lunch", "Lunch"),
            new MealGroup("Dinner", "Dinner"),
            new MealGroup("Snacks", "Snacks"));

    /** A new group's key. */
    public static String newKey() {
        return "g-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * The key of the group an entry's stored group stands for: the group of that key, else the group of that name
     * (entries imported with a group's name), else {@code null} (Other).
     */
    public static String resolve(List<MealGroup> groups, String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        for (MealGroup group : groups) {
            if (group.key().equals(stored)) {
                return group.key();
            }
        }
        String lower = stored.trim().toLowerCase(Locale.ROOT);
        for (MealGroup group : groups) {
            if (group.name() != null && group.name().trim().toLowerCase(Locale.ROOT).equals(lower)) {
                return group.key();
            }
        }
        return null;
    }
}
