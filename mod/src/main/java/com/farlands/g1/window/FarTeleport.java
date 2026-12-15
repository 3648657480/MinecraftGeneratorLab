package com.farlands.g1.window;

import com.farlands.g1.util.FarConfig;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** One bounded, server-thread destination-frame request. Owns the empty-frame transition and its timing. */
public final class FarTeleport {
    private static final Map<Entity, FrameCoordinates> STAGED = new ConcurrentHashMap<>();

    public static boolean isStaged(Entity entity) {
        return STAGED.containsKey(entity);
    }

    public static void requireActive(Entity entity) throws CommandSyntaxException {
        if (isStaged(entity)) {
            throw new SimpleCommandExceptionType(
                    Component.literal("This entity already has a far teleport in progress")).create();
        }
    }

    public static FrameCoordinates playerSaveFrame(ServerPlayer player) {
        return STAGED.getOrDefault(player, FrameCoordinates.of(player.level()));
    }

    /** Checks standing clearance after the destination columns have loaded. */
    public static double clearLandingY(ServerLevel level, ServerPlayer player, Vec3 target) {
        var box = player.getDimensions(Pose.STANDING).makeBoundingBox(target);
        if (!level.getBlockCollisions(player, box).iterator().hasNext()) {
            return target.y;
        }
        int firstY = Math.max(level.getMinY(), Mth.floor(target.y) + 1);
        if (level.dimension() == Level.OVERWORLD && FarConfig.cwgNoise()) {
            // A standing-sized cave below a CWG cliff can still trap a gliding player.
            for (int x = Mth.floor(box.minX); x <= Mth.floor(Math.nextDown(box.maxX)); x++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(Math.nextDown(box.maxZ)); z++) {
                    firstY = Math.max(firstY, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
                }
            }
        }
        for (int y = firstY; y <= level.getMaxY() + 1; y++) {
            if (!level.getBlockCollisions(player, box.move(0, y - target.y, 0)).iterator().hasNext()) {
                LogUtils.getLogger().info("[Frame] tp-player-clearance-v1 requestedY={} landingY={}", target.y, y);
                return y;
            }
        }
        return target.y;
    }

    public interface Access {
        void farlands$requestTeleport(FarTeleport request) throws CommandSyntaxException;
        void farlands$publishTeleportFrame(FrameCoordinates frame);
        boolean farlands$deferEagerSaves();
        FarTeleport farlands$unloadingTeleport();
    }

    public interface DestinationReads {
        void farlands$prefetchDestination(FrameCoordinates frame, ChunkPos center);
        void farlands$discardDestinationReads();
    }

    public interface PlayerTiming {
        void farlands$observeTeleport(FarTeleport request);
        void farlands$targetChunkSent(ServerLevel level, ChunkPos chunk);
    }

    @FunctionalInterface
    public interface Completion {
        void run() throws CommandSyntaxException;
    }

    private static final boolean DEFER_EAGER_SAVES =
            Boolean.parseBoolean(System.getProperty("farlands.tp.deferEagerSaves", "true"));
    private static final int MAX_TICKS = 2400;
    private static final long MAX_NANOS = 120_000_000_000L;
    private static final int DESTINATION_RADIUS = 1;
    private static final TicketType HOLD = new TicketType(TicketType.NO_TIMEOUT,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);
    private static final TicketType DESTINATION_READY = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
    private final CommandSourceStack source;
    private final Entity entity;
    private final ServerLevel level;
    private final FrameCoordinates destination;
    private final Vec3 destinationLocal;
    private final Completion completion;
    private Vec3 original;
    private final ServerLevel originalLevel;
    private final long started;
    private long enqueued;
    private long unloadStart;
    private long frameReady;
    private long destinationReady;
    private long landed;
    private long sent;
    private int dirty;
    private int skipped;
    private long saveNanos;
    private final AtomicInteger pendingWrites = new AtomicInteger();
    private final AtomicInteger failedWrites = new AtomicInteger();
    private boolean saveWarningScheduled;
    private boolean timingFinished;
    private final ChunkPos targetColumn;
    private final int startedTick;
    private final ChunkWriteTiming.Sample initialWrites;
    private final Long2ObjectOpenHashMap<List<Ticket>> suspended = new Long2ObjectOpenHashMap<>();
    private final Map<String, Integer> gateWaitTicks = new LinkedHashMap<>();
    private int gateChecksBlocked;
    private boolean staged;
    private boolean detached;
    private String reason = "gate";
    private final Ticket hold = new Ticket(HOLD, 31);
    private final ChunkPos originalColumn;
    private boolean published;

