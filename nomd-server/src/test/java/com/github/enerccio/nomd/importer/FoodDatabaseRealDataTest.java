package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Imports a real food database download (as downloaded from the database's site) into the test database and
 * prints what came of it. Runs only when given the file and its database ({@code -Dnomd.fooddb.file=...
 * -Dnomd.fooddb.database=USDA_SR_LEGACY}, a {@link FoodDatabase} name); downloads are never part of the
 * repository.
 */
@EnabledIfSystemProperty(named = "nomd.fooddb.file", matches = ".+")
class FoodDatabaseRealDataTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Test
    void importsTheDownload() throws Exception {
        Path file = Path.of(System.getProperty("nomd.fooddb.file"));
        FoodDatabase database = FoodDatabase.valueOf(System.getProperty("nomd.fooddb.database"));
        loginAdmin();
        long start = System.currentTimeMillis();
        FoodDatabaseImportService.Result result = importService.importFile(database, file, read -> {
            if (read % 1000 == 0) {
                System.out.println(read + " foods read");
            }
        });
        System.out.printf("%s: %d foods (%d new, %d left out) in %d s%n", file.getFileName(), result.foods(),
                result.created(), result.skipped(), (System.currentTimeMillis() - start) / 1000);
        result.warnings().forEach(w -> System.out.println("  " + w));
        assertThat(result.foods()).isPositive();
    }
}
