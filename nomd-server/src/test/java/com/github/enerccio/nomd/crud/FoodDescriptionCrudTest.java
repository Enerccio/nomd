package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.FoodDescription;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class FoodDescriptionCrudTest extends ExtendableCrudContract<FoodDescription> {

    @Autowired
    private FoodDescriptionService service;

    @Override
    protected OwnedService<FoodDescription, ?> service() {
        return service;
    }

    @Override
    protected FoodDescription newEntity() {
        FoodDescription description = new FoodDescription();
        description.setFoodUuid("0b0e6c3c-5d5d-4d2b-9a55-000000000002");
        description.setText("dried onion flakes");
        return description;
    }

    @Override
    protected void assertCreated(FoodDescription loaded) {
        assertThat(loaded.getFoodUuid()).isEqualTo("0b0e6c3c-5d5d-4d2b-9a55-000000000002");
        assertThat(loaded.getText()).isEqualTo("dried onion flakes");
    }

    @Override
    protected void modify(FoodDescription entity) {
        entity.setText("fried onion, salted");
    }

    @Override
    protected void assertModified(FoodDescription loaded) {
        assertThat(loaded.getText()).isEqualTo("fried onion, salted");
    }
}
