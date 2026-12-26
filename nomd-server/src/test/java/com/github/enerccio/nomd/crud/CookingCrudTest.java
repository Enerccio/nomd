package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.service.CookingService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CookingCrudTest extends ExtendableCrudContract<Cooking> {

    @Autowired
    private CookingService service;

    @Override
    protected OwnedService<Cooking, ?> service() {
        return service;
    }

    @Override
    protected Cooking newEntity() {
        Cooking cooking = new Cooking();
        cooking.setName("Stew");
        cooking.setDay(LocalDate.of(2026, 2, 1));
        cooking.setShare(0.5);
        cooking.setLeftovers(List.of(new Cooking.Leftover("a-batch", "Broth", 250)));
        return cooking;
    }

    @Override
    protected void assertCreated(Cooking loaded) {
        assertThat(loaded.getName()).isEqualTo("Stew");
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(loaded.getShare()).isEqualTo(0.5);
        assertThat(loaded.getLeftovers()).containsExactly(new Cooking.Leftover("a-batch", "Broth", 250));
    }

    @Override
    protected void modify(Cooking entity) {
        entity.setLeftovers(List.of());
    }

    @Override
    protected void assertModified(Cooking loaded) {
        assertThat(loaded.getLeftovers()).isEmpty();
    }
}
