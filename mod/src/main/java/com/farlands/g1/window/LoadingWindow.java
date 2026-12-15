package com.farlands.g1.window;

import com.farlands.g1.util.FarConfig.PerformanceOption;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;

/** Horizontal prefetch tickets for the integrated server owner, confined to the server thread. */
public final class LoadingWindow {
    public interface DispatcherStats {
        int farlands$parallelBatchCount();
    }

    public interface SendStats {
        void farlands$recordChunkSent(int tick);
        int farlands$chunksSentAt(int tick);
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SAMPLES = 20;
    private static final int LOGIN_RADIUS = 3;
    private static final int COLUMN_LIMIT = PerformanceOption.LOAD_COLUMNS.intValue();
    private static final int TIME_LIMIT_MS = PerformanceOption.LOAD_BUDGET_MS.intValue();
    private static final int MAX_PENDING = Math.max(0, Integer.getInteger("farlands.load.maxPending", 0));
    private static final boolean LOG = Boolean.parseBoolean(System.getProperty("farlands.load.log", "true"));
    private static final TicketType PREFETCH = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);

    /** Loader health from the previous server tick: 1.0 normal, lower when ticks run long. */
    public static volatile double health = 1.0;

    record Budget(int ms, int columns) {}

    private static Budget scaled(Budget budget) {
        double scale = Math.max(0.25, Math.min(1.0, health));
        int ms = (int) Math.max(1L, Math.round(budget.ms() * scale));
        int columns = (int) Math.max(8L, Math.round(budget.columns() * scale));
        return new Budget(Math.min(ms, budget.ms()), Math.min(columns, budget.columns()));
    }

    static Budget budget(double speed, boolean flying, int msLimit, int columnLimit) {
        if (flying || speed > 0.5) {
            return scaled(new Budget(msLimit, columnLimit));
        }
        if (speed < 0.1) {
            return scaled(new Budget(Math.min(3, msLimit), Math.min(32, columnLimit)));
        }
        return new Budget(Math.min(6, msLimit), Math.min(48, columnLimit));
    }

    static ChunkPos center(ChunkPos player, double vx, double vz, int radius) {
        double speed = Math.hypot(vx, vz);
        if (speed == 0) {
            return player;
        }
        double lead = Math.min(speed * 40, radius / 2.0);
        int dx = (int) (lead * (vx / speed));
        int dz = (int) (lead * (vz / speed));
        return Math.hypot(dx, dz) > radius - 2 ? player : new ChunkPos(player.x() + dx, player.z() + dz);
    }

    private final double[] samplesX = new double[SAMPLES];
    private final double[] samplesZ = new double[SAMPLES];
    private final Set<ChunkPos> tickets = new HashSet<>();
    private List<ChunkPos> offsets = List.of();
    private ServerPlayer owner;
    private boolean initialViewReady;
    private ChunkPos center;
    private int radius;
    private int lastTick;
    private int lastTeleport;
    private int sampleIndex;
    private double lastX;
    private double lastZ;
    private double sumX;
    private double sumZ;

