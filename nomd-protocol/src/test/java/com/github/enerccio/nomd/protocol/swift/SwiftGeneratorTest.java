package com.github.enerccio.nomd.protocol.swift;

import com.github.enerccio.nomd.protocol.NomdProtocol;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Swift package of the iOS app is written from the schemas, and its generated files are in Git (an Xcode build does
 * not run Maven): a schema changed without a new generation fails here, with the command to run.
 */
class SwiftGeneratorTest {

    /** The module's folder is the working folder of the tests. */
    private static final Path PACKAGE = Path.of("..", "nomd-ios", "Packages", "NomdProtocol");

    @Test
    void theGeneratedSwiftIsCurrent() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(PACKAGE), "no nomd-ios folder");
        Map<String, String> files = SwiftGenerator.generate();
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = PACKAGE.resolve(file.getKey());
            if (!Files.isRegularFile(path) || !Files.readString(path, StandardCharsets.UTF_8).equals(file.getValue())) {
                wrong.add(file.getKey());
            }
        }
        for (String directory : List.of(SwiftGenerator.SOURCES, SwiftGenerator.TESTS)) {
            Path path = PACKAGE.resolve(directory);
            if (Files.isDirectory(path)) {
                try (Stream<Path> existing = Files.list(path)) {
                    existing.map(f -> PACKAGE.relativize(f).toString()).filter(f -> !files.containsKey(f))
                            .forEach(f -> wrong.add(f + " (not generated any more)"));
                }
            }
        }
        assertThat(wrong).as("The Swift package is not what the schemas make. Run: mvn -Pswift process-test-classes -pl nomd-protocol")
                .isEmpty();
    }

    @Test
    void theSamplesMatchTheirSchemas() {
        JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012, builder -> builder
                .schemaMappers(mappers -> mappers.mapPrefix("https://enerccio.github.io/nomd/protocol/",
                        "classpath:" + NomdProtocol.RESOURCE_ROOT + "/schemas/")));
        Map<String, String> samples = SwiftGenerator.samples();
        assertThat(samples).containsKeys("DiaryDay", "Food", "LogAnswer");
        for (Map.Entry<String, String> sample : samples.entrySet()) {
            JsonSchema schema = factory.getSchema(SchemaLocation.of("https://enerccio.github.io/nomd/protocol/"
                    + sample.getKey() + ".schema.json"));
            Set<ValidationMessage> errors = schema.validate(sample.getValue(), com.networknt.schema.InputFormat.JSON);
            assertThat(errors).as(sample.getKey() + ": " + sample.getValue()).isEmpty();
        }
    }

    @Test
    void namesAreSwiftNames() {
        assertThat(SwiftGenerator.camel("device_code")).isEqualTo("deviceCode");
        assertThat(SwiftGenerator.camel("BODY_PHOTO")).isEqualTo("bodyPhoto");
        assertThat(SwiftGenerator.camel("3d")).isEqualTo("_3d");
        assertThat(SwiftGenerator.propertyName("mealGroup")).isEqualTo("mealGroup");
        assertThat(SwiftGenerator.propertyName("expires_in")).isEqualTo("expiresIn");
        assertThat(SwiftGenerator.caseName("none")).isEqualTo("noneValue");
        assertThat(SwiftGenerator.identifier("protocol")).isEqualTo("`protocol`");
    }

    @Test
    void everyApiSchemaIsGenerated() {
        Map<String, String> files = SwiftGenerator.generate();
        assertThat(files).containsKeys(SwiftGenerator.SOURCES + "DiaryDay.swift", SwiftGenerator.SOURCES + "FoodKind.swift",
                SwiftGenerator.SOURCES + "TokenResponse.swift", SwiftGenerator.TESTS + "FixtureTests.swift")
                .doesNotContainKeys(SwiftGenerator.SOURCES + "NomdFile.swift");
        assertThat(files.get(SwiftGenerator.SOURCES + "FoodKind.swift")).contains("case unknown(String)");
    }
}
