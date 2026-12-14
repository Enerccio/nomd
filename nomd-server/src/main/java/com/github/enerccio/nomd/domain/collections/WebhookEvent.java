package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.llm.commons.domain.webhook.WebhookEventType;
import com.github.enerccio.nomd.loc.NM_L;

/**
 * The events nomd tells a user's webhooks about (the platform's {@code WebhookService}; the test {@code ping} is the platform's). The code is the envelope's {@code type} and the
 * {@code X-Nomd-Event} header, stored in a webhook's events and in the deliveries: never rename one.
 */
public enum WebhookEvent implements WebhookEventType {

    ENTRY_ADDED("diary.entry.added", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_ADDED),
    ENTRY_CHANGED("diary.entry.changed", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_CHANGED),
    ENTRY_DELETED("diary.entry.deleted", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_DELETED),
    DAY_FINISHED("diary.day.finished", NM_L.ENUM_WEBHOOK_EVENT_DAY_FINISHED),
    /** The language model's evaluation of a finished day (the code is older than the split). */
    EVALUATION_READY("diary.evaluation.ready", NM_L.ENUM_WEBHOOK_EVENT_EVALUATION_READY),
    /** The language model's evaluation of a day not finished yet. */
    EVALUATION_UNFINISHED("diary.evaluation.unfinished", NM_L.ENUM_WEBHOOK_EVENT_EVALUATION_UNFINISHED),
    BUDGET_EXCEEDED("budget.exceeded", NM_L.ENUM_WEBHOOK_EVENT_BUDGET_EXCEEDED),
    TARGETS_SHORT("targets.short", NM_L.ENUM_WEBHOOK_EVENT_TARGETS_SHORT, 20),
    NOTHING_LOGGED("diary.nothing_logged", NM_L.ENUM_WEBHOOK_EVENT_NOTHING_LOGGED, 14),
    BIOMETRIC_RECORDED("biometric.recorded", NM_L.ENUM_WEBHOOK_EVENT_BIOMETRIC_RECORDED),
    WEEKLY_SUMMARY("summary.weekly", NM_L.ENUM_WEBHOOK_EVENT_WEEKLY_SUMMARY),
    /** A day's cheat meal set or taken back, or a repayment of its debt changed. */
    CHEAT_CHANGED("diary.cheat.changed", NM_L.ENUM_WEBHOOK_EVENT_CHEAT_CHANGED);

    private final String code;
    private final NM_L label;
    private final Integer defaultHour;

    WebhookEvent(String code, NM_L label) {
        this(code, label, null);
    }

    WebhookEvent(String code, NM_L label, Integer defaultHour) {
        this.code = code;
        this.label = label;
        this.defaultHour = defaultHour;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public NM_L getLabel() {
        return label;
    }

    /** The hour of the user's day of a scheduled event (a webhook may set its own), {@code null} for the others. */
    @Override
    public Integer getDefaultHour() {
        return defaultHour;
    }

}
