package com.github.enerccio.nomd.protocol.kotlin;

import com.github.enerccio.llm.commons.protocol.auth.AuthProtocol;
import com.github.enerccio.nomd.protocol.NomdProtocol;
import com.github.enerccio.nomd.protocol.swift.SwiftGenerator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Writes the Kotlin protocol types of the Android app ({@code nomd-android/protocol}) from the JSON Schemas, as
 * {@link SwiftGenerator} does for the iOS app (ported from Joi's generator).
 * <p>
 * What it writes, all in a {@code generated} folder of the package {@code io.github.enerccio.nomd.protocol}: a
 * {@code @Serializable} data class per object schema (kotlinx.serialization), a value class over the string per enum schema
 * (its values as constants, so a value of a newer server is kept, not a failed decode), the constants of
 * {@link NomdProtocol} and {@link AuthProtocol}, and a test with a decode and an encode of each of
 * {@link SwiftGenerator#samples()}. Dates are strings, as the API sends them; binary is {@code Bytes}. The hand-written files
 * ({@code NomdJson.kt}...) are not touched.
 * <p>
 * Run by {@code mvn -Pkotlin process-test-classes -pl nomd-protocol}; {@code KotlinGeneratorTest} fails when the files differ.
 */
public final class KotlinGenerator {

    static final String PACKAGE = "io.github.enerccio.nomd.protocol";
    static final String SOURCES = "src/main/kotlin/io/github/enerccio/nomd/protocol/generated/";
    static final String TESTS = "src/test/kotlin/io/github/enerccio/nomd/protocol/generated/";

    private static final Pattern PLAIN_NAME = Pattern.compile("[a-z][A-Za-z0-9]*");

    /** Words Kotlin does not take as a name without backticks (the hard keywords). */
    private static final Set<String> KEYWORDS = Set.of("as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if",
            "in", "interface", "is", "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof",
            "val", "var", "when", "while");

    private final Map<String, JsonObject> schemas;
    private final Map<String, String> files = new LinkedHashMap<>();

    private KotlinGenerator(Map<String, JsonObject> schemas) {
        this.schemas = schemas;
    }

    /** Runs with the module folder as the argument (else {@code ../nomd-android/protocol}). */
    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args.length > 0 ? args[0] : "../nomd-android/protocol");
        Map<String, String> files = generate();
        write(folder, files);
        System.out.println("Kotlin: " + files.size() + " files written to " + folder.toAbsolutePath().normalize());
    }

    /** The generated files: the path from the module folder, and the text. */
    public static Map<String, String> generate() {
        try {
            return new KotlinGenerator(SwiftGenerator.readSchemas()).run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes the files and removes the ones of the generated folders that are not generated any more. */
    static void write(Path folder, Map<String, String> files) throws IOException {
        for (String directory : List.of(SOURCES, TESTS)) {
            Path path = folder.resolve(directory);
            if (Files.isDirectory(path)) {
                try (Stream<Path> existing = Files.list(path)) {
                    for (Path file : existing.toList()) {
                        if (!files.containsKey(folder.relativize(file).toString())) {
                            Files.delete(file);
                        }
                    }
                }
            }
        }
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = folder.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue(), StandardCharsets.UTF_8);
        }
    }

    private Map<String, String> run() {
        for (Map.Entry<String, JsonObject> schema : schemas.entrySet()) {
            String name = schema.getKey();
            JsonObject object = schema.getValue();
            if ("string".equals(string(object, "type")) && object.has("enum")) {
                files.put(SOURCES + name + ".kt", enumSource(name, object));
            } else if ("object".equals(string(object, "type")) && object.has("properties")) {
                files.put(SOURCES + name + ".kt", classSource(name, object));
            } else {
                throw new IllegalStateException(name + ": a schema of this shape is not known to the Kotlin generator");
            }
        }
        files.put(SOURCES + "NomdProtocolInfo.kt", infoSource(NomdProtocol.class, "NomdProtocolInfo",
                "The version and the paths of nomd's API."));
        files.put(SOURCES + "AuthProtocolInfo.kt", infoSource(AuthProtocol.class, "AuthProtocolInfo",
                "The version and the paths of the login of clients (the platform's)."));
        files.put(TESTS + "FixtureTests.kt", fixturesSource());
        return files;
    }

    // ---------------------------------------------------------------- enums and classes

    private String enumSource(String name, JsonObject schema) {
        List<String> values = new ArrayList<>();
        schema.getAsJsonArray("enum").forEach(v -> values.add(v.getAsString()));
        List<String> constants = values.stream().map(KotlinGenerator::constantName).toList();
        StringBuilder out = header(name, "import kotlinx.serialization.Serializable\n");
        out.append("/**\n");
        doc(out, string(schema, "description"));
        out.append(" *\n * A value of a newer server that this version does not know is kept as it is (minor versions only add things): see `isKnown`.\n */\n");
        out.append("@Serializable\n@JvmInline\npublic value class ").append(name).append("(public val value: String) {\n");
        out.append("    public val isKnown: Boolean get() = this in known\n\n");
        out.append("    override fun toString(): String = value\n\n");
        out.append("    public companion object {\n");
        for (int i = 0; i < values.size(); i++) {
            out.append("        public val ").append(constants.get(i)).append(": ").append(name).append(" = ").append(name).append("(")
                    .append(literal(values.get(i))).append(")\n");
        }
        out.append("\n        /** The values of this version. */\n        public val known: List<").append(name).append("> = listOf(")
                .append(String.join(", ", constants)).append(")\n    }\n}\n");
        return out.toString();
    }

    private String classSource(String name, JsonObject schema) {
        JsonObject properties = schema.getAsJsonObject("properties");
        Set<String> required = new TreeSet<>();
        if (schema.has("required")) {
            schema.getAsJsonArray("required").forEach(r -> required.add(r.getAsString()));
        }
        record Property(String json, String kotlin, String type, boolean optional, String description) {
        }
        List<Property> list = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : properties.entrySet()) {
            Type type = type(name + "." + entry.getKey(), entry.getValue().getAsJsonObject());
            boolean optional = type.nullable || !required.contains(entry.getKey());
            list.add(new Property(entry.getKey(), propertyName(entry.getKey()), type.kotlin, optional,
                    string(entry.getValue().getAsJsonObject(), "description")));
        }
        boolean names = list.stream().anyMatch(p -> !p.json.equals(p.kotlin));
        StringBuilder out = header(name, (names ? "import kotlinx.serialization.SerialName\n" : "") + "import kotlinx.serialization.Serializable\n");
        StringBuilder text = new StringBuilder();
        doc(text, string(schema, "description"));
        for (Property p : list) {
            if (p.description != null && !p.description.isBlank()) {
                text.append(" * @property ").append(identifier(p.kotlin)).append(" ").append(oneLine(p.description)).append("\n");
            }
        }
        if (!text.isEmpty()) {
            out.append("/**\n").append(text).append(" */\n");
        }
        out.append("@Serializable\npublic data class ").append(name).append("(\n");
        for (Property p : list) {
            out.append("    ");
            if (!p.json.equals(p.kotlin)) {
                out.append("@SerialName(").append(literal(p.json)).append(") ");
            }
            out.append("val ").append(identifier(p.kotlin)).append(": ").append(p.type).append(p.optional ? "? = null" : "").append(",\n");
        }
        out.append(")\n");
        return out.toString();
    }

    /** A Kotlin type, and whether the schema lets the value be null. */
    private record Type(String kotlin, boolean nullable) {
    }

    private Type type(String where, JsonObject schema) {
        if (schema.has("$ref")) {
            return new Type(SwiftGenerator.schemaName(schemas, where, schema.get("$ref").getAsString()), false);
        }
        if (schema.has("oneOf")) {
            JsonArray choices = schema.getAsJsonArray("oneOf");
            JsonObject other = null;
            boolean nullable = false;
            for (JsonElement choice : choices) {
                if ("null".equals(string(choice.getAsJsonObject(), "type"))) {
                    nullable = true;
                } else {
                    other = choice.getAsJsonObject();
                }
            }
            if (choices.size() != 2 || !nullable || other == null) {
                throw new IllegalStateException(where + ": only oneOf of null and one type is known");
            }
            return new Type(type(where, other).kotlin, true);
        }
        JsonElement declared = schema.get("type");
        if (declared == null) {
            throw new IllegalStateException(where + ": no type");
        }
        boolean nullable = false;
        String base = null;
        if (declared.isJsonArray()) {
            for (JsonElement t : declared.getAsJsonArray()) {
                if ("null".equals(t.getAsString())) {
                    nullable = true;
                } else if (base == null) {
                    base = t.getAsString();
                } else {
                    throw new IllegalStateException(where + ": more than one type is not known");
                }
            }
        } else {
            base = declared.getAsString();
        }
        if (base == null) {
            throw new IllegalStateException(where + ": no type but null");
        }
        String kotlin = switch (base) {
            case "string" -> {
                String format = string(schema, "format");
                if (format != null && !format.equals("date") && !format.equals("date-time")) {
                    throw new IllegalStateException(where + ": the format " + format + " is not known");
                }
                yield "base64".equals(string(schema, "contentEncoding")) ? "Bytes" : "String";
            }
            case "integer" -> "Int";
            case "number" -> "Double";
            case "boolean" -> "Boolean";
            case "array" -> {
                if (!schema.has("items")) {
                    throw new IllegalStateException(where + ": an array without items");
                }
                Type item = type(where + "[]", schema.getAsJsonObject("items"));
                if (item.nullable) {
                    throw new IllegalStateException(where + ": null items are not known");
                }
                yield "List<" + item.kotlin + ">";
            }
            default -> throw new IllegalStateException(where + ": the type " + base + " is not known (an object gets a schema)");
        };
        return new Type(kotlin, nullable);
    }

    // ---------------------------------------------------------------- constants and tests

    private String infoSource(Class<?> type, String name, String doc) {
        StringBuilder out = new StringBuilder(HEADER_LINE);
        out.append("// The constants of ").append(type.getSimpleName()).append(".java.\n\n");
        out.append("package ").append(PACKAGE).append("\n\n");
        out.append("/** ").append(doc).append(" */\npublic object ").append(name).append(" {\n");
        for (Field field : type.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                try {
                    out.append("    public const val ").append(field.getName()).append(": String = ")
                            .append(literal((String) field.get(null))).append("\n");
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        out.append("}\n");
        return out.toString();
    }

    private String fixturesSource() {
        StringBuilder out = new StringBuilder(HEADER_LINE);
        out.append("// A decode and an encode of a sample of each schema (every property filled, checked against the schema in Java).\n\n");
        out.append("package ").append(PACKAGE).append("\n\nimport kotlin.test.Test\n\nclass FixtureTests {\n");
        for (Map.Entry<String, String> sample : SwiftGenerator.samples().entrySet()) {
            String type = sample.getKey();
            if (sample.getValue().contains("\"\"\"")) {
                throw new IllegalStateException("a sample with a raw string end in it");
            }
            out.append("\n    @Test fun ").append(identifier(Character.toLowerCase(type.charAt(0)) + type.substring(1))).append("() {\n");
            out.append("        val json = \"\"\"\n").append(sample.getValue().replace("$", "${'$'}")).append("\n\"\"\"\n");
            out.append("        roundTrip(").append(type).append(".serializer(), json)\n    }\n");
        }
        out.append("}\n");
        return out.toString();
    }

    // ---------------------------------------------------------------- text

    private static final String HEADER_LINE = "// Generated by KotlinGenerator (nomd-protocol, src/test) from the JSON Schemas. Do not edit: change the schema and run\n"
            + "// mvn -Pkotlin process-test-classes -pl nomd-protocol\n";

    private static StringBuilder header(String name, String imports) {
        return new StringBuilder(HEADER_LINE).append("// From ").append(name).append(".schema.json.\n\npackage ").append(PACKAGE)
                .append("\n\n").append(imports).append("\n");
    }

    private static void doc(StringBuilder out, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (String line : text.strip().split("\n")) {
            out.append(" * ").append(comment(line.strip())).append("\n");
        }
    }

    private static String oneLine(String text) {
        return comment(text.strip().replaceAll("\\s*\n\\s*", " "));
    }

    /** Text that neither ends nor opens a comment (Kotlin's nest). */
    private static String comment(String text) {
        return text.replace("*/", "*&#47;").replace("/*", "&#47;*");
    }

    private static String literal(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\"";
    }

    /** The name in Kotlin of a property: as it is when it is plain lower camel case, else camel-cased (with a serial name). */
    static String propertyName(String json) {
        return PLAIN_NAME.matcher(json).matches() ? json : SwiftGenerator.camel(json);
    }

    /** The constant of an enum value: {@code body_photo} is {@code BODY_PHOTO}, {@code audio-out} is {@code AUDIO_OUT}. */
    static String constantName(String value) {
        StringBuilder out = new StringBuilder();
        for (char c : SwiftGenerator.camel(value).toCharArray()) {
            if (Character.isUpperCase(c) && !out.isEmpty()) {
                out.append('_');
            }
            out.append(Character.toUpperCase(c));
        }
        return out.toString();
    }

    /** A name as an identifier: with backticks when it is a keyword of Kotlin. */
    static String identifier(String name) {
        return KEYWORDS.contains(name) ? "`" + name + "`" : name;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
}
