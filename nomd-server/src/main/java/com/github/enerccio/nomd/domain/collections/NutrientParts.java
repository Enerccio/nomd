package com.github.enerccio.nomd.domain.collections;

import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The totals that are the sum of their parts, counted from those parts when a food does not give the total itself: a
 * label or a capsule that lists ALA, EPA and DHA but no omega-3, or soluble and insoluble fiber but no fiber. Only what
 * is eaten is counted this way (a day's totals, its foods' rows, statistics); a food keeps the values it was given, and
 * nothing computed is stored. A total the food gives is never replaced, even when its parts add up to more.
 * <p>
 * Carbohydrates, fat, protein and vitamin A are not among them: their parts are not all of them (fat's fatty acids
 * leave out the glycerol, the amino acids are rarely all known) or not in one unit.
 */
public final class NutrientParts {

    /** Each total with its parts, a total before the totals made of it (omega-3 before polyunsaturated). */
    private static final Map<Nutrient, List<Nutrient>> SUMS = new LinkedHashMap<>();

    static {
        SUMS.put(Nutrient.OMEGA_3, List.of(Nutrient.ALA, Nutrient.EPA, Nutrient.DHA));
        SUMS.put(Nutrient.OMEGA_6, List.of(Nutrient.LA, Nutrient.AA));
        SUMS.put(Nutrient.POLYUNSATURATED, List.of(Nutrient.OMEGA_3, Nutrient.OMEGA_6));
        SUMS.put(Nutrient.FIBER, List.of(Nutrient.FIBER_SOLUBLE, Nutrient.FIBER_INSOLUBLE));
        // added sugars are among these, not beside them
        SUMS.put(Nutrient.SUGARS, List.of(Nutrient.SUCROSE, Nutrient.GLUCOSE, Nutrient.FRUCTOSE, Nutrient.LACTOSE,
                Nutrient.MALTOSE, Nutrient.GALACTOSE));
    }

    private NutrientParts() {
    }

    /** One food's values with each missing total counted from its parts it has; the map itself when none is missing. */
    public static Map<Nutrient, Double> withTotals(Map<Nutrient, Double> values) {
        if (values == null) {
            return null;
        }
        Map<Nutrient, Double> filled = null;
        for (Map.Entry<Nutrient, List<Nutrient>> sum : SUMS.entrySet()) {
            Map<Nutrient, Double> current = filled == null ? values : filled;
            if (current.get(sum.getKey()) != null) {
                continue;
            }
            Double total = sumOf(current, sum.getValue());
            if (total != null) {
                if (filled == null) {
                    filled = values.isEmpty() ? new EnumMap<>(Nutrient.class) : new EnumMap<>(values);
                }
                filled.put(sum.getKey(), total);
            }
        }
        return filled == null ? values : filled;
    }

    /** The same for values by code (the user's own nutrients pass through). */
    public static Map<String, Double> withTotalCodes(Map<String, Double> values) {
        Map<String, Double> filled = null;
        for (Map.Entry<Nutrient, List<Nutrient>> sum : SUMS.entrySet()) {
            Map<String, Double> current = filled == null ? values : filled;
            if (current.get(sum.getKey().getCode()) != null) {
                continue;
            }
            Double total = null;
            for (Nutrient part : sum.getValue()) {
                Double amount = current.get(part.getCode());
                if (amount != null) {
                    total = (total == null ? 0 : total) + amount;
                }
            }
            if (total != null) {
                if (filled == null) {
                    filled = new LinkedHashMap<>(values);
                }
                filled.put(sum.getKey().getCode(), total);
            }
        }
        return filled == null ? values : filled;
    }

    /** The codes with the codes of their parts (and the parts' parts), for counting those totals. */
    public static Set<String> withPartCodes(Collection<String> codes) {
        Set<String> all = new LinkedHashSet<>(codes);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Map.Entry<Nutrient, List<Nutrient>> sum : SUMS.entrySet()) {
                if (all.contains(sum.getKey().getCode())) {
                    for (Nutrient part : sum.getValue()) {
                        grew |= all.add(part.getCode());
                    }
                }
            }
        }
        return all;
    }

    /** Whether the nutrient is counted from its parts when a food lacks it. */
    public static boolean isSum(Nutrient nutrient) {
        return SUMS.containsKey(nutrient);
    }

    private static Double sumOf(Map<Nutrient, Double> values, List<Nutrient> parts) {
        Double total = null;
        for (Nutrient part : parts) {
            Double amount = values.get(part);
            if (amount != null) {
                total = (total == null ? 0 : total) + amount;
            }
        }
        return total;
    }
}
