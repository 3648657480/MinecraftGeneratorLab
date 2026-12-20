package com.generatorlab.core.doc;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.GeneratorLabException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Parses, validates and canonicalizes {@code generatorlab.document/1} documents.
 *
 * <p>Validation is deliberately strict: unknown fields, missing fields, wrong
 * types, invalid ids, unsafe source paths and size overruns are rejected with a
 * {@link GeneratorLabException}. There is no silent fallback.</p>
 */
public final class DocumentCodec {
    public static final String SCHEMA = "generatorlab.document/1";
    public static final String CAPABILITY_PORTABLE = "portable";
    public static final String CAPABILITY_H1_EXACT = "h1-exact";
    public static final String KIND_JAVA = "java";
    public static final int MAX_FILES = 32;
    public static final int MAX_FILE_BYTES = 64 * 1024;
    public static final int MAX_TOTAL_BYTES = 256 * 1024;
    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern ENTRY_CLASS =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");
    private static final Pattern PATH_SEGMENT = Pattern.compile("[A-Za-z0-9_$.-]+");

    private static final java.util.Set<String> ROOT_FIELDS = java.util.Set.of(
            "schema", "id", "name", "description", "apiVersion", "capability", "kind", "source");
    private static final java.util.Set<String> SOURCE_FIELDS = java.util.Set.of("entryClass", "files");

    private DocumentCodec() {
    }

