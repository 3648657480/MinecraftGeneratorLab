package com.farlands.g1.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.core.BlockPos;

/**
 * Object-backed identity for block positions outside the packed-long domain.
 *
 * <p>{@code BlockPos.asLong()} carries X/Y/Z in 27+10+27 bits, so positions past
 * 67,108,863 cannot be represented. Transient consumers (light queue, scheduled
 * ticks, pathfinding caches) still use the long form; for those, far positions
 * get a synthetic key that {@code BlockPos.of(long)} and the static decoders
 * resolve back to the real coordinates.</p>
 *
 * <p>Keys are session-local. Persisted structures must not store them; the
 * block-position NBT path is handled separately (W1c).</p>
 */
public final class FarBlockKeys {

    /** Same limit as the patched 27-bit horizontal packing. */
    public static final long HORIZONTAL_LIMIT = 67_108_863L;
    public static final int VERTICAL_LIMIT = 512;

    private static final ConcurrentHashMap<Long, BlockPos> BY_KEY = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> BY_POS = new ConcurrentHashMap<>();
    private static final AtomicLong SEQ = new AtomicLong(0x2C1B3D5E7F9A4B6DL);

    private FarBlockKeys() {
    }

    public static boolean far(int x, int y, int z) {
        return Math.abs((long) x) > HORIZONTAL_LIMIT
            || Math.abs((long) z) > HORIZONTAL_LIMIT
            || y < -VERTICAL_LIMIT || y > VERTICAL_LIMIT;
    }

    public static long keyFor(int x, int y, int z) {
        String pos = x + "," + y + "," + z;
        Long known = BY_POS.get(pos);
        if (known != null) {
            return known;
        }
        return BY_POS.computeIfAbsent(pos, ignored -> {
            long key = allocate();
            BY_KEY.put(key, new BlockPos(x, y, z));
            return key;
        });
    }

    public static BlockPos posFor(long key) {
        return BY_KEY.get(key);
    }

    private static long allocate() {
        long key;
        do {
            key = SEQ.incrementAndGet() ^ 0x9E3779B97F4A7C15L;
        } while (BY_KEY.containsKey(key));
        return key;
    }
}
