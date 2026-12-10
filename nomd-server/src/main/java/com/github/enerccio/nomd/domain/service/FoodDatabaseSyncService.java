package com.github.enerccio.nomd.domain.service;

import java.util.Date;
import java.util.concurrent.CompletableFuture;

/**
 * Keeps Open Food Facts up to date: on a schedule an administrator sets (a cron expression, Mondays at 2:00 unless
 * changed; off until turned on) the server downloads Open Food Facts' CSV export and imports it like an uploaded file
 * ({@link FoodDatabaseImportService#importScheduled}). The export is asked for with the {@code Last-Modified} of the one
 * imported last, so an export that has not changed since is not downloaded again. A scheduled time that passed while
 * the server was not running is made up for a few minutes after it starts.
 */
public interface FoodDatabaseSyncService {

    /** The schedule until an administrator sets another: Mondays at 2:00. */
    String DEFAULT_SCHEDULE = "0 2 * * 1";

    /** Open Food Facts' CSV export, about 1.5 GB. */
    String EXPORT_URL = "https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz";

    /** How an update ended. */
    enum Outcome {
        /** The export was downloaded and imported. */
        IMPORTED,
        /** The export had not changed since the last import; nothing was downloaded. */
        UNCHANGED,
        /** The download or the import failed; the database stayed as it was. */
        FAILED
    }

    /**
     * The schedule and the last update.
     *
     * @param schedule   the cron expression
     * @param lastRun    when the last update ran, {@code null} when none has
     * @param lastDetail the foods imported, or why the update failed
     * @param next       when the next scheduled update runs, {@code null} when it is off
     * @param running    whether an update runs now
     */
    record Status(boolean enabled, String schedule, Date lastRun, Outcome lastOutcome, String lastDetail, Date next,
                  boolean running) {
    }

    /** What an update started by hand is doing. */
    interface Progress {
        /** Bytes of the export downloaded so far, of {@code total} ({@code -1} when unknown). */
        void downloaded(long bytes, long total);

        /** Foods of the export read so far. */
        void imported(int foods);
    }

    /** The schedule and the last update; administrators only. */
    Status getStatus() throws Exception;

    /**
     * Turns the scheduled update on or off and sets its schedule; administrators only.
     *
     * @throws IllegalArgumentException when the schedule is not a valid cron expression
     */
    Status updateSchedule(boolean enabled, String schedule) throws Exception;

    /**
     * Starts an update now, in the background; administrators only.
     *
     * @return the status once the update ended
     * @throws IllegalStateException when an update or a food database import already runs
     */
    CompletableFuture<Status> startNow(Progress progress) throws Exception;
}
