package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WaterTargetsTest {

    @Test
    void theGoalIsRecommendedFromTheWeight() {
        UserSetting setting = new UserSetting();
        WaterTargets.Goal goal = WaterTargets.of(setting, 75.0);
        // 75 kg * 33 ml = 2475 ml, rounded to 50 ml
        assertThat(goal.amount()).isEqualTo(2500);
        assertThat(goal.source()).isEqualTo(WaterTargets.Source.WEIGHT);
        assertThat(goal.automatic()).isTrue();
    }

    @Test
    void withoutAWeightTheHeightGivesAWeightAtTheReferenceBmi() {
        UserSetting setting = new UserSetting();
        setting.setHeight(180.0);
        WaterTargets.Goal goal = WaterTargets.of(setting, null);
        // 22 * 1.8^2 = 71.28 kg, 33 ml each: 2352 ml -> 2350
        assertThat(goal.amount()).isEqualTo(2350);
        assertThat(goal.source()).isEqualTo(WaterTargets.Source.HEIGHT);
        // a weight measured wins over the height
        assertThat(WaterTargets.of(setting, 90.0).amount()).isEqualTo(2950);
    }

    @Test
    void withoutABodyTheSexOrTheGeneralDefaultIsUsed() {
        assertThat(WaterTargets.recommended(null, null, Sex.MALE)).isEqualTo(new WaterTargets.Goal(2500, WaterTargets.Source.DEFAULT));
        assertThat(WaterTargets.recommended(null, null, Sex.FEMALE).amount()).isEqualTo(2000);
        assertThat(WaterTargets.recommended(null, null, null).amount()).isEqualTo(2000);
    }

    @Test
    void theRecommendationStaysBetweenTheBounds() {
        assertThat(WaterTargets.recommended(30.0, null, null).amount()).isEqualTo(WaterTargets.MIN);
        assertThat(WaterTargets.recommended(250.0, null, null).amount()).isEqualTo(WaterTargets.MAX);
    }

    @Test
    void theUsersOwnGoalWinsAndNoneIsAutomatic() {
        UserSetting setting = new UserSetting();
        setting.setWaterGoal(3000.0);
        WaterTargets.Goal own = WaterTargets.of(setting, 60.0);
        assertThat(own.amount()).isEqualTo(3000);
        assertThat(own.source()).isEqualTo(WaterTargets.Source.MANUAL);
        assertThat(own.automatic()).isFalse();
        // clearing it (0 or none) goes back to the recommendation
        setting.setWaterGoal(0.0);
        assertThat(setting.getWaterGoal()).isNull();
        assertThat(WaterTargets.of(setting, 60.0).source()).isEqualTo(WaterTargets.Source.WEIGHT);
        assertThat(setting.getWaterGlass()).isEqualTo(WaterTargets.DEFAULT_GLASS);
        setting.setWaterGlass(330.0);
        assertThat(setting.getWaterGlass()).isEqualTo(330);
    }
}
