package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * The events nomd tells a user's webhooks about ({@code WebhookService}). The code is the envelope's {@code type} and the
 * {@code X-Nomd-Event} header, stored in a webhook's events and in the deliveries: never rename one.
 */
public enum WebhookEvent {

    ENTRY_ADDED("diary.entry.added", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_ADDED),
    ENTRY_CHANGED("diary.entry.changed", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_CHANGED),
    ENTRY_DELETED("diary.entry.deleted", NM_L.ENUM_WEBHOOK_EVENT_ENTRY_DELETED),
    DAY_FINISHED("diary.day.finished", NM_L.ENUM_WEBHOOK_EVENT_DAY_FINISHED),
    EVALUATION_READY("diary.evaluation.ready", NM_L.ENUM_WEBHOOK_EVENT_EVALUATION_READY),
    BUDGET_EXCEEDED("budget.exceeded", NM_L.ENUM_WEBHOOK_EVENT_BUDGET_EXCEEDED),
    TARGETS_SHORT("targets.short", NM_L.ENUM_WEBHOOK_EVENT_TARGETS_SHORT),
    NOTHING_LOGGED("diary.nothing_logged", NM_L.ENUM_WEBHOOK_EVENT_NOTHING_LOGGED),
    BIOMETRIC_RECORDED("biometric.recorded", NM_L.ENUM_WEBHOOK_EVENT_BIOMETRIC_RECORDED),
    WEEKLY_SUMMARY("summary.weekly", NM_L.ENUM_WEBHOOK_EVENT_WEEKLY_SUMMARY),
    /** The test of the settings' Send test; always sent, whatever events the webhook has. */
    PING("ping", NM_L.ENUM_WEBHOOK_EVENT_PING);

    private final String code;
    private final NM_L label;

    WebhookEvent(String code, NM_L label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The event of the code, {@code null} for an unknown one. */
    public static WebhookEvent ofCode(String code) {
        for (WebhookEvent event : values()) {
            if (event.code.equals(code)) {
                return event;
            }
        }
        return null;
    }
}
