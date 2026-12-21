package com.generatorlab.standalone;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainBundle;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * M1/M2 developer-gated block-level terrain runtime. M1 can load an env pack
 * root; M2 loads a world-local binding + verified snapshot. User-facing
 * selection (M4) still calls the same world binding format.
 */
public final class StandaloneTerrainRuntime {
    public static final String VERSION = "generatorlab-terrain-v1";
    public static final String ENV_ROOT = "GENERATORLAB_M1_TERRAIN_PACK_ROOT";
    public static final String ENV_WORLD_DIR = "GENERATORLAB_M2_WORLD_DIR";
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static volatile LoadedTerrainGenerator loaded;
    private static volatile Path boundWorld;
    private static volatile TerrainWorldStore.Binding binding;

    private StandaloneTerrainRuntime() {
    }

    public static synchronized void initialize() {
        String root = System.getenv(ENV_ROOT);
        if (root == null || root.isBlank()) {
            return;
        }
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
            boundWorld = world;
            binding = bound;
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

    /**
     * Resolve the world directory for the developer gate. The explicit env is
     * used for both environments; on a dedicated server we also read
     * server.properties level-name so a CLI-installed world binding is picked
     * up without an env. Integrated client selection still requires the env
     * until the real UI hook lands.
     */
    public static Path locateWorldDir() {
        String env = System.getenv(ENV_WORLD_DIR);
        if (env != null && !env.isBlank()) {
            return Path.of(env).toAbsolutePath().normalize();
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
            if (!world.startsWith(cwd) || !Files.isDirectory(world)) {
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