    public static GeneratorDocument parse(String text) {
        if (text == null) {
            throw new GeneratorLabException("document: text is null");
        }
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setStrictness(Strictness.STRICT);
            element = com.google.gson.JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new GeneratorLabException("document: trailing data after JSON value");
            }
        } catch (JsonParseException | java.io.IOException e) {
            throw new GeneratorLabException("document: invalid JSON: " + e.getMessage(), e);
        }
        JsonObject root = object(element, "document");
        allowOnly(root, "document", ROOT_FIELDS);

        String schema = requiredString(root, "schema", "document", 200);
        if (!SCHEMA.equals(schema)) {
            throw new GeneratorLabException("document.schema: expected '" + SCHEMA + "', got '" + schema + "'");
        }
        String id = requiredString(root, "id", "document", 64);
        if (!ID.matcher(id).matches()) {
            throw new GeneratorLabException("document.id: must match [a-z][a-z0-9_]{1,31}, got '" + id + "'");
        }
        String name = requiredString(root, "name", "document", MAX_NAME_LENGTH);
        if (name.isBlank()) {
            throw new GeneratorLabException("document.name: must not be blank");
        }
        String description = optionalString(root, "description", "document", MAX_DESCRIPTION_LENGTH);
        int apiVersion = requiredInt(root, "apiVersion", "document");
        if (apiVersion != GeneratorLabApi.VERSION) {
            throw new GeneratorLabException("document.apiVersion: unsupported version " + apiVersion
                    + " (this core supports " + GeneratorLabApi.VERSION + ")");
        }
        String capability = requiredString(root, "capability", "document", 64);
        if (!CAPABILITY_PORTABLE.equals(capability) && !CAPABILITY_H1_EXACT.equals(capability)) {
            throw new GeneratorLabException("document.capability: expected 'portable' or 'h1-exact', got '"
                    + capability + "'");
        }
        String kind = requiredString(root, "kind", "document", 32);
        if (!KIND_JAVA.equals(kind)) {
            throw new GeneratorLabException("document.kind: this core supports only 'java', got '" + kind + "'");
        }

        JsonObject source = object(required(root, "source", "document"), "document.source");
        allowOnly(source, "document.source", SOURCE_FIELDS);
        String entryClass = requiredString(source, "entryClass", "document.source", 256);
        if (!ENTRY_CLASS.matcher(entryClass).matches()) {
            throw new GeneratorLabException("document.source.entryClass: invalid Java class name '" + entryClass + "'");
        }
        JsonObject files = object(required(source, "files", "document.source"), "document.source.files");
        if (files.size() < 1 || files.size() > MAX_FILES) {
            throw new GeneratorLabException("document.source.files: must contain 1.." + MAX_FILES
                    + " files, got " + files.size());
        }
        Map<String, String> sourceFiles = new LinkedHashMap<>();
        int totalBytes = 0;
        for (String path : files.keySet()) {
            validateSourcePath(path);
            JsonElement value = files.get(path);
            if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) {
                throw new GeneratorLabException("document.source.files[" + path + "]: must be a string");
            }
            String content = primitive.getAsString();
            int bytes = content.getBytes(StandardCharsets.UTF_8).length;
            if (bytes > MAX_FILE_BYTES) {
                throw new GeneratorLabException("document.source.files[" + path + "]: file is " + bytes
                        + " bytes (limit " + MAX_FILE_BYTES + ")");
            }
            totalBytes += bytes;
            if (totalBytes > MAX_TOTAL_BYTES) {
                throw new GeneratorLabException("document.source.files: total size exceeds "
                        + MAX_TOTAL_BYTES + " bytes");
            }
            sourceFiles.put(path, content);
        }
        String entryPath = entryClass.replace('.', '/') + ".java";
        if (!sourceFiles.containsKey(entryPath)) {
            throw new GeneratorLabException("document.source.files: entryClass '" + entryClass
                    + "' needs source file '" + entryPath + "'");
        }
        return new GeneratorDocument(id, name, description, apiVersion, capability, kind, entryClass,
                sourceFiles, root);
    }

    private static void validateSourcePath(String path) {
        if (path.isEmpty() || path.length() > 200) {
            throw new GeneratorLabException("document.source.files: invalid path '" + path + "'");
        }
        if (!path.endsWith(".java")) {
            throw new GeneratorLabException("document.source.files[" + path + "]: only .java files are allowed");
        }
        if (path.indexOf('\\') >= 0 || path.startsWith("/") || path.contains(":")) {
            throw new GeneratorLabException("document.source.files[" + path + "]: path must be relative with '/'");
        }
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")
                    || !PATH_SEGMENT.matcher(segment).matches()) {
                throw new GeneratorLabException("document.source.files[" + path + "]: unsafe path segment");
            }
        }
    }

    private static JsonObject object(JsonElement element, String where) {
        if (!(element instanceof JsonObject object)) {
            throw new GeneratorLabException(where + ": must be a JSON object");
        }
        return object;
    }

    private static void allowOnly(JsonObject object, String where, java.util.Set<String> allowed) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) {
                throw new GeneratorLabException(where + ": unknown field '" + key + "'");
            }
        }
    }

    private static JsonElement required(JsonObject object, String key, String where) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            throw new GeneratorLabException(where + "." + key + ": missing");
        }
        return value;
    }

    private static String requiredString(JsonObject object, String key, String where, int maxLength) {
        JsonElement value = required(object, key, where);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new GeneratorLabException(where + "." + key + ": must be a string");
        }
        String text = primitive.getAsString();
        if (text.length() > maxLength) {
            throw new GeneratorLabException(where + "." + key + ": longer than " + maxLength + " characters");
        }
        return text;
    }

    private static String optionalString(JsonObject object, String key, String where, int maxLength) {
        if (!object.has(key)) {
            return "";
        }
        return requiredString(object, key, where, maxLength);
    }

    private static int requiredInt(JsonObject object, String key, String where) {
        JsonElement value = required(object, key, where);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new GeneratorLabException(where + "." + key + ": must be an integer");
        }
        try {
            BigDecimal decimal = primitive.getAsBigDecimal();
            if (decimal.stripTrailingZeros().scale() > 0) {
                throw new GeneratorLabException(where + "." + key + ": must be an integer");
            }
            return decimal.intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new GeneratorLabException(where + "." + key + ": must be a 32-bit integer");
        }
    }

    /** Compact canonical JSON with recursively sorted object keys. */
    public static String canonicalJson(JsonElement element) {
        return GSON.toJson(canonical(element));
    }

    private static JsonElement canonical(JsonElement element) {
        if (element instanceof JsonObject object) {
            List<String> keys = new ArrayList<>(object.keySet());
            Collections.sort(keys);
            JsonObject sorted = new JsonObject();
            for (String key : keys) {
                sorted.add(key, canonical(object.get(key)));
            }
            return sorted;
        }
        if (element instanceof JsonArray array) {
            JsonArray copy = new JsonArray();
            for (JsonElement child : array) {
                copy.add(canonical(child));
            }
            return copy;
        }
        return element;
    }

    public static String canonicalJson(GeneratorDocument document) {
        return canonicalJson(document.root());
    }

    public static String hash(GeneratorDocument document) {
        return sha256Hex(canonicalJson(document).getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Pretty JSON for editor/source readability; not the hashed form. */
    public static String prettyJson(GeneratorDocument document) {
        return new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(canonical(document.root()));
    }
}
