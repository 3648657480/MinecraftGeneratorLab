package com.generatorlab.standalone;

import com.generatorlab.api.DensityGenerator;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.GeneratorPackageSelection;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.generatorlab.standalone.mixin.StandaloneRandomStateAccessor;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Runtime of an exported/self-contained GeneratorLab jar or the generic
 * generatorlab_runtime mod. Embedded metadata is loaded at mod init; in
 * external-package mode the package is resolved only when a world is opened,
 * so an existing world's marker always wins over library/config defaults.
 */
public final class StandaloneGeneratorRuntime {
    public static final String VERSION = "generatorlab-standalone-v1";
    public static final String EXPORT_SCHEMA = "generatorlab.export/1";
    public static final String BINDING_SCHEMA = "generatorlab.binding/1";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");
    private static final String EXTRA_DIMENSIONS_SCHEMA = "generatorlab.dimensions/1";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private static volatile boolean externalMode;
    private static volatile String id = "";
    private static volatile String name = "";
    private static volatile String entryClass = "";
    private static volatile String documentHash = "";
    private static volatile String bundleHash = "";
    private static volatile DensityGenerator generator;
    private static final AtomicBoolean logOnce = new AtomicBoolean();
    private static volatile boolean active;
    private static volatile Set<String> extraDimensions = Set.of();

    private StandaloneGeneratorRuntime() {
    }

