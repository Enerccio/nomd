package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings page saves the settings it read; when they were saved elsewhere since (another window, the phone, a
 * food's page), its copy would put back the old values of everything, so it shows them again instead of saving.
 */
class UserSettingsStaleTest extends PlatformUITestBase {

    @Autowired
    private SettingService settingService;

    private static void save(UserPart part) throws Exception {
        Method save = UserPart.class.getDeclaredMethod("save");
        save.setAccessible(true);
        save.invoke(part);
    }

    @Test
    void aPageOpenedBeforeAChangeElsewhereDoesNotUndoIt() throws Exception {
        login();
        UserPart part = new UserPart(null);
        UI.getCurrent().add(part.create());

        // the energy is changed elsewhere after the page was opened
        Thread.sleep(5);
        UserSetting elsewhere = settingService.getOrCreate(UserSetting.class);
        elsewhere.setAutomaticCalories(true);
        elsewhere.setCalorieChange(1000.0);
        settingService.save(elsewhere);

        save(part);
        UserSetting stored = settingService.getOrCreate(UserSetting.class);
        assertThat(stored.isAutomaticCalories()).isTrue();
        assertThat(stored.getCalorieChange()).isEqualTo(1000.0);

        // shown again, the page saves, and saves again
        save(part);
        save(part);
        stored = settingService.getOrCreate(UserSetting.class);
        assertThat(stored.isAutomaticCalories()).isTrue();
        assertThat(stored.getCalorieChange()).isEqualTo(1000.0);
    }
}
