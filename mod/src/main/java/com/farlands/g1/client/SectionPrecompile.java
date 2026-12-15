package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Client-level telemetry and bounded lookahead for terrain compilation. */
public final class SectionPrecompile {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED =
            com.farlands.g1.util.FarConfig.PerformanceOption.SECTION_PRECOMPILE.enabled();
    private static final int REPORT_FRAMES = 20;
    private static final int SCAN_TICKS = 20;
    private static final int MARK_LIMIT = 32;
    private static final int BORDER = 3 * 16;
    private static final Comparator<Candidate> PRIORITY = Comparator.comparingInt(Candidate::rank)
            .thenComparingDouble(Candidate::distanceSquared);

    private final BlockPos.MutableBlockPos block = new BlockPos.MutableBlockPos();
    private int ticks;
    private int frames;
    private int maximum;
    private long total;

    public SectionPrecompile() {
        LOGGER.info("[Precompile] section-precompile-v1 enabled={}", ENABLED);
    }

    public void tick() {
        if (ENABLED && ticks < SCAN_TICKS) ticks++;
    }

    public ObjectArrayList<RenderSection> extract(Minecraft minecraft, ClientLevel level, ViewArea view,
            SectionUpdateTracker tracker, Frustum frustum, ObjectArrayList<RenderSection> visible) {
        if (view == null || frustum == null) return visible;
        var center = view.getCameraSectionPos();
        if (center.x() == Integer.MIN_VALUE) return visible;
        var player = minecraft.player;
        boolean scan = ticks == SCAN_TICKS && player != null;
        if (scan) ticks = 0;
        int queue = scan ? RingAuto.compileQueueSize(minecraft) : -1;
        // Leave headroom for newly visible work when the dispatcher already has a backlog.
        int budget = queue >= 0 ? Math.max(0, MARK_LIMIT - queue) : 0;
        var candidates = budget > 0 ? new CandidateScan(budget, visible, frustum) : null;

        int radius = view.getViewDistance();
        int bottom = Math.max(view.minSectionY(), level.getMinSectionY());
        int top = Math.min(view.maxSectionY(), level.getMaxSectionY());
        int count = 0;
        var chunks = level.getChunkSource();
        for (int z = center.z() - radius; z <= center.z() + radius; z++) {
            for (int x = center.x() - radius; x <= center.x() + radius; x++) {
                int blockX = SectionPos.sectionToBlockCoord(x);
                int blockZ = SectionPos.sectionToBlockCoord(z);
                var column = new AABB(blockX, SectionPos.sectionToBlockCoord(bottom), blockZ,
                        blockX + 16, SectionPos.sectionToBlockCoord(top + 1), blockZ + 16);
                boolean inView = frustum.isVisible(column);
                boolean nearView = false;
                if (candidates != null) {
                    int dx = x - player.chunkPosition().x();
                    int dz = z - player.chunkPosition().z();
                    nearView = dx * dx + dz * dz <= radius * radius && frustum.isVisible(column.inflate(BORDER));
                }
                if (!inView && !nearView) continue;
                var chunk = chunks.getChunk(x, z, false);
                if (chunk == null) continue;
                int surface = nearView && chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)
                        ? SectionPos.blockToSectionCoord(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8))
                        : Integer.MIN_VALUE;
                var sections = chunk.getSections();
                for (int y = bottom; y <= top; y++) {
                    if (sections[level.getSectionIndexFromSectionY(y)].hasOnlyAir()) continue;
                    var render = view.getRenderSectionAt(block.set(blockX, SectionPos.sectionToBlockCoord(y), blockZ));
                    long key = SectionPos.asLong(x, y, z);
                    if (render == null || render.getSectionNode() != key
                            || render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED) continue;
                    var bounds = render.getBoundingBox();
                    if (inView && frustum.isVisible(bounds)) {
                        count++;
                    } else if (nearView && frustum.isVisible(bounds.inflate(BORDER))) {
                        candidates.consider(level, tracker, frustum, render, key, bounds, y == surface);
                    }
                }
            }
        }
        report(count);
        if (!scan) return visible;

        int marked = 0;
        ObjectArrayList<RenderSection> updates = visible;
        if (candidates != null && !candidates.best.isEmpty()) {
            var selected = new ObjectArrayList<>(candidates.best);
            selected.sort(PRIORITY);
            for (var candidate : selected) {
                var render = candidate.section();
                if (render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED
                        || ClientRenderShift.hasPendingCompile(render)) continue;
                long key = render.getSectionNode();
                minecraft.levelExtractor.setSectionDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
                if (updates == visible) {
                    // Only terrain update extraction sees this list. Drawing and occlusion keep the vanilla list.
                    updates = new ObjectArrayList<>(visible.size() + selected.size());
                    updates.addAll(visible);
                }
                updates.add(render);
                marked++;
            }
        }
        LOGGER.info("[Precompile] marked={} skipped={} queue={}", marked,
                candidates == null ? 0 : candidates.considered - marked, queue);
        return updates;
    }

    private void report(int count) {
        maximum = Math.max(maximum, count);
        total += count;
        if (++frames == REPORT_FRAMES) {
            LOGGER.info("[Precompile] frames={} visibleMeshlessMax={} avg={}", frames, maximum, (double) total / frames);
            frames = maximum = 0;
            total = 0;
        }
    }

    private record Candidate(RenderSection section, int rank, double distanceSquared) {}

    private static final class CandidateScan {
        private final int budget;
        private final Set<RenderSection> visible;
        private final Vec3 cameraPosition;
        private final PriorityQueue<Candidate> best;
        private int considered;

        private CandidateScan(int budget, ObjectArrayList<RenderSection> visible, Frustum frustum) {
            this.budget = budget;
            this.visible = new HashSet<>(visible);
            this.cameraPosition = new Vec3(frustum.getCamX(), frustum.getCamY(), frustum.getCamZ());
            this.best = new PriorityQueue<>(budget, PRIORITY.reversed());
        }

        private void consider(ClientLevel level, SectionUpdateTracker tracker, Frustum frustum,
                RenderSection render, long key, AABB bounds, boolean surface) {
            considered++;
            if (visible.contains(render) || ClientRenderShift.hasPendingCompile(render)) return;
            var dirty = tracker.getDirtyState(key);
            if (dirty == null || dirty.getSectionNode() != key || !tracker.hasAllNeighbors(level, key)) return;

            // Prefer surface meshes close to the edge, where the terrain silhouette changes first.
            int rank = frustum.isVisible(bounds.inflate(16)) ? 0 : frustum.isVisible(bounds.inflate(32)) ? 1 : 2;
            if (!surface) rank += 3;
            var candidate = new Candidate(render, rank, bounds.distanceToSqr(cameraPosition));
            if (best.size() == budget) {
                if (PRIORITY.compare(candidate, best.element()) >= 0) return;
                best.remove();
            }
            best.add(candidate);
        }
    }
}
