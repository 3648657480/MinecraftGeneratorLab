package com.farlands.g1.worldgen.terrain;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * M3 dedicated H1 terrain block writer. World binding/snapshot use the same
 * TerrainWorldStore format as the standalone runtime; H1 zero-frame only.
 */
public final class H1TerrainRuntime {
    public static final String VERSION = "generatorlab-h1-terrain-v1";
    public static final String ENV_WORLD_DIR = "GENERATORLAB_H1_TERRAIN_WORLD_DIR";
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static volatile LoadedTerrainGenerator loaded;
    private static volatile Path boundWorld;

    private H1TerrainRuntime() {
    }

    public static Path locateWorldDir() {
        String explicit = System.getenv(ENV_WORLD_DIR);
        if (explicit != null && !explicit.isBlank()) {
            return Path.of(explicit).toAbsolutePath().normalize();
        }
        try {
            if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return null;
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
            boundWorld = world;
            System.out.println("[GeneratorLab] " + VERSION + " bound-world id=" + binding.id()
                    + " terrainHash=" + binding.terrainHash() + " world=" + world);
            System.out.flush();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("H1 terrain activation failed", e);
        }
    }

    public static boolean isBoundTo(Path worldDir) {
        return loaded != null && boundWorld != null
                && boundWorld.equals(worldDir.toAbsolutePath().normalize());
    }

    public static boolean isActiveFor(net.minecraft.resources.ResourceKey<Level> dimension) {
        return loaded != null && dimension == Level.OVERWORLD;
    }

    public static void fillChunk(ChunkAccess chunk, WorldGenRegion region) {
        LoadedTerrainGenerator current = loaded;
        if (current == null) throw new IllegalStateException("H1 terrain runtime is not active");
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