    public FarTeleport(CommandSourceStack source, Entity entity, ServerLevel level,
            FrameCoordinates destination, Vec3 destinationLocal, long started, Completion completion) {
        this.source = source;
        this.entity = entity;
        this.level = level;
        this.destination = destination;
        this.destinationLocal = destinationLocal;
        this.completion = completion;
        this.started = started;
        targetColumn = ChunkPos.containing(BlockPos.containing(destinationLocal));
        original = entity.position();
        originalLevel = (ServerLevel) entity.level();
        originalColumn = entity.chunkPosition();
        startedTick = level.getServer().getTickCount();
        initialWrites = writeTiming().sample();
    }

    private boolean loggedEagerSaveYield;

    public boolean deferEagerSaves() {
        if (!DEFER_EAGER_SAVES || staged || level != originalLevel || !level.getServer().isSingleplayer()
                || level.getServer().isPublished()
                || System.nanoTime() - started >= 5_000_000_000L
                || level.players().size() != 1 || level.players().getFirst() != entity
                || !(entity instanceof ServerPlayer player) || !level.getServer().isSingleplayerOwner(player.nameAndId())) {
            return false;
        }
        if (!loggedEagerSaveYield) {
            loggedEagerSaveYield = true;
            LogUtils.getLogger().info("[Frame] tp-eager-save-yield-v1 maxMs=5000");
        }
        return true;
    }

    public void retainSource() {
        originalLevel.getChunkSource().addTicket(hold, originalColumn);
        enqueued = System.nanoTime();
    }

    public boolean isUnloading() {
        return staged && !published;
    }

    public void recordSave(boolean submitted, long elapsed) {
        if (submitted) dirty++;
        else skipped++;
        saveNanos += elapsed;
    }

    public void trackWrite(FrameCoordinates.AbsoluteChunk column, CompletableFuture<Void> write) {
        var pending = pendingWrites;
        pending.incrementAndGet();
        if (!saveWarningScheduled) {
            saveWarningScheduled = true;
            var origin = FrameCoordinates.of(level).sectionOrigin();
            CompletableFuture.delayedExecutor(30, TimeUnit.SECONDS).execute(() -> {
                int count = pending.get();
                if (count != 0) LogUtils.getLogger().warn("[Tp68] old-frame saves pending after 30s origin={} count={}",
                        origin, count);
            });
        }
        write.whenComplete((unused, failure) -> {
            if (failure != null) {
                failedWrites.incrementAndGet();
                LogUtils.getLogger().error("[Tp68] old-frame save failed absolute={}", column, failure);
            }
            pending.decrementAndGet();
        });
    }

    private void reportSaves() {
        LogUtils.getLogger().info("[Tp68] save dirty={} skipped={} ms={} pending={}",
                dirty, skipped, saveNanos / 1_000_000.0, pendingWrites.get());
    }

    public void targetChunkSent(ServerLevel sentLevel, ChunkPos column) {
        if (sent == 0 && sentLevel == level && column.equals(targetColumn)) sent = System.nanoTime();
    }

    public boolean observeMovement(Vec3 before, ServerPlayer player) {
        if (sent == 0 || player.level() != level || player.position().equals(before)) return false;
        finishTiming(System.nanoTime(), true);
        return true;
    }

