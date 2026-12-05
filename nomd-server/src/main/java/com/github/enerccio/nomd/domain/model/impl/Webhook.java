package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.model.converter.EncryptedStringConverter;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.WebhookEvent;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import jakarta.persistence.*;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * An address of the user's that nomd tells about diary events (a POST of JSON signed with the webhook's secret, see
 * {@code WebhookService}). The secret is stored encrypted with the installation key and shown to the user once.
 */
@Entity
@Table(name = "webhooks")
public class Webhook extends ExtendableEntity {

    /** The hour of {@code targets.short} when the user set none. */
    public static final int DEFAULT_TARGETS_HOUR = 20;
    /** The hour of {@code diary.nothing_logged} when the user set none. */
    public static final int DEFAULT_NOTHING_LOGGED_HOUR = 14;

    private static final Gson GSON = new Gson();

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean enabled;

    /** The key of the signature (HMAC-SHA256), encrypted. */
    @Convert(converter = EncryptedStringConverter.class)
    @Column(length = 512)
    private String secret;

    /** http or https; never written to the log. */
    @ExtendedAttribute
    @Transient
    private String url;

    /** The codes of the events it is told about, a JSON array. */
    @ExtendedAttribute
    @Transient
    private String events;

    /** The hour (0–23 of the user's day) of {@code targets.short}; {@code null}: {@link #DEFAULT_TARGETS_HOUR}. */
    @ExtendedAttribute
    @Transient
    private Integer targetsHour;

    /** The hour of {@code diary.nothing_logged}; {@code null}: {@link #DEFAULT_NOTHING_LOGGED_HOUR}. */
    @ExtendedAttribute
    @Transient
    private Integer nothingLoggedHour;

    /**
     * The scheduled events sent already: the code of the event and the day (or the week's first day) it was sent for, a
     * JSON object. A scheduled event goes once a day (a week).
     */
    @ExtendedAttribute
    @Transient
    private String sent;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    /** The events it is told about. */
    public Set<WebhookEvent> getEvents() {
        Set<WebhookEvent> set = EnumSet.noneOf(WebhookEvent.class);
        for (String code : JsonLists.read(events, String.class)) {
            WebhookEvent event = WebhookEvent.ofCode(code);
            if (event != null && event != WebhookEvent.PING) {
                set.add(event);
            }
        }
        return set;
    }

    public void setEvents(Set<WebhookEvent> events) {
        this.events = events == null ? null : JsonLists.write(events.stream()
                .filter(event -> event != WebhookEvent.PING).map(WebhookEvent::getCode).sorted().toList());
    }

    /** Whether it is on and told about the event ({@code ping} always). */
    public boolean wants(WebhookEvent event) {
        return enabled && (event == WebhookEvent.PING || getEvents().contains(event));
    }

    public int getTargetsHour() {
        return targetsHour == null ? DEFAULT_TARGETS_HOUR : targetsHour;
    }

    public void setTargetsHour(Integer targetsHour) {
        this.targetsHour = targetsHour == null ? null : Math.clamp(targetsHour, 0, 23);
    }

    public int getNothingLoggedHour() {
        return nothingLoggedHour == null ? DEFAULT_NOTHING_LOGGED_HOUR : nothingLoggedHour;
    }

    public void setNothingLoggedHour(Integer nothingLoggedHour) {
        this.nothingLoggedHour = nothingLoggedHour == null ? null : Math.clamp(nothingLoggedHour, 0, 23);
    }

    /** The day the scheduled event was last sent for, {@code null} when never. */
    public String getSentFor(WebhookEvent event) {
        return sentMap().get(event.getCode());
    }

    public void setSentFor(WebhookEvent event, String day) {
        Map<String, String> map = sentMap();
        map.put(event.getCode(), day);
        sent = GSON.toJson(map);
    }

    private Map<String, String> sentMap() {
        if (sent == null || sent.isBlank()) {
            return new LinkedHashMap<>();
        }
        Map<String, String> map = GSON.fromJson(sent, new TypeToken<LinkedHashMap<String, String>>() {
        }.getType());
        return map == null ? new LinkedHashMap<>() : map;
    }
}
