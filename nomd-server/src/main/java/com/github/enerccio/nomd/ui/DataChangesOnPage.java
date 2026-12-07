package com.github.enerccio.nomd.ui;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.ui.components.RunsOnPage;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.springframework.web.context.request.RequestAttributes;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shows on a page what the user changed elsewhere (the phone app, the API, the MCP server, another tab): the page refreshes, through
 * {@code ui.access} and a push, with the request scope of the page, at most once in {@value #QUIET_MILLIS} ms after a burst of
 * changes (a recipe logged as its ingredients is one refresh). The page's own changes are not told ({@link UserDataChanges}).
 */
public final class DataChangesOnPage {

    static final long QUIET_MILLIS = 400;

    private static final ScheduledExecutorService LATER = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "data-changes-on-page");
        thread.setDaemon(true);
        return thread;
    });

    private DataChangesOnPage() {
    }

    /**
     * Refreshes the page when the user's data changes; call on the page's thread (on attach).
     *
     * @return stops listening (on detach)
     */
    public static Registration listen(UI ui, long userId, Runnable refresh) {
        RequestAttributes scope = ThreadCopyRequestAttributes.create();
        AtomicBoolean scheduled = new AtomicBoolean();
        AtomicBoolean removed = new AtomicBoolean();
        Runnable stop = UserDataChanges.listen(userId, ui, () -> {
            if (scheduled.compareAndSet(false, true)) {
                LATER.schedule(() -> {
                    scheduled.set(false);
                    if (!removed.get()) {
                        RunsOnPage.inPage(ui, scope, refresh, true);
                    }
                }, QUIET_MILLIS, TimeUnit.MILLISECONDS);
            }
        });
        return () -> {
            removed.set(true);
            stop.run();
        };
    }
}
