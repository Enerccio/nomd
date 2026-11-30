package com.github.enerccio.nomd.protocol;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every schema of the protocol is a valid JSON Schema 2020-12 with an {@code $id} named after its file, and the
 * OpenAPI description has the version of {@link NomdProtocol#VERSION}.
 */
class SchemaFilesTest {

    private static final Path SCHEMAS = Path.of("src/main/resources", NomdProtocol.RESOURCE_ROOT, "schemas");

    @Test
    void schemasAreValidAndNamedAfterTheirFiles() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(SCHEMAS)) {
            files = list.filter(p -> p.toString().endsWith(".schema.json")).sorted().toList();
        }
        assertThat(files).isNotEmpty();
        JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
        for (Path file : files) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject schema = JsonParser.parseString(text).getAsJsonObject();
            assertThat(schema.get("$schema").getAsString()).isEqualTo("https://json-schema.org/draft/2020-12/schema");
            assertThat(schema.get("$id").getAsString()).endsWith("/" + file.getFileName());
            factory.getSchema(text);
        }
    }

    @Test
    void openApiHasTheProtocolVersion() throws IOException {
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream(NomdProtocol.RESOURCE_ROOT + "/openapi.yaml")) {
            assertThat(in).isNotNull();
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(text).contains("version: \"" + NomdProtocol.VERSION + "\"");
        }
    }
}
