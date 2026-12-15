package com.farlands.g1.client;

import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

/** Session-local, low-detail horizon for terrain the client has already visited. */
public final class RetainedTerrainLod {
    public static final boolean ENABLED = com.farlands.g1.util.TenStackTrial.flag("farlands.perf.retainedTerrainLod");
    private static final int MAX_CACHED_TILES = 512;
    private static final int MAX_RENDERED_TILES = 96;

    public interface Access {
        RetainedTerrainLod farlands$retainedTerrainLod();
    }

    private record Column(BigInteger x, BigInteger z) {}
    private record Tile(BigInteger originY, int[] heights, int[] colors) {}

    private final LinkedHashMap<Column, Tile> tiles = new LinkedHashMap<>();
    private boolean logged;

    public void remember(ClientLevel level, LevelChunk chunk) {
        Address origin = ((ClientFrameLevel) level).farlands$frame().origin();
        var pos = chunk.getPos();
        var column = new Column(origin.x().add(BigInteger.valueOf(pos.x())),
                origin.z().add(BigInteger.valueOf(pos.z())));
        var heights = new int[4];
        var colors = new int[4];
        var sample = new BlockPos.MutableBlockPos();
        for (int index = 0; index < 4; index++) {
            int x = (index / 2) * 8 + 4;
            int z = (index % 2) * 8 + 4;
            int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (y < chunk.getMinY()) continue;
            sample.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z);
            var state = chunk.getBlockState(sample);
            heights[index] = y + 1;
            colors[index] = state.getMapColor(level, sample).calculateARGBColor(MapColor.Brightness.NORMAL);
        }
        tiles.remove(column);
        tiles.put(column, new Tile(origin.y(), heights, colors));
        if (tiles.size() > MAX_CACHED_TILES) tiles.pollFirstEntry();
    }

    public void emit(ClientLevel level, ClientChunkCache cache, Vec3 camera, int viewDistance) {
        Address origin = ((ClientFrameLevel) level).farlands$frame().origin();
        int cameraX = Math.floorDiv((int) Math.floor(camera.x), 16);
        int cameraZ = Math.floorDiv((int) Math.floor(camera.z), 16);
        int rendered = 0;
        for (var entry : tiles.reversed().entrySet()) {
            var deltaX = entry.getKey().x().subtract(origin.x());
            var deltaZ = entry.getKey().z().subtract(origin.z());
            if (deltaX.bitLength() > 27 || deltaZ.bitLength() > 27) continue;
            int x = deltaX.intValue();
            int z = deltaZ.intValue();
            long distance = Math.max(Math.abs((long) x - cameraX), Math.abs((long) z - cameraZ));
            if (distance < viewDistance || distance > viewDistance + 16L) continue;
            var tile = entry.getValue();
            if (!tile.originY().equals(origin.y()) || cache.getChunk(x, z, ChunkStatus.FULL, false) != null) continue;
            for (int index = 0; index < 4; index++) {
                int color = tile.colors()[index];
                if ((color >>> 24) == 0) continue;
                double bx = x * 16.0 + (index / 2) * 8.0;
                double bz = z * 16.0 + (index % 2) * 8.0;
                double y = tile.heights()[index];
                Gizmos.rect(new Vec3(bx, y, bz), new Vec3(bx, y, bz + 8),
                        new Vec3(bx + 8, y, bz + 8), new Vec3(bx + 8, y, bz), GizmoStyle.fill(color));
            }
            if (++rendered >= MAX_RENDERED_TILES) break;
        }
        if (rendered > 0 && !logged) {
            logged = true;
            LogUtils.getLogger().info("[ClientChunks] retained-terrain-lod-v1 tiles={}", rendered);
        }
    }
}
