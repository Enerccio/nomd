package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;

import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Translates the names of the food databases' foods and the exercise activities' texts into a language with a language
 * model chosen for it (Admin → Food databases): an administrator translates a whole database once, so its foods are
 * shown and found in the users' language. The names are sent a chunk at a time; what is translated is kept (in the
 * database's file, see {@code ReferenceStore}), so a translation that stops goes on where it stopped, and a newer
 * release of the database keeps the names of the foods that did not change. Nutrient values are never sent or touched.
 */
public interface NameTranslationService {

    /** How many names go to the model in one request. */
    int CHUNK = 100;

    /**
     * @param translated names translated and kept
     * @param failed     names the model gave no translation for (or whose request failed); a next run tries them again
     */
    record Result(int translated, int failed) {
    }

    /** Told how far a translation is. */
    interface Progress {

        /**
         * @param done  names done so far (translated or failed)
         * @param total names to do in this run
         */
        void progress(int done, int total);
    }

    /** Whether a translation is running (one at a time). */
    boolean isRunning();

    /** The AI that translates, {@code null} when none is chosen (or it was deleted). */
    AI model() throws Exception;

    /** The AIs of the current user (an administrator) to choose from. */
    List<AI> models() throws Exception;

    /** Chooses the AI that translates ({@code null}: none). Administrators only. */
    void setModel(AI ai) throws Exception;

    /** The language the names were last translated into, {@code null} for none. */
    String language() throws Exception;

    /**
     * How many of the database's foods have a name in each language (language code → count).
     */
    Map<String, Long> counts(FoodDatabase database) throws Exception;

    /** How many of the activities' texts there are, and how many of them are translated into the language. */
    int[] activityCounts(String language) throws Exception;

    /**
     * Translates the names of the database's foods not translated into the language yet, then the cached copies of
     * its foods get them. Administrators only.
     *
     * @param language  the language's code ({@code cs})
     * @param progress  told how far it is; may be {@code null}
     * @param cancelled asked between chunks; a stop keeps what was translated
     * @throws IllegalStateException    when no AI is chosen, or a translation is running
     * @throws IllegalArgumentException when the database's names are not translated (branded products) or it has no file
     * @throws SecurityException        when the user is not an administrator
     */
    Result translateFoods(FoodDatabase database, String language, Progress progress, BooleanSupplier cancelled)
            throws Exception;

    /** Translates the exercise activities' texts not translated into the language yet. As {@link #translateFoods}. */
    Result translateActivities(String language, Progress progress, BooleanSupplier cancelled) throws Exception;
}
