package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.slf4j.Logger;

/** Repairs missed dirty marks using the current client render window. */
public final class MeshAudit {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SCAN_INTERVAL = 10;
    private static final int REPORT_SCANS = 5;
    private static final int MARK_LIMIT = 64;
    private static final int LEAK_THRESHOLD = 32;
    private static final int LEAK_SCANS = 3;

    private final BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
    private final long[] samples = new long[5];
    private LocalPlayer player;
    private double x;
    private double y;
    private double z;
    private ViewArea window;
    private long epoch;
    private int ticks;
    private int scans;
    private int cursor;
    private boolean moved;
    private int reportScanned;
    private int reportMarked;
    private int highMarkScans;
    private boolean leakReported;

    public void tick(Minecraft minecraft, long currentEpoch) {
        var currentPlayer = minecraft.player;
        var view = minecraft.levelRenderer.viewArea();
        if (player != currentPlayer || window != view || epoch != currentEpoch) {
            player = currentPlayer;
            window = view;
            epoch = currentEpoch;
            ticks = scans = cursor = reportScanned = reportMarked = highMarkScans = 0;
            moved = leakReported = false;
            if (player != null) {
                x = player.getX();
                y = player.getY();
                z = player.getZ();
            }
        }
        if (player == null || view == null) return;
        moved |= x != player.getX() || y != player.getY() || z != player.getZ();
        x = player.getX();
        y = player.getY();
        z = player.getZ();
        if (++ticks < SCAN_INTERVAL) return;
        ticks = 0;

        var center = view.getCameraSectionPos();
        var tracker = RingDump.tracker(minecraft);
        if (center.x() == Integer.MIN_VALUE || tracker == null) return;
        scan(minecraft, view, center, tracker);
        if (++scans < REPORT_SCANS) return;
        if (moved || reportMarked != 0) {
            LOGGER.info("[MeshAudit] scanned={} marked={} queue={} epoch={}",
                    reportScanned, reportMarked, RingAuto.compileQueueSize(minecraft), epoch);
        }
        scans = reportMarked = 0;
        moved = false;
    }

    private void scan(Minecraft minecraft, ViewArea view, SectionPos center, SectionUpdateTracker tracker) {
        var level = minecraft.level;
        var chunks = level.getChunkSource();
        int radius = view.getViewDistance();
        int width = radius * 2 + 1;
        int bottom = Math.max(view.minSectionY(), level.getMinSectionY());
        int top = Math.min(view.minSectionY() + view.sectionCount(), level.getMaxSectionY() + 1);
        int height = top - bottom;
        if (height <= 0) return;
        int windowSize = width * width * height;
        int scanned = 0;
        int marked = 0;

        // Resume where the mark budget ran out. Each column lookup covers all remaining Y slots there.
        for (int remaining = windowSize; remaining > 0 && marked < MARK_LIMIT; ) {
            int column = cursor / height;
            int offset = cursor % height;
            int chunkX = center.x() - radius + column % width;
            int chunkZ = center.z() - radius + column / width;
            int count = Math.min(height - offset, remaining);
            var chunk = chunks.getChunk(chunkX, chunkZ, false);
            int visited = 0;
            if (chunk == null) {
                visited = count;
            } else {
                var sections = chunk.getSections();
                for (; visited < count && marked < MARK_LIMIT; visited++) {
                    int sectionY = bottom + offset + visited;
                    scanned++;
                    if (sections[level.getSectionIndexFromSectionY(sectionY)].hasOnlyAir()) continue;

                    long key = SectionPos.asLong(chunkX, sectionY, chunkZ);
                    var dirty = tracker.getDirtyState(key);
                    if (dirty == null || dirty.getSectionNode() != key || dirty.isDirty()) continue;
                    var render = view.getRenderSectionAt(block.set(SectionPos.sectionToBlockCoord(chunkX),
                            SectionPos.sectionToBlockCoord(sectionY), SectionPos.sectionToBlockCoord(chunkZ)));
                    if (render == null || render.getSectionNode() != key
                            || render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED
                            || ClientRenderShift.hasPendingCompile(render)
                            || render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED) continue;

                    minecraft.levelExtractor.setSectionDirty(chunkX, sectionY, chunkZ);
                    if (!leakReported && marked < samples.length) samples[marked] = key;
                    marked++;
                }
            }
            remaining -= visited;
            cursor += visited;
            if (cursor == windowSize) cursor = 0;
        }

        // Keep the latest hit, or the latest scan when the entire report interval had no hits.
        if (marked != 0 || reportMarked == 0) {
            reportScanned = scanned;
            reportMarked = marked;
        }
        if (leakReported) return;
        highMarkScans = marked > LEAK_THRESHOLD ? highMarkScans + 1 : 0;
        if (highMarkScans == LEAK_SCANS) {
            leakReported = true;
            StringBuilder sample = new StringBuilder();
            for (long key : samples) {
                if (!sample.isEmpty()) sample.append(", ");
                sample.append('(').append(SectionPos.x(key)).append(',').append(SectionPos.y(key))
                        .append(',').append(SectionPos.z(key))
                        .append("){loaded=true,onlyAir=false,mesh=UNCOMPILED,pending=false,dirty=false}");
            }
            LOGGER.info("[MeshAudit] leak epoch={} sample=[{}]", epoch, sample);
        }
    }
}