    public void abandonTiming() {
        finishTiming(0, false);
    }

    public boolean expireTiming() {
        if (System.nanoTime() - started < MAX_NANOS) return false;
        finishTiming(0, false);
        return true;
    }

    private double elapsed(long timestamp) {
        return timestamp == 0 ? -1 : (timestamp - started) / 1_000_000.0;
    }

    private void finishTiming(long firstMove, boolean ok) {
        if (timingFinished) return;
        timingFinished = true;
        LogUtils.getLogger().info("[Tp68] enqueue={} unloadStart={} frameReady={} ready={} landed={} sent={} firstMove={} total={} ok={}",
                elapsed(enqueued), elapsed(unloadStart), elapsed(frameReady), elapsed(destinationReady), elapsed(landed),
                elapsed(sent), elapsed(firstMove),
                elapsed(System.nanoTime()), ok);
    }

    public void cancel(String detail) {
        reject(detail);
    }

    /** Called once per level tick; true releases this request, including after rejection. */
    public boolean tick() {
        if (level.getServer().getTickCount() - startedTick >= MAX_TICKS
                || System.nanoTime() - started >= MAX_NANOS) {
            if (staged) {
                var tickets = activeTickets();
                LogUtils.getLogger().warn("[Frame] tp-staged-timeout-v1 ticketColumns={} sample={}",
                        tickets.size(), tickets.entrySet().stream().limit(8)
                                .map(entry -> ChunkPos.unpack(entry.getKey()) + "=" + entry.getValue()).toList());
            }
            return reject("timed out waiting for " + reason);
        }
        try {
            if (!staged) {
                if (entity.isRemoved() || entity.level() != originalLevel) {
                    return reject("entity no longer available");
                }
                if (level.players().stream().anyMatch(player -> player != entity)) {
                    reason = "other players in destination dimension";
                    return false;
                }
                if (entity.isPassenger() || entity.isVehicle()) {
                    return reject("dismount before requesting a far teleport");
                }
                if (entity instanceof ServerPlayer player
                        && (player.isChangingDimension() || FrameSwitch.isTeleportPending(player))) {
                    recordGateBlocker("previous player teleport");
                    return false;
                }
                ChunkPos sourceColumn = entity.chunkPosition();
                if (originalLevel.getChunkSource().getChunkNow(sourceColumn.x(), sourceColumn.z()) == null) {
                    recordGateBlocker("source column");
                    return false;
                }
                // Vanilla may drain old work while tickets are withdrawn. Publication still waits for it.
                TicketStorage storage = tickets();
                if (activeTickets().values().stream().flatMap(List::stream)
                        .anyMatch(ticket -> ticket.getType().persist())) {
                    recordGateBlocker("persistent destination tickets");
                    return false;
                }
                logGate("ready");
                unloadStart = System.nanoTime();
                LogUtils.getLogger().info("[Frame] tp-stage version=tp68-v1 origin={} chunks={} entities={}",
                        FrameCoordinates.of(level).sectionOrigin(), level.getChunkSource().getLoadedChunksCount(),
                        ((Map<?, ?>) FrameSwitchGate.field(level.getChunkSource().chunkMap, "entityMap")).size());
                // Detaching keeps the same object and position available for rollback. No intermediate teleport.
                if (entity.level() == level) {
                    original = entity.position();
                    STAGED.put(entity, FrameCoordinates.of(level));
                    if (entity instanceof ServerPlayer player) {
                        level.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
                    } else {
                        entity.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
                    }
                    detached = true;
                }
                // The player ticket tracker releases its own queued columns as the player leaves.
                storage.removeTicketIf((ticket, key) -> ticket.getType() != TicketType.PLAYER_LOADING, suspended);
                staged = true;
                destinationReads().farlands$prefetchDestination(destination, targetColumn);
                reason = "old-frame unload";
                return false;
            }
            if (!level.players().isEmpty() || (!detached && (entity.isRemoved() || entity.level() != originalLevel))) {
                return reject("destination players or source entity changed during unload");
            }
            var gate = new StringBuilder();
            if (!EmptyFrameSwitch.ready(level, gate)) {
                reason = gate.toString();
                if (reason.equals("entitySections")) {
                    int queued = EmptyFrameSwitch.queueRemainingEntityUnloads(level);
                    if (queued > 0) {
                        LogUtils.getLogger().info("[Frame] tp-entity-unload-v1 queued={} origin={}",
                                queued, FrameCoordinates.of(level).sectionOrigin());
                    }
                }
                if ((level.getServer().getTickCount() - startedTick) % 100 == 0) {
                    Object chunks = level.getChunkSource().chunkMap;
                    var tickets = activeTickets();
                    long visible = ((Map<?, ?>) FrameSwitchGate.field(chunks, "visibleChunkMap")).size();
                    long pending = ((Map<?, ?>) FrameSwitchGate.field(chunks, "pendingUnloads")).size();
                    long entities = ((Map<?, ?>) FrameSwitchGate.field(chunks, "entityMap")).size();
                    LogUtils.getLogger().info("[Frame] tp-wait tickets={} visible={} pendingUnloads={} entities={} gate={} ticks={} ticketSample={}",
                            tickets.size(), visible, pending, entities, reason, level.getServer().getTickCount() - startedTick,
                            tickets.entrySet().stream().limit(8)
                                    .map(entry -> ChunkPos.unpack(entry.getKey()) + "=" + entry.getValue()).toList());
                }
                return false;
            }
            var oldOrigin = FrameCoordinates.of(level).sectionOrigin();
            var dy = destination.sectionOrigin().y().subtract(oldOrigin.y());
            if (dy.signum() != 0) {
                if (failedWrites.get() != 0) return reject("old vertical window save failed");
                if (pendingWrites.get() != 0) {
                    reason = "old vertical window writes";
                    return false;
                }
                LogUtils.getLogger().info("[Frame] vertical-window-v1 originY={} targetOriginY={} dySections={}",
                        oldOrigin.y(), destination.sectionOrigin().y(), dy);
            }
            reportSaves();
            EmptyFrameSwitch.commit(level, destination);
            published = true;
            frameReady = System.nanoTime();
            try {
                loadDestination();
                if (detached) {
                    // Re-register in the new frame only after the destination area is ready.
                    restore(destination, false);
                }
                completion.run();
                landed = System.nanoTime();
                if (entity instanceof ServerPlayer player) {
                    ((PlayerTiming) player.connection).farlands$observeTeleport(this);
                } else {
                    finishTiming(0, true);
                }
            } finally {
                destinationReads().farlands$discardDestinationReads();
                level.getChunkSource().removeTicketWithRadius(DESTINATION_READY, targetColumn, DESTINATION_RADIUS);
            }
            STAGED.remove(entity);
            suspended.clear();
            ((TicketStorage) FrameSwitchGate.field(originalLevel.getChunkSource().chunkMap, "ticketStorage"))
                    .removeTicket(hold, originalColumn);
            return true;
        } catch (CommandSyntaxException | RuntimeException failure) {
            if (published) {
                finishTiming(0, false);
                throw new IllegalStateException("Teleport failed after destination frame publication", failure);
            }
            return reject(failure.getMessage());
        }
    }

