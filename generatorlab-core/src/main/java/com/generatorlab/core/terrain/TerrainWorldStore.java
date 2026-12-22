package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Minimal M2 Runtime-side install/binding for world-bound terrain packs.
 * Snapshot = world/generatorlab-export/terrain/snapshot; binding =
 * world/generatorlab-export/terrain/binding.json; managed vanilla datapack =
 * world/datapacks/generatorlab-terrain-&lt;terrainHash&gt;.
 */
public final class TerrainWorldStore {
    public static final String SCHEMA = "generatorlab.terrain.binding/1";
    public static final String EXPORT_DIR = "generatorlab-export";
    public static final String TERRAIN_DIR = "generatorlab-export/terrain";
    public static final String BINDING = "generatorlab-export/terrain/binding.json";
    public static final String SNAPSHOT = "generatorlab-export/terrain/snapshot";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    public record Binding(String id, String name, String terrainHash, String bundleHash,
                          String documentHash, String dataPackDigest, Set<String> enabledSwitches) {
        public String managedPack() {
            return "generatorlab-terrain-" + terrainHash;
        }
    }

    private TerrainWorldStore() {
    }

    public static Binding readBinding(Path worldDir) throws IOException {
        Path file = worldDir.resolve(BINDING);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("terrain binding not found: " + file);
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!(parsed instanceof JsonObject object)) throw new GeneratorLabException("terrain binding must be an object");
            root = object;
        } catch (RuntimeException e) {
            if (e instanceof GeneratorLabException g) throw g;
            throw new GeneratorLabException("terrain binding is unreadable: " + file, e);
        }
        if (!SCHEMA.equals(string(root, "schema")) || !"terrain".equals(string(root, "kind"))) {
            throw new GeneratorLabException("terrain binding schema/kind mismatch: " + file);
        }
        Set<String> enabled = new TreeSet<>();
        if (root.has("enabledSwitches")) {
            if (!root.get("enabledSwitches").isJsonArray()) {
                throw new GeneratorLabException("terrain binding enabledSwitches must be an array: " + file);
            }
            for (JsonElement item : root.getAsJsonArray("enabledSwitches")) {
                if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()
                        || !TerrainPack.AVAILABLE_SWITCHES.contains(item.getAsString())) {
                    throw new GeneratorLabException("terrain binding has invalid enabled switch: " + file);
                }
                enabled.add(item.getAsString());
            }
        }
        Binding binding = new Binding(string(root, "id"), string(root, "name"), string(root, "terrainHash"),
                string(root, "bundleHash"), string(root, "documentHash"), string(root, "dataPackDigest"), enabled);
        Map<String, Boolean> switches = new LinkedHashMap<>();
        for (String name : TerrainPack.AVAILABLE_SWITCHES) switches.put(name, enabled.contains(name));
        String expected = TerrainPack.computeHash(binding.id(), binding.bundleHash(), binding.dataPackDigest(), switches);
        if (!expected.equals(binding.terrainHash())) {
            throw new GeneratorLabException("terrain binding hash does not match its fields: " + file);
        }
        return binding;
    }

    public static void install(Path worldDir, Path packDir) throws IOException {
        Path world = worldDir.toAbsolutePath().normalize();
        Path terrainDir = world.resolve(TERRAIN_DIR);
        Files.createDirectories(terrainDir);
        Path lockFile = terrainDir.resolve(".install.lock");
        try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); FileLock ignored = tryLock(channel, world)) {
            installLocked(worldDir, packDir);
        }
    }

    private static FileLock tryLock(FileChannel channel, Path world) throws IOException {
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) throw new GeneratorLabException("another terrain install is in progress for " + world);
            return lock;
        } catch (OverlappingFileLockException e) {
            throw new GeneratorLabException("another terrain install is in progress for " + world);
        }
    }

    private static void installLocked(Path worldDir, Path packDir) throws IOException {
        TerrainPack pack = TerrainPack.read(packDir);
        Path world = worldDir.toAbsolutePath().normalize();
        Files.createDirectories(world);
        Path export = world.resolve(EXPORT_DIR);
        if (Files.isRegularFile(export.resolve("binding.json"), LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("world already has a density generator binding: " + world);
        }
        Path snapshot = world.resolve(SNAPSHOT);
        Path terrainDir = world.resolve(TERRAIN_DIR);
        Files.createDirectories(terrainDir);
        boolean createdSnapshot = false;
        boolean createdManaged = false;
        Path managedDir = world.resolve("datapacks").resolve("generatorlab-terrain-" + pack.hash());
        boolean managedExisted = Files.exists(managedDir, LinkOption.NOFOLLOW_LINKS);
        boolean bindingExisted = Files.isRegularFile(world.resolve(BINDING), LinkOption.NOFOLLOW_LINKS);
        try {
            if (Files.exists(snapshot, LinkOption.NOFOLLOW_LINKS)) {
                TerrainPack existing = TerrainPack.read(snapshot);
                if (!existing.hash().equals(pack.hash())) {
                    throw new GeneratorLabException("world already has a different terrain snapshot: " + snapshot);
                }
            } else {
                Path stageRoot = Files.createTempDirectory(terrainDir, ".snapshot-stage-");
                Path staged = stageRoot.resolve("snapshot");
                try {
                    copyTree(packDir, staged);
                    TerrainPack.read(staged);
                    Files.move(staged, snapshot);
                    createdSnapshot = true;
                } finally {
                    deleteTree(stageRoot);
                }
            }
        Set<String> enabled = new TreeSet<>();
        for (Map.Entry<String, Boolean> entry : pack.switches().entrySet()) {
            if (Boolean.TRUE.equals(entry.getValue())) enabled.add(entry.getKey());
        }
        Binding binding = new Binding(pack.id(), pack.name(), pack.hash(), pack.bundleHash(),
                pack.documentHash(), pack.dataPackDigest(), enabled);
        ensureManagedPack(world, binding);
        createdManaged = !managedExisted && Files.isDirectory(managedDir, LinkOption.NOFOLLOW_LINKS);
        Path bindingFile = world.resolve(BINDING);
        Files.createDirectories(bindingFile.getParent());
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA);
        root.addProperty("kind", "terrain");
        root.addProperty("id", binding.id());
        root.addProperty("name", binding.name());
        root.addProperty("terrainHash", binding.terrainHash());
        root.addProperty("bundleHash", binding.bundleHash());
        root.addProperty("documentHash", binding.documentHash());
        root.addProperty("dataPackDigest", binding.dataPackDigest());
        com.google.gson.JsonArray enabledArray = new com.google.gson.JsonArray();
        for (String name : binding.enabledSwitches()) enabledArray.add(name);
        root.add("enabledSwitches", enabledArray);
        Path bindingStage = Files.createTempFile(terrainDir, ".binding-", ".tmp");
        Files.writeString(bindingStage, GSON.toJson(root) + "\n", StandardCharsets.UTF_8);
        try {
            Files.move(bindingStage, bindingFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(bindingStage, bindingFile, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(bindingStage);
        }
        } catch (IOException | RuntimeException e) {
            if (!bindingExisted) {
                if (createdManaged) deleteTree(managedDir);
                if (createdSnapshot) deleteTree(snapshot);
            }
            throw e;
        }
    }

    /** Ensures the world-local managed datapack exists and matches the terrain snapshot. */
    public static Path ensureManagedPack(Path worldDir, Binding binding) throws IOException {
        Path world = worldDir.toAbsolutePath().normalize();
        Path snapshot = world.resolve(SNAPSHOT);
        TerrainPack snap = TerrainPack.read(snapshot);
        if (!snap.hash().equals(binding.terrainHash()) || !snap.bundleHash().equals(binding.bundleHash())
                || !snap.documentHash().equals(binding.documentHash())
                || !snap.dataPackDigest().equals(binding.dataPackDigest())) {
            throw new GeneratorLabException("terrain snapshot does not match binding for " + world);
        }
        Path managed = world.resolve("datapacks").resolve(binding.managedPack());
        if (!Files.isDirectory(managed, LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(managed.getParent());
            Path stageRoot = Files.createTempDirectory(managed.getParent(), ".terrain-datapack-");
            Path staged = stageRoot.resolve("datapack");
            try {
                copyTree(snapshot.resolve(TerrainPack.DATAPACK), staged);
                String stagedDigest = TerrainPack.treeDigest(staged);
                if (!stagedDigest.equals(binding.dataPackDigest())) {
                    throw new GeneratorLabException("staged managed terrain datapack digest mismatch for " + world);
                }
                Files.move(staged, managed);
            } finally {
                deleteTree(stageRoot);
            }
        }
        String actual = TerrainPack.treeDigest(managed);
        if (!actual.equals(binding.dataPackDigest())) {
            throw new GeneratorLabException("managed terrain datapack digest mismatch: " + managed);
        }
        return managed;
    }

    /**
     * Explicit recovery path: verify the frozen snapshot against the binding,
     * then rebuild a missing or corrupted managed datapack from that snapshot.
     * Normal startup remains strict and never silently repairs a tampered pack.
     */
    public static Path restoreManagedPack(Path worldDir) throws IOException {
        Path world = worldDir.toAbsolutePath().normalize();
        Binding binding = readBinding(world);
        TerrainPack snap = TerrainPack.read(world.resolve(SNAPSHOT));
        if (!snap.hash().equals(binding.terrainHash()) || !snap.bundleHash().equals(binding.bundleHash())
                || !snap.documentHash().equals(binding.documentHash())
                || !snap.dataPackDigest().equals(binding.dataPackDigest())) {
            throw new GeneratorLabException("terrain snapshot does not match binding for " + world);
        }
        Set<String> enabled = new TreeSet<>();
        for (Map.Entry<String, Boolean> entry : snap.switches().entrySet()) {
            if (Boolean.TRUE.equals(entry.getValue())) enabled.add(entry.getKey());
        }
        if (!enabled.equals(binding.enabledSwitches())) {
            throw new GeneratorLabException("terrain snapshot switches do not match binding for " + world);
        }
        Path managed = world.resolve("datapacks").resolve(binding.managedPack());
        if (Files.isDirectory(managed, LinkOption.NOFOLLOW_LINKS)
                && TerrainPack.treeDigest(managed).equals(binding.dataPackDigest())) {
            return managed;
        }
        if (Files.exists(managed, LinkOption.NOFOLLOW_LINKS)) deleteTree(managed);
        Files.createDirectories(managed.getParent());
        Path stageRoot = Files.createTempDirectory(managed.getParent(), ".terrain-repair-");
        Path staged = stageRoot.resolve("datapack");
        try {
            copyTree(world.resolve(SNAPSHOT).resolve(TerrainPack.DATAPACK), staged);
            if (!TerrainPack.treeDigest(staged).equals(binding.dataPackDigest())) {
                throw new GeneratorLabException("staged repaired terrain datapack digest mismatch for " + world);
            }
            Files.move(staged, managed);
        } finally {
            deleteTree(stageRoot);
        }
        return managed;
    }

    private static void copyTree(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from, LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("cannot copy non-directory terrain tree: " + from);
        }
        if (Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("terrain destination already exists: " + to);
        }
        Path source = from.toAbsolutePath().normalize();
        Path target = to.toAbsolutePath().normalize();
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path entry : walk.sorted(Comparator.naturalOrder()).toList()) {
                BasicFileAttributes attributes = Files.readAttributes(entry, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attributes.isSymbolicLink() || attributes.isOther()) {
                    throw new GeneratorLabException("terrain tree contains a link or reparse point: " + entry);
                }
                Path relative = source.relativize(entry);
                Path destination = target.resolve(relative.toString());
                if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination);
                } else if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination.getParent());
                    Files.copy(entry, destination, StandardCopyOption.COPY_ATTRIBUTES);
                } else {
                    throw new GeneratorLabException("terrain tree contains a link or special file: " + entry);
                }
            }
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (root == null || !Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path entry : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(entry);
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new GeneratorLabException("terrain binding missing string field " + key);
        }
        return value.getAsString();
    }
}
