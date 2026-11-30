package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.service.BiometricService;
import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class BiometricCrudTest extends ExtendableCrudContract<Biometric> {

    @Autowired
    private BiometricService service;

    @Override
    protected OwnedService<Biometric, ?> service() {
        return service;
    }

    @Override
    protected Biometric newEntity() throws Exception {
        Biometric b = new Biometric();
        b.setMetric(Biometric.WEIGHT);
        b.setMeasuredAt(new Date(1_700_000_000_000L));
        b.setValue(70.5);
        b.setUnit("kg");
        return b;
    }

    @Override
    protected void assertCreated(Biometric loaded) {
        assertThat(loaded.getMetric()).isEqualTo(Biometric.WEIGHT);
        assertThat(loaded.getMeasuredAt().getTime()).isEqualTo(1_700_000_000_000L);
        assertThat(loaded.getValue()).isEqualTo(70.5);
        assertThat(loaded.getUnit()).isEqualTo("kg");
    }

    @Override
    protected void modify(Biometric entity) {
        entity.setValue(70.1);
        entity.setOrigin("manual");
    }

    @Override
    protected void assertModified(Biometric loaded) {
        assertThat(loaded.getValue()).isEqualTo(70.1);
        assertThat(loaded.getOrigin()).isEqualTo("manual");
    }
}
