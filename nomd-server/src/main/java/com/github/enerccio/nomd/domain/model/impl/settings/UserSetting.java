package com.github.enerccio.nomd.domain.model.impl.settings;

import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.model.JsonLists;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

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

    /** When the user's day starts, if none is set: a snack at 01:30 still belongs to the evening before. */
    public static final LocalTime DEFAULT_DAY_START = LocalTime.of(4, 0);

    /** {@code HH:mm}. */
    @ExtendedAttribute
    @Transient
    private String dayStart;

    /** JSON array of the user's meal groups, {@code null} for the default ones. */
    @ExtendedAttribute
    @Transient
    private String mealGroups;

    public LocalTime getDayStart() {
        return dayStart == null || dayStart.isBlank() ? DEFAULT_DAY_START : LocalTime.parse(dayStart);
    }

    public void setDayStart(LocalTime dayStart) {
        this.dayStart = dayStart == null ? null : dayStart.toString();
    }

    /** The user's day of the moment: before the day start it is still the day before. */
    public LocalDate dayOf(LocalDateTime time) {
        LocalDate day = time.toLocalDate();
        return time.toLocalTime().isBefore(getDayStart()) ? day.minusDays(1) : day;
    }

    /** The user's own meal groups, empty when they use the default ones. */
    public List<String> getMealGroups() {
        return JsonLists.read(mealGroups, String.class);
    }

    public void setMealGroups(List<String> groups) {
        this.mealGroups = JsonLists.write(groups);
    }
}
