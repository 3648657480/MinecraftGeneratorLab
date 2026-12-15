package com.farlands.g1.window;

import com.farlands.g1.worldgen.GlobalWorldGenExecutors;
import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.AbstractConsecutiveExecutor;

/**
 * Read-only checks that must pass before the runtime frame may switch.
 *
 * <p>Nothing here mutates state. If any check fails the caller must defer the
 * switch to a later tick instead of migrating a half-quiet level.</p>
 */
public final class FrameSwitchGate {

    public interface LightUpdates {
        boolean farlands$hasPendingLightUpdates();
    }

    private FrameSwitchGate() {
    }

    /** Result of the gate: true means the level is quiet enough to switch. */
    public static boolean isQuiet(ServerLevel level, StringBuilder reason) {
        return isQuiet(level, reason, true);
    }

    static boolean isQuietForEmptyFrame(ServerLevel level, StringBuilder reason) {
        // The storage mixins capture absolute addresses and snapshot coordinates at submission.
        return isQuiet(level, reason, false);
    }

    private static boolean isQuiet(ServerLevel level, StringBuilder reason, boolean waitForWrites) {
        Object chunkMap = level.getChunkSource().chunkMap;
        if (hasWork(chunkMap, "pendingUnloads")) {
            reason.append("pendingUnloads");
            return false;
        }
        if (hasWork(chunkMap, "unloadQueue")) {
            reason.append("unloadQueue");
            return false;
        }
        if (hasWork(chunkMap, "pendingGenerationTasks")) {
            reason.append("genTasks");
            return false;
        }
        if (waitForWrites && longField(chunkMap, "activeChunkWrites") > 0L) {
            reason.append("writes");
            return false;
        }
        var dispatcher = (ChunkTaskDispatcher) field(chunkMap, "worldgenTaskDispatcher");
        // The last poll can be running with an empty queue before it registers a pool batch.
        Object genExecutor = GlobalWorldGenExecutors.ENABLED ? field(dispatcher, "dispatcher") : null;
        if ((genExecutor != null && !executorIdle(genExecutor)) || dispatcher.hasWork()
                || (genExecutor != null && !executorIdle(genExecutor))) {
            reason.append("genTasks");
            return false;
        }
        // Ticket dispatcher Runnables capture column keys and cannot be rekeyed.
        var tickets = (ChunkTaskDispatcher) field(field(chunkMap, "distanceManager"), "ticketDispatcher");
        Object ticketExecutor = field(tickets, "dispatcher");
        if (!executorIdle(ticketExecutor) || tickets.hasWork()
                || hasWork(tickets, "chunkPositionsInExecution") || !executorIdle(ticketExecutor)) {
            reason.append("ticketDispatcher");
            return false;
        }
        Object poi = field(chunkMap, "poiManager");
        synchronized (field(poi, "loadLock")) {
            if (hasPoiReadInFlight(poi)) {
                reason.append("poi");
                return false;
            }
        }
        for (String name : new String[]{"updatingChunkMap", "visibleChunkMap"}) {
            for (Object value : ((Map<?, ?>) field(chunkMap, name)).values()) {
                ChunkHolder holder = (ChunkHolder) value;
                if (!holderQuiet(holder)) {
                    reason.append("holderWork");
                    return false;
                }
            }
        }
        Object manager = field(level, "entityManager");
        // Completed loads still in the inbox carry positions and a column in the old frame.
        if (hasWork(manager, "loadingInbox")
                || ((Map<?, ?>) field(manager, "chunkLoadStatuses")).values().stream()
                        .anyMatch(status -> ((Enum<?>) status).name().equals("PENDING"))) {
            reason.append("entityLoads");
            return false;
        }
        for (ServerPlayer player : level.players()) {
            if (player.isChangingDimension()) {
                reason.append("other-entity:player/dimensionChange");
                return false;
            }
            if (FrameSwitch.isTeleportPending(player)) {
                reason.append("teleport");
                return false;
            }
        }
        return true;
    }

    static boolean hasPoiReadInFlight(Object poi) {
        return ((Map<?, ?>) field(poi, "pendingLoads")).values().stream()
                .anyMatch(value -> !((CompletableFuture<?>) value).isDone());
    }

    public static boolean isLightQuiet(ServerLevel level) {
        var light = level.getChunkSource().getLightEngine();
        var dispatcher = (ChunkTaskDispatcher) field(light, "taskDispatcher");
        Object dispatchExecutor = field(dispatcher, "dispatcher");
        // A running executor can have an empty queue while executing its last task.
        return executorIdle(dispatchExecutor) && !dispatcher.hasWork()
                && executorIdle(field(light, "consecutiveExecutor")) && executorIdle(dispatchExecutor)
                && !((AtomicBoolean) field(light, "scheduled")).get()
                && !hasWork(light, "lightTasks") && !light.hasLightWork()
                && !((LightUpdates) level.getChunkSource()).farlands$hasPendingLightUpdates();
    }

    private static boolean executorIdle(Object executor) {
        var state = (AtomicReference<?>) field(executor, "status");
        return ((Enum<?>) state.get()).name().equals("SLEEPING")
                && ((AbstractConsecutiveExecutor<?>) executor).size() == 0;
    }

    static Set<ChunkAccess> chunks(ChunkHolder holder) {
        Set<ChunkAccess> chunks = new LinkedHashSet<>();
        var futures = (AtomicReferenceArray<?>) field(holder, "futures");
        for (int index = 0; index < futures.length(); index++) {
            var future = (CompletableFuture<?>) futures.get(index);
            if (future != null && future.getNow(null) instanceof ChunkResult<?> result
                    && result.orElse(null) instanceof ChunkAccess chunk) {
                chunks.add(chunk);
                if (chunk instanceof ImposterProtoChunk wrapper) {
                    chunks.add(wrapper.getWrapped());
                }
            }
        }
        return chunks;
    }

    private static boolean holderQuiet(ChunkHolder holder) {
        if (((AtomicReference<?>) field(holder, "task")).get() != null
                || longField(holder, "generationRefCount") != 0L
                || !holder.getSaveSyncFuture().isDone() || !holder.getSendSyncFuture().isDone()) {
            return false;
        }
        var generationSave = (CompletableFuture<?>) field(holder, "generationSaveSyncFuture");
        if (generationSave != null && !generationSave.isDone()) {
            return false;
        }
        var futures = (AtomicReferenceArray<?>) field(holder, "futures");
        for (int index = 0; index < futures.length(); index++) {
            var future = (CompletableFuture<?>) futures.get(index);
            if (future != null && (!future.isDone() || future.isCompletedExceptionally())) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasWork(Object owner, String fieldName) {
        Object value = field(owner, fieldName);
        if (value instanceof Map<?, ?> map) {
            return !map.isEmpty();
        }
        if (value instanceof java.util.Collection<?> collection) {
            return !collection.isEmpty();
        }
        return value != null;
    }

    private static long longField(Object owner, String fieldName) {
        Object value = field(owner, fieldName);
        return ((Number) value).longValue();
    }

    static Object field(Object owner, String name) {
        try {
            return findField(owner, name).get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read frame field " + name, e);
        }
    }

    static Field findField(Object owner, String name) {
        return FrameFields.access(owner.getClass(), name).field();
    }
}
