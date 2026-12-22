package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.ShareKind;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class FoodShareCrudTest extends ExtendableCrudContract<FoodShare> {

    @Autowired
    private FoodShareService service;

    @Override
    protected OwnedService<FoodShare, ?> service() {
        return service;
    }

    @Override
    protected FoodShare newEntity() throws Exception {
        FoodShare share = new FoodShare();
        share.setRecipient(createUser());
        share.setKind(ShareKind.RECIPE);
        share.setSourceUuid("1b2c");
        share.setName("Soup");
        share.setContent("{}");
        share.setSentAt(1000L);
        return share;
    }

    @Override
    protected void assertCreated(FoodShare loaded) {
        assertThat(loaded.getRecipient()).isNotNull();
        assertThat(loaded.getKind()).isEqualTo(ShareKind.RECIPE);
        assertThat(loaded.isPending()).isTrue();
        assertThat(loaded.getSourceUuid()).isEqualTo("1b2c");
        assertThat(loaded.getName()).isEqualTo("Soup");
        assertThat(loaded.getContent()).isEqualTo("{}");
        assertThat(loaded.getSentAt()).isEqualTo(1000L);
    }

    @Override
    protected void modify(FoodShare entity) {
        entity.setStatus(ShareStatus.DECLINED);
        entity.setContent(null);
        entity.setUpdate(true);
    }

    @Override
    protected void assertModified(FoodShare loaded) {
        assertThat(loaded.getStatus()).isEqualTo(ShareStatus.DECLINED);
        assertThat(loaded.getContent()).isNull();
        assertThat(loaded.isUpdate()).isTrue();
    }
}
