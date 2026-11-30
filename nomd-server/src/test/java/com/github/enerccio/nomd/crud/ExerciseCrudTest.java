package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseCrudTest extends ExtendableCrudContract<Exercise> {

    @Autowired
    private ExerciseService service;

    @Override
    protected OwnedService<Exercise, ?> service() {
        return service;
    }

    @Override
    protected Exercise newEntity() throws Exception {
        Exercise e = new Exercise();
        e.setDay(LocalDate.of(2026, 5, 6));
        e.setName("Cycling");
        e.setMinutes(45.0);
        e.setEnergy(320);
        return e;
    }

    @Override
    protected void assertCreated(Exercise loaded) {
        assertThat(loaded.getName()).isEqualTo("Cycling");
        assertThat(loaded.getMinutes()).isEqualTo(45.0);
        assertThat(loaded.getEnergy()).isEqualTo(320);
    }

    @Override
    protected void modify(Exercise entity) {
        entity.setEnergy(300);
        entity.setName("Cycling, easy");
    }

    @Override
    protected void assertModified(Exercise loaded) {
        assertThat(loaded.getEnergy()).isEqualTo(300);
        assertThat(loaded.getName()).isEqualTo("Cycling, easy");
    }
}
