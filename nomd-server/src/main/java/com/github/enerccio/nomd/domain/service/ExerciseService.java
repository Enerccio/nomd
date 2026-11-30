package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.ExerciseRepository;
import java.time.LocalDate;
import java.util.List;

public interface ExerciseService extends ExtendableService<Exercise, ExerciseRepository> {

    /** The user's exercise of the days from and to (both included). */
    List<Exercise> findDays(LocalDate from, LocalDate to) throws Exception;

}
