package com.farlands.g1.worldgen.cwg;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Exact Flow Noise evaluation for CWG: same gradient table, hash, octave order,
 * fold rule and int32 saturation as the double path.
 */
final class CwgExactNoise {
    private static final BigDecimal TWO = new BigDecimal(2.0);
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal THREE = new BigDecimal(3.0);
    private static final BigDecimal FOLD_LIMIT = new BigDecimal(1073741824.0);
    private static final BigDecimal GRADIENT_OFFSET = new BigDecimal(0.5);
    private static final BigDecimal INTEGER_MAX = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final BigDecimal INTEGER_MIN = BigDecimal.valueOf(Integer.MIN_VALUE);

    private CwgExactNoise() {}

    static BigDecimal normalized(CwgNoise noise, BigDecimal x, BigDecimal y, BigDecimal z) {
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
}
