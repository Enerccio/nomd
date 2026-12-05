package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import java.time.LocalDate;
import java.util.List;

public interface DiaryDayRepository extends ExtendableRepository<DiaryDay> {

    /** The user's row of the day, {@code null} when there is none. */
    DiaryDay findByDay(User user, LocalDate day) throws Exception;

    /** The user's rows of the days from and to (both included), oldest first. */
    List<DiaryDay> findDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The user's completed days from and to (both included). */
    List<LocalDate> findCompletedDays(User user, LocalDate from, LocalDate to) throws Exception;

}
