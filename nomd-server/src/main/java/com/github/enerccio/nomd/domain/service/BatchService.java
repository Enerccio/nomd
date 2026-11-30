package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.BatchRepository;
import java.time.LocalDate;
import java.util.List;

public interface BatchService extends ExtendableService<Batch, BatchRepository> {

    /** The user's open batches, oldest first. */
    List<Batch> findOpen() throws Exception;

    /** The batches of the recipe. */
    List<Batch> findByRecipe(Food recipe) throws Exception;

    /** Takes grams out of the batch (a portion eaten from it); never below zero. */
    Batch take(Batch batch, double grams) throws Exception;

    /** Closes the batch as finished or discarded on the day. */
    Batch close(Batch batch, BatchStatus status, LocalDate day) throws Exception;

}
