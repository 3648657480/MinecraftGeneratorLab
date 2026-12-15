package com.farlands.g1.window;

import com.farlands.g1.util.FarProjection;
import java.math.BigInteger;
import java.util.function.IntFunction;

public final class StructureMidpoint {
    private StructureMidpoint() {}

    public static int x(int min, int max) {
        return local(min, max, FarProjection::samplerBlockX);
    }

    public static int z(int min, int max) {
        return local(min, max, FarProjection::samplerBlockZ);
    }

    private static int local(int min, int max, IntFunction<BigInteger> absoluteBlock) {
        // The frame translation commutes with floor division. For an odd sum,
        // vanilla's truncation instead rounds up when the absolute midpoint is negative.
        long sum = (long) min + max;
        int floor = (int) Math.floorDiv(sum, 2);
        return (sum & 1) != 0 && absoluteBlock.apply(floor).signum() < 0 ? floor + 1 : floor;
    }
}
