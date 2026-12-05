package com.github.enerccio.nomd.ui.workspace.diary;

import com.vaadin.flow.server.VaadinSession;

import java.time.LocalDate;

/**
 * The day the diary shows, kept in the session: the diary opens on it again, and a food's Log goes to it (to log
 * tomorrow's meals ahead, say). A diary left on today follows today when the day turns; another day stays.
 */
public final class DiaryDayMemory {

    private record Shown(LocalDate day, LocalDate today) {
    }

    private DiaryDayMemory() {
    }

    /** The day the diary was left on, today when it was left on today (or never shown). */
    public static LocalDate get(LocalDate today) {
        VaadinSession session = VaadinSession.getCurrent();
        Shown shown = session == null ? null : session.getAttribute(Shown.class);
        if (shown == null || shown.day().equals(shown.today())) {
            return today;
        }
        return shown.day();
    }

    /** The diary shows the day now. */
    public static void set(LocalDate day, LocalDate today) {
        VaadinSession session = VaadinSession.getCurrent();
        if (session != null && day != null) {
            session.setAttribute(Shown.class, new Shown(day, today));
        }
    }
}
