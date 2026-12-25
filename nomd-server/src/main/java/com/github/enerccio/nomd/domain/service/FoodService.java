package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.FoodRepository;

import java.util.List;
import java.util.Map;

/**
 * Foods, their nutrient values and recipes. The current user sees their own foods and the shared ones; only
 * administrators (or the application's own work) change shared foods.
 * <p>
 * The foods of the reference databases live in their files ({@code ReferenceStore}); what the searches find there and
 * is not used yet is a <em>transient</em> food: no id, read only, its values read from the file. Using one (logging,
 * a recipe, a reference in a data file) stores a copy as a shared food first ({@link #cache(Food)}), which an import of
 * the database's next release refreshes.
 */
public interface FoodService extends ExtendableService<Food, FoodRepository> {

    /**
     * The user's and the shared foods with every word of the text at the start of a word of their name, brand or
     * aliases (diacritics do not matter; the stored foods when blank), the user's own first, then the reference
     * databases' best matches; when no food has every word, the same with mistyped words corrected
     * ({@link #correctTypos}), else those with all but one (else with any). A barcode (8 to 14 digits)
     * finds the foods with it first. {@code limit <= 0} for all.
     */
    List<Food> search(String text, int limit) throws Exception;

    /**
     * Shared foods that may be what a name means, for matching: any word of the name counts, the foods sharing the
     * most (and the rarest) words first, words in the food's name weighing more than in its aliases.
     */
    List<Food> findSharedCandidates(String name, int limit) throws Exception;

    /**
     * The user's own foods that may be what a name means: any word of the name counts, the foods sharing the most (and
     * the rarest) words first.
     */
    List<Food> findOwnCandidates(String name, int limit) throws Exception;

    /**
     * The shared foods (the food databases) with every word of the text at the start of a word of their name, brand or
     * aliases, the best matches first; when none has all, the same with mistyped words corrected, else those with all
     * but one (else any); a barcode (8 to 14 digits)
     * finds the foods with it first; none for a text without words.
     */
    List<Food> searchShared(String text, int limit) throws Exception;

    /** What {@link #searchSharedCorrected} found: the foods, and the text corrected for them ({@code null}: as typed). */
    record SharedSearch(List<Food> foods, String corrected) {
    }

    /** {@link #searchShared}, saying which mistyped words it corrected. */
    SharedSearch searchSharedCorrected(String text, int limit) throws Exception;

    /**
     * The text with its mistyped words corrected, {@code null} when it has none: a word of 4 letters or more without
     * digits that no word of the foods' indexes starts with (or only rarely, beside a word 50 times as common) becomes the
     * closest index word (one typing mistake, two from 8
     * letters; the one the most foods have among those as close). The searches use it when no food has every word.
     */
    String correctTypos(String text) throws Exception;

    /** The visible foods with the barcode, the user's own first, then the stored shared ones, then the reference databases'. */
    List<Food> findByBarcode(String barcode) throws Exception;

    /**
     * The visible food of a source's id (to find a food imported or fetched before), a reference database's food cached
     * when it is not stored yet; {@code null} when there is none.
     */
    Food findBySource(String source, String sourceId) throws Exception;

    /**
     * The stored food of a food: a transient reference food is cached (stored as a shared food, or the copy stored
     * before, its values from the file); a stored food is returned as it is.
     */
    Food cache(Food food) throws Exception;

    /**
     * Updates a cached reference food from its database's food (name, category, portions, values): an import of the
     * database's next release. Administrators and the application's own work only.
     */
    Food updateCached(Food cached, ImportedFood item) throws Exception;

    /**
     * Stores a product a database was asked for online as a shared food, as {@link #cache} does with one of its file;
     * the stored one when there is one. For the service that asked, never with what a user typed.
     */
    Food storeFound(ImportedFood item) throws Exception;

    /** The stored shared foods (the cached copies) of a reference database. */
    List<Food> findCached(String source) throws Exception;

    /**
     * Copies the translated names of a reference database's foods from its file to their cached copies (after a
     * translation of the database). Administrators only.
     *
     * @return how many cached foods changed
     */
    int refreshTranslatedNames(String source) throws Exception;

