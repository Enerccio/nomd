package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.bls.BlsReader;
import com.github.enerccio.nomd.domain.importer.ciqual.CiqualReader;
import com.github.enerccio.nomd.domain.importer.cofid.CofidReader;
import com.github.enerccio.nomd.domain.importer.fineli.FineliReader;
import com.github.enerccio.nomd.domain.importer.cnf.CnfReader;
import com.github.enerccio.nomd.domain.importer.japan.JapanReader;
import com.github.enerccio.nomd.domain.importer.swedish.SwedishReader;
import com.github.enerccio.nomd.domain.importer.swiss.SwissReader;
import com.github.enerccio.nomd.domain.importer.nutridatabaze.NutriDatabazeReader;
import com.github.enerccio.nomd.domain.importer.off.OpenFoodFactsReader;
import com.github.enerccio.nomd.domain.importer.usda.UsdaReader;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class FoodDatabaseImportServiceImpl implements FoodDatabaseImportService {

    private static final Logger log = LoggerFactory.getLogger(FoodDatabaseImportServiceImpl.class);

    private static final int MAX_WARNINGS = 200;
    private static final int MAX_UNMAPPED = 60;
    private static final int PROGRESS_EVERY = 100;
    /** How much of a workbook's shared strings is read to find its title. */
    private static final int WORKBOOK_STRINGS_READ = 4096;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private ReferenceStore referenceStore;

    @Autowired
    private AdminGuard adminGuard;

    @Autowired
    private User currentUser;

    private final AtomicBoolean running = new AtomicBoolean();

    @Override
    public boolean isRunning() {
        return running.get();
    }

    /**
     * The foods go into a new file of the reference store, which replaces the database's old one when every food was
     * read (an import that stops half way changes nothing); then the cached copies of the database's foods are
     * refreshed from it. The readers read the files as streams.
     */
    @Override
    @NoTx
    public Result importFile(FoodDatabase database, Path file, IntConsumer progress) throws Exception {
        if (!adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators import food databases");
        }
        return importChecked(database, file, progress);
    }

    @Override
    @NoTx
    public Result importScheduled(FoodDatabase database, Path file, IntConsumer progress) throws Exception {
        if (sessionUserId() != null) {
            throw new SecurityException("A scheduled import runs without a user");
        }
        return importChecked(database, file, progress);
    }

    private Long sessionUserId() {
        try {
            return currentUser.getId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Result importChecked(FoodDatabase database, Path file, IntConsumer progress) throws Exception {
        FoodDatabase.Format format = formatOf(file);
        if (format != database.getFormat()) {
            throw new WrongFileException(database, format == null ? null : format.getLabel());
        }
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("A food database import is already running");
        }
        try (ReferenceStore.Writer writer = referenceStore.create(database.getSource())) {
            Run run = new Run(database, progress, writer);
            readerFor(format).read(file, run);
            if (run.read == 0) {
                throw new IllegalArgumentException("no foods in the file");
            }
            writer.commit();
            FoodEditService.Refreshed refreshed = foodEditService.refreshCached(database.getSource());
            log.info("Food database import of {}: {} foods, {} cached foods refreshed, {} diary entries, {} recipes",
                    database.getSource(), run.foods, refreshed.foods(), refreshed.entriesUpdated(), refreshed.recipesUpdated());
            return run.result(refreshed);
        } finally {
            running.set(false);
        }
    }

    private static FoodDatabaseReader readerFor(FoodDatabase.Format format) {
        return switch (format) {
            case USDA_JSON -> new UsdaReader();
            case BLS_XLSX -> new BlsReader();
            case NUTRIDATABAZE_CSV -> new NutriDatabazeReader();
            case CNF_CSV -> new CnfReader();
            case SWISS_XLSX -> new SwissReader();
            case SWEDISH_XLSX -> new SwedishReader();
            case JAPAN_XLSX -> new JapanReader();
            case CIQUAL_XML -> new CiqualReader();
            case COFID_XLSX -> new CofidReader();
            case FINELI_CSV -> new FineliReader();
            case OFF_CSV -> new OpenFoodFactsReader();
        };
    }

    /**
     * What the file is, from its start: a CSV whose header starts with {@code OrigFdCd} is NutriDatabáze's; one whose
     * header starts with {@code code} (gzip-packed or not) is Open Food Facts'; a ZIP with
     * {@code xl/workbook.xml} is an XLSX workbook: the Swiss database's when it has the sheet "Generic Foods", the Japanese
     * main table when it has the sheet 表全体, CoFID when it has the sheet "1.3 Proximates", the Swedish
     * export when its first strings hold its title, else BLS; a ZIP with {@code compo_*.xml} is Ciqual; a ZIP with {@code component_value.csv} is Fineli; a ZIP with {@code NUTRIENT AMOUNT.csv} is the Canadian
     * Nutrient File; a ZIP with a JSON file, or JSON itself, is USDA's;
     * {@code null} for anything else. Which of the USDA databases a JSON is shows only in its foods.
     */
    static FoodDatabase.Format formatOf(Path file) throws IOException {
        byte[] magic;
        try (InputStream in = Files.newInputStream(file)) {
            magic = in.readNBytes(16);
        }
        String start = new String(magic, StandardCharsets.ISO_8859_1).replace("\u00ef\u00bb\u00bf", "");
        if (start.startsWith(NutriDatabazeReader.FIRST_COLUMN)) {
            return FoodDatabase.Format.NUTRIDATABAZE_CSV;
        }
        if (start.startsWith(OpenFoodFactsReader.FIRST_COLUMN)) {
            return FoodDatabase.Format.OFF_CSV;
        }
        if (OpenFoodFactsReader.isGzip(magic)) {
            try (InputStream in = OpenFoodFactsReader.open(file)) {
                String unpacked = new String(in.readNBytes(16), StandardCharsets.UTF_8).replace("\uFEFF", "");
                return unpacked.startsWith(OpenFoodFactsReader.FIRST_COLUMN) ? FoodDatabase.Format.OFF_CSV : null;
            } catch (IOException e) {
                return null;
            }
        }
        if (magic.length >= 2 && magic[0] == 'P' && magic[1] == 'K') {
            boolean json = false;
            String workbook = null;
            String strings = "";
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(file))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.getName().equals("xl/workbook.xml")) {
                        workbook = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                    } else if (entry.getName().equals("xl/sharedStrings.xml")) {
                        // the first strings are the title rows
                        strings = new String(zip.readNBytes(WORKBOOK_STRINGS_READ), StandardCharsets.UTF_8);
                    }
                    if (CnfReader.isCnf(entry)) {
                        return FoodDatabase.Format.CNF_CSV;
                    }
                    if (CiqualReader.isCiqual(entry)) {
                        return FoodDatabase.Format.CIQUAL_XML;
                    }
                    if (FineliReader.isFineli(entry)) {
                        return FoodDatabase.Format.FINELI_CSV;
                    }
                    json |= !entry.isDirectory() && entry.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".json");
                }
            } catch (IOException e) {
                return null;
            }
            if (workbook != null) {
                // the Swiss workbook by its sheet, the Swedish export by its title; any other workbook is taken for BLS
                if (workbook.contains("name=\"" + SwissReader.GENERIC_SHEET + "\"")) {
                    return FoodDatabase.Format.SWISS_XLSX;
                }
                if (workbook.contains("name=\"" + JapanReader.TABLE_SHEET + "\"")) {
                    return FoodDatabase.Format.JAPAN_XLSX;
                }
                if (workbook.contains("name=\"" + CofidReader.PROXIMATES_SHEET + "\"")) {
                    return FoodDatabase.Format.COFID_XLSX;
                }
                for (String title : SwedishReader.TITLES) {
                    if (strings.contains("<t>" + title) || strings.contains(">" + title)) {
                        return FoodDatabase.Format.SWEDISH_XLSX;
                    }
                }
                return FoodDatabase.Format.BLS_XLSX;
            }
            return json ? FoodDatabase.Format.USDA_JSON : null;
        }
        String trimmed = start.strip();
        return trimmed.startsWith("{") || trimmed.startsWith("[") ? FoodDatabase.Format.USDA_JSON : null;
    }

    /** One import: counts, warnings, and the writing of each food. */
    private final class Run implements FoodDatabaseReader.Sink {
        final FoodDatabase database;
        final IntConsumer progress;
        final ReferenceStore.Writer writer;
        int read;
        int foods;
        int skipped;
        int withoutEnergy;
        final Set<String> warnings = new LinkedHashSet<>();
        final Map<String, Integer> unmapped = new HashMap<>();

        Run(FoodDatabase database, IntConsumer progress, ReferenceStore.Writer writer) {
            this.database = database;
            this.progress = progress;
            this.writer = writer;
        }

        @Override
        public void food(ImportedFood food) throws Exception {
            // the first food tells a USDA file of another database, before anything is written
            if (!database.getSource().equals(food.source())) {
                FoodDatabase other = FoodDatabase.ofSource(food.source());
                throw new WrongFileException(database, other == null ? null : other.getLabel());
            }
            read++;
            if (writer.add(food)) {
                foods++;
                if (!food.values().containsKey(Nutrient.ENERGY)) {
                    withoutEnergy++;
                }
            } else {
                skipped++;
            }
            if (read % PROGRESS_EVERY == 0) {
                if (progress != null) {
                    progress.accept(read);
                }
                if (read % 1000 == 0) {
                    log.info("Food database import: {} foods read", read);
                }
            }
        }

        @Override
        public void unmapped(String nutrient) {
            unmapped.merge(nutrient, 1, Integer::sum);
        }

        @Override
        public void warn(String text) {
            if (warnings.size() < MAX_WARNINGS) {
                warnings.add(text);
            }
        }

        @Override
        public void skipped() {
            skipped++;
        }

        Result result(FoodEditService.Refreshed refreshed) {
            List<String> all = new ArrayList<>();
            if (withoutEnergy > 0) {
                all.add(withoutEnergy + " foods have no energy value");
            }
            unmapped.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                    .limit(MAX_UNMAPPED)
                    .forEach(e -> all.add("Not in nomd's catalog: " + e.getKey() + " (" + e.getValue() + " foods)"));
            if (unmapped.size() > MAX_UNMAPPED) {
                all.add((unmapped.size() - MAX_UNMAPPED) + " more nutrients not in nomd's catalog");
            }
            all.addAll(warnings);
            return new Result(foods, refreshed.foods(), skipped, List.copyOf(all));
        }
    }
}
