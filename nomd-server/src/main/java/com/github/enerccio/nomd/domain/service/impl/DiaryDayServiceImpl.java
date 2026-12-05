package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.repository.DiaryDayRepository;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.webhook.WebhookEvents;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.util.List;

public class DiaryDayServiceImpl extends ExtendableServiceImpl<DiaryDay, DiaryDayRepository> implements DiaryDayService {

    // the webhooks' events: a day finished, an evaluation written
    @Autowired
    @Lazy
    private WebhookEvents webhookEvents;

    @Override
    @CommonTxReadOnly
    public DiaryDay findDay(LocalDate day) throws Exception {
        return getRepository().findByDay(currentUser, day);
    }

    @Override
    @CommonTx
    public DiaryDay setCompleted(LocalDate day, boolean completed) throws Exception {
        DiaryDay row = dayRow(day);
        boolean finishing = completed && !row.isCompleted();
        row.setCompleted(completed);
        DiaryDay saved = save(row);
        if (finishing) {
            webhookEvents.dayFinished(day);
        }
        return saved;
    }

    @Override
    @CommonTx
    public DiaryDay setAiNote(LocalDate day, String note) throws Exception {
        DiaryDay row = dayRow(day);
        row.setAiNote(note == null || note.isBlank() ? null : note);
        row.setAiNoteAt(note == null || note.isBlank() ? null
                : java.time.LocalDateTime.now().withNano(0).toString());
        DiaryDay saved = save(row);
        webhookEvents.evaluationReady(day, note);
        return saved;
    }

    @Override
    @CommonTx
    public DiaryDay setNote(LocalDate day, String note) throws Exception {
        DiaryDay row = dayRow(day);
        row.setNote(note == null || note.isBlank() ? null : note);
        return save(row);
    }

    @Override
    @CommonTxReadOnly
    public java.util.Set<Long> findSkippedStacks(LocalDate day) throws Exception {
        DiaryDay row = getRepository().findByDay(currentUser, day);
        return row == null ? java.util.Set.of() : row.getSkippedStacks();
    }

    @Override
    @CommonTx
    public void setStackSkipped(LocalDate day, long stack, boolean skipped) throws Exception {
        DiaryDay row = dayRow(day);
        java.util.Set<Long> ids = row.getSkippedStacks();
        if (skipped ? ids.add(stack) : ids.remove(stack)) {
            row.setSkippedStacks(ids);
            save(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<LocalDate> findCompletedDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findCompletedDays(currentUser, from, to);
    }

    private DiaryDay dayRow(LocalDate day) throws Exception {
        DiaryDay row = getRepository().findByDay(currentUser, day);
        if (row == null) {
            row = new DiaryDay();
            row.setDay(day);
        }
        return row;
    }
}
