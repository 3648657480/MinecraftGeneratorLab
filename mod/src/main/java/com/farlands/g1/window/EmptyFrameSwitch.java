package com.farlands.g1.window;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;

/** Destination-frame publication after vanilla has saved and unloaded every old column. */
public final class EmptyFrameSwitch {
    private EmptyFrameSwitch() {}

    /** Called after the ticket and chunk maps drain, while entity sections still belong to the old frame. */
    static int queueRemainingEntityUnloads(ServerLevel level) {
        var manager = (PersistentEntitySectionManager<?>) FrameSwitchGate.field(level, "entityManager");
        var sections = (EntitySectionStorage<?>) FrameSwitchGate.field(manager, "sectionStorage");
        var queued = (LongSet) FrameSwitchGate.field(manager, "chunksToUnload");
        int added = 0;
        for (long column : sections.getAllChunksWithExistingSections()) {
            if (!queued.contains(column)) {
                // Hidden columns can have entities without ever receiving a chunk-status transition.
                manager.updateChunkStatus(ChunkPos.unpack(column), Visibility.HIDDEN);
                added++;
            }
        }
        return added;
    }

    public static boolean ready(ServerLevel level, StringBuilder reason) {
        Object chunks = level.getChunkSource().chunkMap;
        Object tickets = FrameSwitchGate.field(chunks, "ticketStorage");
        if (!((Map<?, ?>) FrameSwitchGate.field(tickets, "tickets")).isEmpty()) {
            reason.append("tickets");
            return false;
        }
        for (String field : List.of("updatingChunkMap", "visibleChunkMap", "pendingUnloads", "entityMap")) {
            if (!((Map<?, ?>) FrameSwitchGate.field(chunks, field)).isEmpty()) {
                reason.append(field);
                return false;
            }
        }
        Object manager = FrameSwitchGate.field(level, "entityManager");
        Object sections = FrameSwitchGate.field(manager, "sectionStorage");
        if (!((Map<?, ?>) FrameSwitchGate.field(sections, "sections")).isEmpty()) {
            reason.append("entitySections");
            return false;
        }
        Object poi = FrameSwitchGate.field(chunks, "poiManager");
        if (!((Collection<?>) FrameSwitchGate.field(poi, "dirtyChunks")).isEmpty()) {
            reason.append("dirtyPoi");
            return false;
        }
        if (!FrameSwitchGate.isQuietForEmptyFrame(level, reason)) return false;
        if (!FrameSwitchGate.isLightQuiet(level)) {
            reason.append("light");
            return false;
        }
        return true;
    }

    public static void commit(ServerLevel level, FrameCoordinates destination) {
        var reason = new StringBuilder();
        if (!ready(level, reason)) throw new IllegalStateException("old frame is still active: " + reason);
        var undo = new ArrayDeque<Runnable>();
        try {
            Object chunks = level.getChunkSource().chunkMap;
            clear(chunks, "chunkTypeCache", undo);
            clear(chunks, "nextChunkSaveTime", undo);
            clear(chunks, "chunksToEagerlySave", undo);
            Object cache = level.getChunkSource();
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(cache, "lastChunk"), null);
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(cache, "lastChunkStatus"), null);
            java.util.Arrays.fill((long[]) FrameSwitchGate.field(cache, "lastChunkPos"), net.minecraft.world.level.ChunkPos.INVALID_CHUNK_POS);
            Object manager = FrameSwitchGate.field(level, "entityManager");
            clear(level, "blockEvents", undo);
            clear(level, "blockEventsToReschedule", undo);
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(level.getPathTypeCache(), "pathTypes"), null);
            clear(manager, "chunkVisibility", undo);
            clear(manager, "chunkLoadStatuses", undo);
            Object poi = FrameSwitchGate.field(chunks, "poiManager");
            synchronized (FrameSwitchGate.field(poi, "loadLock")) {
                clear(poi, "pendingLoads", undo);
            }
            clear(poi, "storage", undo);
            clear(poi, "loadedChunks", undo);
            Field inherited = SectionStorage.class.getDeclaredField("loadedChunks");
            inherited.setAccessible(true);
            clearValue(inherited.get(poi), undo);
            Object tracker = FrameSwitchGate.field(poi, "distanceTracker");
            clear(tracker, "levels", undo);
            clearGraph(tracker, undo);
            Object light = level.getChunkSource().getLightEngine();
            for (String name : List.of("blockEngine", "skyEngine")) {
                Object engine = FrameSwitchGate.field(light, name);
                if (engine == null) continue;
                Object storage = FrameSwitchGate.field(engine, "storage");
                for (String field : List.of("sectionStates", "queuedSections", "columnsWithSources",
                        "columnsToRetainQueuedDataFor", "changedSections", "sectionsAffectedByLightUpdates", "toRemove")) {
                    clear(storage, field, undo);
                }
                for (String field : List.of("updatingSectionData", "visibleSectionData")) {
                    Object data = FrameSwitchGate.field(storage, field);
                    clear(data, "map", undo);
                    if (name.equals("skyEngine")) clear(data, "topSections", undo);
                    data.getClass().getMethod("clearCache").invoke(data);
                }
                java.util.Arrays.fill((long[]) FrameSwitchGate.field(engine, "lastChunkPos"), net.minecraft.world.level.ChunkPos.INVALID_CHUNK_POS);
                java.util.Arrays.fill((Object[]) FrameSwitchGate.field(engine, "lastChunk"), null);
            }
            ((FarTeleport.Access) level).farlands$publishTeleportFrame(destination);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            while (!undo.isEmpty()) undo.pop().run();
            throw new IllegalStateException("Cannot publish empty destination frame", failure);
        }
    }

    private static void clearGraph(Object graph, Deque<Runnable> undo) {
        clear(graph, "computedLevels", undo);
        for (Object queue : (Object[]) FrameSwitchGate.field(FrameSwitchGate.field(graph, "priorityQueue"), "queues")) {
            clearValue(queue, undo);
        }
    }

    private static void clear(Object owner, String field, Deque<Runnable> undo) {
        clearValue(FrameSwitchGate.field(owner, field), undo);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void clearValue(Object value, Deque<Runnable> undo) {
        if (value instanceof Map map) {
            Map snapshot = new java.util.LinkedHashMap(map);
            undo.push(() -> { map.clear(); map.putAll(snapshot); });
            map.clear();
        } else if (value instanceof Collection collection) {
            List snapshot = new ArrayList(collection);
            undo.push(() -> { collection.clear(); collection.addAll(snapshot); });
            collection.clear();
        } else {
            throw new IllegalStateException("Not a spatial index: " + value.getClass());
        }
    }
}
