package com.generatorlab.core.bundle;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
 * Reads and writes the frozen generator bundle:
 * {@code generator.json}, {@code manifest.json} and {@code classes/}.
 */
public final class GeneratorBundle {
    public static final String SCHEMA = "generatorlab.bundle/1";
    public static final String RUNTIME = "generatorlab-runtime/1";
    public static final String MANIFEST = "manifest.json";
    public static final String DOCUMENT = "generator.json";
    public static final String CLASSES = "classes";

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Pattern CLASS_NAME =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");

    private GeneratorBundle() {
    }

    public static void write(Path directory, CompiledGenerator generator) throws IOException {
        GeneratorDocument document = generator.document();
        Files.createDirectories(directory);
        deleteRecursively(directory.resolve(CLASSES));
        generator.writeClasses(directory.resolve(CLASSES));
        Files.writeString(directory.resolve(DOCUMENT), DocumentCodec.canonicalJson(document) + "\n",
                StandardCharsets.UTF_8);
        Map<String, String> classHashes = hashes(generator.classFiles());
        JsonObject manifest = new JsonObject();
        manifest.addProperty("schema", SCHEMA);
        manifest.addProperty("runtime", RUNTIME);
        manifest.addProperty("id", document.id());
        manifest.addProperty("apiVersion", document.apiVersion());
        manifest.addProperty("capability", document.capability());
        manifest.addProperty("kind", document.kind());
        manifest.addProperty("entryClass", document.entryClass());
        manifest.addProperty("documentHash", generator.documentHash());
        JsonObject hashes = new JsonObject();
        for (Map.Entry<String, String> entry : classHashes.entrySet()) {
            hashes.addProperty(entry.getKey(), entry.getValue());
        }
        manifest.add("classHashes", hashes);
        manifest.addProperty("bundleHash", fingerprint(document.documentHash(), classHashes));
        Files.writeString(directory.resolve(MANIFEST), GSON.toJson(manifest) + "\n", StandardCharsets.UTF_8);
    }

    /** Verify package bytes and metadata without loading or executing generated classes. */
    public static GeneratorDocument inspect(Path directory, String id, String bundleHash) {
        VerifiedBundle bundle = verify(directory);
        if (!id.equals(bundle.document().id()) || !bundleHash.equals(bundle.bundleHash())) {
            throw new GeneratorLabException("package directory does not match its manifest: " + directory);
        }
        return bundle.document();
    }

    private record VerifiedBundle(GeneratorDocument document, Map<String, byte[]> classes,
                                  String documentHash, String bundleHash) {
    }

    public static LoadedGenerator read(Path directory) {
        VerifiedBundle bundle = verify(directory);
        CompiledGenerator compiled = JavaGeneratorCompiler.load(bundle.document(), bundle.classes());
        if (!compiled.documentHash().equals(bundle.documentHash())) {
            throw new GeneratorLabException("bundle: compiled document hash mismatch");
        }
        return new LoadedGenerator(bundle.document(), compiled, bundle.documentHash(), bundle.bundleHash(), directory);
    }

