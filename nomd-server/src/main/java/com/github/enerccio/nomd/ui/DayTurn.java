package com.github.enerccio.nomd.ui;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.ui.components.RunsOnPage;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;

import java.time.LocalDate;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Tells a page when the user's day turns (at the day start of their settings, 4:00 by default), so a diary or a dashboard that
 * shows today moves on to the new day by itself. The day is checked at once and then every {@value #CHECK_SECONDS} seconds off
 * the page (the supplier must not touch the database: a day start the page read already), against the today the page shows:
 * a page that was off the screen (detached) when the day turned learns it as soon as it is back. Only a change enters the page,
 * through {@code ui.access} and a push, with the request scope of the page.
 */
public final class DayTurn {

    private static final Logger log = LoggerFactory.getLogger(DayTurn.class);

    static final long CHECK_SECONDS = 30;

    private static final ScheduledExecutorService CLOCK = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "day-turn");
        thread.setDaemon(true);
        return thread;
    });

    private DayTurn() {
    }

    /**
     * Watches the day while the page is open; call on the page's thread (on attach).
     *
     * @param shown  the day the page shows as today (from its last load), {@code null}: the day now
     * @param today  the user's day now, cheap (no database)
     * @param turned in the page when the day changed: the day before and the new one
     * @return stops watching (on detach)
     */
    public static Registration watch(UI ui, LocalDate shown, Supplier<LocalDate> today,
                                     BiConsumer<LocalDate, LocalDate> turned) {
        RequestAttributes scope = ThreadCopyRequestAttributes.create();
        AtomicReference<LocalDate> last = new AtomicReference<>(shown != null ? shown : today.get());
        ScheduledFuture<?> check = CLOCK.scheduleAtFixedRate(() -> {
            try {
                LocalDate before = last.get();
                LocalDate now = today.get();
                if (!now.equals(before) && last.compareAndSet(before, now)) {
                    RunsOnPage.inPage(ui, scope, () -> turned.accept(before, now), true);
                }
            } catch (RuntimeException e) {
                log.warn("The day turn of a page failed", e);
            }
        }, 0, CHECK_SECONDS, TimeUnit.SECONDS);
        return () -> check.cancel(false);
    }
}
