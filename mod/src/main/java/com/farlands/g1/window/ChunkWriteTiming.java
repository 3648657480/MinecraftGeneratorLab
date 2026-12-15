package com.farlands.g1.window;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Tracks the storage future handed back to vanilla, including time waiting for its snapshot. */
public final class ChunkWriteTiming {
    public interface Access {
        ChunkWriteTiming farlands$chunkWriteTiming();
    }

    public record Sample(long submitted, long completed, int pending, long oldestMs) {}

    private final Map<Long, Long> pending = new LinkedHashMap<>();
    private long submitted;
    private long completed;

    public synchronized long begin() {
        long id = ++submitted;
        pending.put(id, System.nanoTime());
        return id;
    }

    public void observe(long id, CompletableFuture<Void> future) {
        future.whenComplete((ignored, failure) -> finish(id));
    }

    public synchronized void finish(long id) {
        pending.remove(id);
        completed++;
    }

    public synchronized Sample sample() {
        long oldestMs = pending.isEmpty() ? 0
                : (System.nanoTime() - pending.values().iterator().next()) / 1_000_000;
        return new Sample(submitted, completed, pending.size(), oldestMs);
    }
}