    private static VerifiedBundle verify(Path directory) {
        try {
            requireLocal(directory, true);
            requireLocal(directory.resolve(DOCUMENT), false);
            requireLocal(directory.resolve(MANIFEST), false);
            GeneratorDocument document = DocumentCodec.parse(
                    Files.readString(directory.resolve(DOCUMENT), StandardCharsets.UTF_8));
            JsonElement parsed;
            try {
                parsed = com.google.gson.JsonParser.parseString(
                        Files.readString(directory.resolve(MANIFEST), StandardCharsets.UTF_8));
            } catch (RuntimeException e) {
                throw new GeneratorLabException("manifest.json: invalid JSON: " + e.getMessage(), e);
            }
            if (!(parsed instanceof JsonObject manifest)) {
                throw new GeneratorLabException("manifest.json: must be a JSON object");
            }
            String schema = string(manifest, "schema");
            if (!SCHEMA.equals(schema)) {
                throw new GeneratorLabException("manifest.json: unsupported schema '" + schema + "'");
            }
            if (manifest.has("runtime") && !RUNTIME.equals(string(manifest, "runtime"))) {
                throw new GeneratorLabException("manifest.json: unsupported runtime '"
                        + manifest.get("runtime").getAsString() + "', expected '" + RUNTIME + "'");
            }
            if (!document.id().equals(string(manifest, "id"))) {
                throw new GeneratorLabException("manifest.json: id does not match generator.json");
            }
            if (!manifest.has("apiVersion") || !manifest.get("apiVersion").isJsonPrimitive()
                    || !manifest.getAsJsonPrimitive("apiVersion").isNumber()
                    || manifest.get("apiVersion").getAsDouble() != document.apiVersion()) {
                throw new GeneratorLabException("manifest.json: apiVersion does not match generator.json");
            }
            if (!document.capability().equals(string(manifest, "capability"))) {
                throw new GeneratorLabException("manifest.json: capability does not match generator.json");
            }
            if (!document.kind().equals(string(manifest, "kind"))) {
                throw new GeneratorLabException("manifest.json: kind does not match generator.json");
            }
            if (!document.entryClass().equals(string(manifest, "entryClass"))) {
                throw new GeneratorLabException("manifest.json: entryClass does not match generator.json");
            }
            String documentHash = DocumentCodec.hash(document);
            if (!documentHash.equals(string(manifest, "documentHash"))) {
                throw new GeneratorLabException("manifest.json: documentHash does not match generator.json");
            }
            JsonElement hashElement = manifest.get("classHashes");
            if (!(hashElement instanceof JsonObject hashObject)) {
                throw new GeneratorLabException("manifest.json: classHashes must be an object");
            }
            Map<String, String> declared = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : hashObject.entrySet()) {
                if (!CLASS_NAME.matcher(entry.getKey()).matches()) {
                    throw new GeneratorLabException("manifest.json: invalid class name '" + entry.getKey() + "'");
                }
                if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw new GeneratorLabException("manifest.json: class hash for " + entry.getKey()
                            + " must be a string");
                }
                declared.put(entry.getKey(), entry.getValue().getAsString());
            }
            if (!declared.containsKey(document.entryClass())) {
                throw new GeneratorLabException("manifest.json: entry class is not listed in classHashes");
            }
            Path classesDir = directory.resolve(CLASSES);
            Map<String, byte[]> loaded = new LinkedHashMap<>();
            List<String> onDisk = new ArrayList<>();
            requireLocal(classesDir, true);
            try (Stream<Path> walk = Files.walk(classesDir)) {
                for (Path file : walk.toList()) {
                    boolean directoryEntry = Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS);
                    requireLocal(file, directoryEntry);
                    if (directoryEntry) continue;
                    String relative = classesDir.relativize(file).toString().replace('\\', '/');
                    if (!relative.endsWith(".class")) {
                        continue;
                    }
                    onDisk.add(relative.substring(0, relative.length() - ".class".length()).replace('/', '.'));
                }
            }
            Collections.sort(onDisk);
            List<String> declaredNames = new ArrayList<>(declared.keySet());
            Collections.sort(declaredNames);
            if (!onDisk.equals(declaredNames)) {
                throw new GeneratorLabException("bundle classes on disk do not match manifest classHashes: "
                        + "disk=" + onDisk + " manifest=" + declaredNames);
            }
            for (Map.Entry<String, String> entry : declared.entrySet()) {
                Path classFile = classesDir.resolve(entry.getKey().replace('.', '/') + ".class");
                byte[] bytes = Files.readAllBytes(classFile);
                String actual = DocumentCodec.sha256Hex(bytes);
                if (!actual.equals(entry.getValue())) {
                    throw new GeneratorLabException("class hash mismatch for '" + entry.getKey() + "'");
                }
                loaded.put(entry.getKey(), bytes);
            }
            String expectedBundleHash = fingerprint(documentHash, declared);
            if (!expectedBundleHash.equals(string(manifest, "bundleHash"))) {
                throw new GeneratorLabException("manifest.json: bundleHash does not match the verified contents");
            }
            return new VerifiedBundle(document, loaded, documentHash, expectedBundleHash);
        } catch (IOException e) {
            throw new GeneratorLabException("cannot read generator bundle " + directory + ": " + e.getMessage(), e);
        }
    }

    private static void requireLocal(Path path, boolean directory) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        boolean correctType = directory ? Files.isDirectory(absolute, LinkOption.NOFOLLOW_LINKS)
                : Files.isRegularFile(absolute, LinkOption.NOFOLLOW_LINKS);
        if (!correctType || !absolute.equals(absolute.toRealPath())) {
            throw new IOException("missing, redirected or unexpected bundle entry: " + path);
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

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new GeneratorLabException("manifest.json: missing string field '" + key + "'");
        }
        return value.getAsString();
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            List<Path> entries = walk.sorted(Collections.reverseOrder()).toList();
            for (Path entry : entries) {
                Files.delete(entry);
            }
        }
    }
}
