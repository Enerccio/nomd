package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import java.time.LocalDate;
import java.util.List;

public interface ExerciseRepository extends ExtendableRepository<Exercise> {

    /** The user's exercise of the days from and to (both included). */
    List<Exercise> findByDays(User user, LocalDate from, LocalDate to) throws Exception;

}
