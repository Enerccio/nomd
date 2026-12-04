package com.github.enerccio.nomd.loc;

import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.TextBundleBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.regex.Pattern;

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
    void everyLanguageHasEveryKeyWithTheSamePlaceholders() {
        NomdLocalizationBundleEN en = new NomdLocalizationBundleEN();
        List<TextBundleBase<NM_L>> bundles = List.of(new NomdLocalizationBundleDE(), new NomdLocalizationBundleFR(),
                new NomdLocalizationBundleES(), new NomdLocalizationBundleIT(), new NomdLocalizationBundleCZ(),
                new NomdLocalizationBundleSK(), new NomdLocalizationBundleJP(), new NomdLocalizationBundleKO());
        for (TextBundleBase<NM_L> bundle : bundles) {
            for (NM_L key : NM_L.values()) {
                String text = bundle.getValue(key);
                assertNotNull(text, bundle.getLanguage() + " " + key.name());
                assertEquals(placeholders(en.getValue(key)), placeholders(text), bundle.getLanguage() + " " + key.name());
            }
        }
        // the platform's bundle of each language is registered too
        assertEquals("Abmelden", loc.getValue(Language.of("de"), NM_L.LABEL_LOGOUT));
    }

    /** The format placeholders of a text, sorted, their positions ({@code %2$s}) and literal {@code %%} left out. */
    private static List<String> placeholders(String text) {
        return Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[sdfxXc]").matcher(text.replace("%%", "")).results()
                .map(match -> match.group().replaceFirst("^%\\d+\\$", "%")).sorted().toList();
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
