package com.farlands.g1.worldgen.cwg;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.concurrent.atomic.AtomicBoolean;

import com.farlands.g1.util.GenerationCoordinateProbe;

/**
 * Exact CWG arithmetic for coordinates whose scaled top octave exceeds 2^36.
 *
 * <p>Same gradient table, hash, octave order and int32 saturation as the double path.
 * The double literals below are frozen with {@code new BigDecimal(double)} so the
 * exact path evaluates the same binary64 constants the double path uses.</p>
 */
final class CwgExact {
    private static final BigDecimal TWO = new BigDecimal(2.0);
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal THREE = new BigDecimal(3.0);
    private static final BigDecimal FOLD_LIMIT = new BigDecimal(1073741824.0);
    private static final BigDecimal GRADIENT_OFFSET = new BigDecimal(0.5);
    private static final BigDecimal INTEGER_MAX = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final BigDecimal INTEGER_MIN = BigDecimal.valueOf(Integer.MIN_VALUE);

    private static final BigDecimal SELECTOR_FACTOR = new BigDecimal(12.75);
    private static final BigDecimal SELECTOR_OFFSET = new BigDecimal(0.5);
    private static final BigDecimal DEPTH_FACTOR = new BigDecimal(1.024);
    private static final BigDecimal DEPTH_DRY_SCALE = new BigDecimal(-0.3);
    private static final BigDecimal DEPTH_BIAS = new BigDecimal(2.0);
    private static final BigDecimal DEPTH_NEGATIVE_SCALE = new BigDecimal(2.0 * 2.0 * 1.4);
    private static final BigDecimal DEPTH_POSITIVE_SCALE = new BigDecimal(8.0);
    private static final BigDecimal DEPTH_FINAL_SCALE = new BigDecimal(0.2 * 17.0 / 64.0);
    private static final BigDecimal HEIGHT_FACTOR = new BigDecimal(64.0);
    private static final BigDecimal HEIGHT_OFFSET = new BigDecimal(64.0);
    private static final BigDecimal HEIGHT_SPECIAL = new BigDecimal(0.25);
    private static final BigDecimal VARIATION_FACTOR = new BigDecimal(64.0);

    private static final BigDecimal TWO_POW_32 = BigDecimal.valueOf(4294967296L);
    private static final BigDecimal FLOAT_LIMIT =
            new BigDecimal(Float.MAX_VALUE / 4.0).multiply(TWO_POW_32);
    private static final MathContext DIVISION = MathContext.DECIMAL128;
    private static final BigDecimal MINUS_TWO = new BigDecimal(-2.0);
    private static final AtomicBoolean REPORTED = new AtomicBoolean();

    private CwgExact() {}

    static boolean mayNeed(CwgDensity density, BigInteger x, BigInteger y, BigInteger z) {
        return exceeds(density.selector(), x, y, z) || exceeds(density.low(), x, y, z)
                || exceeds(density.high(), x, y, z) || exceeds(density.depth(), x, y, z);
    }

    private static boolean exceeds(CwgNoise noise, BigInteger x, BigInteger y, BigInteger z) {
        return exceeds(x, noise.thresholdX()) || exceeds(y, noise.thresholdY())
                || exceeds(z, noise.thresholdZ());
    }

    private static boolean exceeds(BigInteger value, BigInteger threshold) {
        return threshold != null && value.abs().compareTo(threshold) > 0;
    }

    /** Exact density at absolute block coordinates; returned as the engine's scaled float. */
    static float density(CwgDensity density, BigDecimal x, BigDecimal y, BigDecimal z,
            double offsetValue, double factorValue) {
        if (GenerationCoordinateProbe.ENABLED && REPORTED.compareAndSet(false, true)) {
            System.out.println("[CwgExact] first exact sample x=" + x + " y=" + y + " z=" + z);
        }
        BigDecimal select = clamp(normalized(density.selector(), x, y, z)
                .multiply(SELECTOR_FACTOR).add(SELECTOR_OFFSET), ZERO, ONE);
        BigDecimal lowValue = normalized(density.low(), x, y, z);
        BigDecimal highValue = normalized(density.high(), x, y, z);
        BigDecimal depthValue = normalized(density.depth(), x, y, z).multiply(DEPTH_FACTOR);
        if (depthValue.signum() < 0) {
            depthValue = depthValue.multiply(DEPTH_DRY_SCALE);
        }
        depthValue = clamp(depthValue.multiply(THREE).subtract(DEPTH_BIAS), MINUS_TWO, ONE);
        if (depthValue.signum() < 0) {
            depthValue = depthValue.divide(DEPTH_NEGATIVE_SCALE, DIVISION);
        } else if (depthValue.signum() > 0) {
            depthValue = depthValue.divide(DEPTH_POSITIVE_SCALE);
        }
        depthValue = depthValue.multiply(DEPTH_FINAL_SCALE);

        BigDecimal height = new BigDecimal(offsetValue).multiply(HEIGHT_FACTOR).add(HEIGHT_OFFSET);
        BigDecimal variation = new BigDecimal(factorValue).abs();
        if (height.compareTo(y) > 0) {
            variation = variation.multiply(HEIGHT_SPECIAL);
        }
        BigDecimal volatility = variation.multiply(VARIATION_FACTOR);

        BigDecimal blended = lowValue.add(select.multiply(highValue.subtract(lowValue)));
        BigDecimal exact = blended.add(depthValue).multiply(volatility).add(height)
                .subtract(BigDecimal.valueOf(volatility.signum()).multiply(y));
        return toFloat(exact);
    }

