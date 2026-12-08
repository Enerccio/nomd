package com.github.enerccio.nomd.ui;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** A page learns that the day turned: at once when it shows a today that is over, and not when it shows the day now. */
class DayTurnTest extends PlatformUITestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    private void waitFor(java.util.function.BooleanSupplier done) throws Exception {
        for (int i = 0; i < 500 && !done.getAsBoolean(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
    }

    @Test
    void aPageShowingAnOverTodayLearnsTheNewDayAtOnce() throws Exception {
        List<LocalDate> told = new CopyOnWriteArrayList<>();
        // the page was off the screen at the day start: it still shows the day before
        Registration watch = DayTurn.watch(UI.getCurrent(), DAY, () -> DAY.plusDays(1),
                (LocalDate before, LocalDate now) -> told.addAll(List.of(before, now)));
        try {
            waitFor(() -> !told.isEmpty());
            assertThat(told).containsExactly(DAY, DAY.plusDays(1));
        } finally {
            watch.remove();
        }
    }

    @Test
    void aPageShowingTodayIsNotTold() throws Exception {
        List<LocalDate> told = new CopyOnWriteArrayList<>();
        Registration watch = DayTurn.watch(UI.getCurrent(), DAY, () -> DAY,
                (LocalDate before, LocalDate now) -> told.add(now));
        try {
            Thread.sleep(200);
            MockVaadin.clientRoundtrip();
            assertThat(told).isEmpty();
        } finally {
            watch.remove();
        }
    }
}
