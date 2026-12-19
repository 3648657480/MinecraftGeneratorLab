package com.generatorlab.standalone;

import com.generatorlab.api.DensityGenerator;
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
                System.out.println("[GeneratorLab] " + VERSION + " no embedded generator (export metadata missing)");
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
            require("portable".equals(meta.get("capability").getAsString()), "only portable export is supported");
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