    private static BigDecimal normalized(CwgNoise noise, BigDecimal x, BigDecimal y, BigDecimal z) {
        BigDecimal x1 = x.multiply(new BigDecimal(noise.frequencyX()));
        BigDecimal y1 = y.multiply(new BigDecimal(noise.frequencyY()));
        BigDecimal z1 = z.multiply(new BigDecimal(noise.frequencyZ()));
        BigDecimal value = ZERO;
        BigDecimal persistence = ONE;
        for (int octave = 0; octave < noise.octaves(); octave++) {
            BigDecimal nx = noise.foldCoordinates() ? fold(x1) : x1;
            BigDecimal ny = noise.foldCoordinates() ? fold(y1) : y1;
            BigDecimal nz = noise.foldCoordinates() ? fold(z1) : z1;
            value = value.add(coherent(nx, ny, nz, noise.seed() + octave).multiply(persistence));
            x1 = x1.multiply(TWO);
            y1 = y1.multiply(TWO);
            z1 = z1.multiply(TWO);
            persistence = persistence.multiply(new BigDecimal(0.5));
        }
        return value.multiply(new BigDecimal(noise.normalization())).subtract(ONE);
    }

    private static BigDecimal coherent(BigDecimal x, BigDecimal y, BigDecimal z, int seed) {
        int x0 = floorIndex(x);
        int y0 = floorIndex(y);
        int z0 = floorIndex(z);
        int x1 = x0 + 1;
        int y1 = y0 + 1;
        int z1 = z0 + 1;

        BigDecimal xs = fade(x.subtract(BigDecimal.valueOf(x0)));
        BigDecimal ys = fade(y.subtract(BigDecimal.valueOf(y0)));
        BigDecimal zs = fade(z.subtract(BigDecimal.valueOf(z0)));

        BigDecimal n0 = gradient(x, y, z, x0, y0, z0, seed);
        BigDecimal n1 = gradient(x, y, z, x1, y0, z0, seed);
        BigDecimal ix0 = lerp(n0, n1, xs);
        n0 = gradient(x, y, z, x0, y1, z0, seed);
        n1 = gradient(x, y, z, x1, y1, z0, seed);
        BigDecimal ix1 = lerp(n0, n1, xs);
        BigDecimal iy0 = lerp(ix0, ix1, ys);
        n0 = gradient(x, y, z, x0, y0, z1, seed);
        n1 = gradient(x, y, z, x1, y0, z1, seed);
        ix0 = lerp(n0, n1, xs);
        n0 = gradient(x, y, z, x0, y1, z1, seed);
        n1 = gradient(x, y, z, x1, y1, z1, seed);
        ix1 = lerp(n0, n1, xs);
        BigDecimal iy1 = lerp(ix0, ix1, ys);
        return lerp(iy0, iy1, zs);
    }

    private static BigDecimal gradient(BigDecimal fx, BigDecimal fy, BigDecimal fz,
            int ix, int iy, int iz, int seed) {
        int index = FlowNoise.X_NOISE_GEN * ix + FlowNoise.Y_NOISE_GEN * iy
                + FlowNoise.Z_NOISE_GEN * iz + FlowNoise.SEED_NOISE_GEN * seed;
        index ^= index >> FlowNoise.SHIFT_NOISE_GEN;
        index &= 0xFF;
        BigDecimal value = new BigDecimal(CwgNoise.GRADIENTS[index * 4])
                .multiply(fx.subtract(BigDecimal.valueOf(ix)))
                .add(new BigDecimal(CwgNoise.GRADIENTS[index * 4 + 1])
                        .multiply(fy.subtract(BigDecimal.valueOf(iy))))
                .add(new BigDecimal(CwgNoise.GRADIENTS[index * 4 + 2])
                        .multiply(fz.subtract(BigDecimal.valueOf(iz))));
        return value.add(GRADIENT_OFFSET);
    }

    /**
     * Java {@code (int)} truncation toward zero with saturation, then the
     * {@code x > 0 ? (int) x : (int) x - 1} branch of the double path.
     */
    private static int floorIndex(BigDecimal value) {
        BigDecimal truncated = value.setScale(0, RoundingMode.DOWN);
        int t;
        if (truncated.compareTo(INTEGER_MAX) > 0) {
            t = Integer.MAX_VALUE;
        } else if (truncated.compareTo(INTEGER_MIN) < 0) {
            t = Integer.MIN_VALUE;
        } else {
            t = truncated.intValueExact();
        }
        return value.signum() > 0 ? t : t - 1;
    }

    private static BigDecimal fold(BigDecimal n) {
        if (n.compareTo(FOLD_LIMIT) >= 0) {
            return n.multiply(TWO).remainder(FOLD_LIMIT).subtract(FOLD_LIMIT);
        }
        if (n.compareTo(FOLD_LIMIT.negate()) <= 0) {
            return n.multiply(TWO).remainder(FOLD_LIMIT).add(FOLD_LIMIT);
        }
        return n;
    }

    private static BigDecimal fade(BigDecimal a) {
        BigDecimal square = a.multiply(a);
        return square.multiply(THREE.subtract(a.multiply(TWO)));
    }

    private static BigDecimal lerp(BigDecimal a, BigDecimal b, BigDecimal t) {
        return ONE.subtract(t).multiply(a).add(t.multiply(b));
    }

    private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (value.compareTo(min) < 0) {
            return min;
        }
        return value.compareTo(max) > 0 ? max : value;
    }

    private static float toFloat(BigDecimal density) {
        if (density.compareTo(FLOAT_LIMIT) > 0) {
            return Float.MAX_VALUE / 4.0f;
        }
        if (density.compareTo(FLOAT_LIMIT.negate()) < 0) {
            return -Float.MAX_VALUE / 4.0f;
        }
        double scaled = Math.scalb(density.doubleValue(), -32);
        return (float) Math.clamp(scaled, -Float.MAX_VALUE / 4.0, Float.MAX_VALUE / 4.0);
    }
}
