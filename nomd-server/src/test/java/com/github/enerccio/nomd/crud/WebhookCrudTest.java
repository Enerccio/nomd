package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.WebhookEvent;
import com.github.enerccio.nomd.domain.model.impl.Webhook;
import com.github.enerccio.nomd.domain.service.WebhookService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookCrudTest extends ExtendableCrudContract<Webhook> {

    @Autowired
    private WebhookService service;

    @Override
    protected OwnedService<Webhook, ?> service() {
        return service;
    }

    @Override
    protected Webhook newEntity() throws Exception {
        Webhook w = new Webhook();
        w.setName("Assistant");
        w.setUrl("https://example.com/hook");
        w.setEnabled(true);
        w.setSecret("a-secret");
        w.setEvents(Set.of(WebhookEvent.ENTRY_ADDED, WebhookEvent.PING));
        w.setTargetsHour(19);
        return w;
    }

    @Override
    protected void assertCreated(Webhook loaded) {
        assertThat(loaded.getName()).isEqualTo("Assistant");
        assertThat(loaded.getUrl()).isEqualTo("https://example.com/hook");
        assertThat(loaded.isEnabled()).isTrue();
        // stored encrypted, read back as it was
        assertThat(loaded.getSecret()).isEqualTo("a-secret");
        // ping is never stored: every webhook gets it
        assertThat(loaded.getEvents()).containsExactly(WebhookEvent.ENTRY_ADDED);
        assertThat(loaded.getTargetsHour()).isEqualTo(19);
        assertThat(loaded.getNothingLoggedHour()).isEqualTo(Webhook.DEFAULT_NOTHING_LOGGED_HOUR);
    }

    @Override
    protected void modify(Webhook entity) {
        entity.setEnabled(false);
        entity.setSentFor(WebhookEvent.TARGETS_SHORT, "2026-05-01");
    }

    @Override
    protected void assertModified(Webhook loaded) {
        assertThat(loaded.isEnabled()).isFalse();
        assertThat(loaded.getSentFor(WebhookEvent.TARGETS_SHORT)).isEqualTo("2026-05-01");
    }
}
