package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import java.util.List;

public interface BatchRepository extends ExtendableRepository<Batch> {

    /** The user's open batches, oldest first. */
    List<Batch> findOpen(User user) throws Exception;

    /** The batches (open or closed) of the recipe. */
    List<Batch> findByRecipe(Food recipe) throws Exception;

    /** The id of the last diary entry saved (any user's), 0 when there is none: a weighing counts the entries after it. */
    long lastEntryId() throws Exception;

}
