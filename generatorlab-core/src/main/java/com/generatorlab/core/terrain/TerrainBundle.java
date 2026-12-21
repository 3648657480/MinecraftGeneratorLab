package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.compile.CompiledTerrainGenerator;
import com.generatorlab.core.compile.JavaTerrainCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Internal terrain source bundle ({@code terrain-document.json} +
 * {@code terrain-manifest.json} + {@code classes/}). A future terrain pack
 * embeds these members together with its data pack and metadata.
 */
public final class TerrainBundle {
    public static final String SCHEMA = "generatorlab.terrain.bundle/1";
    public static final String RUNTIME = "generatorlab-terrain-runtime/1";
    public static final String DOCUMENT = "terrain-document.json";
    public static final String MANIFEST = "terrain-manifest.json";
    public static final String CLASSES = "classes";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Pattern CLASS_NAME =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");

    private TerrainBundle() {
    }

    public static void write(Path directory, CompiledTerrainGenerator generator) throws IOException {
        TerrainDocument document = generator.document();
        Files.createDirectories(directory);
        deleteRecursively(directory.resolve(CLASSES));
        generator.writeClasses(directory.resolve(CLASSES));
        Files.writeString(directory.resolve(DOCUMENT),
                TerrainDocumentCodec.canonicalJson(document) + "\n", StandardCharsets.UTF_8);
        Map<String, String> classHashes = hashes(generator.classFiles());
        JsonObject manifest = new JsonObject();
        manifest.addProperty("schema", SCHEMA);
        manifest.addProperty("runtime", RUNTIME);
        manifest.addProperty("id", document.id());
        manifest.addProperty("terrainApi", document.terrainApi());
        manifest.addProperty("entryClass", document.entryClass());
        manifest.addProperty("documentHash", generator.documentHash());
        JsonObject hashes = new JsonObject();
        for (Map.Entry<String, String> entry : classHashes.entrySet()) {
            hashes.addProperty(entry.getKey(), entry.getValue());
        }
        manifest.add("classHashes", hashes);
        manifest.addProperty("bundleHash", fingerprint(generator.documentHash(), classHashes));
        Files.writeString(directory.resolve(MANIFEST), GSON.toJson(manifest) + "\n", StandardCharsets.UTF_8);
    }

