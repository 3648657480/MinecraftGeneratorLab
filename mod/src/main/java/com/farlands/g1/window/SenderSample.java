package com.farlands.g1.window;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

/** Sender telemetry. The active windows are confined to the server thread. */
public final class SenderSample {
    // Temporarily default-on for the 2026-12-08 switch-correlation flight; set
    // -Dfarlands.perf.senderSample=false to silence it again.
    public static final boolean ENABLED =
            Boolean.parseBoolean(System.getProperty("farlands.perf.senderSample", "false"));

    public interface Access {
        SenderSample farlands$senderSample();
        int farlands$pendingChunkCount();
    }

    public interface EpochAccess {
        long farlands$senderSampleEpoch();
    }

    private record FrameKey(ResourceKey<Level> dimension, long epoch) {}
    private record ServerCounts(int tick, int before, int after, long added) {}
    private record ClientCounts(Set<FrameCoordinates.AbsoluteChunk> kept, int dropped) {}
    private record ResendCounts(int tick, int marks, int enqueued, int sent, int direct,
            Set<FrameCoordinates.AbsoluteChunk> columns) {}
    private static final int RESEND_TICKS = 100;

    private static final class ResendWindow {
        final ServerLevel level;
        final long epoch;
        final int startTick;
        final Set<FrameCoordinates.AbsoluteChunk> columns = new HashSet<>();
        int marks;
        int enqueued;
        int sent;
        int direct;

        ResendWindow(ServerLevel level, long epoch, int startTick) {
            this.level = level;
            this.epoch = epoch;
            this.startTick = startTick;
        }

        boolean includes(ServerLevel level, int tick) {
            return this.level == level && tick - startTick < RESEND_TICKS;
        }

        ResendCounts finish() {
            return new ResendCounts(startTick, marks, enqueued, sent, direct, columns);
        }
    }

    private static final class Observations {
        ServerCounts server;
        ClientCounts client;
        ResendCounts resend;
    }

    // Flush may deliver the marker several ticks after the switch. Match both observations
    // by dimension and epoch without waiting on either game thread or sending another packet.
    private static final Map<MinecraftServer, LinkedHashMap<FrameKey, Observations>> FRAMES =
            ENABLED ? new WeakHashMap<>() : null;
    private static final Logger LOGGER = ENABLED ? LogUtils.getLogger() : null;

    private final StackWalker walker = StackWalker.getInstance();
    private int marks;
    private int enqueueTick = Integer.MIN_VALUE;
    private int enqueued;
    private int priorEnqueueTick = Integer.MIN_VALUE;
    private int priorEnqueued;
    private long totalAdded;
    private ServerLevel lastLevel;
    private int lastPending;
    private long lastLogTick = Long.MIN_VALUE / 2;
    private Switch pendingSwitch;
    private final ArrayList<ResendWindow> resendWindows = new ArrayList<>();

    private record Switch(ServerLevel level, long epoch, int tick, int before, int after, long previouslyAdded) {}

    public void mark(LevelChunk chunk, boolean added) {
        var level = (ServerLevel) chunk.getLevel();
        int tick = level.getServer().getTickCount();
        for (var window : resendWindows) {
            if (window.includes(level, tick)) {
                window.marks++;
                if (added) window.enqueued++;
            }
        }
        if (enqueueTick != tick) {
            priorEnqueueTick = enqueueTick;
            priorEnqueued = enqueued;
            enqueueTick = tick;
            enqueued = 0;
        }
        if (added) {
            enqueued++;
            totalAdded++;
        }
        if ((++marks & 63) == 0) {
            long epoch = ((EpochAccess) level).farlands$senderSampleEpoch();
            String source = walker.walk(frames -> frames.limit(20)
                    .dropWhile(frame -> !frame.getMethodName().equals("markChunkPendingToSend"))
                    .skip(1).limit(6)
                    .map(frame -> frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber())
                    .collect(Collectors.joining(" <- ")));
            LOGGER.info("[SwitchCorr] source epoch={} tick={} dimension={} local={} added={} caller={}",
                    epoch, tick, level.dimension().identifier(), chunk.getPos(), added, source);
        }
    }

    public long totalAdded() {
        return totalAdded;
    }

    public void switched(ServerLevel level, long epoch, int before, int after, long previouslyAdded) {
        int tick = level.getServer().getTickCount();
        pendingSwitch = new Switch(level, epoch, tick, before, after, previouslyAdded);
        resendWindows.add(new ResendWindow(level, epoch, tick));
    }

