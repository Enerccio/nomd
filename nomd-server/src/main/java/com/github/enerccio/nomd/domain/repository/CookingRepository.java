package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.util.List;

public interface CookingRepository extends ExtendableRepository<Cooking> {

    /** The user's cookings, the oldest first. */
    List<Cooking> findMine(User user) throws Exception;

    /** The user's cookings of the recipe, the latest first. */
    List<Cooking> findByRecipe(User user, Food recipe, int limit) throws Exception;

    /** The user's cookings whose food went into the storage, the oldest first. */
    List<Cooking> findByBatch(User user, Batch batch) throws Exception;

    /** The user's cookings after the one of the id, the oldest first. */
    List<Cooking> findAfter(User user, long id) throws Exception;

    /** The id of the last cooking saved (any user's), 0 when there is none: a weighing counts the ones after it. */
    long lastId() throws Exception;

    /** The user's cooking sent with the phone's key, one taken back too, {@code null} for none. */
    Cooking findByKey(User user, String key) throws Exception;

    /** Whether a cooking of any user has the uuid, one in the trash too. */
    boolean isTaken(String uuid) throws Exception;
}
