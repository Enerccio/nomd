package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SupplementStackCrudTest extends ExtendableCrudContract<SupplementStack> {

    @Autowired
    private SupplementStackService service;

    @Override
    protected OwnedService<SupplementStack, ?> service() {
        return service;
    }

    @Override
    protected SupplementStack newEntity() throws Exception {
        SupplementStack s = new SupplementStack();
        s.setName("Morning");
        s.setItems(List.of(new SupplementStack.Item(7L, 2.0, null)));
        s.setDays(Set.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY));
        s.setTime("08:00");
        s.setAutoLog(true);
        s.setActiveFrom(LocalDate.of(2026, 1, 5));
        return s;
    }

    @Override
    protected void assertCreated(SupplementStack loaded) {
        assertThat(loaded.getName()).isEqualTo("Morning");
        assertThat(loaded.getItems()).containsExactly(new SupplementStack.Item(7L, 2.0, null));
        assertThat(loaded.getDays()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
        assertThat(loaded.getTime()).isEqualTo("08:00");
        assertThat(loaded.isAutoLog()).isTrue();
        assertThat(loaded.getActiveFrom()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(loaded.isPlannedOn(LocalDate.of(2026, 1, 8))).isTrue();
        assertThat(loaded.isPlannedOn(LocalDate.of(2026, 1, 7))).isFalse();
        assertThat(loaded.isPlannedOn(LocalDate.of(2026, 1, 1))).isFalse();
    }

    @Override
    protected void modify(SupplementStack entity) {
        entity.setDays(Set.of());
        entity.setAutoLog(false);
    }

    @Override
    protected void assertModified(SupplementStack loaded) {
        assertThat(loaded.isEveryDay()).isTrue();
        assertThat(loaded.getDays()).hasSize(7);
        assertThat(loaded.isAutoLog()).isFalse();
    }
}
