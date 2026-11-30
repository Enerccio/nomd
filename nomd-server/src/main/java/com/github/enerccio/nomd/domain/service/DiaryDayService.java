package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import java.time.LocalDate;
import java.util.List;

public interface DiaryDayService extends ExtendableService<DiaryDay, DiaryDayRepository> {

    /** The user's row of the day, {@code null} when there is none (not completed, no note). */
    DiaryDay findDay(LocalDate day) throws Exception;

    /** Marks the day completed or not, creating its row when needed. */
    DiaryDay setCompleted(LocalDate day, boolean completed) throws Exception;

    /** Sets the note of the day, creating its row when needed. */
    DiaryDay setNote(LocalDate day, String note) throws Exception;

    /** The user's completed days from and to (both included). */
    List<LocalDate> findCompletedDays(LocalDate from, LocalDate to) throws Exception;

}
