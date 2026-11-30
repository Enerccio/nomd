package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.FoodState;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class FoodCrudTest extends ExtendableCrudContract<Food> {

    @Autowired
    private FoodService service;

    @Override
    protected OwnedService<Food, ?> service() {
        return service;
    }

    @Override
    protected Food newEntity() throws Exception {
        Food food = new Food();
        food.setName("Rye bread");
        food.setBrand("Some Bakery");
        food.setBarcodes(List.of("8590000000017"));
        food.setAliases(List.of("bread", "rye"));
        food.setProvenance(Provenance.LABEL);
        food.setPortions(List.of(new Portion("slice", "1 slice", 40.0)));
        food.setDefaultPortion("slice");
        return food;
    }

    @Override
    protected void assertCreated(Food loaded) {
        assertThat(loaded.getName()).isEqualTo("Rye bread");
        assertThat(loaded.getBrand()).isEqualTo("Some Bakery");
        assertThat(loaded.getBarcodes()).containsExactly("8590000000017");
        assertThat(loaded.getAliases()).containsExactly("bread", "rye");
        assertThat(loaded.getProvenance()).isEqualTo(Provenance.LABEL);
        assertThat(loaded.getState()).isEqualTo(FoodState.AS_SOLD);
        assertThat(loaded.getPortion("slice")).isEqualTo(new Portion("slice", "1 slice", 40.0));
        assertThat(loaded.getDefaultPortion()).isEqualTo("slice");
        assertThat(loaded.getSource()).isEqualTo("custom");
    }

    @Override
    protected void modify(Food entity) {
        entity.setName("Wholegrain rye bread");
        entity.setState(FoodState.AS_PREPARED);
        entity.setDefaultPortion(null);
    }

    @Override
    protected void assertModified(Food loaded) {
        assertThat(loaded.getName()).isEqualTo("Wholegrain rye bread");
        assertThat(loaded.getState()).isEqualTo(FoodState.AS_PREPARED);
        assertThat(loaded.getDefaultPortion()).isNull();
    }
}
