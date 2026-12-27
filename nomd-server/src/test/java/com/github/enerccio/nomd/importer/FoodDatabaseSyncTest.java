package com.github.enerccio.nomd.importer;

import java.sql.Statement;
import java.sql.DriverManager;
import java.sql.Connection;
import java.nio.file.Files;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodDatabaseSyncService;
import com.github.enerccio.nomd.domain.service.FoodDatabaseSyncService.Outcome;
import com.github.enerccio.nomd.domain.service.FoodDatabaseSyncService.Status;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.impl.FoodDatabaseSyncServiceImpl;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The scheduled update of Open Food Facts, against a local server that serves a made-up export, answers 304 to a
 * request for a newer one than it has, and fails when told to.
 */
class FoodDatabaseSyncTest extends NomdTestBase {


    private static final String EXPORT = String.join("\n",
            String.join("\t", "code", "product_name", "brands", "energy-kcal_100g", "proteins_100g"),
            String.join("\t", "0099000000116", "Test sync oats", "Sync Granary", "380", "13"),
            String.join("\t", "0099000000123", "Test sync milk", "Test Dairy", "64", "3.3")) + "\n";

    @Autowired
    private FoodDatabaseSyncService syncService;

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ReferenceStore referenceStore;

    @TempDir
    Path dir;

    /** The export's Last-Modified, another in each test, so an earlier test's import does not count as this one's. */
    private String lastModified;
    private HttpServer server;
    /** The If-Modified-Since of each request, "" when it had none. */
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private volatile int failWith;

    @BeforeEach
    void serve() throws Exception {
        lastModified = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC).minusSeconds(System.nanoTime() % 100_000));
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        try (OutputStream out = new GZIPOutputStream(gz)) {
            out.write(EXPORT.getBytes(StandardCharsets.UTF_8));
        }
        byte[] body = gz.toByteArray();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/export.csv.gz", exchange -> {
            String since = exchange.getRequestHeaders().getFirst("If-Modified-Since");
            asked.add(since == null ? "" : since);
            if (failWith != 0) {
                exchange.sendResponseHeaders(failWith, -1);
            } else if (lastModified.equals(since)) {
                exchange.sendResponseHeaders(304, -1);
            } else {
                exchange.getResponseHeaders().add("Last-Modified", lastModified);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        FoodDatabaseSyncServiceImpl impl = AopTestUtils.getTargetObject(syncService);
        impl.setExportUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/export.csv.gz");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private Status updateNow() throws Exception {
        return syncService.startNow(null).get(60, TimeUnit.SECONDS);
    }

    @Test
    void anUpdateImportsTheExportAndSkipsItWhileItHasNotChanged() throws Exception {
        loginAdmin();
        Status first = updateNow();
        assertThat(first.lastOutcome()).isEqualTo(Outcome.IMPORTED);
        assertThat(first.lastDetail()).isEqualTo("2");
        assertThat(first.lastRun()).isNotNull();
        assertThat(first.running()).isFalse();
        login();
        assertThat(foodService.findByBarcode("0099000000116")).extracting(f -> f.getName()).containsExactly("Test sync oats");

        loginAdmin();
        Status second = updateNow();
        assertThat(second.lastOutcome()).isEqualTo(Outcome.UNCHANGED);
        assertThat(asked.getLast()).isEqualTo(lastModified);
    }

    /** Such a file is imported again although the export has not changed (the sync asks {@code knowsPhotos}). */
    @Test
    void aFileFromBeforeThePhotosIsToldFromOneWithTheirColumns() throws Exception {
        loginAdmin();
        updateNow();
        assertThat(referenceStore.knowsPhotos("off")).isTrue();
        Files.copy(referenceStore.folder().resolve("off.sqlite"), dir.resolve("off.sqlite"));
        try (Connection db = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("off.sqlite"));
             Statement st = db.createStatement()) {
            st.execute("ALTER TABLE food DROP COLUMN label_photo");
            st.execute("ALTER TABLE food DROP COLUMN photo");
        }
        ReferenceStore old = new ReferenceStore();
        old.setFolder(dir);
        try {
            assertThat(old.knowsPhotos("off")).isFalse();
            assertThat(old.photos("off", "0099000000116")).isNull();
            assertThat(old.knowsPhotos("bls")).isFalse();
        } finally {
            old.delete("off");
        }
    }

    @Test
    void aFailedDownloadIsRecordedAndChangesNothing() throws Exception {
        loginAdmin();
        failWith = 500;
        Status status = updateNow();
        assertThat(status.lastOutcome()).isEqualTo(Outcome.FAILED);
        assertThat(status.lastDetail()).contains("500");
    }

    @Test
    void theScheduleIsMondaysAtTwoAndOffUntilTurnedOn() throws Exception {
        loginAdmin();
        Status status = syncService.updateSchedule(false, null);
        assertThat(status.enabled()).isFalse();
        assertThat(status.schedule()).isEqualTo(FoodDatabaseSyncService.DEFAULT_SCHEDULE);
        assertThat(status.next()).isNull();

        status = syncService.updateSchedule(true, "30 3 * * *");
        assertThat(status.enabled()).isTrue();
        assertThat(status.schedule()).isEqualTo("30 3 * * *");
        assertThat(status.next()).isNotNull();

        assertThatThrownBy(() -> syncService.updateSchedule(true, "every monday")).isInstanceOf(IllegalArgumentException.class);
        assertThat(syncService.getStatus().schedule()).isEqualTo("30 3 * * *");
        syncService.updateSchedule(false, null);
    }

    @Test
    void onlyAdministratorsAndTheServerItselfUpdate() throws Exception {
        login();
        assertThatThrownBy(() -> syncService.getStatus()).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> syncService.startNow(null)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> syncService.updateSchedule(true, null)).isInstanceOf(SecurityException.class);
        loginAdmin();
        // the import without an administrator's check is the server's own: refused in a user's session
        assertThatThrownBy(() -> importService.importScheduled(FoodDatabase.OPEN_FOOD_FACTS, dir.resolve("x.csv"), null))
                .isInstanceOf(SecurityException.class);
    }
}