    /** Called from the Fabric main entrypoint. Missing metadata selects deferred external mode. */
    public static void initialize() {
        try (InputStream in = StandaloneGeneratorRuntime.class.getResourceAsStream("/generatorlab-export.json")) {
            if (in == null) {
                externalMode = true;
                System.out.println("[GeneratorLab] " + VERSION
                        + " external runtime ready; packages resolved at world binding");
                System.out.flush();
                return;
            }
            JsonObject meta = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            require(EXPORT_SCHEMA.equals(meta.get("schema").getAsString()), "unsupported export schema");
            if (meta.has("runtime")) {
                require(VERSION.equals(meta.get("runtime").getAsString()),
                        "unsupported embedded runtime: " + meta.get("runtime").getAsString());
            }
            id = meta.get("id").getAsString();
            name = meta.get("name").getAsString();
            entryClass = meta.get("entryClass").getAsString();
            documentHash = meta.get("documentHash").getAsString();
            bundleHash = meta.get("bundleHash").getAsString();
            require(ID.matcher(id).matches(), "invalid generator id");
            require(HEX64.matcher(documentHash).matches() && HEX64.matcher(bundleHash).matches(),
                    "invalid export hashes");
            require(meta.get("apiVersion").getAsInt() == 1, "unsupported apiVersion");
            String capability = meta.get("capability").getAsString();
            require("portable".equals(capability) || "h1-exact".equals(capability),
                    "unsupported export capability: " + capability);
            require("26.3".equals(meta.get("minecraft").getAsString()), "unexpected target Minecraft version");
            Class<?> raw;
            try {
                raw = Class.forName(entryClass, true, StandaloneGeneratorRuntime.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("generator class not found: " + entryClass, e);
            }
            require(DensityGenerator.class.isAssignableFrom(raw), "entry class does not implement DensityGenerator");
            generator = (DensityGenerator) raw.getDeclaredConstructor().newInstance();
            System.out.println("[GeneratorLab] " + VERSION + " loaded id=" + id + " name=" + name
                    + " entryClass=" + entryClass + " documentHash=" + documentHash
                    + " bundleHash=" + bundleHash);
            System.out.flush();
        } catch (Throwable error) {
            throw new IllegalStateException("GeneratorLab export initialization failed: " + error, error);
        }
    }

    static Path libraryRoot() {
        String override = System.getProperty("farlands.generatorlab.home");
        if (override == null || override.isBlank()) {
            override = System.getProperty("generatorlab.home");
        }
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim()).toAbsolutePath().normalize();
        }
        try {
            var container = net.fabricmc.loader.api.FabricLoader.getInstance()
                    .getModContainer("generatorlab_runtime");
            if (container.isPresent()) {
                for (Path origin : container.get().getOrigin().getPaths()) {
                    Path dir = Files.isRegularFile(origin) ? origin.getParent() : origin;
                    if (dir != null && dir.getFileName() != null
                            && dir.getFileName().toString().equals("mods") && dir.getParent() != null) {
                        return dir.getParent().resolve("generatorlab");
                    }
                    if (dir != null && Files.isDirectory(dir.resolve("generatorlab"), LinkOption.NOFOLLOW_LINKS)) {
                        return dir.resolve("generatorlab");
                    }
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // fall through to code-source/gameDir detection
        }
        try {
            var location = net.minecraft.SharedConstants.class.getProtectionDomain().getCodeSource().getLocation();
            Path path = Path.of(location.toURI()).toAbsolutePath().normalize();
            Path directory = Files.isRegularFile(path) ? path.getParent() : path;
            if (directory != null && directory.getParent() != null
                    && "versions".equals(directory.getParent().getFileName().toString())) {
                return directory.resolve("generatorlab");
            }
        } catch (RuntimeException | java.net.URISyntaxException ignored) {
            // fall through to gameDir
        }
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize()
                .resolve("generatorlab");
    }

    private static void applyExternal(LoadedGenerator loaded, Path selected) {
        String loadedCapability = loaded.document().capability();
        require("portable".equals(loadedCapability) || "h1-exact".equals(loadedCapability),
                "unsupported package capability: " + loadedCapability);
        id = loaded.document().id();
        name = loaded.document().name();
        entryClass = loaded.document().entryClass();
        documentHash = loaded.documentHash();
        bundleHash = loaded.bundleHash();
        generator = loaded.compiled().generator();
        System.out.println("[GeneratorLab] " + VERSION + " loaded-external id=" + id + " name=" + name
                + " entryClass=" + entryClass + " capability=" + loadedCapability
                + " documentHash=" + documentHash + " bundleHash=" + bundleHash
                + " package=" + selected);
        System.out.flush();
    }

    /**
     * Existing world marker path: prefer the world's own snapshot. If this is
     * an old world without a snapshot, copy the bound library package into the
     * world once so later library deletion cannot break the save.
     */
    private static void loadExternalForMarker(String markerId, String markerDocument, String markerBundle,
                                              Path snapshot) throws IOException {
        require(ID.matcher(markerId).matches(), "invalid marker id: " + markerId);
        require(HEX64.matcher(markerDocument).matches() && HEX64.matcher(markerBundle).matches(),
                "invalid marker hashes");
        LoadedGenerator loaded;
        if (Files.exists(snapshot, LinkOption.NOFOLLOW_LINKS)) {
            require(Files.isDirectory(snapshot, LinkOption.NOFOLLOW_LINKS), "invalid generator snapshot: " + snapshot);
            loaded = GeneratorBundle.read(snapshot);
            requireMarkerMatch(loaded, markerId, markerDocument, markerBundle, snapshot);
        } else {
            Path library = libraryRoot().resolve("packages").resolve(markerId).resolve(markerBundle);
            if (!Files.isDirectory(library)) {
                throw new IllegalStateException("world marker generator snapshot is missing at " + snapshot
                        + " and library package is not installed at " + library);
            }
            LoadedGenerator source = GeneratorBundle.read(library);
            requireMarkerMatch(source, markerId, markerDocument, markerBundle, library);
            loaded = snapshotFromLibrary(source, snapshot);
        }
        applyExternal(loaded, snapshot);
    }

    /**
     * New world path: one package is automatic; several require
     * config/generatorlab.properties generator=<id> or <id>@<bundleHash>.
     * Returns false when no packages are installed (new world remains vanilla).
     */
    private static boolean selectAndLoadExternalForNewWorld(Path snapshot) throws IOException {
        Path root = libraryRoot();
        Path packagesRoot = root.resolve("packages");
        Path configFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("generatorlab.properties");
        String selection = "";
        if (Files.exists(configFile, LinkOption.NOFOLLOW_LINKS)) {
            Properties properties = new Properties();
            try (InputStream config = Files.newInputStream(configFile)) {
                properties.load(config);
            }
            selection = properties.getProperty("generator", "").trim();
        }
        Path selected;
        try {
            selected = GeneratorPackageSelection.select(GeneratorPackageSelection.discover(packagesRoot), selection)
                    .orElse(null);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(e.getMessage() + " in " + packagesRoot + "; config: " + configFile, e);
        }
        if (selected == null) {
            System.out.println("[GeneratorLab] " + VERSION + " no library generator under " + root
                    + "; new world left vanilla");
            System.out.flush();
            return false;
        }
        String packageId = selected.getParent().getFileName().toString();
        String packageHash = selected.getFileName().toString();
        LoadedGenerator loaded = GeneratorBundle.read(selected);
        require(packageId.equals(loaded.document().id()) && packageHash.equals(loaded.bundleHash()),
                "library package directory does not match its manifest");
        LoadedGenerator frozen = snapshotFromLibrary(loaded, snapshot);
        applyExternal(frozen, snapshot);
        return true;
    }

    private static void requireMarkerMatch(LoadedGenerator loaded, String markerId, String markerDocument,
                                           String markerBundle, Path where) {
        require(markerId.equals(loaded.document().id()) && markerBundle.equals(loaded.bundleHash()),
                "world generator snapshot does not match its binding (id/bundleHash): " + where);
        require(markerDocument.equals(loaded.documentHash()),
                "world generator snapshot does not match its binding (documentHash): " + where);
    }

    private static LoadedGenerator snapshotFromLibrary(LoadedGenerator source, Path destination) throws IOException {
        Path sourceDir = source.directory();
        Path staging = destination.resolveSibling(destination.getFileName() + ".tmp-"
                + ProcessHandle.current().pid() + "-" + System.nanoTime());
        try {
            Files.createDirectories(staging);
            try (Stream<Path> walk = Files.walk(sourceDir)) {
                for (Path entry : walk.sorted().toList()) {
                    if (entry.equals(sourceDir)) {
                        continue;
                    }
                    Path relative = sourceDir.relativize(entry);
                    Path target = staging.resolve(relative.toString());
                    if (Files.isSymbolicLink(entry)) {
                        throw new IOException("generator package contains a symbolic link: " + relative);
                    }
                    if (Files.isDirectory(entry)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(entry, target, StandardCopyOption.COPY_ATTRIBUTES);
                    }
                }
            }
            LoadedGenerator copied = GeneratorBundle.read(staging);
            require(copied.document().id().equals(source.document().id())
                            && copied.documentHash().equals(source.documentHash())
                            && copied.bundleHash().equals(source.bundleHash()),
                    "copied generator snapshot does not match its library package");
            try {
                Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(staging, destination);
            }
            LoadedGenerator published = GeneratorBundle.read(destination);
            require(published.document().id().equals(source.document().id())
                            && published.documentHash().equals(source.documentHash())
                            && published.bundleHash().equals(source.bundleHash()),
                    "published generator snapshot does not match its library package: " + destination);
            System.out.println("[GeneratorLab] " + VERSION + " snapshot id=" + published.document().id()
                    + " documentHash=" + published.documentHash() + " bundleHash=" + published.bundleHash()
                    + " path=" + destination);
            System.out.flush();
            return published;
        } catch (IOException | RuntimeException error) {
            deleteTreeQuietly(staging);
            throw error;
        }
    }

    private static void deleteTreeQuietly(Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach((entry) -> {
                try {
                    Files.deleteIfExists(entry);
                } catch (IOException ignored) {
                    // best-effort cleanup of a failed staging directory
                }
            });
        } catch (IOException ignored) {
            // best-effort cleanup of a failed staging directory
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static boolean hasGenerator() {
        return generator != null;
    }

    public static boolean isActive() {
        return active;
    }

    /** Whether the active GeneratorLab router should replace a dimension's final_density. */
    public static boolean appliesTo(ResourceKey<Level> dimension) {
        return active && generator != null
                && (dimension == Level.OVERWORLD || extraDimensions.contains(dimension.identifier().toString()));
    }

    /**
     * Called at {@code MinecraftServer.createLevels} HEAD. In external mode the
     * world marker is resolved before any config/single-package default; an
     * existing world without a marker is never modified.
     */
    public static synchronized void bindWorld(MinecraftServer server) {
        active = false;
        extraDimensions = Set.of();
        if (!externalMode && generator == null) {
            return;
        }
        Path worldDir = server.getWorldPath(LevelResource.ROOT);
        Path root = worldDir.resolve("generatorlab-export");
        Path marker = root.resolve("binding.json");
        Path snapshot = root.resolve("snapshot");
        try {
            if (Files.exists(root.resolve("terrain/binding.json"), LinkOption.NOFOLLOW_LINKS)) {
                if (!StandaloneTerrainRuntime.isBoundTo(worldDir)) {
                    throw new IllegalStateException("GeneratorLab terrain binding exists for " + worldDir
                            + " but the terrain runtime was not activated");
                }
                System.out.println("[GeneratorLab] " + VERSION + " terrain-bound world=true density=skipped terrainHash="
                        + StandaloneTerrainRuntime.boundTerrainHash() + " world=" + worldDir);
                System.out.flush();
                return;
            }
            loadExtraDimensions(root);
            if (Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
                require(Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS), "invalid binding file: " + marker);
                JsonObject bound;
                try {
                    bound = JsonParser.parseString(Files.readString(marker, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (RuntimeException e) {
                    throw new IllegalStateException("GeneratorLab binding is unreadable: " + marker, e);
                }
                String markerId = bound.get("id").getAsString();
                String markerDocument = bound.get("documentHash").getAsString();
                String markerBundle = bound.get("bundleHash").getAsString();
                require(BINDING_SCHEMA.equals(bound.get("schema").getAsString())
                                && ID.matcher(markerId).matches()
                                && HEX64.matcher(markerDocument).matches()
                                && HEX64.matcher(markerBundle).matches(),
                        "GeneratorLab binding is malformed: " + marker);
                if (externalMode) {
                    loadExternalForMarker(markerId, markerDocument, markerBundle, snapshot);
                } else if (!id.equals(markerId) || !documentHash.equals(markerDocument)
                        || !bundleHash.equals(markerBundle)) {
                    throw new IllegalStateException("GeneratorLab: world is bound to a different generator build ("
                            + bound + "); installed export is id=" + id + " documentHash=" + documentHash
                            + " bundleHash=" + bundleHash);
                }
                active = true;
                System.out.println("[GeneratorLab] " + VERSION + " active=marker id=" + id
                        + " documentHash=" + documentHash + " bundleHash=" + bundleHash);
                System.out.flush();
                return;
            }
            // The verified snapshot is the first durable commit. A retry after
            // interrupted marker publication uses that identity even if config changed.
            if (Files.exists(snapshot, LinkOption.NOFOLLOW_LINKS)) {
                require(externalMode && Files.isDirectory(snapshot, LinkOption.NOFOLLOW_LINKS),
                        "unexpected generator snapshot: " + snapshot);
                LoadedGenerator frozen = GeneratorBundle.read(snapshot);
                writeBinding(marker, frozen.document().id(), frozen.documentHash(), frozen.bundleHash());
                applyExternal(frozen, snapshot);
                active = true;
                System.out.println("[GeneratorLab] " + VERSION + " restored binding from " + snapshot);
                System.out.flush();
                return;
            }
            boolean initialized = server.getWorldData().overworldData().isInitialized();
            boolean regionsExist = hasRegionFiles(worldDir.resolve("region"))
                    || hasRegionFiles(worldDir.resolve("dimensions/minecraft/overworld/region"));
            if (initialized || regionsExist) {
                System.out.println("[GeneratorLab] " + VERSION + " skip existing world without binding: " + worldDir);
                System.out.flush();
                return;
            }
            if (externalMode && !selectAndLoadExternalForNewWorld(snapshot)) {
                return;
            }
            writeBinding(marker, id, documentHash, bundleHash);
            active = true;
            System.out.println("[GeneratorLab] " + VERSION + " active=new-world id=" + id
                    + " documentHash=" + documentHash + " bundleHash=" + bundleHash);
            System.out.flush();
        } catch (IOException e) {
            throw new IllegalStateException("GeneratorLab cannot bind world: " + e, e);
        }
    }

    /**
     * Optional world-local extra dimensions that should receive the active
     * GeneratorLab final_density in addition to the overworld. Runtime probe
     * format for WorldProfile integration; the editor will eventually write it.
     */
    private static void loadExtraDimensions(Path root) throws IOException {
        Path extra = root.resolve("dimensions.json");
        if (!Files.isRegularFile(extra, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        JsonObject config;
        try {
            config = JsonParser.parseString(Files.readString(extra, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalStateException("GeneratorLab dimensions config is unreadable: " + extra, e);
        }
        require(config.has("schema") && EXTRA_DIMENSIONS_SCHEMA.equals(config.get("schema").getAsString()),
                "GeneratorLab dimensions config schema must be " + EXTRA_DIMENSIONS_SCHEMA + ": " + extra);
        require(config.has("dimensions") && config.get("dimensions").isJsonArray(),
                "GeneratorLab dimensions config requires a dimensions array: " + extra);
        LinkedHashSet<String> parsed = new LinkedHashSet<>();
        for (JsonElement element : config.getAsJsonArray("dimensions")) {
            require(element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(),
                    "GeneratorLab dimensions config contains a non-string dimension id: " + extra);
            try {
                parsed.add(Identifier.parse(element.getAsString()).toString());
            } catch (RuntimeException e) {
                throw new IllegalStateException("invalid dimension id in " + extra + ": " + element, e);
            }
        }
        extraDimensions = Set.copyOf(parsed);
        if (!parsed.isEmpty()) {
            System.out.println("[GeneratorLab] " + VERSION + " extra-dimensions=" + parsed);
            System.out.flush();
        }
    }

    private static void writeBinding(Path marker, String id, String documentHash, String bundleHash)
            throws IOException {
        JsonObject binding = new JsonObject();
        binding.addProperty("schema", BINDING_SCHEMA);
        binding.addProperty("id", id);
        binding.addProperty("documentHash", documentHash);
        binding.addProperty("bundleHash", bundleHash);
        writeAtomic(marker, GSON.toJson(binding) + "\n");
    }

    private static void writeAtomic(Path target, String text) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(target.getFileName() + ".tmp-" + ProcessHandle.current().pid()
                + "-" + System.nanoTime());
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static boolean hasRegionFiles(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> list = Files.list(dir)) {
            return list.anyMatch(path -> path.getFileName().toString().endsWith(".mca"));
        }
    }

    public static NoiseRouter createRouter(NoiseRouter vanilla, long seed) {
        DensityGenerator current = generator;
        if (current == null) {
            throw new IllegalStateException("GeneratorLab has no active generator");
        }
        return new NoiseRouter(vanilla.temperature(), vanilla.vegetation(), vanilla.continents(),
                vanilla.erosion(), vanilla.depth(), vanilla.ridges(), vanilla.chunkSurfaceLevel(),
                new StandaloneGeneratorDensity(current, seed));
    }

    public static boolean uses(RandomState state) {
        return state != null && ((StandaloneRandomStateAccessor) (Object) state).glab$router()
                .finalDensity() instanceof StandaloneGeneratorDensity;
    }

    public static String generatorId() {
        return id;
    }

    public static String documentHash() {
        return documentHash;
    }

    public static String bundleHash() {
        return bundleHash;
    }
}
