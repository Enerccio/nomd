package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.BatchRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * The storage of the user's recipes: a recipe put in the fridge (or the freezer) is an open {@link Batch}, in a
 * container or none, with what is left and how long it keeps. The diary's entries of a stored recipe are taken from
 * it; a weighing of what is left can log the difference.
 */
public interface BatchService extends ExtendableService<Batch, BatchRepository> {

    /** The user's open batches, oldest first. */
    List<Batch> findOpen() throws Exception;

    /** The batches of the recipe. */
    List<Batch> findByRecipe(Food recipe) throws Exception;

    /** The recipe's storage: its open batch, {@code null} when it is not stored. */
    Batch storage(Food recipe) throws Exception;

    /**
     * Stores the user's recipe (its open batch when it has one): made on {@code madeOn} (the user's today when
     * {@code null}), in the fridge, what is left the recipe's final weight less what the diary has of it already.
     */
    Batch store(Food recipe, LocalDate madeOn) throws Exception;

    /**
     * Puts what a cooking made into the recipe's storage: added to what is left there, else a new one made on the
     * cooking's day in the fridge. An empty storage is closed as
     * eaten up first, one past its use-by day as thrown away. What the diary has of the
     * recipe on that day without a storage was eaten of it. The cooking is told what was done (not saved here).
     *
     * @param weight grams, {@code null} when not known
     */
    Batch storeCooked(Cooking cooking, Food recipe, Double weight) throws Exception;

    /**
     * Takes back what {@link #storeCooked} did, of a cooking that no longer counts: a storage made by cooking goes when no
     * other cooking put something into it, and one closed for it is open again.
     */
    void takeBack(Cooking cooking) throws Exception;

    /**
     * Changes the storage: the container ({@code null}: none), the place, the day it was made and the days it keeps
     * ({@code null}: unknown, it never expires).
     */
    Batch change(Batch batch, Cookware container, StoragePlace place, LocalDate madeOn, Integer keepForDays)
            throws Exception;

    /** Sets how long it keeps and where, with why (the language model's gauge); the place stays when {@code null}. */
    Batch keepFor(Batch batch, int days, StoragePlace place, String note) throws Exception;

    /**
     * Grams left: as last weighed, less the diary's entries (eaten, not planned) taken from it since, with what cookings put
     * into it and less what they took for other recipes since; {@code null} when
     * it was never weighed and the recipe has no weight.
     */
    Double remaining(Batch batch) throws Exception;

    /**
     * The food's weight of what the scale shows: less the container's empty weight and its lid's with {@code withLid};
     * the whole of it without a container.
     */
    double net(Batch batch, double scale, boolean withLid);

    /**
     * Weighs what is left: the scale with the food in the container ({@code moveTo}: the food moved into that piece,
     * which becomes its container; {@code null}: the batch's own). Nothing is logged.
     */
    Batch weigh(Batch batch, double scale, boolean withLid, Cookware moveTo) throws Exception;

    /**
     * Logs what was eaten as what is left now taken from what was left: the scale with the container (its lid with
     * {@code withLid}); the batch is weighed with it. More left than there was is refused
     * ({@link IllegalArgumentException}).
     */
    DiaryEntry logRemaining(LocalDate day, Batch batch, double scale, boolean withLid, String mealGroup, String time)
            throws Exception;

    /** Closes the batch as eaten up or thrown away on the day. */
    Batch close(Batch batch, BatchStatus status, LocalDate day) throws Exception;

    /** Whether the batch is past its use-by day (the user's today). */
    boolean isExpired(Batch batch) throws Exception;

    /**
     * The ids of the recipes the diary's search leaves out: stored and past their use-by day, or eaten up or thrown away
     * last.
     */
    Set<Long> hiddenRecipes() throws Exception;

    /** The ids of the recipes whose last storage is closed as eaten up. */
    Set<Long> eatenUpRecipes() throws Exception;

    /**
     * Whether each recipe is eaten up: its last storage is closed as eaten up. A recipe never stored is not in the map.
     *
     * @return the recipes' ids to whether they are eaten up
     */
    java.util.Map<Long, Boolean> eatenUp(java.util.Collection<Food> recipes) throws Exception;

    /**
     * Marks the recipes eaten up or not. On: an open storage is closed as eaten up
     * today, a thrown-away one counts as eaten up instead, and a recipe never stored gets a storage made on its day,
     * closed as eaten up. Off: an eaten-up recipe's last storage is opened again, one that was only marked is not stored
     * again; one never stored or thrown away is left. Only the user's own recipes.
     *
     * @return how many recipes changed
     */
    int setEatenUp(java.util.Collection<Food> recipes, boolean eaten) throws Exception;

}
