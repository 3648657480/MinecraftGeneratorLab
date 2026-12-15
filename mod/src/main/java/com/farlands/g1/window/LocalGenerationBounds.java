package com.farlands.g1.window;

/** Horizontal bounds for integer geometry in the current runtime frame. */
public final class LocalGenerationBounds {
    private static final int LIMIT = 30_000_000;

    private LocalGenerationBounds() {}

    public static boolean contains(double x, double z) {
        return x >= -LIMIT && x <= LIMIT && z >= -LIMIT && z <= LIMIT;
    }

    public static void require(int x, int z, String source) {
        if (x < -LIMIT || x > LIMIT || z < -LIMIT || z > LIMIT) {
            throw new IllegalArgumentException("[Frame] " + source + " received local block ("
                    + x + "," + z + ") outside ±" + LIMIT + " in the current frame");
        }
    }
}
