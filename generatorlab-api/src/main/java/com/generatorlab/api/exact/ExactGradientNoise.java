package com.generatorlab.api.exact;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * GeneratorLab's own exact-profile gradient noise.
 *
 * <p>The inputs are <em>already scaled</em> coordinates. Scaling must be done
 * before the call with exact BigDecimal arithmetic (for example
 * {@code new BigDecimal(point.x()).multiply(new BigDecimal("0.0078125"))}). The
 * lattice cell is obtained by flooring that BigDecimal to a BigInteger, never
 * by converting the absolute coordinate to double. This is intentionally a
 * GeneratorLab semantic, not a bit-for-bit copy of Minecraft or CWG noise.</p>
 *
 * <p>Instances are immutable and safe for concurrent use.</p>
 */
public final class ExactGradientNoise {
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal SIX = BigDecimal.valueOf(6);
    private static final BigDecimal FIFTEEN = BigDecimal.valueOf(15);
    private static final BigDecimal TEN = BigDecimal.TEN;

    private final long seed;

    public ExactGradientNoise(long seed) {
        this.seed = seed;
    }

    /** Single octave, approximately in [-1, 1]. */
    public BigDecimal sample(BigDecimal x, BigDecimal y, BigDecimal z) {
        Objects.requireNonNull(x, "x");
        Objects.requireNonNull(y, "y");
        Objects.requireNonNull(z, "z");
        FloorFraction fx = split(x);
        FloorFraction fy = split(y);
        FloorFraction fz = split(z);
        BigDecimal u = fade(fx.frac);
        BigDecimal v = fade(fy.frac);
        BigDecimal w = fade(fz.frac);
        BigInteger ix = fx.floor;
        BigInteger iy = fy.floor;
        BigInteger iz = fz.floor;
        BigDecimal x0 = fx.frac;
        BigDecimal x1 = fx.frac.subtract(ONE);
        BigDecimal y0 = fy.frac;
        BigDecimal y1 = fy.frac.subtract(ONE);
        BigDecimal z0 = fz.frac;
        BigDecimal z1 = fz.frac.subtract(ONE);

        BigDecimal n000 = grad(hash(ix, iy, iz), x0, y0, z0);
        BigDecimal n100 = grad(hash(ix.add(BigInteger.ONE), iy, iz), x1, y0, z0);
        BigDecimal n010 = grad(hash(ix, iy.add(BigInteger.ONE), iz), x0, y1, z0);
        BigDecimal n110 = grad(hash(ix.add(BigInteger.ONE), iy.add(BigInteger.ONE), iz), x1, y1, z0);
        BigDecimal n001 = grad(hash(ix, iy, iz.add(BigInteger.ONE)), x0, y0, z1);
        BigDecimal n101 = grad(hash(ix.add(BigInteger.ONE), iy, iz.add(BigInteger.ONE)), x1, y0, z1);
        BigDecimal n011 = grad(hash(ix, iy.add(BigInteger.ONE), iz.add(BigInteger.ONE)), x0, y1, z1);
        BigDecimal n111 = grad(hash(ix.add(BigInteger.ONE), iy.add(BigInteger.ONE), iz.add(BigInteger.ONE)), x1, y1, z1);

        BigDecimal a = lerp(u, n000, n100);
        BigDecimal b = lerp(u, n010, n110);
        BigDecimal c = lerp(u, n001, n101);
        BigDecimal d = lerp(u, n011, n111);
        return lerp(w, lerp(v, a, b), lerp(v, c, d));
    }

    /**
     * Normalized fractal sum; amplitudes are divided by their total.
     *
     * @param octaves 1..16
     * @param persistence amplitude multiplier, (0, 1]
     * @param lacunarity frequency multiplier, &gt; 0
     */
    public BigDecimal fbm(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                          BigDecimal persistence, BigDecimal lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal amplitude = ONE;
        BigDecimal totalAmplitude = BigDecimal.ZERO;
        BigDecimal fx = x;
        BigDecimal fy = y;
        BigDecimal fz = z;
        for (int octave = 0; octave < octaves; octave++) {
            sum = sum.add(sample(fx, fy, fz).multiply(amplitude, ExactMath.CONTEXT), ExactMath.CONTEXT);
            totalAmplitude = totalAmplitude.add(amplitude, ExactMath.CONTEXT);
            amplitude = amplitude.multiply(persistence, ExactMath.CONTEXT);
            // Coordinate scaling must stay unlimited precision: at 1e307 a
            // 34-digit multiply would erase the fractional part needed by the
            // next octave. The individual octave sample splits the residual.
            fx = fx.multiply(lacunarity);
            fy = fy.multiply(lacunarity);
            fz = fz.multiply(lacunarity);
        }
        return sum.divide(totalAmplitude, ExactMath.CONTEXT);
    }

