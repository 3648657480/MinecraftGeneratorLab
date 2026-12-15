package com.farlands.g1.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.core.SectionPos;

/**
 * Object-backed identity for section positions beyond the 27-bit packed domain.
 *
 * <p>{@code SectionPos.asLong()} uses 27+27+10 bits, which tops out at
 * 67,108,863 sections (1,073,741,808 blocks). For the 2^31 block target the
 * light/render/storage maps need distinguishable keys, so far sections get a
 * synthetic key that the static decoders resolve back to the real section.</p>
 */
public final class FarSectionKeys {

    /** Same limit as the patched 27-bit section packing. */
    public static final long SECTION_LIMIT = 67_108_863L;
    public static final int VERTICAL_LIMIT = 512;

    private static final ConcurrentHashMap<Long, SectionPos> BY_KEY = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> BY_POS = new ConcurrentHashMap<>();
    private static final AtomicLong SEQ = new AtomicLong(0x71C3A5E9D2B84F60L);

    private FarSectionKeys() {
    }

    public static boolean far(int x, int y, int z) {
        return Math.abs((long) x) > SECTION_LIMIT
            || Math.abs((long) z) > SECTION_LIMIT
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
            BY_KEY.put(key, SectionPos.of(x, y, z));
            return key;
        });
    }

    public static SectionPos posFor(long key) {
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
