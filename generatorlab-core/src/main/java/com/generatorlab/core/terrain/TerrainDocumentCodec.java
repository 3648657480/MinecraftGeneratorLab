package com.generatorlab.core.terrain;

import com.generatorlab.api.terrain.TerrainApi;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.doc.DocumentCodec;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Strict parser/canonicalizer for {@code generatorlab.terrain.document/1}. */
public final class TerrainDocumentCodec {
    public static final String SCHEMA = "generatorlab.terrain.document/1";
    public static final String KIND_JAVA = "java";
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern ENTRY =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");
    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9_$.-]+");
    private static final Set<String> ROOT = Set.of(
            "schema", "id", "name", "description", "terrainApi", "kind", "source");
    private static final Set<String> SOURCE = Set.of("entryClass", "files");

    private TerrainDocumentCodec() {
    }

    public static TerrainDocument parse(String text) {
        JsonElement value;
        try {
            JsonReader reader = new JsonReader(new StringReader(text == null ? "" : text));
            reader.setStrictness(Strictness.STRICT);
            value = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new GeneratorLabException("terrain document: trailing data after JSON value");
            }
        } catch (JsonParseException | java.io.IOException e) {
            throw new GeneratorLabException("terrain document: invalid JSON: " + e.getMessage(), e);
        }
        JsonObject root = object(value, "terrain document");
        only(root, ROOT, "terrain document");
        if (!SCHEMA.equals(string(root, "schema", "terrain document"))) {
            throw new GeneratorLabException("terrain document.schema: expected " + SCHEMA);
        }
        String id = string(root, "id", "terrain document");
        if (!ID.matcher(id).matches()) {
            throw new GeneratorLabException("terrain document.id: must match [a-z][a-z0-9_]{1,31}");
        }
        String name = string(root, "name", "terrain document");
        if (name.isBlank()) {
            throw new GeneratorLabException("terrain document.name: must not be blank");
        }
        String description = root.has("description") ? string(root, "description", "terrain document") : "";
        int api = integer(root, "terrainApi", "terrain document");
        if (api != TerrainApi.VERSION) {
            throw new GeneratorLabException("terrain document.terrainApi: unsupported " + api
                    + " (expected " + TerrainApi.VERSION + ")");
        }
        String kind = string(root, "kind", "terrain document");
        if (!KIND_JAVA.equals(kind)) {
            throw new GeneratorLabException("terrain document.kind: expected 'java'");
        }
        JsonObject source = object(root.get("source"), "terrain document.source");
        only(source, SOURCE, "terrain document.source");
        String entryClass = string(source, "entryClass", "terrain document.source");
        if (!ENTRY.matcher(entryClass).matches()) {
            throw new GeneratorLabException("terrain document.source.entryClass: invalid Java class name");
        }
        JsonObject files = object(source.get("files"), "terrain document.source.files");
        if (files.size() < 1 || files.size() > DocumentCodec.MAX_FILES) {
            throw new GeneratorLabException("terrain document.source.files: must contain 1.."
                    + DocumentCodec.MAX_FILES + " files");
        }
        Map<String, String> sources = new LinkedHashMap<>();
        int total = 0;
        for (String path : files.keySet()) {
            validatePath(path);
            JsonElement item = files.get(path);
            if (!(item instanceof JsonPrimitive p) || !p.isString()) {
                throw new GeneratorLabException("terrain document.source.files[" + path + "]: must be a string");
            }
            String code = p.getAsString();
            int bytes = code.getBytes(StandardCharsets.UTF_8).length;
            if (bytes > DocumentCodec.MAX_FILE_BYTES) {
                throw new GeneratorLabException("terrain document.source.files[" + path + "]: file too large");
            }
            total += bytes;
            if (total > DocumentCodec.MAX_TOTAL_BYTES) {
                throw new GeneratorLabException("terrain document.source.files: total size too large");
            }
            sources.put(path, code);
        }
        String entryPath = entryClass.replace('.', '/') + ".java";
        if (!sources.containsKey(entryPath)) {
            throw new GeneratorLabException("terrain document.source.files: missing entry source " + entryPath);
        }
        return new TerrainDocument(id, name, description, api, kind, entryClass, sources, root);
    }

    public static String canonicalJson(TerrainDocument document) {
        return DocumentCodec.canonicalJson(document.root());
    }

    public static String pretty(TerrainDocument document) {
        return PRETTY.toJson(root(document));
    }

    private static JsonElement root(TerrainDocument document) {
        return JsonParser.parseString(canonicalJson(document));
    }

    private static JsonObject object(JsonElement value, String where) {
        if (!(value instanceof JsonObject o)) {
            throw new GeneratorLabException(where + ": must be a JSON object");
        }
        return o;
    }

    private static void only(JsonObject object, Set<String> allowed, String where) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) {
                throw new GeneratorLabException(where + ": unknown field '" + key + "'");
            }
        }
    }

    private static String string(JsonObject object, String key, String where) {
        JsonElement value = object.get(key);
        if (!(value instanceof JsonPrimitive p) || !p.isString()) {
            throw new GeneratorLabException(where + "." + key + ": missing string");
        }
        return p.getAsString();
    }

    private static int integer(JsonObject object, String key, String where) {
        JsonElement value = object.get(key);
        if (!(value instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new GeneratorLabException(where + "." + key + ": must be an integer");
        }
        try {
            return p.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new GeneratorLabException(where + "." + key + ": must be a 32-bit integer");
        }
    }

    private static void validatePath(String path) {
        if (path.isEmpty() || path.length() > 200 || path.indexOf('\\') >= 0 || path.startsWith("/")
                || path.contains(":") || !path.endsWith(".java")) {
            throw new GeneratorLabException("terrain document.source.files: unsafe path '" + path + "'");
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..") || !SEGMENT.matcher(segment).matches()) {
                throw new GeneratorLabException("terrain document.source.files: unsafe path '" + path + "'");
            }
        }
    }
}
