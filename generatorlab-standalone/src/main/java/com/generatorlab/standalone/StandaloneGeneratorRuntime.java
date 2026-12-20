package com.generatorlab.standalone;

import com.generatorlab.api.DensityGenerator;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.generatorlab.standalone.mixin.StandaloneRandomStateAccessor;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Runtime of an exported GeneratorLab mod. The exported jar carries
 * {@code /generatorlab-export.json} and the compiled generator classes.
 */
public final class StandaloneGeneratorRuntime {
    public static final String VERSION = "generatorlab-standalone-v1";
    public static final String EXPORT_SCHEMA = "generatorlab.export/1";
    public static final String BINDING_SCHEMA = "generatorlab.binding/1";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private static volatile String id = "";
    private static volatile String name = "";
    private static volatile String entryClass = "";
    private static volatile String documentHash = "";
    private static volatile String bundleHash = "";
    private static volatile DensityGenerator generator;
    private static final AtomicBoolean logOnce = new AtomicBoolean();
    private static volatile boolean active;

    private StandaloneGeneratorRuntime() {
    }

    /** Called from the Fabric main entrypoint. Missing metadata means an empty runtime jar. */
    public static void initialize() {
        try (InputStream in = StandaloneGeneratorRuntime.class.getResourceAsStream("/generatorlab-export.json")) {
            if (in == null) {
                loadExternalPackage();
                return;
            }
            JsonObject meta = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            require(EXPORT_SCHEMA.equals(meta.get("schema").getAsString()), "unsupported export schema");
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

    /**
     * Generic-runtime mode: no embedded generator, load one neutral package from
     * the version-scoped library. One package is automatic; several require
     * config/generatorlab.properties generator=<id> or <id>@<bundleHash>.
     */
    private static void loadExternalPackage() {
        try {
            Path root = libraryRoot();
            Path packagesRoot = root.resolve("packages");
            List<Path> packages = new ArrayList<>();
            if (Files.isDirectory(packagesRoot)) {
                try (Stream<Path> ids = Files.list(packagesRoot)) {
                    for (Path idDir : ids.filter(Files::isDirectory).sorted().toList()) {
                        try (Stream<Path> hashes = Files.list(idDir)) {
                            hashes.filter(Files::isDirectory).sorted().forEach(packages::add);
                        }
                    }
                }
            }
            if (packages.isEmpty()) {
                System.out.println("[GeneratorLab] " + VERSION + " no embedded or library generator under " + root);
                System.out.flush();
                return;
            }
            Path selected = packages.get(0);
            if (packages.size() > 1) {
                Path configFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                        .resolve("generatorlab.properties");
                String selection = "";
                if (Files.isRegularFile(configFile)) {
                    Properties properties = new Properties();
                    try (InputStream config = Files.newInputStream(configFile)) {
                        properties.load(config);
                    }
                    selection = properties.getProperty("generator", "").trim();
                }
                if (selection.isEmpty()) {
                    throw new IllegalStateException("multiple generator packages in " + packagesRoot
                            + "; set generator=<id> (or <id>@<bundleHash>) in " + configFile);
                }
                String wantedId;
                String wantedHash = "";
                int at = selection.indexOf('@');
                if (at >= 0) {
                    wantedId = selection.substring(0, at);
                    wantedHash = selection.substring(at + 1);
                } else {
                    wantedId = selection;
                }
                selected = null;
                for (Path candidate : packages) {
                    String candidateId = candidate.getParent().getFileName().toString();
                    String candidateHash = candidate.getFileName().toString();
                    if (candidateId.equals(wantedId) && (wantedHash.isEmpty() || candidateHash.equals(wantedHash))) {
                        if (selected != null) {
                            throw new IllegalStateException("generator selection '" + selection
                                    + "' matches more than one package; add @<bundleHash>");
                        }
                        selected = candidate;
                    }
                }
                if (selected == null) {
                    throw new IllegalStateException("generator selection '" + selection + "' not found in " + packagesRoot);
                }
            }
            String packageId = selected.getParent().getFileName().toString();
            String packageHash = selected.getFileName().toString();
            LoadedGenerator loaded = GeneratorBundle.read(selected);
            require(packageId.equals(loaded.document().id()) && packageHash.equals(loaded.bundleHash()),
                    "library package directory does not match its manifest");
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
        } catch (Throwable error) {
            throw new IllegalStateException("GeneratorLab external package initialization failed: " + error, error);
        }
    }

    private static Path libraryRoot() {
        String override = System.getProperty("farlands.generatorlab.home");
        if (override == null || override.isBlank()) {
            override = System.getProperty("generatorlab.home");
        }
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim()).toAbsolutePath().normalize();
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

    /**
     * Called at {@code MinecraftServer.createLevels} HEAD. Binds a marker or
     * activates only for a new world; an existing unmarked world is left alone.
     */
    public static synchronized void bindWorld(MinecraftServer server) {
        active = false;
        if (generator == null) {
            return;
        }
        Path worldDir = server.getWorldPath(LevelResource.ROOT);
        Path root = worldDir.resolve("generatorlab-export");
        Path marker = root.resolve("binding.json");
        try {
            if (Files.isRegularFile(marker)) {
                JsonObject bound;
                try {
                    bound = JsonParser.parseString(Files.readString(marker, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (RuntimeException e) {
                    throw new IllegalStateException("GeneratorLab binding is unreadable: " + marker, e);
                }
                if (!BINDING_SCHEMA.equals(bound.get("schema").getAsString())
                        || !id.equals(bound.get("id").getAsString())
                        || !documentHash.equals(bound.get("documentHash").getAsString())
                        || !bundleHash.equals(bound.get("bundleHash").getAsString())) {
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
            boolean initialized = server.getWorldData().overworldData().isInitialized();
            boolean regionsExist = hasRegionFiles(worldDir.resolve("region"))
                    || hasRegionFiles(worldDir.resolve("dimensions/minecraft/overworld/region"));
            if (initialized || regionsExist) {
                System.out.println("[GeneratorLab] " + VERSION + " skip existing world without binding: " + worldDir);
                System.out.flush();
                return;
            }
            JsonObject binding = new JsonObject();
            binding.addProperty("schema", BINDING_SCHEMA);
            binding.addProperty("id", id);
            binding.addProperty("documentHash", documentHash);
            binding.addProperty("bundleHash", bundleHash);
            Files.createDirectories(root);
            Files.writeString(marker, GSON.toJson(binding) + "\n", StandardCharsets.UTF_8);
            active = true;
            System.out.println("[GeneratorLab] " + VERSION + " active=new-world id=" + id
                    + " documentHash=" + documentHash + " bundleHash=" + bundleHash);
            System.out.flush();
        } catch (IOException e) {
            throw new IllegalStateException("GeneratorLab cannot bind world: " + e, e);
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
            throw new IllegalStateException("GeneratorLab has no embedded generator");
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
