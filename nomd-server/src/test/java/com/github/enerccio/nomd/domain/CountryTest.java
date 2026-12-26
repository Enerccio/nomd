package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The country the user lives in, a day's own country, and what the model is told. */
class CountryTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Test
    void theModelKnowsWhereTheUserLivesAndADaySpentElsewhere() throws Exception {
        login();
        assertThat(assistantService.data(DAY, List.of()).getCountry()).isEqualTo("unknown");
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setCountry("SK");
        settingService.save(setting);
        assertThat(dayService.countryOn(DAY)).isEqualTo("SK");
        assertThat(assistantService.data(DAY, List.of()).getCountry()).isEqualTo("Slovakia (where the user lives)");

        dayService.setCountry(DAY, " jp ");
        assertThat(dayService.findDay(DAY).getCountry()).isEqualTo("JP");
        assertThat(dayService.countryOn(DAY)).isEqualTo("JP");
        assertThat(dayService.countryOn(DAY.plusDays(1))).isEqualTo("SK");
        assertThat(assistantService.data(DAY, List.of()).getCountry())
                .isEqualTo("Japan on this day (the user lives in Slovakia)");
        // a review says where the user lives and lists the days elsewhere
        var review = assistantService.reviewData(ReviewPeriod.DAYS, DAY.minusDays(2), DAY.plusDays(2), null);
        assertThat(review.getCountry()).isEqualTo("Slovakia (where the user lives)");
        assertThat(review.getReviewDays()).contains("Days spent in another country: 2026-07-14 Japan.");

        // the country the user lives in is no country of its own; blank is none
        dayService.setCountry(DAY, "SK");
        assertThat(dayService.findDay(DAY).getCountry()).isNull();
        dayService.setCountry(DAY, "JP");
        dayService.setCountry(DAY, "");
        assertThat(dayService.findDay(DAY).getCountry()).isNull();
        assertThatThrownBy(() -> dayService.setCountry(DAY, "XX")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void countriesAreNamedAndSortedInTheLanguage() {
        assertThat(Countries.name("DE", Locale.GERMAN)).isEqualTo("Deutschland");
        List<String> codes = Countries.codes(Locale.ENGLISH);
        assertThat(codes.indexOf("AT")).isLessThan(codes.indexOf("DE"));
        assertThat(Countries.normalize(" sk ")).isEqualTo("SK");
        assertThat(Countries.normalize(" ")).isNull();
    }

    @Test
    void theCountryIsProposedFromALanguageOfOneCountryOnly() {
        assertThat(Countries.proposed(Locale.of("sk"))).isEqualTo("SK");
        assertThat(Countries.proposed(Locale.of("de", "AT"))).isEqualTo("AT");
        assertThat(Countries.proposed(Locale.US)).isNull();
        assertThat(Countries.proposed(Locale.ENGLISH)).isNull();
    }
}
