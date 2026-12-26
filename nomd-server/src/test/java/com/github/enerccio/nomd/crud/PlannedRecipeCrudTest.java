package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedRecipeCrudTest extends ExtendableCrudContract<PlannedRecipe> {

    @Autowired
    private RecipePlanService service;

    @Autowired
    private FoodService foodService;

    private Food recipe;

    @BeforeEach
    void makeRecipe() throws Exception {
        recipe = new Food();
        recipe.setName(uniqueName("recipe"));
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.save(recipe);
    }

    @Override
    protected OwnedService<PlannedRecipe, ?> service() {
        return service;
    }

    @Override
    protected PlannedRecipe newEntity() {
        PlannedRecipe planned = new PlannedRecipe();
        planned.setRecipe(recipe);
        planned.setName("Stew");
        planned.setDay(LocalDate.of(2026, 2, 1));
        planned.setShare(0.5);
        planned.setAmount(2.0);
        planned.setPortion("bowl");
        planned.setShopping(true);
        return planned;
    }

    @Override
    protected void assertCreated(PlannedRecipe loaded) {
        assertThat(loaded.getName()).isEqualTo("Stew");
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(loaded.getShare()).isEqualTo(0.5);
        assertThat(loaded.getAmount()).isEqualTo(2);
        assertThat(loaded.getPortion()).isEqualTo("bowl");
        assertThat(loaded.isShopping()).isTrue();
        assertThat(loaded.isOpen()).isTrue();
    }

    @Override
    protected void modify(PlannedRecipe entity) {
        entity.setDay(null);
    }

    @Override
    protected void assertModified(PlannedRecipe loaded) {
        assertThat(loaded.getDay()).isNull();
    }
}
