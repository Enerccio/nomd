package com.github.enerccio.nomd;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import org.apache.commons.lang3.StringUtils;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.sqlite.SQLiteDataSource;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The platform's {@link Configuration} with nomd's two development aids for the time before the first release:
 * <ul>
 *     <li>{@value #REINITIALIZE_PROPERTY}: wipes the application folder on start, migrates a new database and runs an
 *     SQL file on it (the schema is still edited in {@code V1__initial.sql}, test data is loaded again with it);</li>
 *     <li>{@value #AUTOLOGIN_PROPERTY}: logs in a user without a password without the login screen.</li>
 * </ul>
 * For the desktop app they are the launcher options {@code --reinitialize-with-sql <file>} and
 * {@code --nomd-autologin <login>}.
 */
public class NomdConfiguration extends Configuration {

    private static final Logger log = LoggerFactory.getLogger(NomdConfiguration.class);

    /**
     * VM argument ({@code -Dreinitialize-with-sql=/path/to/file.sql}), see {@link #setReinitializeWithSql}.
     */
    public static final String REINITIALIZE_PROPERTY = "reinitialize-with-sql";
    /**
     * VM argument ({@code -Dnomd-autologin=<login>}): the user with this login is logged in without the login screen,
     * but only when they have no password.
     */
    public static final String AUTOLOGIN_PROPERTY = "nomd-autologin";
    // a line with nothing but BEGIN, COMMIT or END (TRANSACTION)
    private static final Pattern TRANSACTION_CONTROL = Pattern.compile(
            "^[ \\t]*(?:BEGIN(?:[ \\t]+(?:DEFERRED|IMMEDIATE|EXCLUSIVE))?(?:[ \\t]+TRANSACTION)?|COMMIT|END(?:[ \\t]+TRANSACTION)?)[ \\t]*;[ \\t]*$",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    /**
     * What of the application folder survives the wipe: the desktop launcher keeps the Jetty base of the running
     * application in {@code desktop}, and the secret key stays so the encrypted values in the script can be read.
     */
    private static final Set<String> REINITIALIZE_KEEP = Set.of("desktop", SECRET_KEY_FILE);

    private File reinitializeSqlFile;
    // the script, read before the wipe (it may lie in the wiped folder); null when nothing is to be reinitialized
    private String reinitializeSql;
    private String autologin;

    /**
     * Makes the next start reinitialize the application: the whole folder is wiped (before anything is created in it),
     * the database is created and migrated by Flyway and the SQL file is run on it, then the application continues.
     * When not set, the system property {@value #REINITIALIZE_PROPERTY} is used. <b>It destroys all data</b>, so the
     * argument has to be removed after the start, or the data is wiped at every start.
     */
    public void setReinitializeWithSql(File reinitializeSqlFile) {
        this.reinitializeSqlFile = reinitializeSqlFile;
    }

    /**
     * Login of the user that is logged in automatically, {@code null} when nobody is. When not set, the system property
     * {@value #AUTOLOGIN_PROPERTY} is used. The user is only logged in when they have no password.
     */
    public String getAutologin() {
        if (autologin != null) {
            return StringUtils.trimToNull(autologin);
        }
        return StringUtils.trimToNull(System.getProperty(AUTOLOGIN_PROPERTY));
    }

    public void setAutologin(String autologin) {
        this.autologin = autologin;
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        if (reinitializeSqlFile == null && StringUtils.isNotBlank(System.getProperty(REINITIALIZE_PROPERTY))) {
            reinitializeSqlFile = new File(System.getProperty(REINITIALIZE_PROPERTY).trim());
        }
        if (reinitializeSqlFile != null) {
            // the folder super.afterPropertiesSet() will use: the setting, else ~/.<id>
            File folder = getFolder() != null && !getFolder().getPath().isEmpty() ? getFolder()
                    : new File(System.getProperty("user.home"), "." + BuildInfo.current().getId());
            wipeForReinitialization(folder);
        }
        super.afterPropertiesSet();
    }

    @Override
    public String resolveDb(String db) throws IOException {
        if (reinitializeSql != null) {
            try {
                reinitializeDatabase(new File(getFolder(), db));
            } catch (IOException | RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        return super.resolveDb(db);
    }

    /**
     * Wipes the application folder for {@link #setReinitializeWithSql}. Nothing is touched unless the script can be
     * read and the folder is not one that must never be wiped (a filesystem root, the home folder), so a typo does
     * not leave the user with neither data nor a script. The script is read first because it may be in the folder.
     * The folder itself stays (it may be a mount point).
     */
    private void wipeForReinitialization(File folder) throws IOException {
        File sqlFile = reinitializeSqlFile.getAbsoluteFile();
        if (!sqlFile.isFile() || !sqlFile.canRead()) {
            throw new IllegalStateException("Cannot reinitialize, the SQL file " + sqlFile + " (VM argument -D"
                    + REINITIALIZE_PROPERTY + ") is not a readable file; nothing was deleted");
        }
        Path target = folder.getAbsoluteFile().toPath().normalize();
        Path home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
        if (target.getParent() == null || target.equals(home)) {
            throw new IllegalStateException("Cannot reinitialize, refusing to wipe " + target + "; nothing was deleted");
        }
        reinitializeSql = Files.readString(sqlFile.toPath(), StandardCharsets.UTF_8);

        log.warn("Reinitializing: wiping everything in {} (except {}), the database will be created again and {} run on it",
                target, REINITIALIZE_KEEP, sqlFile);
        if (Files.isDirectory(target)) {
            try (var children = Files.list(target)) {
                for (Path child : children.toList()) {
                    if (!REINITIALIZE_KEEP.contains(child.getFileName().toString())) {
                        deleteRecursively(child);
                    }
                }
            }
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        // links are deleted, never followed
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException e) throws IOException {
                if (e != null) {
                    throw e;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Creates the database of a reinitialization: Flyway migrates it exactly like on a normal start (so the application's
     * own Flyway has nothing left to do), then the script is run in one transaction. A script that fails stops the
     * start, the database stays as migrated, without the script.
     */
    private void reinitializeDatabase(File db) throws Exception {
        // the script runs in a transaction of its own, so the ones a dump of sqlite3 wraps itself in would fail
        String sql = TRANSACTION_CONTROL.matcher(reinitializeSql).replaceAll("");
        reinitializeSql = null;
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + db.getAbsolutePath() + "?busy_timeout=10000&journal_mode=WAL");
        new Flyway(flywayConfiguration(dataSource)).migrate();
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ScriptUtils.executeSqlScript(connection, new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw new IllegalStateException("The SQL file " + reinitializeSqlFile.getAbsolutePath()
                        + " failed, the database is migrated but empty: " + e.getMessage(), e);
            }
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA wal_checkpoint(TRUNCATE)");
            }
        }
        log.warn("The database was reinitialized from {}", reinitializeSqlFile.getAbsolutePath());
    }
}