    /**
     * Normalized ridged fractal sum: each octave contributes (1 - |sample|)^2.
     * The result is in [0, 1]; 1 is a ridge crest.
     */
    public BigDecimal ridged(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                             BigDecimal persistence, BigDecimal lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal amplitude = ONE;
        BigDecimal totalAmplitude = BigDecimal.ZERO;
        BigDecimal fx = x;
        BigDecimal fy = y;
        BigDecimal fz = z;
        for (int octave = 0; octave < octaves; octave++) {
            BigDecimal n = ONE.subtract(sample(fx, fy, fz).abs(ExactMath.CONTEXT), ExactMath.CONTEXT);
            sum = sum.add(n.multiply(n, ExactMath.CONTEXT).multiply(amplitude, ExactMath.CONTEXT), ExactMath.CONTEXT);
            totalAmplitude = totalAmplitude.add(amplitude, ExactMath.CONTEXT);
            amplitude = amplitude.multiply(persistence, ExactMath.CONTEXT);
            fx = fx.multiply(lacunarity);
            fy = fy.multiply(lacunarity);
            fz = fz.multiply(lacunarity);
        }
        return sum.divide(totalAmplitude, ExactMath.CONTEXT);
    }

    private static void checkShape(int octaves, BigDecimal persistence, BigDecimal lacunarity) {
        if (octaves < 1 || octaves > 16) {
            throw new IllegalArgumentException("octaves must be 1..16, got " + octaves);
        }
        if (persistence == null || persistence.signum() <= 0 || persistence.compareTo(ONE) > 0) {
            throw new IllegalArgumentException("persistence must be in (0, 1], got " + persistence);
        }
        if (lacunarity == null || lacunarity.signum() <= 0) {
            throw new IllegalArgumentException("lacunarity must be > 0, got " + lacunarity);
        }
    }

    private long hash(BigInteger x, BigInteger y, BigInteger z) {
        long h = mix64(seed ^ 0x6a09e667f3bcc909L);
        h = mix64(h ^ x.longValue());
        h = mix64(h ^ (y.longValue() + 0x9e3779b97f4a7c15L));
        h = mix64(h ^ (z.longValue() * 0xc2b2ae3d27d4eb4fL));
        return h;
    }

    private static long mix64(long value) {
        long z = value + 0x9e3779b97f4a7c15L;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private static FloorFraction split(BigDecimal value) {
        BigDecimal floor = value.setScale(0, RoundingMode.FLOOR);
        BigInteger cell = floor.toBigIntegerExact();
        BigDecimal frac = value.subtract(new BigDecimal(cell)).round(ExactMath.CONTEXT);
        return new FloorFraction(cell, frac);
    }

    private static BigDecimal fade(BigDecimal t) {
        // t*t*t*(t*(t*6 - 15) + 10)
        BigDecimal t2 = t.multiply(t, ExactMath.CONTEXT);
        BigDecimal inner = t.multiply(t.multiply(SIX, ExactMath.CONTEXT).subtract(FIFTEEN, ExactMath.CONTEXT), ExactMath.CONTEXT)
                .add(TEN, ExactMath.CONTEXT);
        return t2.multiply(t, ExactMath.CONTEXT).multiply(inner, ExactMath.CONTEXT);
    }

    private static BigDecimal lerp(BigDecimal t, BigDecimal a, BigDecimal b) {
        return a.add(t.multiply(b.subtract(a, ExactMath.CONTEXT), ExactMath.CONTEXT), ExactMath.CONTEXT);
    }

    private static BigDecimal grad(long hash, BigDecimal x, BigDecimal y, BigDecimal z) {
        int h = (int) (hash & 15);
        BigDecimal u = h < 8 ? x : y;
        BigDecimal v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        BigDecimal a = (h & 1) == 0 ? u : u.negate();
        BigDecimal b = (h & 2) == 0 ? v : v.negate();
        return a.add(b, ExactMath.CONTEXT);
    }

    private record FloorFraction(BigInteger floor, BigDecimal frac) {
    }
}
