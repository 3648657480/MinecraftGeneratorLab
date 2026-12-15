package com.farlands.g1.runtime;

/** Mojang 26.3's 26/12/26-bit BlockPos key for generation caches. */
public final class VanillaBlockPosKey {
    private static final long HORIZONTAL_MASK = (1L << 26) - 1;
    private static final long VERTICAL_MASK = (1L << 12) - 1;

    private VanillaBlockPosKey() {}

    public static long pack(int x, int y, int z) {
        return ((x & HORIZONTAL_MASK) << 38) | ((z & HORIZONTAL_MASK) << 12) | (y & VERTICAL_MASK);
    }

    public static int x(long key) {
        return (int) (key >> 38);
    }

    public static int y(long key) {
        return (int) (key << 52 >> 52);
    }

    public static int z(long key) {
        return (int) (key << 26 >> 38);
    }
}
