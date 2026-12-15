package com.farlands.g1.runtime;

import com.farlands.g1.util.FarProjection;
import java.math.BigInteger;

/** Lossless position in the current sampling projection. Y remains in the generation band. */
public record GenerationCachePoint(BigInteger x, int y, BigInteger z) {
    public static GenerationCachePoint at(int x, int y, int z) {
        return new GenerationCachePoint(FarProjection.samplerBlockX(x), y, FarProjection.samplerBlockZ(z));
    }

    @Override
    public int hashCode() {
        // Match Vec3i's hash within the vanilla int domain, including tree iteration order.
        return (y + z.hashCode() * 31) * 31 + x.hashCode();
    }
}
