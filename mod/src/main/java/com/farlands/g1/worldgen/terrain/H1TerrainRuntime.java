package com.farlands.g1.worldgen.terrain;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.api.terrain.SpawnPoint;
import com.generatorlab.api.terrain.TerrainWorld;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainLibrary;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.generatorlab.core.terrain.TerrainWorldSwitches;
import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.worldgen.generatorlab.GeneratorLibrary;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

/**
 * M3 H1 terrain block writer. World binding/snapshot use the same
 * TerrainWorldStore format as the standalone runtime; H1 zero-frame only.
 */
public final class H1TerrainRuntime {
    public static final String VERSION = "generatorlab-h1-terrain-v1";
    public static final String ENV_WORLD_DIR = "GENERATORLAB_H1_TERRAIN_WORLD_DIR";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static volatile LoadedTerrainGenerator loaded;
    private static volatile Path boundWorld;
    private static volatile TerrainPack activePack;
    private static volatile Map<String, Boolean> runtimeSwitches = Map.of();

    private H1TerrainRuntime() {
    }

    public static Path locateWorldDir() {
        // Client registry previews do not belong to a world. Use the actual storage
        // access at integrated-server handoff, never an ambient "next world".
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return null;
        String explicit = System.getenv(ENV_WORLD_DIR);
        if (explicit != null && !explicit.isBlank()) {
            return Path.of(explicit).toAbsolutePath().normalize();
        }
        try {
            Path cwd = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
            Path props = cwd.resolve("server.properties");
            if (!Files.isRegularFile(props)) return null;
            Properties values = new Properties();
            try (var in = Files.newInputStream(props)) { values.load(in); }
            String name = values.getProperty("level-name", "world").trim();
            if (name.isEmpty() || name.contains("..")) return null;
            Path world = cwd.resolve(name).normalize();
            return world.startsWith(cwd) && Files.isDirectory(world) ? world : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static synchronized void deactivate() {
        loaded = null;
        activePack = null;
        boundWorld = null;
        runtimeSwitches = Map.of();
    }

    public static synchronized void activate(Path worldDir) {
        try {
            Path world = worldDir.toAbsolutePath().normalize();
            TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
            TerrainPack snapshot = TerrainPack.read(world.resolve(TerrainWorldStore.SNAPSHOT));
            if (!snapshot.id().equals(binding.id()) || !snapshot.hash().equals(binding.terrainHash())
                    || !snapshot.bundleHash().equals(binding.bundleHash())
                    || !snapshot.documentHash().equals(binding.documentHash())) {
                throw new IllegalStateException("H1 terrain snapshot does not match binding: " + world);
            }
            loaded = snapshot.bundle();
            activePack = snapshot;
            boundWorld = world;
            runtimeSwitches = TerrainWorldSwitches.read(world);
            System.out.println("[GeneratorLab] " + VERSION + " bound-world id=" + binding.id()
                    + " terrainHash=" + binding.terrainHash() + " world=" + world);
            System.out.flush();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("H1 terrain activation failed", e);
        }
    }

    /** Dedicated selection accepts a level.dat stub but skips generated or bound worlds. */
    public static boolean installFromWorldProperties(Path worldDir) {
        return installFromWorldProperties(worldDir, false);
    }

    /** Only the new-world screen can vouch for packs copied from its temporary folder. */
    public static boolean installForCreation(Path worldDir) {
        return installFromWorldProperties(worldDir, true);
    }

    private static synchronized boolean installFromWorldProperties(Path worldDir, boolean creating) {
        try {
            Path world = worldDir.toAbsolutePath().normalize();
            if (Files.exists(world.resolve(TerrainWorldStore.BINDING), LinkOption.NOFOLLOW_LINKS)
                    || hasWorldData(world) || (!creating && hasDataPacks(world))) {
                if (creating) throw new IllegalStateException("Cannot create terrain over existing world data: " + world);
                return false;
            }
            Path file = world.resolve("farlands.properties");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return false;
            Properties values = new Properties();
            try (var in = Files.newInputStream(file)) { values.load(in); }
            String selection = values.getProperty("terrain", "").trim();
            if (selection.isEmpty()) return false;
            String noise = values.getProperty("noise", "").trim();
            if (noise.startsWith("lab:")) {
                throw new IllegalStateException("farlands.properties cannot select both terrain and a GeneratorLab density noise");
            }
            int at = selection.lastIndexOf('@');
            if (at <= 0 || at == selection.length() - 1) {
                throw new IllegalStateException("terrain must be <id>@<64-hex full hash>, got " + selection);
            }
            String id = selection.substring(0, at);
            String hash = selection.substring(at + 1);
            if (!ID.matcher(id).matches() || !HASH.matcher(hash).matches()) {
                throw new IllegalStateException("terrain must be <id>@<64-hex full hash>, got " + selection);
            }
            TerrainPack pack = TerrainLibrary.find(GeneratorLibrary.root(), id, hash);
            TerrainWorldStore.install(world, pack.directory());
            System.out.println("[GeneratorLab] " + VERSION + " selected terrain=" + id + "@" + hash
                    + " for new world=" + world);
            System.out.flush();
            return true;
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalStateException state) throw state;
            throw new IllegalStateException("H1 terrain config selection failed", e);
        }
    }

    private static boolean hasWorldData(Path world) {
        return Files.exists(world.resolve("region"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(world.resolve("dimensions"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(world.resolve("generatorlab"), LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean hasDataPacks(Path world) {
        Path datapacks = world.resolve("datapacks");
        if (!Files.isDirectory(datapacks, LinkOption.NOFOLLOW_LINKS)) return false;
        try (var entries = Files.list(datapacks)) {
            return entries.findAny().isPresent();
        } catch (IOException e) {
            return true;
        }
    }

    public static boolean isBoundTo(Path worldDir) {
        return loaded != null && boundWorld != null
                && boundWorld.equals(worldDir.toAbsolutePath().normalize());
    }

    public static boolean isActiveFor(ResourceKey<Level> dimension) {
        return loaded != null && dimension == Level.OVERWORLD;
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
        if (current == null || world == null) throw new IllegalStateException("no active H1 terrain world");
        if (!TerrainWorldSwitches.KEYS.contains(key)) throw new IllegalArgumentException("unknown terrain switch: " + key);
        Map<String, Boolean> next = new java.util.LinkedHashMap<>(runtimeSwitches);
        if (value == null) next.remove(key); else next.put(key, value);
        TerrainWorldSwitches.write(world, next);
        runtimeSwitches = Map.copyOf(next);
        return TerrainWorldSwitches.effective(current, runtimeSwitches, key);
    }

    /** M5a: apply an optional generator-provided safe overworld spawn. */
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
        if (!overworld.getBlockState(feet.below()).isSolidRender()
                || !overworld.getBlockState(feet).isAir()
                || !overworld.getBlockState(feet.above()).isAir()) {
            System.out.println("[GeneratorLab] terrain spawn rejected unsafe point " + point.x() + ","
                    + point.y() + "," + point.z() + "; keeping vanilla spawn");
            System.out.flush();
            return;
        }
        server.getWorldData().overworldData().setSpawn(LevelData.RespawnData.of(Level.OVERWORLD,
                feet, 0.0f, 0.0F));
        System.out.println("[GeneratorLab] "+ VERSION + " terrain spawn applied " + point.x() + ","
                + point.y() + "," + point.z());
        System.out.flush();
    }

    public static void fillChunk(ChunkAccess chunk, WorldGenRegion region) {
        fillChunk(chunk, region.getSeed());
    }

    static void fillChunk(ChunkAccess chunk, long seed) {
        LoadedTerrainGenerator current = loaded;
        if (current == null) throw new IllegalStateException("H1 terrain runtime is not active");
        if (!FarRandom.frame().isIdentity()) {
            throw new IllegalStateException("H1 terrain packs require the zero world frame; wide/moving frame is not supported");
        }
        int chunkX = chunk.getPos().getMinBlockX() / 16;
        int chunkZ = chunk.getPos().getMinBlockZ() / 16;
        int minY = chunk.getMinY();
        int maxY = minY + chunk.getHeight();
        TerrainChunk input = new TerrainChunk(chunkX, chunkZ, minY, maxY, seed);
        TerrainBuffer buffer = TerrainBuffer.fill(input, current.compiled().generator());
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = minY; y < maxY; y++) {
                    String state = buffer.blockAt(x, y, z);
                    if (state == null || TerrainBuffer.AIR.equals(state)) continue;
                    LevelChunkSection section = chunk.getSection((y - minY) >> 4);
                    if (section == null) throw new IllegalStateException("missing chunk section at y=" + y);
                    section.setBlockState(x, y & 15, z, state(state));
                }
            }
        }
        for (LevelChunkSection section : chunk.getSections()) {
            if (section != null) section.recalcBlockCounts();
        }
        Heightmap.primeHeightmaps(chunk, ChunkStatus.FINAL_HEIGHTMAPS);
        System.out.println("[GeneratorLab] " + VERSION + " chunk=" + chunkX + "," + chunkZ
                + " blocks=" + buffer.nonAirCount() + " id=" + current.document().id());
        System.out.flush();
    }

    private static BlockState state(String raw) {
        BlockState existing = STATES.get(raw);
        if (existing != null) return existing;
        String normalized = TerrainBlockState.parse(raw);
        try {
            BlockState parsed = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, normalized, false).blockState();
            STATES.put(raw, parsed);
            return parsed;
        } catch (CommandSyntaxException | RuntimeException e) {
            throw new IllegalStateException("invalid H1 terrain block state: " + raw, e);
        }
    }
}
