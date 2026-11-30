package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.FoodService;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class BatchCrudTest extends ExtendableCrudContract<Batch> {

    @Autowired
    private BatchService service;

    @Autowired
    private FoodService foodService;

    private Food recipe() throws Exception {
        Food food = new Food();
        food.setName("Risotto");
        food.setKind(FoodKind.RECIPE);
        return foodService.save(food);
    }

    @Override
    protected OwnedService<Batch, ?> service() {
        return service;
    }

    @Override
    protected Batch newEntity() throws Exception {
        Batch b = new Batch();
        b.setRecipe(recipe());
        b.setRemaining(900.0);
        b.setCookedOn(LocalDate.of(2026, 2, 1));
        b.setKeepForDays(4);
        return b;
    }

    @Override
    protected void assertCreated(Batch loaded) {
        assertThat(loaded.getStatus()).isEqualTo(BatchStatus.OPEN);
        assertThat(loaded.getRemaining()).isEqualTo(900.0);
        assertThat(loaded.getUseBy()).isEqualTo(LocalDate.of(2026, 2, 5));
    }

    @Override
    protected void modify(Batch entity) {
        entity.setRemaining(500.0);
    }

    @Override
    protected void assertModified(Batch loaded) {
        assertThat(loaded.getRemaining()).isEqualTo(500.0);
    }
}
