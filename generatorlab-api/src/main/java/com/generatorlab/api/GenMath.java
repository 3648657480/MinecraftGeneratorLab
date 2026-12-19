package com.generatorlab.api;

/** Small deterministic math helpers shared by generators and node-graph output. */
public final class GenMath {
    private GenMath() {
    }

    public static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    public static double lerp(double delta, double start, double end) {
        return start + delta * (end - start);
    }

    /** Ken Perlin's quintic fade curve on [0, 1]. */
    public static double fade(double t) {
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    public static int floor(double value) {
        return (int) Math.floor(value);
    }

    public static int floorDiv(int value, int divisor) {
        return Math.floorDiv(value, divisor);
    }

    public static long floorDiv(long value, long divisor) {
        return Math.floorDiv(value, divisor);
    }
}
