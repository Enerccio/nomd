package com.github.enerccio.nomd.protocol.swift;

import com.github.enerccio.llm.commons.protocol.auth.AuthProtocol;
import com.github.enerccio.nomd.protocol.NomdProtocol;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Writes the Swift package of the iOS app's protocol types ({@code nomd-ios/Packages/NomdProtocol}) from the JSON Schemas,
 * the source of truth of the API (ported from Joi's generator). The schemas of nomd's data files ({@code NomdFile},
 * {@code FoodsFile}) are not part of the HTTP API and are left out; the platform's schemas of the login of clients are in.
 * <p>
 * What it writes, all under a {@code Generated} folder: a {@code Codable} struct per object schema, a string enum with an
 * {@code unknown} case per enum schema (a value of a newer server does not fail a decode), the constants of
 * {@link NomdProtocol} and {@link AuthProtocol}, and the tests: a decode and an encode of a sample of each object schema
 * (every property filled; {@code SwiftGeneratorTest} checks the samples against the schemas). Dates are strings, as the
 * API sends them (a day {@code 2026-12-04}, a time with its offset). One schema feature this does not know is an error,
 * not a guess.
 * <p>
 * Run by {@code mvn -Pswift process-test-classes -pl nomd-protocol}; {@code SwiftGeneratorTest} fails when the files differ.
 */
public final class SwiftGenerator {

    /** Where the generated sources and tests are, relative to the package. */
    static final String SOURCES = "Sources/NomdProtocol/Generated/";
    static final String TESTS = "Tests/NomdProtocolTests/Generated/";

    private static final String BASE = "/" + NomdProtocol.RESOURCE_ROOT + "/";

    /** The platform's schemas (the login of clients) on the class path. */
    private static final String PLATFORM_SCHEMAS = "/llm-commons-protocol/schemas";

    /** The {@code $id} base of the platform's schemas. */
    static final String PLATFORM_BASE = "https://github.com/Enerccio/llm-vaadin-commons/protocol/v1/";

    /** The schemas that are not messages of the HTTP API (nomd's data files). */
    static final Set<String> NOT_API = Set.of("NomdFile", "FoodsFile");

    private static final Pattern PLAIN_NAME = Pattern.compile("[a-z][A-Za-z0-9]*");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** Words Swift does not take as a name without backticks. */
    private static final Set<String> KEYWORDS = Set.of("associatedtype", "class", "deinit", "enum", "extension", "fileprivate",
            "func", "import", "init", "inout", "internal", "let", "open", "operator", "private", "precedencegroup", "protocol", "public",
            "rethrows", "static", "struct", "subscript", "typealias", "var", "break", "case", "catch", "continue", "default", "defer", "do",
            "else", "fallthrough", "for", "guard", "if", "in", "repeat", "return", "throw", "switch", "where", "while", "Any", "as", "await",
            "false", "is", "nil", "self", "Self", "super", "throws", "true", "try", "Type");

    private final Map<String, JsonObject> schemas;
    private final Set<String> enums = new TreeSet<>();
    private final Map<String, String> files = new LinkedHashMap<>();

    private SwiftGenerator(Map<String, JsonObject> schemas) {
        this.schemas = schemas;
    }

    /** Runs with the package folder as the argument (else {@code ../nomd-ios/Packages/NomdProtocol}). */
    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args.length > 0 ? args[0] : "../nomd-ios/Packages/NomdProtocol");
        Map<String, String> files = generate();
        write(folder, files);
        System.out.println("Swift: " + files.size() + " files written to " + folder.toAbsolutePath().normalize());
    }

    /** The generated files: the path from the package folder, and the text. */
    public static Map<String, String> generate() {
        try {
            return new SwiftGenerator(readSchemas()).run();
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
            if (isEnum(schema.getValue())) {
                enums.add(schema.getKey());
            }
        }
        for (Map.Entry<String, JsonObject> schema : schemas.entrySet()) {
            String name = schema.getKey();
            JsonObject object = schema.getValue();
            if (enums.contains(name)) {
                files.put(SOURCES + name + ".swift", enumSource(name, object));
            } else if ("object".equals(string(object, "type")) && object.has("properties")) {
                files.put(SOURCES + name + ".swift", structSource(name, object));
            } else {
                throw new IllegalStateException(name + ": a schema of this shape is not known to the Swift generator");
            }
        }
        files.put(SOURCES + "NomdProtocolInfo.swift", infoSource(NomdProtocol.class, "NomdProtocolInfo",
                "The version and the paths of nomd's API."));
        files.put(SOURCES + "AuthProtocolInfo.swift", infoSource(AuthProtocol.class, "AuthProtocolInfo",
                "The version and the paths of the login of clients (the platform's)."));
        files.put(TESTS + "FixtureTests.swift", fixturesSource());
        return files;
    }

    // ---------------------------------------------------------------- enums and structs

    private static boolean isEnum(JsonObject schema) {
        return "string".equals(string(schema, "type")) && schema.has("enum");
    }

    private String enumSource(String name, JsonObject schema) {
        List<String> values = new ArrayList<>();
        schema.getAsJsonArray("enum").forEach(v -> values.add(v.getAsString()));
        List<String> cases = values.stream().map(SwiftGenerator::caseName)
                .map(c -> c.equals("unknown") ? "unknownValue" : c).map(SwiftGenerator::identifier).toList();
        StringBuilder out = header(name);
        doc(out, "", string(schema, "description"));
        out.append("public enum ").append(name).append(": Hashable, Sendable, RawRepresentable, Codable {\n");
        for (String c : cases) {
            out.append("    case ").append(c).append("\n");
        }
        out.append("    /// A value this version does not know: a newer server may send one (minor versions only add things).\n");
        out.append("    case unknown(String)\n\n");
        out.append("    public init(rawValue: String) {\n        switch rawValue {\n");
        for (int i = 0; i < values.size(); i++) {
            out.append("        case ").append(literal(values.get(i))).append(": self = .").append(cases.get(i)).append("\n");
        }
        out.append("        default: self = .unknown(rawValue)\n        }\n    }\n\n");
        out.append("    public var rawValue: String {\n        switch self {\n");
        for (int i = 0; i < values.size(); i++) {
            out.append("        case .").append(cases.get(i)).append(": return ").append(literal(values.get(i))).append("\n");
        }
        out.append("        case .unknown(let value): return value\n        }\n    }\n\n");
        out.append("    /// The values of this version.\n    public static let known: [").append(name).append("] = [")
                .append(String.join(", ", cases.stream().map(c -> "." + c).toList())).append("]\n\n");
        out.append("    public init(from decoder: Decoder) throws {\n");
        out.append("        self.init(rawValue: try decoder.singleValueContainer().decode(String.self))\n    }\n\n");
        out.append("    public func encode(to encoder: Encoder) throws {\n");
        out.append("        var container = encoder.singleValueContainer()\n        try container.encode(rawValue)\n    }\n}\n");
        return out.toString();
    }

    private String structSource(String name, JsonObject schema) {
        JsonObject properties = schema.getAsJsonObject("properties");
        Set<String> required = required(schema);
        record Property(String json, String swift, String type, boolean optional, String description) {
        }
        List<Property> list = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : properties.entrySet()) {
            Type type = type(name + "." + entry.getKey(), entry.getValue().getAsJsonObject());
            boolean optional = type.nullable || !required.contains(entry.getKey());
            list.add(new Property(entry.getKey(), propertyName(entry.getKey()), type.swift, optional,
                    string(entry.getValue().getAsJsonObject(), "description")));
        }
        StringBuilder out = header(name);
        doc(out, "", string(schema, "description"));
        out.append("public struct ").append(name).append(": Codable, Hashable, Sendable {\n");
        for (Property p : list) {
            doc(out, "    ", p.description);
            out.append("    public var ").append(identifier(p.swift)).append(": ").append(p.type).append(p.optional ? "?" : "").append("\n");
        }
        out.append("\n    public init(");
        out.append(String.join(", ", list.stream().map(p -> identifier(p.swift) + ": " + p.type + (p.optional ? "? = nil" : "")).toList()));
        out.append(") {\n");
        for (Property p : list) {
            out.append("        self.").append(identifier(p.swift)).append(" = ").append(identifier(p.swift)).append("\n");
        }
        out.append("    }\n");
        if (list.stream().anyMatch(p -> !p.json.equals(p.swift))) {
            out.append("\n    enum CodingKeys: String, CodingKey {\n");
            for (Property p : list) {
                out.append("        case ").append(identifier(p.swift));
                if (!p.json.equals(p.swift)) {
                    out.append(" = ").append(literal(p.json));
                }
                out.append("\n");
            }
            out.append("    }\n");
        }
        out.append("}\n");
        return out.toString();
    }

    private static Set<String> required(JsonObject schema) {
        Set<String> required = new TreeSet<>();
        if (schema.has("required")) {
            schema.getAsJsonArray("required").forEach(r -> required.add(r.getAsString()));
        }
        return required;
    }

    /** A Swift type, and whether the schema lets the value be null. */
    private record Type(String swift, boolean nullable) {
    }

    private Type type(String where, JsonObject schema) {
        if (schema.has("$ref")) {
            return new Type(schemaName(where, schema.get("$ref").getAsString()), false);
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
            return new Type(type(where, other).swift, true);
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
        String swift = switch (base) {
            case "string" -> {
                String format = string(schema, "format");
                if (format != null && !format.equals("date") && !format.equals("date-time")) {
                    throw new IllegalStateException(where + ": the format " + format + " is not known");
                }
                yield "base64".equals(string(schema, "contentEncoding")) ? "Data" : "String";
            }
            case "integer" -> "Int";
            case "number" -> "Double";
            case "boolean" -> "Bool";
            case "array" -> {
                if (!schema.has("items")) {
                    throw new IllegalStateException(where + ": an array without items");
                }
                Type item = type(where + "[]", schema.getAsJsonObject("items"));
                if (item.nullable) {
                    throw new IllegalStateException(where + ": null items are not known");
                }
                yield "[" + item.swift + "]";
            }
            default -> throw new IllegalStateException(where + ": the type " + base + " is not known (an object gets a schema)");
        };
        return new Type(swift, nullable);
    }

    /** The name of the schema a {@code $ref} of the schemas folder (or an absolute one of the platform's) names. */
    private String schemaName(String where, String ref) {
        return schemaName(schemas, where, ref);
    }

    /** The name of the schema of these that a {@code $ref} names (the Kotlin generator reads them the same way). */
    public static String schemaName(Map<String, JsonObject> schemas, String where, String ref) {
        if (ref.startsWith(PLATFORM_BASE)) {
            ref = ref.substring(PLATFORM_BASE.length());
        }
        String suffix = ".schema.json";
        if (!ref.endsWith(suffix) || ref.contains("/")) {
            throw new IllegalStateException(where + ": " + ref + " is not a schema of this folder");
        }
        String name = ref.substring(0, ref.length() - suffix.length());
        if (!schemas.containsKey(name)) {
            throw new IllegalStateException(where + ": no schema " + name);
        }
        return name;
    }

    // ---------------------------------------------------------------- samples

    /** A sample of each object schema of nomd's: every property filled (the platform's are tested by the platform). */
    public static Map<String, String> samples() {
        try {
            SwiftGenerator generator = new SwiftGenerator(readSchemas());
            Map<String, String> samples = new TreeMap<>();
            for (Map.Entry<String, JsonObject> schema : generator.schemas.entrySet()) {
                if (!isEnum(schema.getValue()) && nomds(schema.getValue())) {
                    samples.put(schema.getKey(), GSON.toJson(generator.sample(schema.getKey(), schema.getValue(), 0)));
                }
            }
            return samples;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean nomds(JsonObject schema) {
        return !string(schema, "$id").startsWith(PLATFORM_BASE);
    }

    private JsonElement sample(String where, JsonObject schema, int depth) {
        if (schema.has("$ref")) {
            String name = schemaName(where, schema.get("$ref").getAsString());
            return sample(name, schemas.get(name), depth + 1);
        }
        if (schema.has("oneOf")) {
            for (JsonElement choice : schema.getAsJsonArray("oneOf")) {
                if (!"null".equals(string(choice.getAsJsonObject(), "type"))) {
                    return sample(where, choice.getAsJsonObject(), depth);
                }
            }
        }
        if (schema.has("enum")) {
            return schema.getAsJsonArray("enum").get(0);
        }
        if (schema.has("const")) {
            return schema.get("const");
        }
        JsonElement declared = schema.get("type");
        String base = declared.isJsonArray() ? declared.getAsJsonArray().asList().stream().map(JsonElement::getAsString)
                .filter(t -> !t.equals("null")).findFirst().orElseThrow() : declared.getAsString();
        return switch (base) {
            case "object" -> {
                JsonObject object = new JsonObject();
                Set<String> required = required(schema);
                for (Map.Entry<String, JsonElement> property : schema.getAsJsonObject("properties").entrySet()) {
                    // deep trees (a recipe's ingredients) stop at their required properties
                    if (depth < 3 || required.contains(property.getKey())) {
                        object.add(property.getKey(), sample(where + "." + property.getKey(), property.getValue().getAsJsonObject(), depth));
                    }
                }
                yield object;
            }
            case "array" -> {
                JsonArray array = new JsonArray();
                if (depth < 3) {
                    array.add(sample(where + "[]", schema.getAsJsonObject("items"), depth));
                }
                yield array;
            }
            case "string" -> {
                String format = string(schema, "format");
                String pattern = string(schema, "pattern");
                if ("base64".equals(string(schema, "contentEncoding"))) {
                    yield GSON.toJsonTree("bm9tZA==");
                } else if ("date-time".equals(format)) {
                    yield GSON.toJsonTree("2026-12-04T08:15:00+01:00");
                } else if ("date".equals(format) || pattern != null && pattern.contains("\\d{4}-\\d{2}-\\d{2}")) {
                    yield GSON.toJsonTree("2026-12-04");
                } else if (pattern != null && pattern.contains(":\\d{2}")) {
                    yield GSON.toJsonTree("08:15");
                } else if (pattern != null) {
                    yield GSON.toJsonTree("energy");
                }
                yield GSON.toJsonTree("text");
            }
            case "integer" -> GSON.toJsonTree(schema.has("minimum") ? Math.max(1, schema.get("minimum").getAsInt()) : 1);
            case "number" -> GSON.toJsonTree(schema.has("minimum") ? Math.max(1.5, schema.get("minimum").getAsDouble()) : 1.5);
            case "boolean" -> GSON.toJsonTree(true);
            default -> throw new IllegalStateException(where + ": no sample for " + base);
        };
    }

    // ---------------------------------------------------------------- constants and tests

    private String infoSource(Class<?> type, String name, String doc) {
        StringBuilder out = new StringBuilder(HEADER_LINE);
        out.append("// The constants of ").append(type.getSimpleName()).append(".java.\n\n");
        out.append("/// ").append(doc).append("\npublic enum ").append(name).append(" {\n");
        for (Field field : type.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                try {
                    out.append("    public static let ").append(identifier(camel(field.getName()))).append(" = ")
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
        out.append("import Testing\n@testable import NomdProtocol\n\n@Suite struct FixtureTests {\n");
        for (Map.Entry<String, String> sample : samples().entrySet()) {
            String type = sample.getKey();
            if (sample.getValue().contains("\"#")) {
                throw new IllegalStateException("a sample with a raw string end in it");
            }
            out.append("\n    @Test func ").append(Character.toLowerCase(type.charAt(0))).append(type.substring(1)).append("() throws {\n");
            out.append("        let json = #\"\"\"\n").append(sample.getValue()).append("\n\"\"\"#\n");
            out.append("        try roundTrip(").append(type).append(".self, json)\n");
            out.append("    }\n");
        }
        out.append("}\n");
        return out.toString();
    }

    // ---------------------------------------------------------------- text

    private static final String HEADER_LINE = "// Generated by SwiftGenerator (nomd-protocol, src/test) from the JSON Schemas. Do not edit: change the schema and run\n"
            + "// mvn -Pswift process-test-classes -pl nomd-protocol\n";

    private static StringBuilder header(String name) {
        StringBuilder out = new StringBuilder(HEADER_LINE);
        out.append("// From ").append(name).append(".schema.json.\n\nimport Foundation\n\n");
        return out;
    }

    private static void doc(StringBuilder out, String indent, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (String line : text.strip().split("\n")) {
            out.append(indent).append("/// ").append(line.strip()).append("\n");
        }
    }

    private static String literal(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** The name in Swift of a property: as it is when it is plain lower camel case, else camel-cased (with a coding key). */
    static String propertyName(String json) {
        return PLAIN_NAME.matcher(json).matches() ? json : camel(json);
    }

    /** The name of an enum case: {@code body_photo} is {@code bodyPhoto}; {@code none} is {@code noneValue}. */
    static String caseName(String value) {
        String name = camel(value);
        return name.equals("none") || name.equals("some") ? name + "Value" : name;
    }

    /** {@code device_code}, {@code audio-out}, {@code DEVICE_CODE} to {@code deviceCode}, {@code audioOut}. */
    public static String camel(String value) {
        String[] words = value.split("[^A-Za-z0-9]+");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            String w = word.equals(word.toUpperCase()) ? word.toLowerCase() : word;
            out.append(out.isEmpty() ? Character.toLowerCase(w.charAt(0)) : Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        if (out.isEmpty() || Character.isDigit(out.charAt(0))) {
            out.insert(0, '_');
        }
        return out.toString();
    }

    /** A name as an identifier: with backticks when it is a keyword of Swift. */
    static String identifier(String name) {
        return KEYWORDS.contains(name) ? "`" + name + "`" : name;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    /** The schemas of the API by name: nomd's (without its data files) and the platform's login of clients. */
    public static Map<String, JsonObject> readSchemas() throws IOException {
        Map<String, JsonObject> schemas = new TreeMap<>();
        readSchemas(BASE + "schemas", schemas);
        NOT_API.forEach(schemas::remove);
        readSchemas(PLATFORM_SCHEMAS, schemas);
        return schemas;
    }

    private static void readSchemas(String resource, Map<String, JsonObject> schemas) throws IOException {
        URI uri;
        try {
            uri = SwiftGenerator.class.getResource(resource).toURI();
        } catch (URISyntaxException | NullPointerException e) {
            throw new IllegalStateException("No schemas at " + resource, e);
        }
        FileSystem jar = "jar".equals(uri.getScheme()) ? FileSystems.newFileSystem(uri, Map.of()) : null;
        try (Stream<Path> list = Files.list(Path.of(uri))) {
            for (Path file : list.filter(f -> f.getFileName().toString().endsWith(".schema.json")).toList()) {
                String name = file.getFileName().toString().replace(".schema.json", "");
                if (schemas.put(name, JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject()) != null) {
                    throw new IllegalStateException("Two schemas named " + name);
                }
            }
        } finally {
            if (jar != null) {
                jar.close();
            }
        }
    }
}
