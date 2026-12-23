package com.github.enerccio.nomd.protocol.kotlin;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Kotlin protocol module of the Android app is written from the schemas, and its generated files are in Git (a Gradle
 * build does not run Maven): a schema changed without a new generation fails here, with the command to run.
 */
class KotlinGeneratorTest {

    /** The module's folder is the working folder of the tests. */
    private static final Path PACKAGE = Path.of("..", "nomd-android", "protocol");

    @Test
    void theGeneratedKotlinIsCurrent() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(PACKAGE.getParent()), "no nomd-android folder");
        Map<String, String> files = KotlinGenerator.generate();
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = PACKAGE.resolve(file.getKey());
            if (!Files.isRegularFile(path) || !Files.readString(path, StandardCharsets.UTF_8).equals(file.getValue())) {
                wrong.add(file.getKey());
            }
        }
        for (String directory : List.of(KotlinGenerator.SOURCES, KotlinGenerator.TESTS)) {
            Path path = PACKAGE.resolve(directory);
            if (Files.isDirectory(path)) {
                try (Stream<Path> existing = Files.list(path)) {
                    existing.map(f -> PACKAGE.relativize(f).toString()).filter(f -> !files.containsKey(f))
                            .forEach(f -> wrong.add(f + " (not generated any more)"));
                }
            }
        }
        assertThat(wrong).as("The Kotlin protocol is not what the schemas make. Run: mvn -Pkotlin process-test-classes -pl nomd-protocol")
                .isEmpty();
    }

    @Test
    void namesAreKotlinNames() {
        assertThat(KotlinGenerator.propertyName("mealGroup")).isEqualTo("mealGroup");
        assertThat(KotlinGenerator.propertyName("expires_in")).isEqualTo("expiresIn");
        assertThat(KotlinGenerator.constantName("body_photo")).isEqualTo("BODY_PHOTO");
        assertThat(KotlinGenerator.constantName("food")).isEqualTo("FOOD");
        assertThat(KotlinGenerator.identifier("object")).isEqualTo("`object`");
        assertThat(KotlinGenerator.identifier("protocol")).isEqualTo("protocol");
    }

    @Test
    void everyApiSchemaIsGenerated() {
        Map<String, String> files = KotlinGenerator.generate();
        assertThat(files).containsKeys(KotlinGenerator.SOURCES + "DiaryDay.kt", KotlinGenerator.SOURCES + "FoodKind.kt",
                KotlinGenerator.SOURCES + "TokenResponse.kt", KotlinGenerator.TESTS + "FixtureTests.kt")
                .doesNotContainKeys(KotlinGenerator.SOURCES + "NomdFile.kt");
        assertThat(files.get(KotlinGenerator.SOURCES + "FoodKind.kt")).contains("public value class FoodKind(public val value: String)");
        assertThat(files.get(KotlinGenerator.SOURCES + "ChatMessage.kt")).contains("val images: List<Bytes>? = null");
    }
}