    public void sent(ServerLevel level, LevelChunk chunk, boolean direct) {
        int tick = level.getServer().getTickCount();
        for (var window : resendWindows) {
            if (window.includes(level, tick)) {
                if (direct) window.direct++;
                else window.sent++;
                var pos = chunk.getPos();
                window.columns.add(FrameCoordinates.of(level).absoluteChunk(pos.x(), pos.z()));
            }
        }
    }

    /** Called at the next level tick head, after the previous tick's connection sends. */
    public void tick(ServerLevel level, int tick, long epoch, int pending, int sent) {
        var change = pendingSwitch;
        if (change != null && change.tick() != tick) {
            pendingSwitch = null;
            // The sender's per-tick counter may already have advanced before ServerLevel.tick.
            long currentTickAdded = enqueueTick == tick ? enqueued : 0;
            correlate(change.level().getServer(), new FrameKey(change.level().dimension(), change.epoch()),
                    new ServerCounts(change.tick(), change.before(), change.after(),
                            totalAdded - change.previouslyAdded() - currentTickAdded), null, null);
        }
        for (var windows = resendWindows.iterator(); windows.hasNext();) {
            var window = windows.next();
            if (tick - window.startTick >= RESEND_TICKS) {
                windows.remove();
                correlate(level.getServer(), new FrameKey(window.level.dimension(), window.epoch),
                        null, null, window.finish());
            }
        }
        int finishedTick = tick - 1;
        // Compare the same tick boundary; sends occur after the preceding level tick.
        if (lastLevel == level && pending > lastPending && (long) finishedTick - lastLogTick >= 20) {
            lastLogTick = finishedTick;
            int added = enqueueTick == finishedTick ? enqueued : priorEnqueueTick == finishedTick ? priorEnqueued : 0;
            LOGGER.info("[SwitchCorr] tick epoch={} pending={} enqueued={} sent={} tick={} dimension={} delta={}",
                    epoch, pending, added, sent, finishedTick,
                    level.dimension().identifier(), pending - lastPending);
        }
        lastLevel = level;
        lastPending = pending;
    }

    public static void clientApplied(MinecraftServer server, ResourceKey<Level> dimension, long epoch,
            Set<FrameCoordinates.AbsoluteChunk> kept, int dropped) {
        if (server != null) {
            correlate(server, new FrameKey(dimension, epoch), null, new ClientCounts(kept, dropped), null);
        }
    }

    private static void correlate(MinecraftServer server, FrameKey key,
            ServerCounts serverCounts, ClientCounts clientCounts, ResendCounts resend) {
        ServerCounts previousSwitch = null;
        ResendCounts completed = null;
        synchronized (FRAMES) {
            var frames = FRAMES.computeIfAbsent(server, ignored -> new LinkedHashMap<>());
            var frame = frames.computeIfAbsent(key, ignored -> new Observations());
            if (serverCounts != null) frame.server = serverCounts;
            if (clientCounts != null) frame.client = clientCounts;
            if (resend != null) frame.resend = resend;
            clientCounts = frame.client;
            if (clientCounts != null) {
                previousSwitch = frame.server;
                frame.server = null;
                completed = frame.resend;
                if (completed != null) frames.remove(key);
            }
            if (frames.size() > 32) frames.pollFirstEntry();
        }
        if (previousSwitch != null) {
            LOGGER.info("[SwitchCorr] epoch={} before={} after={} added={} kept={} dropped={} tick={} dimension={}",
                    key.epoch(), previousSwitch.before(), previousSwitch.after(), previousSwitch.added(),
                    clientCounts.kept().size(), clientCounts.dropped(), previousSwitch.tick(),
                    key.dimension().identifier());
        }
        if (completed != null) {
            var kept = clientCounts.kept();
            int repeated = 0;
            for (var column : completed.columns()) {
                if (kept.contains(column)) repeated++;
            }
            LOGGER.info("[Resend] epoch={} window={} ticks enqueued={} sent={} kept={} ratio={} marks={} "
                            + "direct={} keptResent={} keptRatio={} uniqueSent={} tick={} dimension={} version=resend-v1",
                    key.epoch(), RESEND_TICKS, completed.enqueued(), completed.sent(), kept.size(),
                    ratio(completed.sent(), kept.size()), completed.marks(), completed.direct(), repeated,
                    ratio(repeated, kept.size()), completed.columns().size(), completed.tick(),
                    key.dimension().identifier());
        }
    }

    private static String ratio(int count, int kept) {
        return kept == 0 ? "n/a" : String.format(Locale.ROOT, "%.4f", (double) count / kept);
    }
}
