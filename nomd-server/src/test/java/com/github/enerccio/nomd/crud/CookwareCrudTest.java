package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.service.CookwareService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class CookwareCrudTest extends ExtendableCrudContract<Cookware> {

    @Autowired
    private CookwareService service;

    @Override
    protected OwnedService<Cookware, ?> service() {
        return service;
    }

    @Override
    protected Cookware newEntity() throws Exception {
        Cookware c = new Cookware();
        c.setName("Big pot");
        c.setEmptyWeight(1450.0);
        c.setLidWeight(380.0);
        return c;
    }

    @Override
    protected void assertCreated(Cookware loaded) {
        assertThat(loaded.getName()).isEqualTo("Big pot");
        assertThat(loaded.getEmptyWeight()).isEqualTo(1450.0);
        assertThat(loaded.getLidWeight()).isEqualTo(380.0);
    }

    @Override
    protected void modify(Cookware entity) {
        entity.setEmptyWeight(1460.0);
    }

    @Override
    protected void assertModified(Cookware loaded) {
        assertThat(loaded.getEmptyWeight()).isEqualTo(1460.0);
    }
}
