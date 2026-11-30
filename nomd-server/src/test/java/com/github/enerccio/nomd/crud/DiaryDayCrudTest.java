package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DiaryDayCrudTest extends ExtendableCrudContract<DiaryDay> {

    @Autowired
    private DiaryDayService service;

    @Override
    protected OwnedService<DiaryDay, ?> service() {
        return service;
    }

    @Override
    protected DiaryDay newEntity() throws Exception {
        DiaryDay day = new DiaryDay();
        day.setDay(LocalDate.of(2026, 3, 4));
        day.setNote("a long walk");
        return day;
    }

    @Override
    protected void assertCreated(DiaryDay loaded) {
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 3, 4));
        assertThat(loaded.getNote()).isEqualTo("a long walk");
        assertThat(loaded.isCompleted()).isFalse();
    }

    @Override
    protected void modify(DiaryDay entity) {
        entity.setCompleted(true);
        entity.setNote(null);
    }

    @Override
    protected void assertModified(DiaryDay loaded) {
        assertThat(loaded.isCompleted()).isTrue();
        assertThat(loaded.getNote()).isNull();
    }
}
