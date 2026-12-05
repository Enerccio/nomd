package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Date;
import java.util.concurrent.Callable;

/**
 * No transactions of its own: the setting is read by the setting service, and a refusal does not mark the caller's
 * transaction for rollback.
 */
public class TrackingStartServiceImpl implements TrackingStartService {

    /** Set while {@link #everything} runs on the thread. */
    private static final ThreadLocal<Boolean> EVERYTHING = new ThreadLocal<>();

    @Autowired
    private SettingService settingService;

    @Autowired
    private User currentUser;

    @Override
    public LocalDate start() throws Exception {
        if (Boolean.TRUE.equals(EVERYTHING.get())) {
            return null;
        }
        return settingService.findOrBlank(UserSetting.class, currentUser).getTrackingStart();
    }

    @Override
    public LocalDate clamp(LocalDate from) throws Exception {
        LocalDate start = start();
        return start == null || from != null && !from.isBefore(start) ? from : start;
    }

    @Override
    public Date clamp(Date from) throws Exception {
        LocalDate start = start();
        if (start == null) {
            return from;
        }
        Date midnight = TrackingStartService.midnight(start);
        return from != null && !from.before(midnight) ? from : midnight;
    }

    @Override
    public boolean isHidden(LocalDate day) throws Exception {
        LocalDate start = start();
        return start != null && day != null && day.isBefore(start);
    }

    @Override
    public boolean isHidden(Date time) throws Exception {
        LocalDate start = start();
        return start != null && time != null && time.before(TrackingStartService.midnight(start));
    }

    @Override
    public void checkOpen(LocalDate day) throws Exception {
        LocalDate start = start();
        if (start != null && day != null && day.isBefore(start)) {
            throw new BeforeStartException(day, start);
        }
    }

    /** No transaction of its own: the work joins the caller's (or opens its own). */
    @Override
    public <T> T everything(Callable<T> work) throws Exception {
        Boolean before = EVERYTHING.get();
        EVERYTHING.set(true);
        try {
            return work.call();
        } finally {
            if (before == null) {
                EVERYTHING.remove();
            } else {
                EVERYTHING.set(before);
            }
        }
    }
}
