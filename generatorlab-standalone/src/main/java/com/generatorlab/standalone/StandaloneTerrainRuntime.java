package com.generatorlab.standalone;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.api.terrain.SpawnPoint;
import com.generatorlab.api.terrain.TerrainWorld;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainBundle;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainLibrary;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.generatorlab.core.terrain.TerrainWorldSwitches;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

/**
 * M1/M2 developer-gated block-level terrain runtime. M1 can load an env pack
 * root; M2 loads a world-local binding + verified snapshot. User-facing
 * selection (M4) still calls the same world binding format.
 */
public final class StandaloneTerrainRuntime {
    public static final String VERSION = "generatorlab-terrain-v1";
    public static final String ENV_ROOT = "GENERATORLAB_M1_TERRAIN_PACK_ROOT";
    public static final String ENV_WORLD_DIR = "GENERATORLAB_M2_WORLD_DIR";
    private static final Pattern TERRAIN_ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern TERRAIN_HASH = Pattern.compile("[0-9a-f]{64}");
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static volatile LoadedTerrainGenerator loaded;
    private static volatile Path boundWorld;
    private static volatile TerrainWorldStore.Binding binding;
    private static volatile TerrainPack activePack;
    private static volatile Map<String, Boolean> runtimeSwitches = Map.of();

    private StandaloneTerrainRuntime() {
    }

    public static synchronized void initialize() {
        String root = System.getenv(ENV_ROOT);
        if (root != null && !root.isBlank()) {
            try {
                Path path = Path.of(root).toAbsolutePath().normalize();
                if (!Files.isDirectory(path)) {
                    throw new IllegalStateException("terrain pack root is not a directory: " + path);
                }
                LoadedTerrainGenerator next = TerrainBundle.read(path);
                loaded = next;
                System.out.println("[GeneratorLab] " + VERSION + " active id=" + next.document().id()
                        + " documentHash=" + next.documentHash() + " bundleHash=" + next.bundleHash()
                        + " root=" + path);
                System.out.flush();
            } catch (RuntimeException e) {
                throw new IllegalStateException("GeneratorLab terrain runtime initialization failed", e);
            }
            return;
        }
        initializeFromConfigSelection();
    }

    public static boolean isActiveFor(ResourceKey<Level> dimension) {
        return loaded != null && dimension == Level.OVERWORLD;
    }

    /** M2 developer gate: activate from world/generatorlab-export/terrain/binding.json + snapshot. */
    public static synchronized void initializeFromWorld(Path worldDir) {
        try {
            Path world = worldDir.toAbsolutePath().normalize();
            TerrainWorldStore.Binding bound = TerrainWorldStore.readBinding(world);
            TerrainPack snapshot = TerrainPack.read(world.resolve(TerrainWorldStore.SNAPSHOT));
            if (!snapshot.id().equals(bound.id()) || !snapshot.hash().equals(bound.terrainHash())
                    || !snapshot.bundleHash().equals(bound.bundleHash())
                    || !snapshot.documentHash().equals(bound.documentHash())
                    || !snapshot.dataPackDigest().equals(bound.dataPackDigest())) {
                throw new IllegalStateException("terrain snapshot does not match world binding: " + world);
            }
            loaded = snapshot.bundle();
            activePack = snapshot;
            boundWorld = world;
            binding = bound;
            runtimeSwitches = TerrainWorldSwitches.read(world);
            System.out.println("[GeneratorLab] " + VERSION + " bound-world id=" + bound.id()
                    + " terrainHash=" + bound.terrainHash() + " bundleHash=" + bound.bundleHash()
                    + " documentHash=" + bound.documentHash() + " snapshot="
                    + world.resolve(TerrainWorldStore.SNAPSHOT));
            System.out.flush();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("GeneratorLab terrain world binding initialization failed", e);
        }
    }

    public static boolean isBoundTo(Path worldDir) {
        return loaded != null && boundWorld != null
                && boundWorld.equals(worldDir.toAbsolutePath().normalize());
    }

    public static String boundTerrainHash() {
        TerrainWorldStore.Binding current = binding;
        return current == null ? "" : current.terrainHash();
    }

    public static boolean allowsFeatures(ResourceKey<Level> dimension) {
        TerrainPack current = activePack;
        return !isActiveFor(dimension)
                || (current != null && TerrainWorldSwitches.effective(current, runtimeSwitches, "features"));
    }

    public static boolean allowsStructures(ResourceKey<Level> dimension) {
        TerrainPack current = activePack;
        return !isActiveFor(dimension)
                || (current != null && TerrainWorldSwitches.effective(current, runtimeSwitches, "structures"));
    }