    /** The food of the id when the user may see it (their own or shared, not deleted), else {@code null}. */
    Food findVisible(long id) throws Exception;

    /**
     * The visible food of a source's id without caching it: the stored one, else the reference database's food as a
     * transient food (for a look that is no use of it); {@code null} when there is none.
     */
    Food findReference(String source, String sourceId) throws Exception;

    /** The food of the uuid when the user may see it (their own or shared, not deleted), else {@code null}. */
    Food findVisible(String uuid) throws Exception;

    /** The stored shared food (no owner) of a source's id, deleted or not, {@code null} when there is none. */
    Food findSharedBySource(String source, String sourceId) throws Exception;

    /** How many foods each reference database's file has, by source code. */
    Map<String, Long> countSharedBySource() throws Exception;

    /** Saves a food shared by every user (no owner): administrators and the application's own work only. */
    Food saveShared(Food food) throws Exception;

    /**
     * Gives a food of the user's (a custom food or a recipe) a photo, replacing the one it had, or takes it away.
     *
     * @param photoName the photo's file name
     * @param photo     the photo's bytes (scaled already), {@code null} to remove the photo
     * @return the food as saved
     */
    Food setPhoto(Food food, String photoName, byte[] photo) throws Exception;

    /** The food's photo, {@code null} when it has none (or it is gone). */
    Resource photo(Food food) throws Exception;

    /**
     * Adds a photo to a food of the user's (its label, the ingredients): the main one when it has none, else after
     * the others.
     *
     * @param photoName the photo's file name
     * @param photo     the photo's bytes (scaled already)
     * @return the food as saved
     */
    Food addPhoto(Food food, String photoName, byte[] photo) throws Exception;

    /** Takes one of the food's photos away (the next becomes the main one); the food as it is when it has not that one. */
    Food removePhoto(Food food, String photo) throws Exception;

    /** All the food's photos, the main one first (those gone are left out). */
    List<Resource> photos(Food food) throws Exception;

    /** One of the food's photos by its uuid, {@code null} when the food has not that one. */
    Resource photo(Food food, String photo) throws Exception;

    /**
     * A search of the user's own foods, supplements and recipes. Every part may be left out ({@code null}).
     *
     * @param text     words that must all be in the food's name (or a translation of it), brand, category, aliases or
     *                 notes (case and diacritics do not matter)
     * @param kinds    the kinds searched; empty or {@code null} for every kind
     * @param category the category (case does not matter)
     * @param from     the first day the food was created on
     * @param to       the last day it was created on (included)
     * @param nutrient a nutrient the food must have between {@code min} and {@code max} per 100 g (per unit for a
     *                 supplement), in the nutrient's unit
     * @param hasNote  only the foods with notes
     * @param forward  searched from {@code from} (else the first food) onwards, the oldest first; else back from
     *                 {@code to} (else today), the newest first
     * @param byName   the results by name; else by the day created, the newest first
     * @param limit    the most foods found (from the start, in the direction searched)
     */
    record OwnSearch(String text, java.util.Set<FoodKind> kinds, String category, java.time.LocalDate from,
                     java.time.LocalDate to, Nutrient nutrient, Double min, Double max, boolean hasNote,
                     boolean forward, boolean byName, int limit) {
    }

    /** The user's own foods that match the search, sorted as it asks. */
    List<Food> searchOwn(OwnSearch search) throws Exception;

    /** The food's values, per 100 g (per unit for a supplement), in catalog order. */
    Map<Nutrient, Double> getNutrients(Food food) throws Exception;

    /** The food's values of own nutrients ({@code OwnNutrient}), of anyone: code to amount. */
    Map<String, Double> getOwnValues(Food food) throws Exception;

    /** Every value of the food by its code, the catalog's and own nutrients'. */
    Map<String, Double> getAllValues(Food food) throws Exception;

    /**
     * Sets values of own nutrients on the user's own food: each code given gets its amount, {@code null} removes it;
     * codes not given stay.
     *
     * @throws IllegalArgumentException for a code that is not an own nutrient's
     */
    void setOwnValues(Food food, Map<String, Double> values) throws Exception;

