package com.github.enerccio.nomd.loc;

import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * nomd's texts ({@link NM_L}) on top of the platform's ({@link L}); how bundles are picked and fall back is the
 * platform's and tested there.
 */
class LocalizationTest extends NomdTestBase {

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Test
    void textsOfBothLayers() {
        assertEquals("Self-hosted nutrition tracker with LLM", loc.getValue(NM_L.LABEL_APP_DESC));
        assertNotNull(loc.getValue(L.LABEL_LOGIN));
    }

    @Test
    void allKeysHaveEnglishText() {
        NomdLocalizationBundleEN en = new NomdLocalizationBundleEN();
        for (NM_L key : NM_L.values()) {
            assertNotNull(en.getValue(key), key.name());
        }
    }

    @Test
    void userSettingsAreNomds() throws Exception {
        login();
        assertEquals(UserSetting.class, settingService.getUserSettingClass());
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        assertNull(setting.getLanguage());
        setting.setLanguage("cs");
        settingService.save(setting);

        assertEquals("cs", settingService.getOrCreate(UserSetting.class).getLanguage());
    }
}
