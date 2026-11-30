package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class NutrientTargetCrudTest extends ExtendableCrudContract<NutrientTarget> {

    @Autowired
    private NutrientTargetService service;

    @Override
    protected OwnedService<NutrientTarget, ?> service() {
        return service;
    }

    @Override
    protected NutrientTarget newEntity() throws Exception {
        NutrientTarget target = new NutrientTarget();
        target.setNutrient(Nutrient.MAGNESIUM);
        target.setMinimum(400.0);
        return target;
    }

    @Override
    protected void assertCreated(NutrientTarget loaded) {
        assertThat(loaded.getNutrient()).isEqualTo(Nutrient.MAGNESIUM);
        assertThat(loaded.getMinimum()).isEqualTo(400.0);
        assertThat(loaded.getUpperLimit()).isNull();
    }

    @Override
    protected void modify(NutrientTarget entity) {
        entity.setUpperLimit(350.0);
    }

    @Override
    protected void assertModified(NutrientTarget loaded) {
        assertThat(loaded.getUpperLimit()).isEqualTo(350.0);
    }
}
