package com.github.enerccio.nomd.domain.model.impl.settings;

import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

/**
 * The settings of a nomd user, on top of the platform's ({@link BaseUserSetting}: default model and protocol, theme,
 * language of the interface). {@code SettingService} creates it ({@code userSettingClass} in
 * {@code services-config.xml}). New fields are extended attributes, so adding one needs no migration.
 * <p>
 * The discriminator must be the simple class name: {@code Setting} writes {@code getClass().getSimpleName()} into
 * {@code DTYPE}.
 */
@Entity
@DiscriminatorValue("UserSetting")
public class UserSetting extends BaseUserSetting {

}
