package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The values the language model may estimate for foods that lack them ({@link #ESTIMABLE}: water, fiber, sugars; labels
 * often leave them out, and similar foods of the databases have them measured). The model proposes them
 * ({@code DiaryAssistantService.estimateNutrients}), the user confirms each, and they are stored with the value source
 * {@link #AI_VALUE_SOURCE}; the recipes using the food are computed again.
 * <p>
 * The vitamins and minerals a food lacks ({@link #MICRO}) are never guessed: the model maps the food to measured foods
 * of the databases ({@link ReferencePart}s, a mix by shares), their values are copied ({@link #referenceValues}) and,
 * once the user confirms them, stored with the value source {@link #REFERENCE_VALUE_SOURCE} followed by the
 * references. Energy, protein, fat and carbohydrates are never estimated (DESIGN.md, Principles).
 */
public interface NutrientEstimateService {

    /** The value source of a value the language model estimated and the user confirmed. */
    String AI_VALUE_SOURCE = "ai-estimate";

    /** The nutrients the language model may estimate, in the order they are shown. */
    List<Nutrient> ESTIMABLE = List.of(Nutrient.WATER, Nutrient.FIBER, Nutrient.SUGARS);

    /**
     * The value source of a vitamin or mineral copied from measured foods of the databases; the stored source is this,
     * {@code ": "} and the references ({@link #describe}).
     */
    String REFERENCE_VALUE_SOURCE = "ai-reference";

    /** The vitamins and minerals that may be copied from measured foods, with caffeine, in the catalog's order. */
    List<Nutrient> MICRO = java.util.Arrays.stream(Nutrient.values())
            .filter(nutrient -> nutrient == Nutrient.CAFFEINE || nutrient.ordinal() >= Nutrient.VITAMIN_B1.ordinal()
                    && nutrient.ordinal() <= Nutrient.FLUORIDE.ordinal())
            .toList();

    /**
     * A measured food of the databases that a food is mapped to, with its share of the mix.
     *
     * @param share percent, the shares of a mix sum to 100
     */
    record ReferencePart(Food food, double share) {
    }

    /** Whether the value source is of a value copied from measured foods. */
    static boolean isReference(String valueSource) {
        return valueSource != null && (valueSource.equals(REFERENCE_VALUE_SOURCE)
                || valueSource.startsWith(REFERENCE_VALUE_SOURCE + ":"));
    }

    /** The references of a value source of {@link #isReference copied} values, empty when it names none. */
    static String referencesOf(String valueSource) {
        return isReference(valueSource) && valueSource.length() > REFERENCE_VALUE_SOURCE.length() + 1
                ? valueSource.substring(REFERENCE_VALUE_SOURCE.length() + 1).strip() : "";
    }

    /** The references as kept with the values: each food's name and share, "Beans, kidney, canned (100 %)". */
    static String describe(List<ReferencePart> parts) {
        List<String> names = new java.util.ArrayList<>();
        for (ReferencePart part : parts) {
            double share = Math.round(part.share() * 10) / 10.0;
            names.add(part.food().getName() + " (" + (share == Math.rint(share) ? String.valueOf(Math.round(share))
                    : String.valueOf(share)) + " %)");
        }
        return String.join(", ", names);
    }

    /**
     * A food that lacks some of the estimable values, reached from the diary or a recipe.
     *
     * @param food     the food (never a recipe or a supplement)
     * @param missing  the estimable nutrients it has no value of, in the order of {@link #ESTIMABLE}
     * @param values   its values per 100 g
     * @param writable whether the user may store its values (their own food; a shared one for an administrator)
     */
    record Candidate(Food food, List<Nutrient> missing, Map<Nutrient, Double> values, boolean writable) {

        /** Its water per 100 g by difference ({@link WaterEstimateService#byDifference}), {@code null} unknown. */
        public Double waterByDifference() {
            return WaterEstimateService.byDifference(values);
        }
    }

    /**
     * Why a value can't be the food's, {@code null} when it can: it is negative, water over 100 g, fiber over
     * 100 g − protein − fat (carbohydrates may be total or available, so not against them), sugars over the
     * carbohydrates.
     */
    static String check(Nutrient nutrient, Double grams, Map<Nutrient, Double> values) {
        if (!ESTIMABLE.contains(nutrient)) {
            return "only " + String.join(", ", ESTIMABLE.stream().map(Nutrient::getCode).toList()) + " are estimated";
        }
        if (grams == null || grams.isNaN() || grams < 0) {
            return "the value must be 0 or more grams per 100 g";
        }
        if (grams > 100) {
            return "the value must be at most 100 g per 100 g";
        }
        if (grams > max(nutrient, values) + 0.05) {
            return switch (nutrient) {
                case FIBER -> "fiber can't be more than 100 g minus protein and fat (" + round(max(nutrient, values))
                        + " g)";
                case SUGARS -> "sugars can't be more than the carbohydrates (" + round(max(nutrient, values)) + " g)";
                default -> "the value must be at most " + round(max(nutrient, values)) + " g per 100 g";
            };
        }
        return null;
    }

    /**
     * The most grams per 100 g of an estimable nutrient the food's other values leave room for: 100 g for water, 100 g
     * − protein − fat for fiber, the carbohydrates for sugars (when known).
     */
    static double max(Nutrient nutrient, Map<Nutrient, Double> values) {
        double protein = values.getOrDefault(Nutrient.PROTEIN, 0.0);
        double fat = values.getOrDefault(Nutrient.FAT, 0.0);
        Double carbs = values.get(Nutrient.CARBS);
        return switch (nutrient) {
            case FIBER -> Math.max(0, Math.min(100, 100 - protein - fat));
            case SUGARS -> carbs == null ? 100 : Math.max(0, Math.min(100, carbs));
            default -> 100;
        };
    }

    private static String round(double grams) {
        return String.valueOf(Math.round(Math.max(0, grams) * 10) / 10.0);
    }

    /** The foods lacking an estimable value the entries reach (down the recipes), each once, by name. */
    List<Candidate> candidates(List<DiaryEntry> entries) throws Exception;

    /** The foods lacking an estimable value the food is or reaches (a recipe's ingredients, down to their foods). */
    List<Candidate> candidates(Food food) throws Exception;

    /** The foods lacking an estimable value of everything the user ever logged (down the recipes). */
    List<Candidate> diaryCandidates() throws Exception;

    /**
     * The foods lacking most vitamins and minerals that the entries reach (down the recipes), each once, by name; their
     * {@code missing} are the {@link #MICRO} nutrients they have no value of (or one copied before).
     */
    List<Candidate> microCandidates(List<DiaryEntry> entries) throws Exception;

    /**
     * The food when it lacks any vitamin or mineral (a recipe: its ingredients lacking most of them, down to their
     * foods), as {@link #microCandidates(List)}.
     */
    List<Candidate> microCandidates(Food food) throws Exception;

    /** The foods lacking most vitamins and minerals of everything the user ever logged (down the recipes). */
    List<Candidate> microDiaryCandidates() throws Exception;

    /** The food's vitamins and minerals that may be copied: those it has no value of, or one copied before. */
    List<Nutrient> microMissing(Food food) throws Exception;

    /**
     * The values of the food's missing vitamins and minerals ({@link #microMissing}) copied from the references, per
     * 100 g: each the sum of the references' values by their shares; a nutrient one of them does not know is left out
     * (unknown is not zero), as are the skipped ones.
     *
     * @throws IllegalArgumentException with the reason, when a reference is not a food of the databases (a recipe, a
     *                                  supplement, the user's own food), a share is not above 0 or the shares do not
     *                                  sum to 100
     */
    Map<Nutrient, Double> referenceValues(Food food, List<ReferencePart> parts, java.util.Collection<Nutrient> skip)
            throws Exception;

    /** The food's vitamins and minerals copied from measured foods, with their references, by nutrient. */
    Map<Nutrient, String> referenced(Food food) throws Exception;

    /**
     * Stores the confirmed vitamins and minerals (per 100 g) as copied from the references, then the recipes using the
     * food are computed again. Only a value the food lacks (or one copied before) is stored. Returns how many recipes
     * were computed.
     */
    int saveReferenced(Food food, Map<Nutrient, Double> values, List<ReferencePart> parts) throws Exception;

    /** The food's values that the language model estimated ({@link #AI_VALUE_SOURCE}). */
    Set<Nutrient> estimated(Food food) throws Exception;

    /**
     * The amounts per 100 g of the food that the language model estimated or copied from measured foods, by nutrient:
     * its own such values, a
     * recipe's from its ingredients (down to their foods) per its final weight, at most its own value (cooking takes
     * water away). Nutrients without any are left out.
     *
     * @param cache food id → result, shared by the calls of one view
     */
    Map<Nutrient, Double> estimatedPer100g(Food food, Map<Long, Map<Nutrient, Double>> cache) throws Exception;

    /**
     * Stores the confirmed values (grams per 100 g, by food and nutrient) as estimated by the language model, then
     * the recipes using the foods are computed again. Only a value the food lacks (or one estimated before) is
     * stored; each is {@linkplain #check checked}. Returns how many recipes were computed.
     */
    int save(Map<Food, Map<Nutrient, Double>> values) throws Exception;
}
