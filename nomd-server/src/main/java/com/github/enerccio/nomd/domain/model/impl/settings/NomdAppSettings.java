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
}
