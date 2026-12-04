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
 * Reads go through one read-only connection per file, used by one thread at a time (the queries are short).
 */
public class ReferenceStore implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ReferenceStore.class);

    /** What a source's code may be: it names the file. */
    private static final Pattern SOURCE = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");
    private static final String SUFFIX = ".sqlite";
    private static final String BUILDING = ".building";
    private static final int BATCH = 5000;

    @Autowired
    private Configuration configuration;

    private Path folder;
    private final Map<String, Connection> readers = new HashMap<>();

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
            // ranked in the index first, so only the best rows of the wide table are read (a common word matches
            // tens of thousands of Open Food Facts' products)
            String sql = "SELECT f.*, r.score FROM (SELECT rowid AS rid, bm25(food_fts, 10.0, 1.0) AS score FROM food_fts"
                    + " WHERE food_fts MATCH ? ORDER BY score, rowid" + (limit > 0 ? " LIMIT " + limit : "") + ") r"
                    + " JOIN food f ON f.id = r.rid ORDER BY r.score, f.id";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, textQuery);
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

    private static ImportedFood food(String source, ResultSet rs) throws SQLException {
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
                rs.getString("brand"), barcodes == null ? List.of() : Arrays.asList(barcodes.split(" ")));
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
                        + " brand TEXT, aliases TEXT, category TEXT, url TEXT, portions TEXT, barcodes TEXT" + columns + ")");
                st.execute("CREATE TABLE barcode (code TEXT NOT NULL, food_id INTEGER NOT NULL)");
                st.execute("CREATE VIRTUAL TABLE food_fts USING fts5 (name, rest, content = '',"
                        + " tokenize = 'unicode61 remove_diacritics 2')");
                st.execute("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)");
            }
            connection.setAutoCommit(false);
            StringBuilder names = new StringBuilder("source_id, name, brand, aliases, category, url, portions, barcodes");
            StringBuilder marks = new StringBuilder("?, ?, ?, ?, ?, ?, ?, ?");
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
            int i = 9;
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

        /** Finishes the file and puts it in place of the source's old one. */
        public void commit() throws Exception {
            try (Statement st = connection.createStatement()) {
                st.execute("CREATE INDEX barcode_code ON barcode (code)");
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
