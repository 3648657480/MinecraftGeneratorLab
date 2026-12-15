package com.farlands.g1.worldgen.cwg;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.concurrent.atomic.AtomicBoolean;

import com.farlands.g1.util.GenerationCoordinateProbe;

/**
 * Exact CWG density for coordinates whose scaled top octave exceeds 2^36.
 *
 * <p>Same gradient table, hash, octave order and int32 saturation as the double path.
 * The double literals below are frozen with {@code new BigDecimal(double)} so the
 * exact path evaluates the same binary64 constants the double path uses.</p>
 */
final class CwgExact {
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal THREE = new BigDecimal(3.0);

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
    private static final BigDecimal MINUS_TWO = new BigDecimal(-2.0);

    private static final BigDecimal TWO_POW_32 = BigDecimal.valueOf(4294967296L);
    private static final BigDecimal FLOAT_LIMIT =
            new BigDecimal(Float.MAX_VALUE / 4.0).multiply(TWO_POW_32);
    private static final MathContext DIVISION = MathContext.DECIMAL128;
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
        BigDecimal select = clamp(CwgExactNoise.normalized(density.selector(), x, y, z)
                .multiply(SELECTOR_FACTOR).add(SELECTOR_OFFSET), ZERO, ONE);
        BigDecimal lowValue = CwgExactNoise.normalized(density.low(), x, y, z);
        BigDecimal highValue = CwgExactNoise.normalized(density.high(), x, y, z);
        BigDecimal depthValue = CwgExactNoise.normalized(density.depth(), x, y, z).multiply(DEPTH_FACTOR);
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
