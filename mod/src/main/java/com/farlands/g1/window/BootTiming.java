package com.farlands.g1.window;

import com.mojang.logging.LogUtils;
import java.util.Locale;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

/** One sample per integrated server, recorded on its server thread. */
public final class BootTiming {
    public interface Access {
        BootTiming farlands$bootTiming();
    }

    public enum Phase {
        LEVEL_CONSTRUCTION, ORIGIN_READ, ENTITY_STORAGE, CHUNK_SOURCE, INITIAL_SPAWN, PREPARE_LEVELS
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("farlands.boot.log", "true"));

    private final long t0 = System.nanoTime();
    private final long[] starts = new long[Phase.values().length];
    private final long[] elapsed = new long[starts.length];
    private long firstRequestNanos;
    private String requestSource;
    private long loadLevelNanos;
    private boolean observedRequest;
    private boolean prepared;
    private boolean logged;

    public static BootTiming of(MinecraftServer server) {
        return ((Access) server).farlands$bootTiming();
    }

    public void start(Phase phase) {
        starts[phase.ordinal()] = System.nanoTime();
    }

    public void end(Phase phase) {
        int index = phase.ordinal();
        elapsed[index] += System.nanoTime() - starts[index];
    }

    public boolean active() {
        return !logged;
    }

    public void firstRequest(String source) {
        if (!observedRequest) {
            firstRequestNanos = System.nanoTime() - t0;
            requestSource = source;
            observedRequest = true;
            logIfReady();
        }
    }

    public void prepared() {
        loadLevelNanos = System.nanoTime() - t0;
        prepared = true;
        logIfReady();
    }

    private void logIfReady() {
        if (!logged && prepared && observedRequest) {
            logged = true;
            long initialSpawn = elapsed[Phase.INITIAL_SPAWN.ordinal()];
            long prepareLevels = elapsed[Phase.PREPARE_LEVELS.ordinal()];
            LOGGER.info(String.format(Locale.ROOT,
                    "[Boot] t0=%d originRead=%.3fms entityStorage=%.3fms chunkSource=%.3fms "
                            + "spawnPrep=%.3fms firstRequest=%.3fms levelConstruction=%.3fms "
                            + "initialSpawn=%.3fms prepareLevels=%.3fms loadLevel=%.3fms requestSource=%s timing=boot-v1",
                    t0, ms(Phase.ORIGIN_READ), ms(Phase.ENTITY_STORAGE), ms(Phase.CHUNK_SOURCE),
                    (initialSpawn + prepareLevels) / 1e6, firstRequestNanos / 1e6,
                    ms(Phase.LEVEL_CONSTRUCTION), initialSpawn / 1e6, prepareLevels / 1e6,
                    loadLevelNanos / 1e6, requestSource));
        }
    }

    private double ms(Phase phase) {
        return elapsed[phase.ordinal()] / 1e6;
    }
}
