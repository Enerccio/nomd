package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** What the user tells the evaluator is written in a dialog and kept on the day. */
class OpinionUITest extends PlatformUITestBase {

    @Autowired
    private DiaryDayService diaryDayService;

    @Test
    void theOpinionIsKeptOnTheDay() throws Exception {
        login();
        LocalDate day = LocalDate.of(2026, 5, 4);
        OpinionDialog dialog = new OpinionDialog(day, () -> { }, null);
        dialog.open();
        dialog.saveForTest("A long hike, so I ate more");
        assertThat(dialog.isOpened()).isFalse();
        assertThat(diaryDayService.findDay(day).getOpinion()).isEqualTo("A long hike, so I ate more");
    }
}