    public void tick(ServerLevel level, ServerPlayer player, int windowRadius) {
        int tick = level.getServer().getTickCount();
        int teleport = FrameSwitch.teleportSequence(player);
        boolean reset = owner != player || tick - lastTick != 1 || teleport != lastTeleport
                || player.isChangingDimension() || FrameSwitch.isTeleportPending(player);
        if (reset) {
            Arrays.fill(samplesX, 0);
            Arrays.fill(samplesZ, 0);
            sumX = 0;
            sumZ = 0;
            sampleIndex = 0;
        } else {
            double dx = player.getX() - lastX;
            double dz = player.getZ() - lastZ;
            sumX += dx - samplesX[sampleIndex];
            sumZ += dz - samplesZ[sampleIndex];
            samplesX[sampleIndex] = dx;
            samplesZ[sampleIndex] = dz;
            sampleIndex = (sampleIndex + 1) % SAMPLES;
        }
        if (owner != player) {
            initialViewReady = false;
        }
        owner = player;
        lastTick = tick;
        lastTeleport = teleport;
        lastX = player.getX();
        lastZ = player.getZ();

        if (!initialViewReady && !waitForInitialView(level, player, tick)) {
            return;
        }

        double vx = sumX / SAMPLES;
        double vz = sumZ / SAMPLES;
        double speed = Math.hypot(vx, vz);
        ChunkPos next = center(player.chunkPosition(), vx, vz, windowRadius);
        var chunks = level.getChunkSource();
        if (windowRadius != radius || !next.equals(center)) {
            var entries = tickets.iterator();
            while (entries.hasNext()) {
                ChunkPos pos = entries.next();
                if (Math.hypot((double) pos.x() - next.x(), (double) pos.z() - next.z()) > windowRadius) {
                    chunks.removeTicketWithRadius(PREFETCH, pos, 0);
                    entries.remove();
                }
            }
            center = next;
            if (radius != windowRadius) {
                radius = windowRadius;
                offsets = offsets(radius);
            }
        }

        Budget budget = budget(speed, player.getAbilities().flying || player.isFallFlying(), TIME_LIMIT_MS, COLUMN_LIMIT);
        var vanillaView = player.getChunkTrackingView();
        long start = System.nanoTime();
        int pendingPrefetch = 0;
        if (MAX_PENDING > 0) {
            for (ChunkPos position : tickets) {
                if (chunks.getChunkNow(position.x(), position.z()) == null && ++pendingPrefetch == MAX_PENDING) {
                    break;
                }
            }
        }
        int admission = MAX_PENDING > 0 ? Math.min(budget.columns(), MAX_PENDING - pendingPrefetch) : budget.columns();
        int requested = 0;
        for (ChunkPos offset : offsets) {
            if (requested >= admission || System.nanoTime() - start >= budget.ms() * 1_000_000L) {
                break;
            }
            ChunkPos pos = offset(center, offset);
            if (!vanillaView.contains(pos) && !tickets.contains(pos)
                    && chunks.getChunkNow(pos.x(), pos.z()) == null) {
                chunks.addTicketWithRadius(PREFETCH, pos, 0);
                tickets.add(pos);
                requested++;
            }
        }
        if (LOG && tick % 100 == 0) {
            int pending = 0;
            for (ChunkPos offset : offsets) {
                if (chunks.getChunkNow(center.x() + offset.x(), center.z() + offset.z()) == null) {
                    pending++;
                }
            }
            var dispatcher = (ChunkTaskDispatcher) FrameSwitchGate.field(chunks.chunkMap, "worldgenTaskDispatcher");
            var sends = (SendStats) player.connection.chunkSender;
            LOGGER.info("[Load] speed={} windowRadius={} pendingCols={} genQueue={}+{} sentPerTick={} clientChunks={} budgetMs={} prefetchPending={} prefetchLimit={}",
                    speed, radius, pending, dispatcher.hasWork() ? 1 : 0,
                    ((DispatcherStats) dispatcher).farlands$parallelBatchCount(),
                    sends.farlands$chunksSentAt(tick - 1), FrameSwitch.clientColumnCount(level), budget.ms(), MAX_PENDING > 0 ? pendingPrefetch + requested : -1, MAX_PENDING);
        }
    }

    private boolean waitForInitialView(ServerLevel level, ServerPlayer player, int tick) {
        var view = player.getChunkTrackingView();
        var center = player.chunkPosition();
        var chunkMap = level.getChunkSource().chunkMap;
        int tracked = 0;
        int sendable = 0;
        for (int dz = -LOGIN_RADIUS; dz <= LOGIN_RADIUS; dz++) {
            for (int dx = -LOGIN_RADIUS; dx <= LOGIN_RADIUS; dx++) {
                int x = center.x() + dx;
                int z = center.z() + dz;
                if (view.contains(x, z)) {
                    tracked++;
                    if (chunkMap.getChunkToSend(ChunkPos.pack(x, z)) != null) {
                        sendable++;
                    }
                }
            }
        }
        int clientColumns = FrameSwitch.clientColumnCount(level);
        initialViewReady = tracked > 0 && tracked == sendable && clientColumns >= tracked;
        if (LOG && (initialViewReady || tick % 100 == 0)) {
            LOGGER.info("[Load] loginGate={} tracked={} sendable={} clientChunks={}",
                    initialViewReady ? "released" : "waiting", tracked, sendable, clientColumns);
        }
        return initialViewReady;
    }

    public void rebase(int dx, int dz) {
        lastX -= dx * 16.0;
        lastZ -= dz * 16.0;
        if (center != null) {
            ChunkPos shift = new ChunkPos(-dx, -dz);
            center = offset(center, shift);
            var shifted = new HashSet<ChunkPos>();
            for (ChunkPos pos : tickets) {
                shifted.add(offset(pos, shift));
            }
            tickets.clear();
            tickets.addAll(shifted);
        }
    }

    public void clear(ServerLevel level) {
        for (ChunkPos pos : tickets) {
            level.getChunkSource().removeTicketWithRadius(PREFETCH, pos, 0);
        }
        tickets.clear();
    }

    private static ChunkPos offset(ChunkPos center, ChunkPos offset) {
        return new ChunkPos(center.x() + offset.x(), center.z() + offset.z());
    }

    private static List<ChunkPos> offsets(int radius) {
        List<ChunkPos> positions = new ArrayList<>();
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                if (x * x + z * z <= radius * radius) {
                    positions.add(new ChunkPos(x, z));
                }
            }
        }
        positions.sort(Comparator.comparingInt(pos -> pos.x() * pos.x() + pos.z() * pos.z()));
        return positions;
    }
}
