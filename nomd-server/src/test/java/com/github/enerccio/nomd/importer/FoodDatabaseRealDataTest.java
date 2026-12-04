package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Imports real food database downloads (as downloaded from the databases' sites) into the test's reference store and
 * prints what came of them. Runs only when given the files and their databases: {@code -Dnomd.fooddb.files=
 * USDA_SR_LEGACY=/path/a.zip,BLS=/path/b.xlsx} ({@link FoodDatabase} names); downloads are never part of the
 * repository. With {@code -Dnomd.reference.out=<folder>} the reference files are written there instead (an
 * application folder's {@code reference/}, to build them without uploading each file).
 */
@EnabledIfSystemProperty(named = "nomd.fooddb.files", matches = ".+")
class FoodDatabaseRealDataTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private ReferenceStore referenceStore;

    @Test
    void importsTheDownloads() throws Exception {
        String out = System.getProperty("nomd.reference.out");
        if (out != null && !out.isBlank()) {
            referenceStore.setFolder(Path.of(out));
        }
        loginAdmin();
        for (String pair : System.getProperty("nomd.fooddb.files").split(",")) {
            int eq = pair.indexOf('=');
            FoodDatabase database = FoodDatabase.valueOf(pair.substring(0, eq).trim());
            Path file = Path.of(pair.substring(eq + 1).trim());
            long start = System.currentTimeMillis();
            FoodDatabaseImportService.Result result = importService.importFile(database, file, read -> {
                if (read % 10000 == 0) {
                    System.out.println(read + " foods read");
                }
            });
            System.out.printf("%s: %d foods (%d used foods refreshed, %d left out) in %d s%n", file.getFileName(),
                    result.foods(), result.refreshed(), result.skipped(), (System.currentTimeMillis() - start) / 1000);
            result.warnings().stream().limit(5).forEach(w -> System.out.println("  " + w));
            assertThat(result.foods()).isPositive();
        }
    }
}
