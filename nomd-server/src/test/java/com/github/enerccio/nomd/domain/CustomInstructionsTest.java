package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.nomd.domain.assistant.DiaryPrompts;
import com.github.enerccio.nomd.domain.assistant.DiaryTemplateData;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The user's own instructions to the assistant go into the built-in system prompts, apart from the prompts. */
class CustomInstructionsTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private TemplateService templateService;

    @Test
    void theInstructionsGoIntoTheSystemPromptsOnlyWhenThereAreSome() throws Exception {
        login();
        DiaryTemplateData data = assistantService.data(DAY, List.of());
        assertThat(data.getCustomInstructions()).isEmpty();
        assertThat(assistantService.render(DiaryPrompts.SYSTEM, data)).doesNotContain("own instructions");

        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setCustomInstructions("  I am vegetarian.\nAnswer in two sentences.  ");
        settingService.save(setting);
        assertThat(settingService.getOrCreate(UserSetting.class).getCustomInstructions())
                .isEqualTo("I am vegetarian.\nAnswer in two sentences.");

        String system = assistantService.render(DiaryPrompts.SYSTEM, assistantService.data(DAY, List.of()));
        assertThat(system).contains("'s own instructions").contains("I am vegetarian.\nAnswer in two sentences.");
        // after the rules, before the user's body and the day
        assertThat(system.indexOf("I am vegetarian")).isGreaterThan(system.indexOf("Rules:"))
                .isLessThan(system.indexOf("- Sex:"));
        String review = assistantService.render(DiaryPrompts.REVIEW_SYSTEM,
                assistantService.reviewData(ReviewPeriod.DAYS, DAY.minusDays(2), DAY, null));
        assertThat(review).contains("I am vegetarian.");

        // blank is none
        setting = settingService.getOrCreate(UserSetting.class);
        setting.setCustomInstructions("   ");
        assertThat(setting.getCustomInstructions()).isNull();
    }

    @Test
    void theVariableIsKnownToTheTemplates() throws Exception {
        TemplateService.ValidationResult result = templateService.isValidTemplate(
                "{{#if customInstructions}}{{customInstructions}}{{/if}}", "diary-prompt", DiaryTemplateData.class);
        assertThat(result.isValid()).isTrue();
        assertThat(result.unknownNames()).isEmpty();
    }
}