    public static boolean mobsEnabled() {
        TerrainPack current = activePack;
        return current != null && TerrainWorldSwitches.effective(current, runtimeSwitches, "mobs");
    }

    public static TerrainPack activePack() {
        return activePack;
    }

    public static Path boundWorld() {
        return boundWorld;
    }

    public static Map<String, Boolean> runtimeSwitches() {
        return runtimeSwitches;
    }

    public static boolean manifestSwitch(TerrainPack pack, String key) {
        return switch (key) {
            case "features" -> pack.featuresEnabled();
            case "structures" -> pack.structuresEnabled();
            case "mobs" -> pack.mobsEnabled();
            default -> throw new IllegalArgumentException("unknown terrain switch: " + key);
        };
    }

    /** value == null removes the override and returns to the frozen manifest switch. */
    public static synchronized boolean setRuntimeSwitch(String key, Boolean value) throws IOException {
        TerrainPack current = activePack;
        Path world = boundWorld;
        if (current == null || world == null) throw new IllegalStateException("no active Runtime terrain world");
        if (!TerrainWorldSwitches.KEYS.contains(key)) throw new IllegalArgumentException("unknown terrain switch: " + key);
        Map<String, Boolean> next = new java.util.LinkedHashMap<>(runtimeSwitches);
        if (value == null) next.remove(key); else next.put(key, value);
        TerrainWorldSwitches.write(world, next);
        runtimeSwitches = Map.copyOf(next);
        return TerrainWorldSwitches.effective(current, runtimeSwitches, key);
    }

    /** M5a: optional terrain-generator-provided safe spawn for the overworld. */
    public static void applySpawn(MinecraftServer server) {
        TerrainPack current = activePack;
        if (current == null) return;
        ServerLevel overworld = server.overworld();
        if (overworld == null) return;
        int minY = overworld.getMinY();
        TerrainWorld world = new TerrainWorld(overworld.getSeed(), minY, minY + overworld.getHeight());
        java.util.Optional<SpawnPoint> requested = current.bundle().compiled().generator().spawn(world);
        if (requested.isEmpty()) return;
        SpawnPoint point = requested.get();
        if (point.y() < minY || point.y() + 1 >= minY + overworld.getHeight()) {
            throw new IllegalStateException("terrain spawn Y out of world bounds: " + point);
        }
        BlockPos feet = new BlockPos(point.x(), point.y(), point.z());
        overworld.getChunk(feet.getX() >> 4, feet.getZ() >> 4);
        BlockState below = overworld.getBlockState(feet.below());
        if (!below.isSolidRender() || !overworld.getBlockState(feet).isAir()
                || !overworld.getBlockState(feet.above()).isAir()) {
            System.out.println("[GeneratorLab] terrain spawn rejected unsafe point " + point.x() + ","
                    + point.y() + "," + point.z() + "; keeping vanilla spawn");
            System.out.flush();
            return;
        }
        server.getWorldData().overworldData().setSpawn(LevelData.RespawnData.of(Level.OVERWORLD,
                feet, 0.0f, 0.0F));
        System.out.println("[GeneratorLab] terrain spawn applied " + point.x() + "," + point.y() + "," + point.z());
        System.out.flush();
    }