    /**
     * The values of a diary entry's food per 100 g (per unit): those the entry kept when it was logged (a supplement's),
     * else the food's.
     */
    Map<Nutrient, Double> getEntryNutrients(DiaryEntry entry) throws Exception;

    /** The user's own version of a shared food (stored or a database's transient one), {@code null} when they have none. */
    Food versionOf(Food food) throws Exception;

    /** The shared food a version of the user's is based on, {@code null} for any other food or when it is gone. */
    Food original(Food version) throws Exception;

    /**
     * Puts the food {@code to} in place of {@code from} in the user's recipes (their values are not computed here); returns
     * how many ingredients changed.
     */
    int moveIngredients(Food from, Food to) throws Exception;

    /** The foods with the user's versions in place of their originals, each once, in the same order. */
    List<Food> withVersions(List<Food> foods) throws Exception;

    /** Where the food's values came from: the source all of them share, {@code null} when there are none or they differ. */
    String getValueSource(Food food) throws Exception;

    /** Where one of the food's values came from, {@code null} for the food's own source (or when it is unknown). */
    String getValueSource(Food food, Nutrient nutrient) throws Exception;

    /** Where each of the food's values came from, by nutrient; a value of the food's own source is left out. */
    Map<Nutrient, String> getValueSources(Food food) throws Exception;

    /**
     * Replaces the food's values. A nutrient not in the map becomes unknown. With {@code valueSource} {@code null} (the
     * user's edit) a value that did not change keeps where it came from.
     *
     * @param valueSource where the values came from, {@code null} for the food's own source
     */
    void setNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception;

    /**
     * Sets one of the food's values and where it came from, the others as they are ({@code amount} {@code null}: it
     * becomes unknown). The recipes using the food are not computed again ({@code FoodEditService.setValue} does it).
     */
    void setNutrient(Food food, Nutrient nutrient, Double amount, String valueSource) throws Exception;

    /** The recipe's ingredients, in their order. */
    List<RecipeIngredient> getIngredients(Food recipe) throws Exception;

    /**
     * Replaces the recipe's ingredients (each with its food, and an amount in one of the food's portions or grams),
     * resolves their grams and computes the recipe.
     *
     * @return the recipe as saved
     */
    Food setIngredients(Food recipe, List<RecipeIngredient> ingredients) throws Exception;

    /**
     * Replaces the recipe's ingredients as they are given (food, grams, amount and note), without resolving portions
     * and without computing the recipe: for an import whose values come with the recipe.
     */
    void setIngredientsAsGiven(Food recipe, List<RecipeIngredient> ingredients) throws Exception;

    /**
     * What a recipe's ingredients give.
     *
     * @param rawWeight   the ingredients' grams (supplements, counted in units, do not weigh)
     * @param finalWeight the weight the values are divided by: the cooked weight, or the raw one when not weighed
     * @param totals      the whole dish's values; what the dish gained or lost in cooking is water
     * @param per100      the values per 100 g of the final weight
     */
    record RecipeValues(double rawWeight, Double finalWeight, Map<Nutrient, Double> totals,
                        Map<Nutrient, Double> per100) {
    }

    /**
     * Computes the values of ingredients (each a food, stored or transient, with its grams, or its amount in a portion
     * or grams) without saving anything: what a recipe being edited shows. The difference between the cooked and the
     * raw weight is water (a soup that boiled down lost water, pasta that was cooked took it in); the water is never
     * below zero.
     *
     * @param cookedWeight what the finished dish weighs, {@code null} when it was not weighed
     */
    RecipeValues computeValues(List<RecipeIngredient> ingredients, Double cookedWeight) throws Exception;

    /**
     * Computes a recipe from its ingredients: the raw weight, the weights of its portions by count, and the values per
     * 100 g of the cooked weight (the raw weight when it was not weighed), stored as the recipe's values (see
     * {@link #computeValues}).
     *
     * @return the recipe as saved
     */
    Food computeRecipe(Food recipe) throws Exception;

    /** The recipes (visible to nobody in particular: the ids) that use the food, to compute them again after it changed. */
    List<Long> findRecipeIdsUsing(Food food) throws Exception;

}
