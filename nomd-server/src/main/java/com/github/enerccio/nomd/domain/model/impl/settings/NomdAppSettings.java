package com.github.enerccio.nomd.domain.model.impl.settings;

import com.github.enerccio.llm.commons.domain.model.Setting;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

/**
 * nomd's settings of the installation, one row (the platform's are {@code AppSettings}): what administrators set for
 * everyone. Every field is an extended attribute, so adding one needs no migration.
 * <p>
 * The discriminator must be the simple class name: {@code Setting} writes {@code getClass().getSimpleName()} into
 * {@code DTYPE}.
 */
@Entity
@DiscriminatorValue("NomdAppSettings")
public class NomdAppSettings extends Setting {

    /**
     * The uuid of the AI that translates the names of the food databases and the exercise activities (Admin → Food
     * databases), an AI of an administrator; a small, cheap model does it well. {@code null}: none chosen.
     */
    @Transient
    @ExtendedAttribute
    private String translationAiUuid;

    /** The language code the names were last translated into (the choice the admin page starts with). */
    @Transient
    @ExtendedAttribute
    private String translationLanguage;

    /** Whether Open Food Facts' export is downloaded and imported on {@link #offSyncSchedule}. */
    @Transient
    @ExtendedAttribute
    private Boolean offSyncEnabled;

    /** When Open Food Facts is updated: a cron expression ({@code CronSchedule}); {@code null}: the default. */
    @Transient
    @ExtendedAttribute
    private String offSyncSchedule;

    /** When the last update of Open Food Facts ran (scheduled or started by hand). */
    @Transient
    @ExtendedAttribute
    private java.util.Date offSyncLastRun;

    /** How the last update ended: {@code IMPORTED}, {@code UNCHANGED} or {@code FAILED}. */
    @Transient
    @ExtendedAttribute
    private String offSyncLastOutcome;

    /** The foods the last update imported, or why it failed. */
    @Transient
    @ExtendedAttribute
    private String offSyncLastDetail;

    /** The {@code Last-Modified} of the export last imported, sent back so an unchanged export is not downloaded. */
    @Transient
    @ExtendedAttribute
    private String offSyncExportModified;

    public String getTranslationAiUuid() {
        return translationAiUuid;
    }

    public void setTranslationAiUuid(String translationAiUuid) {
        this.translationAiUuid = translationAiUuid;
    }

    public String getTranslationLanguage() {
        return translationLanguage;
    }

    public void setTranslationLanguage(String translationLanguage) {
        this.translationLanguage = translationLanguage;
    }

    public Boolean getOffSyncEnabled() {
        return offSyncEnabled;
    }

    public void setOffSyncEnabled(Boolean offSyncEnabled) {
        this.offSyncEnabled = offSyncEnabled;
    }

    public String getOffSyncSchedule() {
        return offSyncSchedule;
    }

    public void setOffSyncSchedule(String offSyncSchedule) {
        this.offSyncSchedule = offSyncSchedule;
    }

    public java.util.Date getOffSyncLastRun() {
        return offSyncLastRun;
    }

    public void setOffSyncLastRun(java.util.Date offSyncLastRun) {
        this.offSyncLastRun = offSyncLastRun;
    }

    public String getOffSyncLastOutcome() {
        return offSyncLastOutcome;
    }

    public void setOffSyncLastOutcome(String offSyncLastOutcome) {
        this.offSyncLastOutcome = offSyncLastOutcome;
    }

    public String getOffSyncLastDetail() {
        return offSyncLastDetail;
    }

    public void setOffSyncLastDetail(String offSyncLastDetail) {
        this.offSyncLastDetail = offSyncLastDetail;
    }

    public String getOffSyncExportModified() {
        return offSyncExportModified;
    }

    public void setOffSyncExportModified(String offSyncExportModified) {
        this.offSyncExportModified = offSyncExportModified;
    }
}
