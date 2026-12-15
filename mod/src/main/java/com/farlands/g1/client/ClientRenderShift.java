package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import com.farlands.g1.window.FrameFields;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection.SectionTask;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class ClientRenderShift {
    public static final boolean ENABLED = ClientFrameSwitch.APPLY
            && Boolean.parseBoolean(System.getProperty("farlands.frame.renderShift", "true"));

    public interface Workers {
        ReentrantReadWriteLock farlands$frameGate();
    }

    private static final Field SECTION_NODE = ClientFrameSwitch.field(RenderSection.class, "sectionNode");
    private static final Field BOUNDS = ClientFrameSwitch.field(RenderSection.class, "bb");
    private static final Field COMPILE = ClientFrameSwitch.field(RenderSection.class, "lastCompileTask");
    private static final Field RESORT = ClientFrameSwitch.field(RenderSection.class, "lastResortTransparencyTask");
    private static final Field DIRTY_NODE = ClientFrameSwitch.field(SectionUpdateTracker.SectionDirtyState.class, "sectionNode");
    private static final Field RING_NODES = ClientFrameSwitch.field(RotatingSectionStorage.class, "nodes");
    private static final Field RING_VALUE = ClientFrameSwitch.field(RING_NODES.getType().getComponentType(), "value");
    private static final Field RING_CENTER = ClientFrameSwitch.field(RotatingSectionStorage.class, "centerSectionPos");
    private static final Field TASK_COMPLETED = ClientFrameSwitch.field(SectionTask.class, "isCompleted");
    private static final Field TASK_CANCELLED = ClientFrameSwitch.field(SectionTask.class, "isCancelled");

    private ClientRenderShift() {}

    static boolean inGame(Minecraft minecraft) {
        if (minecraft.level == null) {
            return false;
        }
        var screen = minecraft.gui.screen();
        var overlay = minecraft.gui.overlay();
        return (screen == null || !loadingView(screen.getClass()))
                && (overlay == null || !loadingView(overlay.getClass()));
    }

    private static boolean loadingView(Class<?> view) {
        for (Class<?> type = view; type != null; type = type.getSuperclass()) {
            String name = type.getSimpleName();
            if (name.endsWith("LoadingScreen") || name.endsWith("ProgressScreen")
                    || name.endsWith("LoadingOverlay") || name.endsWith("CreateWorldScreen")
                    || name.equals("ConnectScreen") || name.equals("ReceivingLevelScreen")
                    || name.equals("GenericMessageScreen") || name.equals("SavingLevelScreen")) {
                return true;
            }
        }
        return false;
    }

    static List<ChunkPos> rekey(Minecraft minecraft, long epoch, int dx, int dz, ChunkRekey operation)
            throws ReflectiveOperationException {
        long start = System.nanoTime();
        var renderer = minecraft.levelRenderer;
        var view = renderer.viewArea();
        var dispatcher = renderer.sectionRenderDispatcher();
        var tracker = (SectionUpdateTracker) read(minecraft.levelExtractor, "sectionUpdateTracker");
        long bx = -16L * dx;
        long bz = -16L * dz;
        if (view == null || dispatcher == null || tracker == null
                || !canShift(view.getCameraSectionPos(), view.getViewDistance(), dx, dz)
                || !canShift((RotatingSectionStorage<?>) read(tracker, "storage"), dx, dz)
                || bx != (int) bx || bz != (int) bz) {
            var dropped = operation.run();
            reset(minecraft, epoch);
            return dropped;
        }

        var graph = renderer.sectionOcclusionGraph();
        var lock = ((Workers) dispatcher).farlands$frameGate().writeLock();
        lock.lock();
        int recreated = 0;
        int reDirtied = 0;
        int keptCompiled = 0;
        ShiftAudit audit;
        List<ChunkPos> dropped;
        try {
            awaitGraph(graph);
            var renderRing = (RotatingSectionStorage<?>) read(view, "sections");
            var dirtyRing = (RotatingSectionStorage<?>) read(tracker, "storage");
            // Drain and rekey with every worker paused and old-frame dirty marks still addressable.
            long rekeyStart = System.nanoTime();
            dropped = operation.run();
            start += System.nanoTime() - rekeyStart;
            for (var value : allValues(dirtyRing)) {
                var dirty = (SectionUpdateTracker.SectionDirtyState) value;
                DIRTY_NODE.setLong(dirty, sectionKey(dirty.getSectionNode(), dx, dz));
            }
            rotate(dirtyRing, dx, dz);

            var droppedKeys = new LongOpenHashSet();
            for (var pos : dropped) {
                droppedKeys.add(ChunkPos.pack(pos.x() - dx, pos.z() - dz));
            }
            var resort = new ArrayList<RenderSection>();
            for (var value : allValues(renderRing)) {
                var section = (RenderSection) value;
                long key = sectionKey(section.getSectionNode(), dx, dz);
                boolean lostColumn = droppedKeys.contains(ChunkPos.fromSectionNode(key));
                boolean recompile = false;
                boolean reSort = false;
                if (lostColumn) {
                    section.reset();
                    recreated++;
                } else {
                    if (section.getSectionMesh() != CompiledSectionMesh.UNCOMPILED) {
                        keptCompiled++;
                    }
                    // The installed mesh and completed compile belong to this same world section.
                    // Pending tasks may still hold an old-frame region or camera position.
                    recompile = cancelPending(section, COMPILE);
                    reSort = cancelPending(section, RESORT);
                }
                var origin = (BlockPos.MutableBlockPos) section.getRenderOrigin();
                origin.set(Math.toIntExact(origin.getX() + bx), origin.getY(), Math.toIntExact(origin.getZ() + bz));
                BOUNDS.set(section, section.getBoundingBox().move(bx, 0, bz));
                SECTION_NODE.setLong(section, key);
                if (recompile || lostColumn) {
                    tracker.setDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key), false);
                    reDirtied++;
                }
                if (reSort) {
                    resort.add(section);
                }
            }
            // clearCompileQueue cancels every current entry, so inspect pending flags first.
            dispatcher.clearCompileQueue();
            rotate(renderRing, dx, dz);
            try {
                shiftGraph(graph, dx, dz, (int) bx, (int) bz, droppedKeys);
            } catch (GraphFieldWriteFailure failure) {
                // The coordinate caches have already shifted. Rebuild visibility over the
                // existing ViewArea instead of releasing its meshes and dispatcher.
                graph.waitAndReset(view);
                ((AtomicBoolean) read(graph, "needsFrustumUpdate")).set(true);
            }
            var lastSort = (BlockPos) read(renderer, "lastTranslucentSortBlockPos");
            if (lastSort != null) {
                write(renderer, "lastTranslucentSortBlockPos", lastSort.offset((int) bx, 0, (int) bz));
            }
            var camera = minecraft.gameRenderer.mainCamera();
            var captured = camera.getCapturedFrustum();
            if (captured != null) {
                captured.prepare(captured.getCamX() + bx, captured.getCamY(), captured.getCamZ() + bz);
            }
            var cameraPosition = (AtomicReference<?>) read(dispatcher, "cameraPosition");
            dispatcher.setCameraPosition(((net.minecraft.world.phys.Vec3) cameraPosition.get()).add(bx, 0, bz));
            resort.forEach(RenderSection::resortTransparency);
            audit = audit(renderRing);
        } finally {
            lock.unlock();
        }
        log(minecraft, epoch, view.size(), view.size() - recreated, recreated, 0, reDirtied, keptCompiled, start);
        audit.log(epoch);
        return dropped;
    }

    static void reset(Minecraft minecraft, long epoch) {
        long start = System.nanoTime();
        var renderer = minecraft.levelRenderer;
        int dropped = renderer.viewArea() == null ? 0 : renderer.viewArea().size();
        renderer.resetLevelRenderData();
        minecraft.levelExtractor.allChanged();
        if (minecraft.level != null) {
            ((ClientFrameLevel) minecraft.level).farlands$lightMeshDirty().clear();
        }
        log(minecraft, epoch, dropped, 0, 0, dropped, 0, 0, start);
    }

    @FunctionalInterface
    interface ChunkRekey {
        List<ChunkPos> run() throws ReflectiveOperationException;
    }

    private static List<RotatingSectionStorage.Value> allValues(RotatingSectionStorage<?> ring) {
        var values = new ArrayList<RotatingSectionStorage.Value>(ring.size());
        // 26.3's iterator stops at length - 1. forEach visits the entire backing array.
        ring.forEach(values::add);
        return values;
    }

    private record ShiftAudit(int sections, int mismatched, int outside, int nullSlots) {
        void log(long epoch) {
            LogUtils.getLogger().info("[ShiftAudit] sections={} mismatched={} outside={} nullSlots={} epoch={}",
                    sections, mismatched, outside, nullSlots, epoch);
        }
    }

    private static ShiftAudit audit(RotatingSectionStorage<?> ring) throws IllegalAccessException {
        var nodes = (Object[]) RING_NODES.get(ring);
        var center = ring.centerSectionPos();
        int radius = ring.radius();
        int width = 2 * radius + 1;
        int height = ring.height();
        int minX = center.x() - radius;
        int minZ = center.z() - radius;
        int mismatched = 0;
        int outside = 0;
        int nullSlots = 0;
        for (int i = 0; i < nodes.length; i++) {
            var node = nodes[i];
            var section = node == null ? null : (RenderSection) RING_VALUE.get(node);
            if (section == null) {
                nullSlots++;
                continue;
            }
            // Storage index is (wrapped Z * height + Y offset) * width + wrapped X.
            int x = minX + Math.floorMod(i % width - minX, width);
            int y = ring.minY() + i / width % height;
            int z = minZ + Math.floorMod(i / width / height - minZ, width);
            long expected = SectionPos.asLong(x, y, z);
            long actual = section.getSectionNode();
            if (actual != expected || SectionPos.asLong(section.getRenderOrigin()) != expected) {
                mismatched++;
            }
            if (SectionPos.x(actual) < minX || SectionPos.x(actual) > center.x() + radius
                    || SectionPos.y(actual) < ring.minY() || SectionPos.y(actual) > ring.maxY()
                    || SectionPos.z(actual) < minZ || SectionPos.z(actual) > center.z() + radius) {
                outside++;
            }
        }
        return new ShiftAudit(nodes.length - nullSlots, mismatched, outside, nullSlots);
    }

    private static boolean canShift(RotatingSectionStorage<?> ring, int dx, int dz) {
        return canShift(ring.centerSectionPos(), ring.radius(), dx, dz);
    }

    private static boolean canShift(SectionPos center, int radius, int dx, int dz) {
        if (center.x() == Integer.MIN_VALUE) {
            return false;
        }
        long x = (long) center.x() - dx;
        long z = (long) center.z() - dz;
        return fitsSectionKey(x - radius, z - radius) && fitsSectionKey(x + radius, z + radius);
    }

    private static boolean fitsSectionKey(long x, long z) {
        if (x != (int) x || z != (int) z) {
            return false;
        }
        long key = SectionPos.asLong((int) x, 0, (int) z);
        return SectionPos.x(key) == x && SectionPos.z(key) == z;
    }

    private static void rotate(RotatingSectionStorage<?> ring, int dx, int dz) throws IllegalAccessException {
        var nodes = (Object[]) RING_NODES.get(ring);
        var old = nodes.clone();
        int width = 2 * ring.radius() + 1;
        int height = ring.height();
        int xOffset = Math.floorMod(dx, width);
        int zOffset = Math.floorMod(dz, width);
        for (int z = 0; z < width; z++) {
            int targetZ = Math.floorMod(z - zOffset, width);
            for (int y = 0; y < height; y++) {
                int sourceRow = (z * height + y) * width;
                int targetRow = (targetZ * height + y) * width;
                for (int x = 0; x < width; x++) {
                    nodes[targetRow + Math.floorMod(x - xOffset, width)] = old[sourceRow + x];
                }
            }
        }
        var center = ring.centerSectionPos();
        RING_CENTER.set(ring, SectionPos.of(center.x() - dx, center.y(), center.z() - dz));
    }

    private static void awaitGraph(SectionOcclusionGraph graph) throws ReflectiveOperationException {
        var future = (Future<?>) read(graph, "fullUpdateTask");
        if (future != null) {
            try {
                future.get();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted waiting for the occlusion graph", interrupted);
            } catch (java.util.concurrent.ExecutionException failed) {
                throw new IllegalStateException("Occlusion graph update failed", failed.getCause());
            }
            write(graph, "fullUpdateTask", null);
        }
    }

    private static void shiftGraph(SectionOcclusionGraph graph, int dx, int dz, int bx, int bz,
                                   LongOpenHashSet dropped) throws IllegalAccessException {
        var empty = (LongOpenHashSet) read(graph, "emptySections");
        var loaded = (LongOpenHashSet) read(graph, "loadedChunks");
        long[] oldEmpty = empty.toLongArray();
        long[] oldLoaded = loaded.toLongArray();
        empty.clear();
        loaded.clear();
        for (long key : oldEmpty) {
            long shifted = sectionKey(key, dx, dz);
            if (!dropped.contains(ChunkPos.fromSectionNode(shifted))) {
                empty.add(shifted);
            }
        }
        for (long key : oldLoaded) {
            long shifted = chunkKey(key, dx, dz);
            if (!dropped.contains(shifted)) {
                loaded.add(shifted);
            }
        }

        var state = ((AtomicReference<?>) read(graph, "currentGraph")).get();
        if (state != null) {
            var storage = read(state, "storage");
            @SuppressWarnings("unchecked")
            var waiting = (Long2ObjectMap<LongList>) read(storage, "sectionsWaitingForChunkLoads");
            var oldWaiting = new Long2ObjectOpenHashMap<>(waiting);
            waiting.clear();
            for (var entry : oldWaiting.long2ObjectEntrySet()) {
                var sections = entry.getValue();
                for (int i = 0; i < sections.size(); i++) {
                    sections.set(i, sectionKey(sections.getLong(i), dx, dz));
                }
                waiting.put(chunkKey(entry.getLongKey(), dx, dz), sections);
            }

            var tree = read(storage, "sectionTree");
            var camera = (BlockPos) read(tree, "cameraSectionCenter");
            writeGraphField(tree, "cameraSectionCenter", camera.offset(bx, 0, bz));
            var root = read(tree, "root");
            shiftBranch(root, root.getClass(), bx, bz);
        }

        write(graph, "prevCamX", (double) read(graph, "prevCamX") + bx / 8.0);
        write(graph, "prevCamZ", (double) read(graph, "prevCamZ") + bz / 8.0);
        ((AtomicBoolean) read(graph, "needsFrustumUpdate")).set(true);
        if (!dropped.isEmpty()) {
            // Dropped columns change topology. Let vanilla refresh visibility with the shifted graph still installed.
            graph.invalidate();
        }
    }

    private static void shiftBranch(Object branch, Class<?> branchClass, int bx, int bz)
            throws IllegalAccessException {
        ((BoundingBox) read(branch, "boundingBox")).move(bx, 0, bz);
        writeGraphField(branch, "bbCenterX", (int) read(branch, "bbCenterX") + bx);
        writeGraphField(branch, "bbCenterZ", (int) read(branch, "bbCenterZ") + bz);
        for (Object child : (Object[]) read(branch, "nodes")) {
            if (branchClass.isInstance(child)) {
                shiftBranch(child, branchClass, bx, bz);
            }
        }
    }

    static boolean hasPendingCompile(RenderSection section) {
        try {
            return pending(COMPILE.get(section));
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read render section compile task", failure);
        }
    }

    private static boolean cancelPending(RenderSection section, Field field) throws IllegalAccessException {
        var task = (SectionTask) field.get(section);
        if (!pending(task)) return false;
        task.cancel();
        field.set(section, null);
        return true;
    }

    private static boolean pending(Object task) throws IllegalAccessException {
        return task != null && !((AtomicBoolean) TASK_COMPLETED.get(task)).get()
                && !((AtomicBoolean) TASK_CANCELLED.get(task)).get();
    }

    private static long sectionKey(long key, int dx, int dz) {
        return SectionPos.asLong(SectionPos.x(key) - dx, SectionPos.y(key), SectionPos.z(key) - dz);
    }

    private static long chunkKey(long key, int dx, int dz) {
        var pos = ChunkPos.unpack(key);
        return ChunkPos.pack(pos.x() - dx, pos.z() - dz);
    }

    private static Object read(Object owner, String name) throws IllegalAccessException {
        return ClientFrameSwitch.field(owner.getClass(), name).get(owner);
    }

    private static void write(Object owner, String name, Object value) throws IllegalAccessException {
        ClientFrameSwitch.field(owner.getClass(), name).set(owner, value);
    }

    private static final class GraphFieldWriteFailure extends RuntimeException {
        GraphFieldWriteFailure(Exception cause) {
            super(cause);
        }
    }

    private static void writeGraphField(Object owner, String name, Object value) {
        var field = FrameFields.findField(owner.getClass(), name);
        try {
            FrameFields.writeField(owner, field, value);
        } catch (IllegalAccessException | RuntimeException failure) {
            FrameFields.logSkip(field);
            throw new GraphFieldWriteFailure(failure);
        }
    }

    private static void log(Minecraft minecraft, long epoch, int sections, int kept, int recreated, int dropped,
                            int reDirtied, int keptCompiled, long start) {
        LogUtils.getLogger().info("[Frame] render shift epoch={} sections={} rebuilt={} ms={}",
                epoch, sections - dropped, reDirtied + dropped, (System.nanoTime() - start) / 1_000_000);
        if (minecraft.level instanceof ClientFrameLevel frame) {
            frame.farlands$ringAuto().frameSwitched(epoch, sections, kept, recreated, dropped, reDirtied, keptCompiled);
        }
    }
}
