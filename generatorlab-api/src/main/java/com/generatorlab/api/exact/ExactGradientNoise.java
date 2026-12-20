package com.generatorlab.api.exact;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * GeneratorLab's own exact-profile gradient noise.
 *
 * <p>The inputs are <em>already scaled</em> coordinates. Scaling must be done
 * before the call with exact BigDecimal arithmetic (for example
 * {@code new BigDecimal(point.x()).multiply(new BigDecimal("0.0078125"))}). The
 * lattice cell is obtained by flooring that BigDecimal exactly, never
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

    private static final ThreadLocal<VolumeCache> VOLUME_CACHE = new ThreadLocal<>();

    private final long seedHash;

    public ExactGradientNoise(long seed) {
        this.seedHash = mix64(seed ^ 0x6a09e667f3bcc909L);
    }

    /**
     * Reuses exact noise intermediates during one synchronous volume traversal.
     * Keys retain the full scaled decimal inputs (including scale), and the
     * cache is discarded even if sampling throws.
     */
    public static void sampleVolume(Runnable sampling) {
        VolumeCache enclosing = VOLUME_CACHE.get();
        VOLUME_CACHE.set(new VolumeCache());
        try {
            sampling.run();
        } finally {
            if (enclosing == null) {
                VOLUME_CACHE.remove();
            } else {
                VOLUME_CACHE.set(enclosing);
            }
        }
    }

    /** Single octave, approximately in [-1, 1]. */
    public BigDecimal sample(BigDecimal x, BigDecimal y, BigDecimal z) {
        Objects.requireNonNull(x, "x");
        Objects.requireNonNull(y, "y");
        Objects.requireNonNull(z, "z");
        VolumeCache cache = VOLUME_CACHE.get();
        if (cache == null || y.signum() != 0) {
            return sample(x, y, z, cache);
        }
        PlanePoint point = new PlanePoint(seedHash, x, y, z);
        BigDecimal result = cache.planeSamples.get(point);
        if (result == null) {
            result = sample(x, y, z, cache);
            remember(cache.planeSamples, point, result, VolumeCache.PLANE_LIMIT);
        }
        return result;
    }

    private BigDecimal sample(BigDecimal x, BigDecimal y, BigDecimal z, VolumeCache cache) {
        return sample(axis(x, cache), axis(y, cache), axis(z, cache));
    }

    private BigDecimal sample(Axis fx, Axis fy, Axis fz) {
        BigDecimal u = fx.fade;
        BigDecimal v = fy.fade;
        BigDecimal w = fz.fade;
        int hashes = cornerGradients(fx.cell, fy.cell, fz.cell);
        BigDecimal n000 = grad(hashes, fx.frac, fy.frac, fz.frac);
        BigDecimal n100 = grad(hashes >>> 4, fx.previous, fy.frac, fz.frac);
        BigDecimal n010 = grad(hashes >>> 8, fx.frac, fy.previous, fz.frac);
        BigDecimal n110 = grad(hashes >>> 12, fx.previous, fy.previous, fz.frac);
        BigDecimal n001 = grad(hashes >>> 16, fx.frac, fy.frac, fz.previous);
        BigDecimal n101 = grad(hashes >>> 20, fx.previous, fy.frac, fz.previous);
        BigDecimal n011 = grad(hashes >>> 24, fx.frac, fy.previous, fz.previous);
        BigDecimal n111 = grad(hashes >>> 28, fx.previous, fy.previous, fz.previous);

        BigDecimal a = lerp(u, n000, n100);
        BigDecimal b = lerp(u, n010, n110);
        BigDecimal c = lerp(u, n001, n101);
        BigDecimal d = lerp(u, n011, n111);
        return lerp(w, lerp(v, a, b), lerp(v, c, d));
    }

    private int cornerGradients(long x, long y, long z) {
        long hx0 = mix64(seedHash ^ x);
        long hx1 = mix64(seedHash ^ (x + 1));
        long iy0 = y + 0x9e3779b97f4a7c15L;
        long iz0 = z * 0xc2b2ae3d27d4eb4fL;
        long iz1 = iz0 + 0xc2b2ae3d27d4eb4fL;
        long h00 = mix64(hx0 ^ iy0);
        long h10 = mix64(hx1 ^ iy0);
        long h01 = mix64(hx0 ^ (iy0 + 1));
        long h11 = mix64(hx1 ^ (iy0 + 1));
        // Pack the eight four-bit gradient selectors in interpolation order.
        return gradient(h00 ^ iz0) | gradient(h10 ^ iz0) << 4
                | gradient(h01 ^ iz0) << 8 | gradient(h11 ^ iz0) << 12
                | gradient(h00 ^ iz1) << 16 | gradient(h10 ^ iz1) << 20
                | gradient(h01 ^ iz1) << 24 | gradient(h11 ^ iz1) << 28;
    }

    private static int gradient(long hashInput) {
        return (int) mix64(hashInput) & 15;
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
        return fractal(x, y, z, octaves, persistence, lacunarity, false);
    }

    /**
     * Opt-in binary64 fBm, version 1. Coordinates are scaled and floored in
     * exact decimal arithmetic at each octave, with the same lattice hash as
     * {@link #fbm}. The two local offsets are independently narrowed to doubles.
     * Fades, gradients, interpolation, weights and normalization use IEEE 754
     * binary64 arithmetic. Results can differ from DECIMAL128, even after float
     * conversion, and local offsets closer than binary64 resolution can coincide.
     */
    public double fbmBinary64V1(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                                BigDecimal persistence, BigDecimal lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        VolumeCache cache = VOLUME_CACHE.get();
        BinaryAxis[] xs = binaryAxes(x, octaves, lacunarity, cache);
        BinaryAxis[] ys = binaryAxes(y, octaves, lacunarity, cache);
        BinaryAxis[] zs = binaryAxes(z, octaves, lacunarity, cache);
        double sum = 0;
        double total = 0;
        double amplitude = 1;
        double decay = persistence.doubleValue();
        for (int octave = 0; octave < octaves; octave++) {
            sum += sampleBinary(xs[octave], ys[octave], zs[octave]) * amplitude;
            total += amplitude;
            amplitude *= decay;
        }
        return sum / total;
    }

    /**
     * Opt-in binary64 ridged fBm, version 1. It uses the same exact octave
     * coordinate splitting and lattice hash as {@link #ridged}, then binary64
     * local arithmetic for (1 - |noise|)^2 and normalized accumulation.
     * Results can differ from the DECIMAL128 {@link #ridged} at low bits.
     */
    public double ridgedBinary64V1(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                                   BigDecimal persistence, BigDecimal lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        VolumeCache cache = VOLUME_CACHE.get();
        BinaryAxis[] xs = binaryAxes(x, octaves, lacunarity, cache);
        BinaryAxis[] ys = binaryAxes(y, octaves, lacunarity, cache);
        BinaryAxis[] zs = binaryAxes(z, octaves, lacunarity, cache);
        double sum = 0;
        double total = 0;
        double amplitude = 1;
        double decay = persistence.doubleValue();
        for (int octave = 0; octave < octaves; octave++) {
            double n = 1.0 - Math.abs(sampleBinary(xs[octave], ys[octave], zs[octave]));
            sum += (n * n) * amplitude;
            total += amplitude;
            amplitude *= decay;
        }
        return sum / total;
    }

    private double sampleBinary(BinaryAxis x, BinaryAxis y, BinaryAxis z) {
        int hashes = cornerGradients(x.cell, y.cell, z.cell);
        double a = lerp(x.fade, grad(hashes, x.frac, y.frac, z.frac),
                grad(hashes >>> 4, x.previous, y.frac, z.frac));
        double b = lerp(x.fade, grad(hashes >>> 8, x.frac, y.previous, z.frac),
                grad(hashes >>> 12, x.previous, y.previous, z.frac));
        double c = lerp(x.fade, grad(hashes >>> 16, x.frac, y.frac, z.previous),
                grad(hashes >>> 20, x.previous, y.frac, z.previous));
        double d = lerp(x.fade, grad(hashes >>> 24, x.frac, y.previous, z.previous),
                grad(hashes >>> 28, x.previous, y.previous, z.previous));
        return lerp(z.fade, lerp(y.fade, a, b), lerp(y.fade, c, d));
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    private static BinaryAxis[] binaryAxes(BigDecimal value, int octaves, BigDecimal lacunarity, VolumeCache cache) {
        if (cache == null) {
            return buildBinaryAxes(value, octaves, lacunarity);
        }
        OctaveAxis key = new OctaveAxis(value, octaves, lacunarity);
        BinaryAxis[] axes = cache.binaryAxes.get(key);
        if (axes == null) {
            axes = buildBinaryAxes(value, octaves, lacunarity);
            remember(cache.binaryAxes, key, axes, VolumeCache.OCTAVE_AXIS_LIMIT);
        }
        return axes;
    }

    private static BinaryAxis[] buildBinaryAxes(BigDecimal value, int octaves, BigDecimal lacunarity) {
        BinaryAxis[] axes = new BinaryAxis[octaves];
        for (int octave = 0; octave < octaves; octave++) {
            BigDecimal floor = value.setScale(0, RoundingMode.FLOOR);
            BigDecimal fraction = value.subtract(floor);
            double t = fraction.doubleValue();
            double fade = (t * t * t) * (t * (t * 6 - 15) + 10);
            axes[octave] = new BinaryAxis(floor.longValue(), t, fraction.subtract(ONE).doubleValue(), fade);
            if (octave + 1 < octaves) {
                value = value.multiply(lacunarity);
            }
        }
        return axes;
    }

    /**
     * Normalized ridged fractal sum: each octave contributes (1 - |sample|)^2.
     * The result is in [0, 1]; 1 is a ridge crest.
     */
    public BigDecimal ridged(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                             BigDecimal persistence, BigDecimal lacunarity) {
        return fractal(x, y, z, octaves, persistence, lacunarity, true);
    }

    private BigDecimal fractal(BigDecimal x, BigDecimal y, BigDecimal z, int octaves,
                               BigDecimal persistence, BigDecimal lacunarity, boolean ridged) {
        checkShape(octaves, persistence, lacunarity);
        Objects.requireNonNull(x, "x");
        Objects.requireNonNull(y, "y");
        Objects.requireNonNull(z, "z");
        VolumeCache cache = VOLUME_CACHE.get();
        FractalPoint point = null;
        if (cache != null && y.signum() == 0) {
            point = new FractalPoint(new PlanePoint(seedHash, x, y, z), octaves, persistence, lacunarity, ridged);
            BigDecimal result = cache.planeFractals.get(point);
            if (result != null) {
                return result;
            }
        }

        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal amplitude = ONE;
        BigDecimal totalAmplitude = BigDecimal.ZERO;
        BigDecimal fx = x;
        BigDecimal fy = y;
        BigDecimal fz = z;
        for (int octave = 0; octave < octaves; octave++) {
            BigDecimal n = sample(fx, fy, fz, cache);
            if (ridged) {
                n = ONE.subtract(n.abs(ExactMath.CONTEXT), ExactMath.CONTEXT);
                n = n.multiply(n, ExactMath.CONTEXT);
            }
            sum = sum.add(n.multiply(amplitude, ExactMath.CONTEXT), ExactMath.CONTEXT);
            totalAmplitude = totalAmplitude.add(amplitude, ExactMath.CONTEXT);
            amplitude = amplitude.multiply(persistence, ExactMath.CONTEXT);
            // Unlimited scaling preserves the fraction at distant coordinates.
            fx = fx.multiply(lacunarity);
            fy = fy.multiply(lacunarity);
            fz = fz.multiply(lacunarity);
        }
        BigDecimal result = sum.divide(totalAmplitude, ExactMath.CONTEXT);
        if (point != null) {
            remember(cache.planeFractals, point, result, VolumeCache.PLANE_LIMIT);
        }
        return result;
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

    private static long mix64(long value) {
        long z = value + 0x9e3779b97f4a7c15L;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private static Axis axis(BigDecimal value, VolumeCache cache) {
        if (cache == null) {
            return split(value);
        }
        Axis axis = cache.axes.get(value);
        if (axis == null) {
            axis = split(value);
            remember(cache.axes, value, axis, VolumeCache.AXIS_LIMIT);
        }
        return axis;
    }

    private static Axis split(BigDecimal value) {
        BigDecimal floor = value.setScale(0, RoundingMode.FLOOR);
        BigDecimal frac = value.subtract(floor).round(ExactMath.CONTEXT);
        // Only the low 64 bits enter the hash, including for adjacent cells.
        return new Axis(floor.longValue(), frac, frac.subtract(ONE), fade(frac));
    }

    private static <K, V> void remember(Map<K, V> entries, K key, V value, int limit) {
        if (entries.size() >= limit) {
            entries.clear();
        }
        entries.put(key, value);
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

    private static BigDecimal grad(int hash, BigDecimal x, BigDecimal y, BigDecimal z) {
        int h = hash & 15;
        BigDecimal u = h < 8 ? x : y;
        BigDecimal v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        // HALF_EVEN rounding is symmetric under negation.
        return switch (h & 3) {
            case 0 -> u.add(v, ExactMath.CONTEXT);
            case 1 -> v.subtract(u, ExactMath.CONTEXT);
            case 2 -> u.subtract(v, ExactMath.CONTEXT);
            default -> u.add(v, ExactMath.CONTEXT).negate();
        };
    }

    private record Axis(long cell, BigDecimal frac, BigDecimal previous, BigDecimal fade) {
    }

    private record BinaryAxis(long cell, double frac, double previous, double fade) {
    }

    private record OctaveAxis(BigDecimal value, int octaves, BigDecimal lacunarity) {
    }

    private record PlanePoint(long seedHash, BigDecimal x, BigDecimal y, BigDecimal z) {
    }

    private record FractalPoint(PlanePoint point, int octaves, BigDecimal persistence,
                                BigDecimal lacunarity, boolean ridged) {
    }

    private static final class VolumeCache {
        private static final int AXIS_LIMIT = 8192;
        private static final int OCTAVE_AXIS_LIMIT = 1024;
        private static final int PLANE_LIMIT = 1024;

        private final Map<BigDecimal, Axis> axes = new HashMap<>();
        private final Map<OctaveAxis, BinaryAxis[]> binaryAxes = new HashMap<>();
        private final Map<PlanePoint, BigDecimal> planeSamples = new HashMap<>();
        private final Map<FractalPoint, BigDecimal> planeFractals = new HashMap<>();
    }
}