    private void loadDestination() {
        var chunks = level.getChunkSource();
        var area = chunks.addTicketAndLoadWithRadius(DESTINATION_READY, targetColumn, DESTINATION_RADIUS);
        var executor = (BlockableEventLoop<?>) FrameSwitchGate.field(chunks, "mainThreadProcessor");
        // The vanilla chunk loop can complete terrain, lighting and destination reads here.
        executor.managedBlock(() -> area.isDone() || System.nanoTime() - started >= MAX_NANOS);
        if (!(area.getNow(null) instanceof ChunkResult<?> result) || !result.isSuccess()) {
            throw new IllegalStateException("Destination area failed to load: " + targetColumn);
        }
        destinationReady = System.nanoTime();
    }

    public void sendMarker(long epoch) {
        if (detached && entity instanceof ServerPlayer player) {
            var origin = destination.sectionOrigin();
            try {
                player.connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(
                    new com.farlands.g1.net.FrameChangePayload(epoch, origin.x().toByteArray(),
                            origin.y().toByteArray(), origin.z().toByteArray())));
            } catch (RuntimeException failure) {
                LogUtils.getLogger().warn("[Frame] tp marker send failed", failure);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, List<Ticket>> activeTickets() {
        return (Map<Long, List<Ticket>>) FrameSwitchGate.field(tickets(), "tickets");
    }

    private TicketStorage tickets() {
        return (TicketStorage) FrameSwitchGate.field(level.getChunkSource().chunkMap, "ticketStorage");
    }

    private void restore(FrameCoordinates frame, boolean rollback) {
        try {
            FrameFields.writeField(entity, FrameFields.access(entity.getClass(), "removalReason"), null);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot restore staged teleport entity", failure);
        }
        if (rollback) {
            entity.setPos(original.x, original.y, original.z);
        } else {
            entity.setPos(destinationLocal.x, destinationLocal.y, destinationLocal.z);
        }
        STAGED.put(entity, frame);
        if (entity instanceof ServerPlayer player) {
            level.addRespawnedPlayer(player);
        } else {
            level.addDuringTeleport(entity);
        }
        detached = false;
    }

    private ChunkWriteTiming writeTiming() {
        return ((ChunkWriteTiming.Access) level.getChunkSource().chunkMap).farlands$chunkWriteTiming();
    }

    private void recordGateBlocker(String blocker) {
        reason = blocker;
        gateWaitTicks.merge(blocker, 1, Integer::sum);
        if (++gateChecksBlocked % 40 == 0) logGate("waiting");
    }

    private void logGate(String outcome) {
        var writes = writeTiming().sample();
        LogUtils.getLogger().info(
                "[Frame] tp-writes-v1 outcome={} submitted={} completed={} pendingAtRequest={} pending={} oldestMs={}",
                outcome, writes.submitted() - initialWrites.submitted(),
                writes.completed() - initialWrites.completed(), initialWrites.pending(), writes.pending(), writes.oldestMs());
        LogUtils.getLogger().info("[Frame] tp-gate-v1 outcome={} waitMs={} firstBlockerTicks={}",
                outcome, (System.nanoTime() - started) / 1_000_000.0, gateWaitTicks);
    }

    private DestinationReads destinationReads() {
        return (DestinationReads) level.getChunkSource().chunkMap;
    }

    private boolean reject(String detail) {
        if (!staged) logGate("rejected");
        if (isUnloading()) {
            destinationReads().farlands$discardDestinationReads();
            reportSaves();
        }
        finishTiming(0, false);
        if (detached) {
            restore(FrameCoordinates.of(level), true);
        }
        STAGED.remove(entity);
        for (var entry : suspended.long2ObjectEntrySet()) {
            for (Ticket ticket : entry.getValue()) {
                if (ticket.getType() != HOLD) tickets().addTicket(entry.getLongKey(), ticket);
            }
        }
        ((TicketStorage) FrameSwitchGate.field(originalLevel.getChunkSource().chunkMap, "ticketStorage"))
                .removeTicket(hold, originalColumn);
        source.sendFailure(Component.literal("Far teleport rejected: " + detail));
        LogUtils.getLogger().warn("[Frame] tp-far rejected reason={} staged={} ms={}",
                detail, staged, (System.nanoTime() - started) / 1_000_000.0);
        return true;
    }
}
