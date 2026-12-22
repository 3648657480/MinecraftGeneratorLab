package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.doc.DocumentCodec;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Version-library terrain pack: terrain.json + TerrainBundle files + embedded datapack/.
 * Hash = sha256("generatorlab.terrain/1\n" + id + "\n" + bundleHash + "\n" + dataPackDigest + "\n").
 */
public record TerrainPack(String id, String name, String hash, String bundleHash,
        String documentHash, String dataPackDigest, LoadedTerrainGenerator bundle,
        Map<String, Boolean> switches, Set<String> confirmedSwitches) {
    public static final String SCHEMA = "generatorlab.terrain/1";
    public static final String MANIFEST = "terrain.json";
    public static final String DATAPACK = "datapack";
    public static final Set<String> AVAILABLE_SWITCHES = Set.of("vanillaDecoration", "features", "structures", "mobs");

    public Path directory() {
        return bundle.directory();
    }

    public static String computeHash(String id, String bundleHash, String dataPackDigest) {
        return computeHash(id, bundleHash, dataPackDigest, Map.of());
    }

    public static String computeHash(String id, String bundleHash, String dataPackDigest,
                                     Map<String, Boolean> switches) {
        String base = "generatorlab.terrain/1\n" + id + "\n" + bundleHash + "\n" + dataPackDigest + "\n";
        List<String> enabled = switches.entrySet().stream().filter(e -> Boolean.TRUE.equals(e.getValue()))
                .map(Map.Entry::getKey).sorted().toList();
        String text = enabled.isEmpty() ? base : base + "switches=" + String.join(",", enabled) + "\n";
        return DocumentCodec.sha256Hex(text.getBytes(StandardCharsets.UTF_8));
    }

    public boolean vanillaDecoration() {
        return Boolean.TRUE.equals(switches.get("vanillaDecoration"));
    }

    // Expand the legacy switch only at execution time. Confirmations and hashes
    // describe the declared names, including for existing v1 snapshots.
    public boolean featuresEnabled() {
        return vanillaDecoration() || Boolean.TRUE.equals(switches.get("features"));
    }

    public boolean structuresEnabled() {
        return vanillaDecoration() || Boolean.TRUE.equals(switches.get("structures"));
    }

    public boolean mobsEnabled() {
        return Boolean.TRUE.equals(switches.get("mobs"));
    }

    /** Digest of the embedded data-pack tree, independent of file timestamps. */
    public static String datapackDigest(Path root) throws IOException {
        Path datapack = root.resolve(DATAPACK);
        if (!Files.isDirectory(datapack, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(datapack.resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("terrain pack has no embedded datapack/pack.mcmeta: " + root);
        }
        return treeDigest(datapack);
    }

    /** Digest of any regular-file tree: relative path + NUL + file sha256, sorted. */
    public static String treeDigest(Path datapack) throws IOException {
        Path root = datapack.toAbsolutePath().normalize();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("not a directory for tree digest: " + datapack);
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : walk.toList()) {
                BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attributes.isSymbolicLink() || attributes.isOther()) {
                    throw new GeneratorLabException("terrain tree contains a link or reparse point: " + file);
                }
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    files.add(file);
                }
            }
        }
        List<String> relative = new ArrayList<>();
        for (Path file : files) {
            relative.add(root.relativize(file).toString().replace('\\', '/'));
        }
        Collections.sort(relative);
        StringBuilder text = new StringBuilder();
        for (String name : relative) {
            Path file = root.resolve(name.replace('/', java.io.File.separatorChar));
            text.append(name).append('\0').append(DocumentCodec.sha256Hex(Files.readAllBytes(file))).append('\n');
        }
        return DocumentCodec.sha256Hex(text.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Reads and verifies a terrain pack at any path (does not require the folder name to equal hash). */
    public static TerrainPack read(Path directory) {
        try {
            Path root = directory.toAbsolutePath().normalize();
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) || !root.equals(root.toRealPath())) {
                throw new GeneratorLabException("terrain pack is not a local directory: " + directory);
            }
            Path manifestPath = root.resolve(MANIFEST);
            if (!Files.isRegularFile(manifestPath, LinkOption.NOFOLLOW_LINKS)) {
                throw new GeneratorLabException("terrain pack has no terrain.json: " + root);
            }
            JsonObject manifest;
            try {
                JsonElement parsed = JsonParser.parseString(Files.readString(manifestPath, StandardCharsets.UTF_8));
                if (!(parsed instanceof JsonObject object)) {
                    throw new GeneratorLabException("terrain.json must be an object");
                }
                manifest = object;
            } catch (RuntimeException e) {
                if (e instanceof GeneratorLabException g) throw g;
                throw new GeneratorLabException("terrain.json is invalid: " + root, e);
            }
            if (!SCHEMA.equals(string(manifest, "schema"))) {
                throw new GeneratorLabException("terrain.json: unsupported schema");
            }
            String id = string(manifest, "id");
            String name = string(manifest, "name");
            LoadedTerrainGenerator loaded = TerrainBundle.read(root);
            if (!id.equals(loaded.document().id()) || !id.equals(loaded.compiled().document().id())) {
                throw new GeneratorLabException("terrain.json: id does not match terrain bundle");
            }
            String bundleHash = loaded.bundleHash();
            String documentHash = loaded.documentHash();
            if (!bundleHash.equals(string(manifest, "bundleHash"))
                    || !documentHash.equals(string(manifest, "documentHash"))) {
                throw new GeneratorLabException("terrain.json: bundle/document hash mismatch");
            }
            String digest = datapackDigest(root);
            if (!digest.equals(string(manifest, "dataPackDigest"))) {
                throw new GeneratorLabException("terrain.json: dataPackDigest mismatch");
            }
            Map<String, Boolean> switches = new LinkedHashMap<>();
            for (String switchName : AVAILABLE_SWITCHES) switches.put(switchName, false);
            if (manifest.has("switches")) {
                if (!(manifest.get("switches") instanceof JsonObject object)) {
                    throw new GeneratorLabException("terrain.json: switches must be an object");
                }
                for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                    if (!AVAILABLE_SWITCHES.contains(entry.getKey())) {
                        throw new GeneratorLabException("terrain.json: unknown switch " + entry.getKey());
                    }
                    if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isBoolean()) {
                        throw new GeneratorLabException("terrain.json: switch must be boolean: " + entry.getKey());
                    }
                    switches.put(entry.getKey(), entry.getValue().getAsBoolean());
                }
            }
            Set<String> confirmed = new TreeSet<>();
            if (manifest.has("confirmedSwitches")) {
                if (!(manifest.get("confirmedSwitches").isJsonArray())) {
                    throw new GeneratorLabException("terrain.json: confirmedSwitches must be an array");
                }
                for (JsonElement item : manifest.getAsJsonArray("confirmedSwitches")) {
                    if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()
                            || !AVAILABLE_SWITCHES.contains(item.getAsString()) || !confirmed.add(item.getAsString())) {
                        throw new GeneratorLabException("terrain.json: invalid confirmedSwitches entry");
                    }
                }
            }
            Set<String> enabled = new TreeSet<>();
            for (Map.Entry<String, Boolean> entry : switches.entrySet()) {
                if (Boolean.TRUE.equals(entry.getValue())) enabled.add(entry.getKey());
            }
            if (!confirmed.equals(enabled)) {
                throw new GeneratorLabException("terrain.json: confirmedSwitches must exactly match enabled switches");
            }
            String expected = computeHash(id, bundleHash, digest, switches);
            if (!expected.equals(string(manifest, "hash"))) {
                throw new GeneratorLabException("terrain.json: terrain hash mismatch");
            }
            return new TerrainPack(id, name, expected, bundleHash, documentHash, digest, loaded,
                    Collections.unmodifiableMap(switches), Collections.unmodifiableSet(confirmed));
        } catch (IOException e) {
            throw new GeneratorLabException("cannot read terrain pack " + directory + ": " + e.getMessage(), e);
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new GeneratorLabException("terrain.json: missing string field " + key);
        }
        return value.getAsString();
    }
}
