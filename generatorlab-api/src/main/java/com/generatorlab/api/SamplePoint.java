package com.generatorlab.api;

import java.math.BigInteger;
import java.util.Objects;

/**
 * One absolute block position passed to a {@link DensityGenerator}.
 *
 * <p>The {@link BigInteger} accessors are the authoritative coordinates. The
 * double accessors are a convenience and lose precision far from the origin.</p>
 */
public final class SamplePoint {
    private final BigInteger x;
    private final BigInteger y;
    private final BigInteger z;
    private final long seed;
    private final double xd;
    private final double yd;
    private final double zd;

    public SamplePoint(BigInteger x, BigInteger y, BigInteger z, long seed) {
        this.x = Objects.requireNonNull(x, "x");
        this.y = Objects.requireNonNull(y, "y");
        this.z = Objects.requireNonNull(z, "z");
        this.seed = seed;
        this.xd = x.doubleValue();
        this.yd = y.doubleValue();
        this.zd = z.doubleValue();
    }

    public static SamplePoint of(long x, long y, long z, long seed) {
        return new SamplePoint(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z), seed);
    }

    public BigInteger x() {
        return x;
    }

    public BigInteger y() {
        return y;
    }

    public BigInteger z() {
        return z;
    }

    public double xd() {
        return xd;
    }

    public double yd() {
        return yd;
    }

    public double zd() {
        return zd;
    }

    public long seed() {
        return seed;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SamplePoint p)) {
            return false;
        }
        return seed == p.seed && x.equals(p.x) && y.equals(p.y) && z.equals(p.z);
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z, seed);
    }

    @Override
    public String toString() {
        return "SamplePoint[x=" + x + ", y=" + y + ", z=" + z + ", seed=" + seed + "]";
    }
}
