package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/** Read-only column survey in the current render window. */
public final class RingDump {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LIMIT = 24;
    private static final int COLUMN_CENTER = 8;
    private static final Field TRACKER =
            ClientFrameSwitch.field(LevelExtractor.class, "sectionUpdateTracker");

    private record Column(int x, int z, LevelChunk chunk, double distanceSquared) {}

    private RingDump() {}

    public static void capture(Minecraft minecraft) {
        var survey = scan(minecraft, true);
        if (survey != null) {
            LOGGER.info("[RingDump] survey surface={} noMesh={} darkMesh={} okMesh={}",
                    survey.surface, survey.noMesh, survey.darkMesh, survey.okMesh);
        }
    }

    static Survey scan(Minecraft minecraft, boolean detail) {
        var player = minecraft.player;
        var level = minecraft.level;
        var view = minecraft.levelRenderer.viewArea();
        if (player == null || level == null || view == null) return null;

        var center = view.getCameraSectionPos();
        if (center.x() == Integer.MIN_VALUE) return null;
        int radius = view.getViewDistance();
        double edgeDistance = Math.max(0, radius - 2) * 16.0;
        double edgeDistanceSquared = edgeDistance * edgeDistance;
        var survey = new Survey(level, view);
        var columns = detail ? new ArrayList<Column>() : null;
        var chunks = level.getChunkSource();
        int serverX = 0;
        int serverZ = 0;
        int serverRadius = 0;
        if (!detail) {
            var storage = ClientFrameSwitch.read(chunks, "storage");
            serverX = (int) ClientFrameSwitch.read(storage, "viewCenterX");
            serverZ = (int) ClientFrameSwitch.read(storage, "viewCenterZ");
            serverRadius = (int) ClientFrameSwitch.read(player.connection, "serverChunkRadius");
            survey.clientChunks = chunks.getLoadedChunksCount();
        }
        double playerX = player.getX();
        double playerZ = player.getZ();
        for (int dz = -radius; dz <= radius; dz++) {
            int z = center.z() + dz;
            double deltaZ = z * 16.0 + COLUMN_CENTER - playerZ;
            for (int dx = -radius; dx <= radius; dx++) {
                int x = center.x() + dx;
                double deltaX = x * 16.0 + COLUMN_CENTER - playerX;
                double distanceSquared = deltaX * deltaX + deltaZ * deltaZ;
                if (!detail && !ChunkTrackingView.isInViewDistance(serverX, serverZ, serverRadius, x, z)) continue;
                var chunk = chunks.getChunk(x, z, false);
                if (chunk == null) {
                    if (!detail) survey.noChunk++;
                    continue;
                }
                if (!chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) continue;
                if (detail) {
                    columns.add(new Column(x, z, chunk, distanceSquared));
                } else {
                    survey.sample(x, z, chunk, true, false);
                }
            }
        }
        if (!detail) return survey;

        columns.sort(Comparator.comparingDouble(Column::distanceSquared).reversed());
        var frame = ((ClientFrameLevel) level).farlands$frame();
        var origin = frame.origin();
        String playerPos = xyz(absoluteBlock(playerX, origin.x()), player.getY(),
                absoluteBlock(playerZ, origin.z()));
        var tracker = tracker(minecraft);
        int logged = 0;
        LOGGER.info("[RingDump] begin probe=ring-dump-v2 epoch={} player={} origin={} viewDistance={}",
                frame.epoch(), playerPos, xyz(origin.x(), origin.y(), origin.z()), radius);
        for (var column : columns) {
            boolean logColumn = logged < LIMIT;
            boolean atEdge = column.distanceSquared() >= edgeDistanceSquared;
            if (!logColumn && !atEdge) break;
            if (!survey.sample(column.x(), column.z(), column.chunk(), atEdge, logColumn)) continue;
            if (logColumn) {
                int sectionY = SectionPos.blockToSectionCoord(survey.surfaceY);
                var dirtyState = tracker == null ? null : tracker.getDirtyState(
                        SectionPos.asLong(column.x(), sectionY, column.z()));
                boolean dirty = (dirtyState != null && dirtyState.isDirty())
                        || (survey.render != null && ClientRenderShift.hasPendingCompile(survey.render));
                var x = origin.x().add(BigInteger.valueOf(column.x()));
                var z = origin.z().add(BigInteger.valueOf(column.z()));
                LOGGER.info("[RingDump] column=({},{}) surfaceY={} section={} hasMesh={} inView={} sky={} block={} dirty={}",
                        x, z, survey.surfaceY, xyz(x, sectionY, z), survey.hasMesh, survey.inView,
                        survey.sky, survey.blockLight, dirty);
                logged++;
            }
        }
        return survey;
    }

    static final class Survey {
        private final ClientLevel level;
        private final ViewArea view;
        private final BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
        private RenderSection render;
        private int surfaceY;
        private boolean hasMesh;
        private boolean inView;
        private int sky;
        private int blockLight;
        int surface;
        int noChunk;
        int noMesh;
        int meshlessInView;
        int darkMesh;
        int okMesh;
        int clientChunks;

        private Survey(ClientLevel level, ViewArea view) {
            this.level = level;
            this.view = view;
        }

        private boolean sample(int x, int z, LevelChunk chunk, boolean atEdge, boolean detail) {
            surfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, COLUMN_CENTER, COLUMN_CENTER);
            if (surfaceY < level.getMinY()) return false; // This block column is all air.
            block.set(SectionPos.sectionToBlockCoord(x, COLUMN_CENTER), surfaceY,
                    SectionPos.sectionToBlockCoord(z, COLUMN_CENTER));
            render = view.getRenderSectionAt(block);
            inView = render != null && render.getSectionNode() == SectionPos.asLong(block);
            hasMesh = inView && render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED;

            // Read the light incident on the top face, above the potentially opaque surface block.
            block.setY(surfaceY + 1);
            sky = detail || hasMesh ? level.getBrightness(LightLayer.SKY, block) : 0;
            blockLight = detail || (hasMesh && sky == 0) ? level.getBrightness(LightLayer.BLOCK, block) : 0;
            if (atEdge) {
                surface++;
                if (!hasMesh) {
                    noMesh++;
                    if (inView) meshlessInView++;
                } else if (sky > 0) {
                    okMesh++;
                } else if (blockLight == 0) {
                    darkMesh++;
                }
            }
            return true;
        }
    }

    static SectionUpdateTracker tracker(Minecraft minecraft) {
        try {
            return (SectionUpdateTracker) TRACKER.get(minecraft.levelExtractor);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read section dirty tracker", failure);
        }
    }

    private static String absoluteBlock(double local, BigInteger sectionOrigin) {
        return BigDecimal.valueOf(local).add(new BigDecimal(sectionOrigin.shiftLeft(4))).toPlainString();
    }

    private static String xyz(Object x, Object y, Object z) {
        return "(" + x + "," + y + "," + z + ")";
    }
}
