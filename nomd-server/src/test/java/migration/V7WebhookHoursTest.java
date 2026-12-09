package migration;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;

/** The hours of nomd's two scheduled events move into the platform's {@code hours}, the rest of the webhook stays. */
class V7WebhookHoursTest {

    @TempDir
    Path dir;

    @Test
    void theHoursBecomeThePlatformsHours() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("db.sqlite"))) {
            connection.createStatement().execute("create table webhooks (id bigint primary key, extendedContent blob)");
            // long enough to be gzipped
            insert(connection, 1, "{\"url\":\"https://example.com/" + "x".repeat(600) + "\",\"targetsHour\":\"19\",\"nothingLoggedHour\":\"9\"}");
            insert(connection, 2, "{\"url\":\"https://example.com/b\",\"targetsHour\":\"21\"}");
            insert(connection, 3, "{\"url\":\"https://example.com/c\"}");

            new V7__webhook_hours().migrate(new Context() {
                @Override
                public Configuration getConfiguration() {
                    return null;
                }

                @Override
                public Connection getConnection() {
                    return connection;
                }
            });

            JsonObject first = read(connection, 1);
            assertThat(first.has("targetsHour")).isFalse();
            assertThat(first.has("nothingLoggedHour")).isFalse();
            assertThat(first.get("url").getAsString()).startsWith("https://example.com/xxx");
            assertThat(JsonParser.parseString(first.get("hours").getAsString()).getAsJsonObject())
                    .isEqualTo(JsonParser.parseString("{\"targets.short\":19,\"diary.nothing_logged\":9}"));
            assertThat(JsonParser.parseString(read(connection, 2).get("hours").getAsString()).getAsJsonObject())
                    .isEqualTo(JsonParser.parseString("{\"targets.short\":21}"));
            assertThat(read(connection, 3).toString()).isEqualTo("{\"url\":\"https://example.com/c\"}");
        }
    }

    private static void insert(Connection connection, long id, String json) throws Exception {
        try (PreparedStatement insert = connection.prepareStatement("insert into webhooks values (?, ?)")) {
            insert.setLong(1, id);
            insert.setBytes(2, ExtendableEntity.compress(json.getBytes(StandardCharsets.UTF_8)));
            insert.executeUpdate();
        }
    }

    private static JsonObject read(Connection connection, long id) throws Exception {
        try (PreparedStatement select = connection.prepareStatement("select extendedContent from webhooks where id = ?")) {
            select.setLong(1, id);
            try (ResultSet row = select.executeQuery()) {
                row.next();
                return JsonParser.parseString(new String(ExtendableEntity.plain(row.getBytes(1)), StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
        }
    }
}
