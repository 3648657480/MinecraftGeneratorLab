package com.generatorlab.api.exact;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Arithmetic used by the GeneratorLab-defined exact profile.
 *
 * <p>These helpers do not try to reproduce Minecraft/CWG rounding. Coordinate
 * scaling and add/sub/mul/lerp are <em>unlimited precision</em>: rounding a
 * 1e307 coordinate to 34 significant digits would erase the per-block
 * fractional part before a noise primitive can see it. Division uses
 * {@link MathContext#DECIMAL128}; noise interpolation uses 34-digit residuals
 * after splitting an unlimited-precision coordinate. Portable generators
 * should keep using the double helpers in {@code GenMath}.</p>
 */
public final class ExactMath {
    public static final MathContext CONTEXT = MathContext.DECIMAL128;
    private static final BigDecimal OUTPUT_LIMIT = new BigDecimal("1.0E30");

    private ExactMath() {
    }

    public static BigDecimal add(BigDecimal a, BigDecimal b) {
        return a.add(b);
    }

    public static BigDecimal sub(BigDecimal a, BigDecimal b) {
        return a.subtract(b);
    }

    public static BigDecimal mul(BigDecimal a, BigDecimal b) {
        return a.multiply(b);
    }

    public static BigDecimal div(BigDecimal a, BigDecimal b) {
        return a.divide(b, CONTEXT);
    }

    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    public static BigDecimal max(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    public static BigDecimal abs(BigDecimal value) {
        return value.abs();
    }

    public static BigDecimal neg(BigDecimal value) {
        return value.negate();
    }

    public static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (value.compareTo(min) < 0) {
            return min;
        }
        return value.compareTo(max) > 0 ? max : value;
    }

    public static BigDecimal lerp(BigDecimal delta, BigDecimal start, BigDecimal end) {
        return add(start, mul(delta, sub(end, start)));
    }

    /** Convenience for generated constants without exposing double formatting. */
    public static BigDecimal number(String decimal) {
        return new BigDecimal(decimal);
    }

    /**
     * Fixed final-density narrowing: clamp to +/-1.0E30, then convert to float.
     * The clamp prevents an exact intermediate from turning into +/-Infinity.
     */
    public static float toDensity(BigDecimal value) {
        if (value == null) {
            throw new NullPointerException("value");
        }
        if (value.compareTo(OUTPUT_LIMIT) > 0) {
            return OUTPUT_LIMIT.floatValue();
        }
        if (value.compareTo(OUTPUT_LIMIT.negate()) < 0) {
            return OUTPUT_LIMIT.negate().floatValue();
        }
        return value.floatValue();
    }
}