    public static LoadedTerrainGenerator read(Path directory) {
        try {
            requireLocal(directory, true);
            requireLocal(directory.resolve(DOCUMENT), false);
            requireLocal(directory.resolve(MANIFEST), false);
            TerrainDocument document = TerrainDocumentCodec.parse(
                    Files.readString(directory.resolve(DOCUMENT), StandardCharsets.UTF_8));
            JsonElement parsed;
            try {
                parsed = JsonParser.parseString(Files.readString(directory.resolve(MANIFEST), StandardCharsets.UTF_8));
            } catch (RuntimeException e) {
                throw new GeneratorLabException("terrain manifest.json: invalid JSON: " + e.getMessage(), e);
            }
            if (!(parsed instanceof JsonObject manifest)) {
                throw new GeneratorLabException("terrain manifest.json: must be an object");
            }
            if (!SCHEMA.equals(string(manifest, "schema"))) {
                throw new GeneratorLabException("terrain manifest.json: unsupported schema");
            }
            if (!RUNTIME.equals(string(manifest, "runtime"))) {
                throw new GeneratorLabException("terrain manifest.json: unsupported runtime");
            }
            if (!document.id().equals(string(manifest, "id"))) {
                throw new GeneratorLabException("terrain manifest.json: id mismatch");
            }
            if (intValue(manifest, "terrainApi") != document.terrainApi()) {
                throw new GeneratorLabException("terrain manifest.json: terrainApi mismatch");
            }
            if (!document.entryClass().equals(string(manifest, "entryClass"))) {
                throw new GeneratorLabException("terrain manifest.json: entryClass mismatch");
            }
            String documentHash = document.documentHash();
            if (!documentHash.equals(string(manifest, "documentHash"))) {
                throw new GeneratorLabException("terrain manifest.json: documentHash mismatch");
            }
            JsonObject hashObject = manifest.get("classHashes") instanceof JsonObject o ? o : null;
            if (hashObject == null) {
                throw new GeneratorLabException("terrain manifest.json: classHashes must be an object");
            }
            Map<String, String> declared = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : hashObject.entrySet()) {
                if (!CLASS_NAME.matcher(entry.getKey()).matches()
                        || !entry.getValue().isJsonPrimitive()
                        || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw new GeneratorLabException("terrain manifest.json: invalid classHashes entry");
                }
                declared.put(entry.getKey(), entry.getValue().getAsString());
            }
            if (!declared.containsKey(document.entryClass())) {
                throw new GeneratorLabException("terrain manifest.json: entry class not in classHashes");
            }
            Path classesDir = directory.resolve(CLASSES);
            requireLocal(classesDir, true);
            Map<String, byte[]> classes = new LinkedHashMap<>();
            List<String> onDisk = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(classesDir)) {
                for (Path file : walk.toList()) {
                    boolean directoryEntry = Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS);
                    requireLocal(file, directoryEntry);
                    if (!directoryEntry && file.getFileName().toString().endsWith(".class")) {
                        String name = classesDir.relativize(file).toString().replace('\\', '/');
                        name = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                        onDisk.add(name);
                    }
                }
            }
            Collections.sort(onDisk);
            List<String> declaredNames = new ArrayList<>(declared.keySet());
            Collections.sort(declaredNames);
            if (!onDisk.equals(declaredNames)) {
                throw new GeneratorLabException("terrain bundle classes do not match manifest classHashes");
            }
            for (Map.Entry<String, String> entry : declared.entrySet()) {
                byte[] bytes = Files.readAllBytes(classesDir.resolve(entry.getKey().replace('.', '/') + ".class"));
                if (!DocumentCodec.sha256Hex(bytes).equals(entry.getValue())) {
                    throw new GeneratorLabException("terrain class hash mismatch: " + entry.getKey());
                }
                classes.put(entry.getKey(), bytes);
            }
            String bundleHash = fingerprint(documentHash, declared);
            if (!bundleHash.equals(string(manifest, "bundleHash"))) {
                throw new GeneratorLabException("terrain manifest.json: bundleHash mismatch");
            }
            return new LoadedTerrainGenerator(document, JavaTerrainCompiler.load(document, classes),
                    documentHash, bundleHash, directory);
        } catch (IOException e) {
            throw new GeneratorLabException("cannot read terrain bundle " + directory + ": " + e.getMessage(), e);
        }
    }

    public static String fingerprint(String documentHash, Map<String, String> classHashes) {
        StringBuilder text = new StringBuilder();
        text.append(SCHEMA).append('\n').append(documentHash).append('\n');
        List<String> names = new ArrayList<>(classHashes.keySet());
        Collections.sort(names);
        for (String name : names) {
            text.append(name).append(':').append(classHashes.get(name)).append('\n');
        }
        return DocumentCodec.sha256Hex(text.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> hashes(Map<String, byte[]> classes) {
        Map<String, String> result = new LinkedHashMap<>();
        List<String> names = new ArrayList<>(classes.keySet());
        Collections.sort(names);
        for (String name : names) {
            result.put(name, DocumentCodec.sha256Hex(classes.get(name)));
        }
        return result;
    }

    private static void requireLocal(Path path, boolean directory) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        boolean correct = directory ? Files.isDirectory(absolute, LinkOption.NOFOLLOW_LINKS)
                : Files.isRegularFile(absolute, LinkOption.NOFOLLOW_LINKS);
        if (!correct || !absolute.equals(absolute.toRealPath())) {
            throw new IOException("missing, redirected or unexpected terrain bundle entry: " + path);
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new GeneratorLabException("terrain manifest.json: missing string field " + key);
        }
        return value.getAsString();
    }

    private static int intValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new GeneratorLabException("terrain manifest.json: missing integer field " + key);
        }
        return value.getAsInt();
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> walk = Files.walk(path)) {
            List<Path> entries = walk.sorted(Collections.reverseOrder()).toList();
            for (Path entry : entries) Files.delete(entry);
        }
    }
}
