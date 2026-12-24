package com.github.enerccio.nomd.domain.reference;

import com.github.enerccio.llm.commons.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.EnumMap;
import java.util.Map;

/**
 * The photos of Open Food Facts fetched so far, in a SQLite file of their own ({@code <application
 * folder>/cache/off-photos.sqlite}), not in the database and its backups: everything in it can be fetched again. Each
 * size has its limit; when a new photo exceeds it, the photos used the longest ago go.
 */
public class OffPhotoCache implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(OffPhotoCache.class);

    private static final long MEGABYTE = 1024L * 1024;
    private static final String FILE = "off-photos.sqlite";

    /** The sizes kept, each with its own limit. */
    public enum Size {
        /** What lists show: 200 pixels, about 8 KB; 500 MB of them. */
        THUMBNAIL("200", 500 * MEGABYTE),
        /** What a food's page shows: 400 pixels, about 24 KB; 2 GB of them. */
        FULL("400", 2048 * MEGABYTE);

        private final String pixels;
        private final long limit;

        Size(String pixels, long limit) {
            this.pixels = pixels;
            this.limit = limit;
        }

        /** The size in a photo's address. */
        public String getPixels() {
            return pixels;
        }

        /** The most bytes of the size kept. */
        public long getLimit() {
            return limit;
        }
    }

    /** What is kept of a size. */
    public record Usage(int photos, long bytes) {
    }

    @Autowired
    private Configuration configuration;

    private Path folder;
    private Connection connection;
    private final Map<Size, Long> limits = new EnumMap<>(Size.class);
    private final Map<Size, Long> bytes = new EnumMap<>(Size.class);
    /** The last time given to a use: every use is later than the one before, also within a millisecond. */
    private long lastUse;

    /** For tests: the folder of the file, instead of the application folder's. */
    public synchronized void setFolder(Path folder) {
        close();
        this.folder = folder;
    }

    /** For tests: another limit of a size. */
    public synchronized void setLimit(Size size, long limit) {
        limits.put(size, limit);
    }

    /** The photo kept, {@code null} when it is not; it counts as used now. */
    public synchronized byte[] get(String path, Size size) throws Exception {
        Connection c = connection();
        try (PreparedStatement ps = c.prepareStatement("SELECT p.id, d.data FROM photo p JOIN data d ON d.id = p.id"
                + " WHERE p.path = ? AND p.size = ?")) {
            ps.setString(1, path);
            ps.setString(2, size.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                byte[] data = rs.getBytes(2);
                try (PreparedStatement used = c.prepareStatement("UPDATE photo SET used = ? WHERE id = ?")) {
                    used.setLong(1, now());
                    used.setLong(2, rs.getLong(1));
                    used.executeUpdate();
                }
                return data;
            }
        }
    }

    /** Keeps the photo, and drops the ones used the longest ago while its size takes more than its limit. */
    public synchronized void put(String path, Size size, byte[] data) throws Exception {
        Connection c = connection();
        long limit = limits.getOrDefault(size, size.getLimit());
        if (data.length > limit) {
            return;
        }
        long total = bytes.get(size);
        c.setAutoCommit(false);
        try {
            total -= remove(c, "path = ? AND size = ?", path, size.name());
            long id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO photo (path, size, bytes, used) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, path);
                ps.setString(2, size.name());
                ps.setLong(3, data.length);
                ps.setLong(4, now());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    id = keys.getLong(1);
                }
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO data (id, data) VALUES (?, ?)")) {
                ps.setLong(1, id);
                ps.setBytes(2, data);
                ps.executeUpdate();
            }
            total += data.length;
            while (total > limit) {
                long freed = remove(c, "id = (SELECT id FROM photo WHERE size = ? ORDER BY used LIMIT 1)", size.name());
                if (freed == 0) {
                    break;
                }
                total -= freed;
            }
            c.commit();
            bytes.put(size, total);
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }

    /** Removes the photo of the condition; its bytes, 0 when there is none. */
    private static long remove(Connection c, String condition, String... values) throws SQLException {
        long id;
        long size;
        try (PreparedStatement ps = c.prepareStatement("SELECT id, bytes FROM photo WHERE " + condition)) {
            for (int i = 0; i < values.length; i++) {
                ps.setString(i + 1, values[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return 0;
                }
                id = rs.getLong(1);
                size = rs.getLong(2);
            }
        }
        for (String table : new String[]{"data", "photo"}) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + table + " WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
        }
        return size;
    }

    /** How many photos of a size are kept and what they take. */
    public synchronized Usage usage(Size size) throws Exception {
        try (PreparedStatement ps = connection().prepareStatement("SELECT COUNT(*), COALESCE(SUM(bytes), 0) FROM photo WHERE size = ?")) {
            ps.setString(1, size.name());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new Usage(rs.getInt(1), rs.getLong(2));
            }
        }
    }

    /** Forgets every photo: the file goes. */
    public synchronized void clear() throws IOException {
        close();
        delete();
    }

    private long now() {
        lastUse = Math.max(System.currentTimeMillis(), lastUse + 1);
        return lastUse;
    }

    private Path file() throws IOException {
        if (folder == null) {
            folder = configuration.getFolder().toPath().resolve("cache");
        }
        Files.createDirectories(folder);
        return folder.resolve(FILE);
    }

    private void delete() throws IOException {
        Path file = file();
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            Files.deleteIfExists(file.resolveSibling(FILE + suffix));
        }
    }

    private Connection connection() throws Exception {
        if (connection != null && !connection.isClosed()) {
            return connection;
        }
        try {
            open();
        } catch (SQLException e) {
            // only copies: a file that can't be read starts over
            log.warn("The kept photos of Open Food Facts can't be read, they start over: {}", e.getMessage());
            close();
            delete();
            open();
        }
        return connection;
    }

    private void open() throws Exception {
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        config.setBusyTimeout(10_000);
        connection = DriverManager.getConnection("jdbc:sqlite:" + file(), config.toProperties());
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS photo (id INTEGER PRIMARY KEY, path TEXT NOT NULL, size TEXT NOT NULL,"
                    + " bytes INTEGER NOT NULL, used INTEGER NOT NULL, UNIQUE (path, size))");
            st.execute("CREATE INDEX IF NOT EXISTS photo_used ON photo (size, used)");
            // apart from the rows read to find the oldest
            st.execute("CREATE TABLE IF NOT EXISTS data (id INTEGER PRIMARY KEY, data BLOB NOT NULL)");
            for (Size size : Size.values()) {
                bytes.put(size, 0L);
            }
            try (ResultSet rs = st.executeQuery("SELECT size, SUM(bytes), MAX(used) FROM photo GROUP BY size")) {
                while (rs.next()) {
                    bytes.put(Size.valueOf(rs.getString(1)), rs.getLong(2));
                    lastUse = Math.max(lastUse, rs.getLong(3));
                }
            }
        }
    }

    private void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                log.warn("Closing the kept photos of Open Food Facts: {}", e.getMessage());
            }
            connection = null;
        }
    }

    @Override
    public synchronized void destroy() {
        close();
    }
}
