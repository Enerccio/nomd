package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.components.CronSchedule;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodDatabaseSyncService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

public class FoodDatabaseSyncServiceImpl implements FoodDatabaseSyncService, ApplicationListener<ContextRefreshedEvent>,
        DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(FoodDatabaseSyncServiceImpl.class);

    /** How long after the start a missed update runs: the server settles first. */
    private static final Duration CATCH_UP_DELAY = Duration.ofMinutes(5);
    private static final String USER_AGENT = "nomd (food database update)";
    private static final FoodDatabase DATABASE = FoodDatabase.OPEN_FOOD_FACTS;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AdminGuard adminGuard;

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private ReferenceStore referenceStore;

    private String exportUrl = EXPORT_URL;
    private Duration catchUpDelay = CATCH_UP_DELAY;

    /** Guards the schedule and the read-modify-write of the settings. */
    private final Object lock = new Object();
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean running = new AtomicBoolean();
    private ThreadPoolTaskScheduler scheduler;
    private ScheduledFuture<?> job;
    private ScheduledFuture<?> catchUp;
    private CronSchedule active;

    /** For tests: where the export is downloaded from. */
    public void setExportUrl(String exportUrl) {
        this.exportUrl = exportUrl;
    }

    /** For tests: how long after the start a missed update runs. */
    public void setCatchUpDelay(Duration catchUpDelay) {
        this.catchUpDelay = catchUpDelay;
    }

    @Override
    @NoTx
    public Status getStatus() throws Exception {
        adminGuard.requireAdmin();
        return status();
    }

    private Status status() throws Exception {
        NomdAppSettings settings = settings();
        Outcome outcome = null;
        if (settings.getOffSyncLastOutcome() != null) {
            try {
                outcome = Outcome.valueOf(settings.getOffSyncLastOutcome());
            } catch (IllegalArgumentException e) {
                outcome = null;
            }
        }
        return new Status(Boolean.TRUE.equals(settings.getOffSyncEnabled()), schedule(settings), settings.getOffSyncLastRun(),
                outcome, settings.getOffSyncLastDetail(), next(), running.get());
    }

    private static String schedule(NomdAppSettings settings) {
        return StringUtils.defaultIfBlank(settings.getOffSyncSchedule(), DEFAULT_SCHEDULE);
    }

    private Date next() {
        synchronized (lock) {
            if (active == null) {
                return null;
            }
            ZonedDateTime next = active.next(ZonedDateTime.now(active.getZone()));
            return next == null ? null : Date.from(next.toInstant());
        }
    }

    @Override
    @NoTx
    public Status updateSchedule(boolean enabled, String schedule) throws Exception {
        adminGuard.requireAdmin();
        String expression = CronSchedule.parse(StringUtils.defaultIfBlank(schedule, DEFAULT_SCHEDULE)).getExpression();
        synchronized (lock) {
            NomdAppSettings settings = settings();
            settings.setOffSyncEnabled(enabled);
            settings.setOffSyncSchedule(expression);
            settingService.save(settings);
            log.info("Open Food Facts update schedule changed: enabled={}, cron='{}'", enabled, expression);
            restart(false);
        }
        return status();
    }

    @Override
    @NoTx
    public CompletableFuture<Status> startNow(Progress progress) throws Exception {
        adminGuard.requireAdmin();
        if (running.get() || importService.isRunning()) {
            throw new IllegalStateException("An update or a food database import already runs");
        }
        CompletableFuture<Status> done = new CompletableFuture<>();
        // on the scheduler's thread: no user's session, so the import is the server's own, as a scheduled one
        scheduler().execute(() -> {
            try {
                update(progress);
                done.complete(status());
            } catch (Exception e) {
                done.completeExceptionally(e);
            }
        });
        return done;
    }

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        try {
            synchronized (lock) {
                restart(true);
            }
        } catch (Exception e) {
            log.error("The Open Food Facts update schedule did not start", e);
        }
    }

    /**
     * Cancels the scheduled update and starts it again from the settings.
     *
     * @param catchUp update soon when a scheduled time passed since the last update while the server was not running
     */
    private void restart(boolean catchUp) throws Exception {
        if (job != null) {
            job.cancel(false);
            job = null;
        }
        if (this.catchUp != null) {
            this.catchUp.cancel(false);
            this.catchUp = null;
        }
        active = null;
        NomdAppSettings settings = settings();
        if (!Boolean.TRUE.equals(settings.getOffSyncEnabled())) {
            return;
        }
        CronSchedule schedule;
        try {
            schedule = CronSchedule.parse(schedule(settings));
        } catch (IllegalArgumentException e) {
            log.warn("The Open Food Facts update schedule '{}' is not valid, so it is off: {}", schedule(settings), e.getMessage());
            return;
        }
        job = scheduler().schedule(this::scheduled, new CronTrigger(schedule.getSpringExpression(), schedule.getZone()));
        active = schedule;
        Date last = settings.getOffSyncLastRun();
        if (catchUp && last != null
                && schedule.wasDueBetween(ZonedDateTime.ofInstant(last.toInstant(), schedule.getZone()), ZonedDateTime.now(schedule.getZone()))) {
            log.info("An Open Food Facts update was missed while the server was not running; it runs in {}", catchUpDelay);
            this.catchUp = scheduler().schedule(this::scheduled, Instant.now().plus(catchUpDelay));
        }
    }

    private void scheduled() {
        try {
            update(null);
        } catch (Exception e) {
            log.error("The scheduled Open Food Facts update failed", e);
        }
    }

    /** Downloads the export when it changed and imports it; the outcome goes into the settings. */
    private void update(Progress progress) throws Exception {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Path download = null;
        Outcome outcome;
        String detail;
        String modified = null;
        try {
            if (importService.isRunning()) {
                throw new IllegalStateException("a food database import runs");
            }
            download = Files.createTempFile(referenceStore.folder(), "off-download-", ".csv.gz");
            modified = download(download, progress);
            if (modified == null) {
                outcome = Outcome.UNCHANGED;
                detail = null;
                log.info("Open Food Facts update: the export has not changed");
            } else {
                FoodDatabaseImportService.Result result = importService.importScheduled(DATABASE, download,
                        progress == null ? null : progress::imported);
                outcome = Outcome.IMPORTED;
                detail = Integer.toString(result.foods());
                log.info("Open Food Facts update: {} foods imported, {} used foods refreshed", result.foods(), result.refreshed());
            }
        } catch (Exception e) {
            log.warn("Open Food Facts update failed", e);
            outcome = Outcome.FAILED;
            detail = StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName());
        } finally {
            if (download != null) {
                Files.deleteIfExists(download);
            }
            running.set(false);
        }
        synchronized (lock) {
            NomdAppSettings settings = settings();
            settings.setOffSyncLastRun(new Date());
            settings.setOffSyncLastOutcome(outcome.name());
            settings.setOffSyncLastDetail(detail);
            if (outcome == Outcome.IMPORTED) {
                settings.setOffSyncExportModified(modified);
            }
            settingService.save(settings);
        }
    }

    /**
     * Downloads the export into the file, asking only for one newer than the last imported (when Open Food Facts has
     * been imported at all).
     *
     * @return the export's {@code Last-Modified} ("" when it sends none), {@code null} when it has not changed
     */
    private String download(Path file, Progress progress) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(exportUrl)).header("User-Agent", USER_AGENT).GET();
        String last = settings().getOffSyncExportModified();
        // a file without the photos' addresses gets them, also from an export that has not changed
        if (StringUtils.isNotBlank(last) && referenceStore.knowsPhotos(DATABASE.getSource())) {
            request.header("If-Modified-Since", last);
        }
        HttpResponse<InputStream> response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() == 304) {
                return null;
            }
            if (response.statusCode() != 200) {
                throw new IOException("the download answered HTTP " + response.statusCode());
            }
            long total = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            try (OutputStream out = Files.newOutputStream(file)) {
                byte[] buffer = new byte[1 << 16];
                long read = 0;
                long reported = 0;
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, n);
                    read += n;
                    if (progress != null && read - reported >= 16L << 20) {
                        progress.downloaded(read, total);
                        reported = read;
                    }
                }
                if (progress != null) {
                    progress.downloaded(read, total);
                }
            }
            return response.headers().firstValue("Last-Modified").orElse("");
        }
    }

    private NomdAppSettings settings() throws Exception {
        return settingService.getOrCreateApp(NomdAppSettings.class);
    }

    private ThreadPoolTaskScheduler scheduler() {
        synchronized (lock) {
            if (scheduler == null) {
                scheduler = new ThreadPoolTaskScheduler();
                scheduler.setPoolSize(1);
                scheduler.setThreadNamePrefix("off-update-");
                scheduler.setDaemon(true);
                scheduler.setRemoveOnCancelPolicy(true);
                scheduler.initialize();
            }
            return scheduler;
        }
    }

    @Override
    public void destroy() {
        synchronized (lock) {
            if (scheduler != null) {
                scheduler.shutdown();
                scheduler = null;
            }
            job = null;
            catchUp = null;
            active = null;
        }
    }
}
