package com.generatorlab.standalone;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainBundle;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
 * M1 developer-only block-level terrain runtime. Selection is an environment
 * variable pointing to a pre-staged terrain-pack directory; M2 replaces this
 * with normal creation/config selection, world binding and snapshots.
 */
public final class StandaloneTerrainRuntime {
    public static final String VERSION = "generatorlab-terrain-v1";
    public static final String ENV_ROOT = "GENERATORLAB_M1_TERRAIN_PACK_ROOT";
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static volatile LoadedTerrainGenerator loaded;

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
