package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.traits.LLMField;
import com.github.enerccio.llm.commons.domain.traits.LLMSchema;

import java.util.List;

/**
 * The prompts of translating names (Admin → Food databases): the names of a food database's foods, or the texts of the
 * exercise activities, a chunk at a time, numbered; the model answers with every number and its name in the language
 * ({@link Translated}). {@code %s} is the language's English name.
 */
public final class TranslationPrompts {

    /** The system message of food names. */
    public static final String FOODS = """
            You translate the names of foods from a food composition database into %1$s. Each name comes with a \
            number. Translate each one as a native speaker of %1$s would name the food in a nutrition table or a \
            cookbook: keep every detail (raw, cooked, boiled, without skin, the fat content, percentages, the part of \
            the animal or plant), use the natural word order of %1$s, keep numbers and units. Do not add or leave out \
            anything, do not explain. A name already in %1$s stays as it is; a brand or product name stays as it is. \
            Answer with every number given, once, with its name in %1$s.
            """;

    /** The system message of the exercise activities' texts. */
    public static final String ACTIVITIES = """
            You translate texts of the Compendium of Physical Activities into %1$s: headings (a kind of activity), \
            activities, and the efforts or variants of an activity. Each text comes with a number. Translate each one \
            as a native speaker of %1$s would write it in a fitness app: short, keeping every detail (speed, intensity, \
            weights, numbers and units). Do not add or leave out anything, do not explain. Answer with every number \
            given, once, with its text in %1$s.
            """;

    private TranslationPrompts() {
    }

    /** The answer: the translations of the numbered names. */
    @LLMSchema(description = "The names translated, one for every number given")
    public record Translated(@LLMField(description = "Every number given, once, with its translation") List<Item> names) {

        /** One translated name. */
        public record Item(@LLMField(description = "The number of the name") int number,
                           @LLMField(description = "The name translated") String name) {
        }
    }
}