    /** M2 config selection for a new dedicated world: terrain=<id>@<fullHash>. */
    private static void initializeFromConfigSelection() {
        try {
            Path configFile = FabricLoader.getInstance().getConfigDir().resolve("generatorlab.properties");
            if (!Files.isRegularFile(configFile)) {
                return;
            }
            Properties config = new Properties();
            try (var in = Files.newInputStream(configFile)) {
                config.load(in);
            }
            String selection = config.getProperty("terrain", "").trim();
            if (selection.isEmpty()) {
                return;
            }
            Path world = configuredWorldDir(false);
            if (world == null) {
                return;
            }
            if (Files.isRegularFile(world.resolve(TerrainWorldStore.BINDING), LinkOption.NOFOLLOW_LINKS)
                    || isExistingWorld(world)) {
                System.out.println("[GeneratorLab] " + VERSION
                        + " terrain config selection ignored for existing/newly-bound world=" + world);
                System.out.flush();
                return;
            }
            String generator = config.getProperty("generator", "").trim();
            if (!generator.isEmpty()) {
                throw new IllegalStateException("config/generatorlab.properties cannot set both generator and terrain");
            }
            int at = selection.lastIndexOf('@');
            if (at <= 0 || at == selection.length() - 1) {
                throw new IllegalStateException("terrain must be <id>@<64-hex full hash>, got: " + selection);
            }
            String id = selection.substring(0, at);
            String hash = selection.substring(at + 1);
            if (!TERRAIN_ID.matcher(id).matches() || !TERRAIN_HASH.matcher(hash).matches()) {
                throw new IllegalStateException("terrain must be <id>@<64-hex full hash>, got: " + selection);
            }
            TerrainPack pack = TerrainLibrary.find(StandaloneGeneratorRuntime.libraryRoot(), id, hash);
            TerrainWorldStore.install(world, pack.directory());
            System.out.println("[GeneratorLab] " + VERSION + " selected terrain=" + id + "@" + hash
                    + " for new world=" + world);
            System.out.flush();
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalStateException state) throw state;
            throw new IllegalStateException("GeneratorLab terrain config selection failed", e);
        }
    }

    private static boolean isExistingWorld(Path world) throws IOException {
        if (!Files.exists(world, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        if (Files.exists(world.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(world.resolve("region"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(world.resolve("dimensions"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(world.resolve("datapacks"), LinkOption.NOFOLLOW_LINKS)) {
            return true;
        }
        try (var entries = Files.list(world)) {
            return entries.findAny().isPresent();
        }
    }

    /**
     * Resolve the world directory for the dedicated gate. The explicit env is
     * used for both environments; on a dedicated server we also read
     * server.properties level-name. Integrated client selection still needs
     * the real UI hook.
     */
    public static Path locateWorldDir() {
        return configuredWorldDir(true);
    }

    private static Path configuredWorldDir(boolean requireExistingDirectory) {
        String env = System.getenv(ENV_WORLD_DIR);
        if (env != null && !env.isBlank()) {
            Path explicit = Path.of(env).toAbsolutePath().normalize();
            return !requireExistingDirectory || Files.isDirectory(explicit) ? explicit : null;
        }
        try {
            if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) {
                return null;
            }
            Path cwd = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
            Path properties = cwd.resolve("server.properties");
            if (!Files.isRegularFile(properties)) {
                return null;
            }
            Properties values = new Properties();
            try (var in = Files.newInputStream(properties)) {
                values.load(in);
            }
            String name = values.getProperty("level-name", "world").trim();
            if (name.isEmpty() || name.contains("..")) {
                return null;
            }
            Path world = cwd.resolve(name).normalize();
            if (!world.startsWith(cwd) || (requireExistingDirectory && !Files.isDirectory(world))) {
                return null;
            }
            return world;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static void fillChunk(ChunkAccess chunk, WorldGenRegion region) {
        LoadedTerrainGenerator current = loaded;
        if (current == null) {
            throw new IllegalStateException("GeneratorLab terrain runtime is not active");
        }
        int chunkX = chunk.getPos().getMinBlockX() / 16;
        int chunkZ = chunk.getPos().getMinBlockZ() / 16;
        int minY = chunk.getMinY();
        int maxY = minY + chunk.getHeight();
        TerrainChunk input = new TerrainChunk(chunkX, chunkZ, minY, maxY, region.getSeed());
        TerrainBuffer buffer = TerrainBuffer.fill(input, current.compiled().generator());
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = minY; y < maxY; y++) {
                    String state = buffer.blockAt(x, y, z);
                    if (state == null || TerrainBuffer.AIR.equals(state)) {
                        continue;
                    }
                    LevelChunkSection section = chunk.getSection((y - minY) >> 4);
                    if (section == null) {
                        throw new IllegalStateException("missing chunk section at y=" + y);
                    }
                    section.setBlockState(x, y & 15, z, state(state));
                }
            }
        }
        for (LevelChunkSection section : chunk.getSections()) {
            if (section != null) {
                section.recalcBlockCounts();
            }
        }
        Heightmap.primeHeightmaps(chunk, ChunkStatus.FINAL_HEIGHTMAPS);
        System.out.println("[GeneratorLab] " + VERSION + " chunk=" + chunkX + "," + chunkZ
                + " seed=" + input.seed() + " blocks=" + buffer.nonAirCount()
                + " writes=" + buffer.writes() + " id=" + current.document().id());
        System.out.flush();
    }

    private static BlockState state(String raw) {
        BlockState existing = STATES.get(raw);
        if (existing != null) {
            return existing;
        }
        String normalized = TerrainBlockState.parse(raw);
        try {
            BlockState parsed = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, normalized, false)
                    .blockState();
            STATES.put(raw, parsed);
            return parsed;
        } catch (CommandSyntaxException | RuntimeException e) {
            throw new IllegalStateException("invalid Minecraft block state from terrain generator: " + raw, e);
        }
    }
}
