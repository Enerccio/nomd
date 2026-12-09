package migration;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * The webhooks are the platform's: the hours of the two scheduled events, stored as {@code targetsHour} and
 * {@code nothingLoggedHour}, become the platform's {@code hours} (by event code). The extended content is JSON, gzipped
 * when long, so this is Java and not SQL.
 */
public class V7__webhook_hours extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        try (Statement select = connection.createStatement();
             ResultSet rows = select.executeQuery("select id, extendedContent from webhooks where extendedContent is not null");
             PreparedStatement update = connection.prepareStatement("update webhooks set extendedContent = ? where id = ?")) {
            while (rows.next()) {
                byte[] stored = rows.getBytes(2);
                if (stored == null) {
                    continue;
                }
                JsonObject content = JsonParser.parseString(new String(ExtendableEntity.plain(stored), StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonObject hours = new JsonObject();
                move(content, "targetsHour", hours, "targets.short");
                move(content, "nothingLoggedHour", hours, "diary.nothing_logged");
                if (hours.isEmpty() && !content.has("targetsHour") && !content.has("nothingLoggedHour")) {
                    continue;
                }
                content.remove("targetsHour");
                content.remove("nothingLoggedHour");
                if (!hours.isEmpty()) {
                    content.addProperty("hours", hours.toString());
                }
                update.setBytes(1, ExtendableEntity.compress(content.toString().getBytes(StandardCharsets.UTF_8)));
                update.setLong(2, rows.getLong(1));
                update.executeUpdate();
            }
        }
    }

    private static void move(JsonObject content, String key, JsonObject hours, String code) {
        if (content.has(key) && !content.get(key).isJsonNull()) {
            hours.addProperty(code, content.get(key).getAsInt());
        }
    }
}
