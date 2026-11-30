package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.repository.ExerciseRepository;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import java.time.LocalDate;
import java.util.List;

public class ExerciseServiceImpl extends ExtendableServiceImpl<Exercise, ExerciseRepository> implements ExerciseService {

    @Override
    @CommonTxReadOnly
    public List<Exercise> findDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findByDays(currentUser, from, to);
    }
}
