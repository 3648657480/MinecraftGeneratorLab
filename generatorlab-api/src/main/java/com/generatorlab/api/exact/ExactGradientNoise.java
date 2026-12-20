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
        Axis fx = axis(x, cache);
        Axis fy = axis(y, cache);
        Axis fz = axis(z, cache);
        BigDecimal u = fx.fade;
        BigDecimal v = fy.fade;
        BigDecimal w = fz.fade;
        long hx0 = mix64(seedHash ^ fx.cell);
        long hx1 = mix64(seedHash ^ (fx.cell + 1));
        long iy0 = fy.cell + 0x9e3779b97f4a7c15L;
        long iz0 = fz.cell * 0xc2b2ae3d27d4eb4fL;
        long iz1 = iz0 + 0xc2b2ae3d27d4eb4fL;
        long h00 = mix64(hx0 ^ iy0);
        long h10 = mix64(hx1 ^ iy0);
        long h01 = mix64(hx0 ^ (iy0 + 1));
        long h11 = mix64(hx1 ^ (iy0 + 1));

        BigDecimal n000 = grad(mix64(h00 ^ iz0), fx.frac, fy.frac, fz.frac);
        BigDecimal n100 = grad(mix64(h10 ^ iz0), fx.previous, fy.frac, fz.frac);
        BigDecimal n010 = grad(mix64(h01 ^ iz0), fx.frac, fy.previous, fz.frac);
        BigDecimal n110 = grad(mix64(h11 ^ iz0), fx.previous, fy.previous, fz.frac);
        BigDecimal n001 = grad(mix64(h00 ^ iz1), fx.frac, fy.frac, fz.previous);
        BigDecimal n101 = grad(mix64(h10 ^ iz1), fx.previous, fy.frac, fz.previous);
        BigDecimal n011 = grad(mix64(h01 ^ iz1), fx.frac, fy.previous, fz.previous);
        BigDecimal n111 = grad(mix64(h11 ^ iz1), fx.previous, fy.previous, fz.previous);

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
        return fractal(x, y, z, octaves, persistence, lacunarity, false);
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
            // Keep coordinate scaling unlimited: DECIMAL128 would lose the
            // next octave's fractional part at large absolute coordinates.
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

    private static BigDecimal grad(long hash, BigDecimal x, BigDecimal y, BigDecimal z) {
        int h = (int) (hash & 15);
        BigDecimal u = h < 8 ? x : y;
        BigDecimal v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        BigDecimal a = (h & 1) == 0 ? u : u.negate();
        BigDecimal b = (h & 2) == 0 ? v : v.negate();
        return a.add(b, ExactMath.CONTEXT);
    }

    private record Axis(long cell, BigDecimal frac, BigDecimal previous, BigDecimal fade) {
    }

    private record PlanePoint(long seedHash, BigDecimal x, BigDecimal y, BigDecimal z) {
    }

    private record FractalPoint(PlanePoint point, int octaves, BigDecimal persistence,
                                BigDecimal lacunarity, boolean ridged) {
    }

    private static final class VolumeCache {
        private static final int AXIS_LIMIT = 8192;
        private static final int PLANE_LIMIT = 1024;

        private final Map<BigDecimal, Axis> axes = new HashMap<>();
        private final Map<PlanePoint, BigDecimal> planeSamples = new HashMap<>();
        private final Map<FractalPoint, BigDecimal> planeFractals = new HashMap<>();
    }
}
