package com.github.enerccio.nomd.domain.reference;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.repository.FoodTextQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The reference databases: one read-only SQLite file per source ({@code <application folder>/reference/<source>.sqlite})
 * with its foods in one wide table (a column per nutrient of the catalog, per 100 g), an FTS5 index of the name and
 * the rest (brand, aliases; diacritics do not matter) and an index of the barcodes. A {@link Writer} builds a new file
 * next to the old one and swaps it in when committed, so a source is replaced as a whole.
 * <p>
 * A file may also hold its foods' names translated into other languages (table {@code translation}, one row per food
 * and language, with an FTS5 index of its own so a food is found by its translated name too), written by an
 * administrator's translation ({@link #saveTranslations}); a new file of the source keeps the translations of the foods
 * whose source id and name did not change.
 * <p>
 * Reads go through one read-only connection per file, used by one thread at a time (the queries are short); the
 * translations are written through a connection of their own, under the same lock.
 */
public class ReferenceStore implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ReferenceStore.class);

    /** What a source's code may be: it names the file. */
    private static final Pattern SOURCE = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");
    private static final String SUFFIX = ".sqlite";
    private static final String BUILDING = ".building";
    private static final int BATCH = 5000;
    private static final int BUSY_MILLIS = 10_000;
    private static final String TRANSLATION_TABLES = "CREATE TABLE IF NOT EXISTS translation (id INTEGER PRIMARY KEY,"
            + " food_id INTEGER NOT NULL, lang TEXT NOT NULL, name TEXT NOT NULL, UNIQUE (food_id, lang));"
            + " CREATE VIRTUAL TABLE IF NOT EXISTS translation_fts USING fts5 (name, content = 'translation',"
            + " content_rowid = 'id', tokenize = 'unicode61 remove_diacritics 2')";

    @Autowired
    private Configuration configuration;

    private Path folder;
    private final Map<String, Connection> readers = new HashMap<>();
    /** Whether a source's file has the translation tables (files built before them do not). */
    private final Map<String, Boolean> translated = new HashMap<>();

    /** Whether a source's file has the columns of the photos (files built before them do not). */
    private final Map<String, Boolean> pictured = new HashMap<>();

    /** Where a product's photos are: its own and its nutrition table's (each {@code null} when there is none). */
    public record Photos(String photo, String labelPhoto) {
    }

    /** A food's name to translate: its row in the file, its id in the source and its name. */
    public record Name(long id, String sourceId, String name) {
    }

    /** For tests and tools: the folder of the files, instead of the application folder's. */
    public void setFolder(Path folder) {
        this.folder = folder;
    }

    /** The folder of the files, created when missing. */
    public synchronized Path folder() throws IOException {
        if (folder == null) {
            folder = configuration.getFolder().toPath().resolve("reference");
        }
        Files.createDirectories(folder);
        return folder;
    }

    /** The sources that have a file, sorted. */
    public synchronized List<String> sources() throws IOException {
        List<String> sources = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder())) {
            files.map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(SUFFIX))
                    .map(name -> name.substring(0, name.length() - SUFFIX.length()))
                    .filter(name -> SOURCE.matcher(name).matches())
                    .sorted()
                    .forEach(sources::add);
        }
        return sources;
    }

    // --- reading ---

    /**
     * The foods matching a full-text query ({@link FoodTextQuery}) in every source, the best first; {@code limit <= 0}
     * for all.
     */
    public synchronized List<ImportedFood> search(String textQuery, int limit) throws Exception {
        if (textQuery == null || textQuery.isBlank()) {
            return List.of();
        }
        record Ranked(ImportedFood food, double rank) {
        }
        List<Ranked> all = new ArrayList<>();
        for (String source : sources()) {
            Connection c = reader(source);
            boolean names = hasTranslations(source);
            // ranked in the index first, so only the best rows of the wide table are read (a common word matches
            // tens of thousands of Open Food Facts' products); a translated name counts as much as the name
            String ranked = names
                    ? "SELECT rid, MIN(score) AS score FROM (SELECT rowid AS rid, bm25(food_fts, 10.0, 1.0) AS score"
                    + " FROM food_fts WHERE food_fts MATCH ? UNION ALL SELECT t.food_id AS rid,"
                    + " bm25(translation_fts) * 10.0 AS score FROM translation_fts JOIN translation t"
                    + " ON t.id = translation_fts.rowid WHERE translation_fts MATCH ?) GROUP BY rid"
                    : "SELECT rowid AS rid, bm25(food_fts, 10.0, 1.0) AS score FROM food_fts WHERE food_fts MATCH ?";
            String sql = "SELECT f.*, r.score FROM (" + ranked + " ORDER BY score, rid" + (limit > 0 ? " LIMIT " + limit : "")
                    + ") r JOIN food f ON f.id = r.rid ORDER BY r.score, f.id";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, textQuery);
                if (names) {
                    ps.setString(2, textQuery);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        all.add(new Ranked(food(source, rs), rs.getDouble("score")));
                    }
                }
            }
        }
        all.sort(Comparator.comparingDouble(Ranked::rank));
        List<ImportedFood> foods = new ArrayList<>();
        for (Ranked ranked : all) {
            if (limit > 0 && foods.size() >= limit) {
                break;
            }
            foods.add(ranked.food());
        }
        return foods;
    }

    /**
     * The words of every source's index (names, brands, aliases, translated names) starting with the prefix, each with
     * how many foods have it, summed over the sources; at most {@code limit} per source ({@code <= 0}: all).
     */
    public synchronized Map<String, Integer> terms(String prefix, int limit) throws Exception {
        Map<String, Integer> terms = new HashMap<>();
        if (prefix == null || prefix.isEmpty()) {
            return terms;
        }
        for (String source : sources()) {
            Connection c = reader(source);
            List<String> indexes = hasTranslations(source) ? List.of("food_fts", "translation_fts") : List.of("food_fts");
            for (String index : indexes) {
                String vocab = index.replace("_fts", "_vocab");
                try (Statement st = c.createStatement()) {
                    // the index's own word list, in the connection's temporary schema (the file stays read-only)
                    st.execute("CREATE VIRTUAL TABLE IF NOT EXISTS temp." + vocab + " USING fts5vocab(main, " + index
                            + ", 'row')");
                }
                try (PreparedStatement ps = c.prepareStatement("SELECT term, doc FROM temp." + vocab
                        + " WHERE term >= ? AND term < ?" + (limit > 0 ? " LIMIT " + limit : ""))) {
                    ps.setString(1, prefix);
                    ps.setString(2, prefix + Character.MAX_VALUE);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            terms.merge(rs.getString(1), rs.getInt(2), Integer::sum);
                        }
                    }
                }
            }
        }
        return terms;
    }

    /** The foods of every source with the barcode (digits only). */
    public synchronized List<ImportedFood> findByBarcode(String code) throws Exception {
        List<ImportedFood> foods = new ArrayList<>();
        if (code == null || code.isBlank()) {
            return foods;
        }
        for (String source : sources()) {
            try (PreparedStatement ps = reader(source).prepareStatement(
                    "SELECT f.* FROM barcode b JOIN food f ON f.id = b.food_id WHERE b.code = ? ORDER BY f.id")) {
                ps.setString(1, code);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        foods.add(food(source, rs));
                    }
                }
            }
        }
        return foods;
    }

    /** The food of the source's id, {@code null} when the source or the food is not there. */
    public synchronized ImportedFood find(String source, String sourceId) throws Exception {
        if (source == null || sourceId == null || !hasFile(source)) {
            return null;
        }
        try (PreparedStatement ps = reader(source).prepareStatement("SELECT * FROM food WHERE source_id = ?")) {
            ps.setString(1, sourceId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? food(source, rs) : null;
            }
        }
    }

    /** The photos of the source's food, {@code null} when it has none (or the file was built before they were read). */
    public synchronized Photos photos(String source, String sourceId) throws Exception {
        if (source == null || sourceId == null || !hasFile(source) || !hasPhotos(source)) {
            return null;
        }
        try (PreparedStatement ps = reader(source).prepareStatement("SELECT photo, label_photo FROM food WHERE source_id = ?")) {
            ps.setString(1, sourceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getString(1) == null) {
                    return null;
                }
                String photo = rs.getString(1);
                String label = rs.getString(2);
                return new Photos(photo, label == null ? null : photo.substring(0, photo.lastIndexOf('/') + 1) + label);
            }
        }
    }

    /** Whether the source's file has where the photos are: one written before they were read has not. */
    public synchronized boolean knowsPhotos(String source) throws Exception {
        return hasFile(source) && hasPhotos(source);
    }

    private boolean hasPhotos(String source) throws Exception {
        Boolean has = pictured.get(source);
        if (has == null) {
            try (PreparedStatement ps = reader(source).prepareStatement(
                    "SELECT 1 FROM pragma_table_info('food') WHERE name = 'label_photo'");
                 ResultSet rs = ps.executeQuery()) {
                has = rs.next();
            }
            pictured.put(source, has);
        }
        return has;
    }

    /** How many foods each source's file has. */
    public synchronized Map<String, Long> counts() throws Exception {
        Map<String, Long> counts = new TreeMap<>();
        for (String source : sources()) {
            try (Statement st = reader(source).createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM food")) {
                counts.put(source, rs.next() ? rs.getLong(1) : 0);
            }
        }
        return counts;
    }

    /** Removes the source's file. */
    public synchronized void delete(String source) throws IOException {
        closeReader(source);
        translated.remove(source);
        pictured.remove(source);
        Files.deleteIfExists(file(source));
    }

    private boolean hasFile(String source) throws IOException {
        return SOURCE.matcher(source).matches() && Files.exists(file(source));
    }

    private Path file(String source) throws IOException {
        if (!SOURCE.matcher(source).matches()) {
            throw new IllegalArgumentException("Not a source code: " + source);
        }
        return folder().resolve(source + SUFFIX);
    }

    private Connection reader(String source) throws Exception {
        Connection c = readers.get(source);
        if (c == null || c.isClosed()) {
            SQLiteConfig config = new SQLiteConfig();
            config.setReadOnly(true);
            config.setBusyTimeout(BUSY_MILLIS);
            c = DriverManager.getConnection("jdbc:sqlite:" + file(source), config.toProperties());
            readers.put(source, c);
        }
        return c;
    }

    private void closeReader(String source) {
        Connection c = readers.remove(source);
        if (c != null) {
            try {
                c.close();
            } catch (SQLException e) {
                log.warn("Closing the reference file of {}: {}", source, e.getMessage());
            }
        }
    }

    @Override
    public synchronized void destroy() {
        for (String source : new ArrayList<>(readers.keySet())) {
            closeReader(source);
        }
    }

    private ImportedFood food(String source, ResultSet rs) throws Exception {
        Map<String, String> names = Map.of();
        if (hasTranslations(source)) {
            names = new TreeMap<>();
            try (PreparedStatement ps = reader(source).prepareStatement("SELECT lang, name FROM translation WHERE food_id = ?")) {
                ps.setLong(1, rs.getLong("id"));
                try (ResultSet t = ps.executeQuery()) {
                    while (t.next()) {
                        names.put(t.getString(1), t.getString(2));
                    }
                }
            }
        }
        return food(source, rs, names);
    }

    private static ImportedFood food(String source, ResultSet rs, Map<String, String> names) throws SQLException {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (Nutrient nutrient : Nutrient.values()) {
            double value = rs.getDouble(nutrient.getCode());
            if (!rs.wasNull()) {
                values.put(nutrient, value);
            }
        }
        String aliases = rs.getString("aliases");
        String barcodes = rs.getString("barcodes");
        return new ImportedFood(source, rs.getString("source_id"), rs.getString("name"),
                aliases == null ? List.of() : Arrays.asList(aliases.split("\n")), rs.getString("category"),
                rs.getString("url"), JsonLists.read(rs.getString("portions"), Portion.class), values,
                rs.getString("brand"), barcodes == null ? List.of() : Arrays.asList(barcodes.split(" ")), names);
    }

    // --- translated names ---

    private boolean hasTranslations(String source) throws Exception {
        Boolean has = translated.get(source);
        if (has == null) {
            try (PreparedStatement ps = reader(source).prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'translation'");
                 ResultSet rs = ps.executeQuery()) {
                has = rs.next();
            }
            translated.put(source, has);
        }
        return has;
    }

    /**
     * The names of the source's foods not translated into the language yet, in the order of the file, after the row
     * {@code afterId} (0 for the first), at most {@code limit}.
     */
    public synchronized List<Name> untranslated(String source, String language, long afterId, int limit) throws Exception {
        List<Name> names = new ArrayList<>();
        if (!hasFile(source)) {
            return names;
        }
        String sql = "SELECT id, source_id, name FROM food f WHERE id > ?"
                + (hasTranslations(source)
                ? " AND NOT EXISTS (SELECT 1 FROM translation t WHERE t.food_id = f.id AND t.lang = ?)" : "")
                + " ORDER BY id LIMIT ?";
        try (PreparedStatement ps = reader(source).prepareStatement(sql)) {
            int i = 1;
            ps.setLong(i++, afterId);
            if (hasTranslations(source)) {
                ps.setString(i++, language);
            }
            ps.setInt(i, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(new Name(rs.getLong(1), rs.getString(2), rs.getString(3)));
                }
            }
        }
        return names;
    }

    /** How many of the source's foods have a name in each language. */
    public synchronized Map<String, Long> translationCounts(String source) throws Exception {
        Map<String, Long> counts = new TreeMap<>();
        if (!hasFile(source) || !hasTranslations(source)) {
            return counts;
        }
        try (Statement st = reader(source).createStatement();
             ResultSet rs = st.executeQuery("SELECT lang, COUNT(*) FROM translation GROUP BY lang")) {
            while (rs.next()) {
                counts.put(rs.getString(1), rs.getLong(2));
            }
        }
        return counts;
    }

    /**
     * Writes names of the source's foods in the language (row id → name; a row the file does not have is skipped),
     * replacing the ones they had. Blank names are skipped.
     *
     * @return how many were written
     */
    public synchronized int saveTranslations(String source, String language, Map<Long, String> names) throws Exception {
        if (names.isEmpty() || !hasFile(source)) {
            return 0;
        }
        SQLiteConfig config = new SQLiteConfig();
        config.setBusyTimeout(BUSY_MILLIS);
        int written = 0;
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file(source), config.toProperties())) {
            try (Statement st = c.createStatement()) {
                st.executeUpdate(TRANSLATION_TABLES.split(";")[0]);
                st.executeUpdate(TRANSLATION_TABLES.split(";")[1]);
            }
            c.setAutoCommit(false);
            try (PreparedStatement old = c.prepareStatement("SELECT id, name FROM translation WHERE food_id = ? AND lang = ?");
                 PreparedStatement unindex = c.prepareStatement(
                         "INSERT INTO translation_fts (translation_fts, rowid, name) VALUES ('delete', ?, ?)");
                 PreparedStatement remove = c.prepareStatement("DELETE FROM translation WHERE id = ?");
                 PreparedStatement insert = c.prepareStatement(
                         "INSERT INTO translation (food_id, lang, name) SELECT id, ?, ? FROM food WHERE id = ?",
                         Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement index = c.prepareStatement("INSERT INTO translation_fts (rowid, name) VALUES (?, ?)")) {
                for (Map.Entry<Long, String> entry : names.entrySet()) {
                    String name = entry.getValue() == null ? "" : entry.getValue().strip();
                    if (name.isEmpty()) {
                        continue;
                    }
                    old.setLong(1, entry.getKey());
                    old.setString(2, language);
                    try (ResultSet rs = old.executeQuery()) {
                        if (rs.next()) {
                            unindex.setLong(1, rs.getLong(1));
                            unindex.setString(2, rs.getString(2));
                            unindex.executeUpdate();
                            remove.setLong(1, rs.getLong(1));
                            remove.executeUpdate();
                        }
                    }
                    insert.setString(1, language);
                    insert.setString(2, name);
                    insert.setLong(3, entry.getKey());
                    if (insert.executeUpdate() == 0) {
                        continue;
                    }
                    try (ResultSet keys = insert.getGeneratedKeys()) {
                        keys.next();
                        index.setLong(1, keys.getLong(1));
                    }
                    index.setString(2, name);
                    index.executeUpdate();
                    written++;
                }
            }
            c.commit();
        }
        translated.put(source, true);
        return written;
    }

    // --- writing ---

    /** Starts a new file of the source; the old one stays in use until {@link Writer#commit()}. */
    public Writer create(String source) throws Exception {
        return new Writer(source);
    }

    /** Builds a source's new file; closing it without a commit throws it away. */
    public final class Writer implements AutoCloseable {

        private final String source;
        private final Path building;
        private final Connection connection;
        private final PreparedStatement insertFood;
        private final PreparedStatement insertText;
        private final PreparedStatement insertBarcode;
        private int count;
        private int pending;
        private int kept;
        private boolean done;

        private Writer(String source) throws Exception {
            this.source = source;
            this.building = folder().resolve(source + SUFFIX + BUILDING);
            Files.deleteIfExists(building);
            connection = DriverManager.getConnection("jdbc:sqlite:" + building);
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode = OFF");
                st.execute("PRAGMA synchronous = OFF");
                StringBuilder columns = new StringBuilder();
                for (Nutrient nutrient : Nutrient.values()) {
                    columns.append(", \"").append(nutrient.getCode()).append("\" REAL");
                }
                st.execute("CREATE TABLE food (id INTEGER PRIMARY KEY, source_id TEXT NOT NULL UNIQUE, name TEXT NOT NULL,"
                        + " brand TEXT, aliases TEXT, category TEXT, url TEXT, portions TEXT, barcodes TEXT, photo TEXT,"
                        + " label_photo TEXT" + columns + ")");
                st.execute("CREATE TABLE barcode (code TEXT NOT NULL, food_id INTEGER NOT NULL)");
                st.execute("CREATE VIRTUAL TABLE food_fts USING fts5 (name, rest, content = '',"
                        + " tokenize = 'unicode61 remove_diacritics 2')");
                st.execute("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)");
                for (String table : TRANSLATION_TABLES.split(";")) {
                    st.execute(table);
                }
            }
            connection.setAutoCommit(false);
            StringBuilder names = new StringBuilder("source_id, name, brand, aliases, category, url, portions, barcodes, photo,"
                    + " label_photo");
            StringBuilder marks = new StringBuilder("?, ?, ?, ?, ?, ?, ?, ?, ?, ?");
            for (Nutrient nutrient : Nutrient.values()) {
                names.append(", \"").append(nutrient.getCode()).append('"');
                marks.append(", ?");
            }
            insertFood = connection.prepareStatement("INSERT OR IGNORE INTO food (" + names + ") VALUES (" + marks + ")",
                    Statement.RETURN_GENERATED_KEYS);
            insertText = connection.prepareStatement("INSERT INTO food_fts (rowid, name, rest) VALUES (?, ?, ?)");
            insertBarcode = connection.prepareStatement("INSERT INTO barcode (code, food_id) VALUES (?, ?)");
        }

        /** Adds a food; a second food of the same source id replaces nothing and is skipped. */
        public boolean add(ImportedFood food) throws Exception {
            if (food.sourceId() == null || food.name() == null) {
                return false;
            }
            insertFood.setString(1, food.sourceId());
            insertFood.setString(2, food.name());
            insertFood.setString(3, food.brand());
            insertFood.setString(4, food.aliases().isEmpty() ? null : String.join("\n", food.aliases()));
            insertFood.setString(5, food.category());
            insertFood.setString(6, food.sourceUrl());
            insertFood.setString(7, JsonLists.write(food.portions()));
            insertFood.setString(8, food.barcodes().isEmpty() ? null : String.join(" ", food.barcodes()));
            insertFood.setString(9, food.photo());
            insertFood.setString(10, food.labelPhoto());
            int i = 11;
            for (Nutrient nutrient : Nutrient.values()) {
                Double value = food.values().get(nutrient);
                if (value == null) {
                    insertFood.setNull(i++, java.sql.Types.REAL);
                } else {
                    insertFood.setDouble(i++, value);
                }
            }
            if (insertFood.executeUpdate() == 0) {
                // the source id is there already
                return false;
            }
            long id;
            try (ResultSet keys = insertFood.getGeneratedKeys()) {
                keys.next();
                id = keys.getLong(1);
            }
            count++;
            insertText.setLong(1, id);
            insertText.setString(2, food.name());
            List<String> rest = new ArrayList<>();
            if (food.brand() != null) {
                rest.add(food.brand());
            }
            rest.addAll(food.aliases());
            insertText.setString(3, String.join(" ", rest));
            insertText.executeUpdate();
            for (String code : food.barcodes()) {
                insertBarcode.setString(1, code);
                insertBarcode.setLong(2, id);
                insertBarcode.executeUpdate();
            }
            if (++pending >= BATCH) {
                connection.commit();
                pending = 0;
            }
            return true;
        }

        /** How many foods were added. */
        public int count() {
            return count;
        }

        /** How many translated names the new file kept from the old one (known after {@link #commit()}). */
        public int keptTranslations() {
            return kept;
        }

        /**
         * Finishes the file and puts it in place of the source's old one. The old file's translated names of the foods
         * whose source id and name are the same in the new file are kept.
         */
        public void commit() throws Exception {
            try (Statement st = connection.createStatement()) {
                st.execute("CREATE INDEX barcode_code ON barcode (code)");
                Path old = file(source);
                if (Files.exists(old)) {
                    connection.commit();
                    connection.setAutoCommit(true);
                    try (PreparedStatement attach = connection.prepareStatement("ATTACH DATABASE ? AS old")) {
                        attach.setString(1, old.toString());
                        attach.execute();
                    }
                    try {
                        boolean has;
                        try (ResultSet rs = st.executeQuery(
                                "SELECT 1 FROM old.sqlite_master WHERE type = 'table' AND name = 'translation'")) {
                            has = rs.next();
                        }
                        if (has) {
                            kept = st.executeUpdate("INSERT INTO main.translation (food_id, lang, name)"
                                    + " SELECT n.id, t.lang, t.name FROM old.translation t JOIN old.food o ON o.id = t.food_id"
                                    + " JOIN main.food n ON n.source_id = o.source_id AND n.name = o.name");
                            st.execute("INSERT INTO translation_fts (translation_fts) VALUES ('rebuild')");
                        }
                    } finally {
                        st.execute("DETACH DATABASE old");
                    }
                    connection.setAutoCommit(false);
                }
                try (PreparedStatement ps = connection.prepareStatement("INSERT INTO meta (key, value) VALUES (?, ?)")) {
                    ps.setString(1, "source");
                    ps.setString(2, source);
                    ps.executeUpdate();
                    ps.setString(1, "built");
                    ps.setString(2, java.time.Instant.now().toString());
                    ps.executeUpdate();
                }
                connection.commit();
                connection.setAutoCommit(true);
                st.execute("INSERT INTO food_fts (food_fts) VALUES ('optimize')");
                st.execute("ANALYZE");
            }
            closeWriter();
            synchronized (ReferenceStore.this) {
                closeReader(source);
                translated.remove(source);
                pictured.remove(source);
                Files.move(building, file(source), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            done = true;
        }

        private void closeWriter() throws SQLException {
            insertFood.close();
            insertText.close();
            insertBarcode.close();
            connection.close();
        }

        @Override
        public void close() throws Exception {
            if (!done) {
                try {
                    closeWriter();
                } finally {
                    Files.deleteIfExists(building);
                }
            }
        }
    }
}
