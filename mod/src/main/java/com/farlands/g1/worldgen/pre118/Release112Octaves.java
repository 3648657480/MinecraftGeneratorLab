package com.farlands.g1.worldgen.pre118;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Random;

/** The 1.12.2 Improved noise batch sampler, with optional vanilla coordinate folding. */
final class Release112Octaves {
    static final long EXACT_THRESHOLD = 1L << 36;
    private static final BigDecimal THRESHOLD = BigDecimal.valueOf(EXACT_THRESHOLD);
    private final Improved[] layers;

    Release112Octaves(Random random, int count) {
        layers = new Improved[count];
        Arrays.setAll(layers, i -> new Improved(random));
    }

    double[] release112Column(double startX, double startZ, int x, int z, double horizontal,
                              double vertical, int levels, boolean folded) {
        double[] result = new double[levels];
        double frequency = 1;
        for (Improved layer : layers) {
            double sampleX = startX * frequency * horizontal;
            double sampleZ = startZ * frequency * horizontal;
            if (folded) {
                sampleX = fold(sampleX);
                sampleZ = fold(sampleZ);
            }
            layer.addColumn(result, sampleX + x * (horizontal * frequency),
                    sampleZ + z * (horizontal * frequency), vertical * frequency, 1 / frequency);
            frequency *= 0.5;
        }
        return result;
    }

    BigDecimal[] exactColumn(BigDecimal startX, BigDecimal startZ, int x, int z,
                             double horizontal, double vertical, int levels) {
        BigDecimal[] result = new BigDecimal[levels];
        Arrays.fill(result, BigDecimal.ZERO);
        double[] legacy = new double[levels];
        BigDecimal latticeX = startX.add(BigDecimal.valueOf(x));
        BigDecimal latticeZ = startZ.add(BigDecimal.valueOf(z));
        double frequency = 1;
        for (Improved layer : layers) {
            double step = horizontal * frequency;
            BigDecimal scale = new BigDecimal(step);
            BigDecimal sampleX = latticeX.multiply(scale);
            BigDecimal sampleZ = latticeZ.multiply(scale);
            if (sampleX.abs().compareTo(THRESHOLD) > 0 || sampleZ.abs().compareTo(THRESHOLD) > 0) {
                layer.addExactColumn(result, sampleX, sampleZ, vertical * frequency, 1 / frequency);
            } else {
                Arrays.fill(legacy, 0);
                layer.addColumn(legacy, startX.doubleValue() * frequency * horizontal + x * step,
                        startZ.doubleValue() * frequency * horizontal + z * step,
                        vertical * frequency, 1 / frequency);
                for (int y = 0; y < levels; y++) {
                    result[y] = result[y].add(new BigDecimal(legacy[y]));
                }
            }
            frequency *= 0.5;
        }
        return result;
    }

    private static final class Improved {
        private static final int[] GRAD_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
        private static final int[] GRAD_Y = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
        private static final int[] GRAD_Z = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};
        private final int[] permutation;
        private final double offsetX;
        private final double offsetY;
        private final double offsetZ;

        Improved(Random random) {
            offsetX = random.nextDouble() * 256;
            offsetY = random.nextDouble() * 256;
            offsetZ = random.nextDouble() * 256;
            permutation = noisePermutation(random);
        }

        void addColumn(double[] result, double sampleX, double sampleZ, double stepY, double amplitude) {
            double x = sampleX + offsetX;
            double z = sampleZ + offsetZ;
            int latticeX = classicFloor(x);
            int latticeZ = classicFloor(z);
            x -= latticeX;
            z -= latticeZ;
            double u = fade(x);
            double w = fade(z);
            int ix = latticeX & 255;
            int iz = latticeZ & 255;

            // The height-1 batch has its own XZ path with Y fixed at zero.
            if (result.length == 1) {
                // The first corner is the only one using the two-term gradient.
                int a = permutation[permutation[permutation[ix]] + iz] & 15;
                int b = permutation[permutation[permutation[ix + 1]] + iz] & 15;
                double front = lerp(u, GRAD_X[a] * x + GRAD_Z[a] * z,
                        GRAD_X[b] * (x - 1) + GRAD_Y[b] * 0.0 + GRAD_Z[b] * z);
                double back = row(ix, 0, iz + 1, x, 0, z - 1, u);
                result[0] += lerp(w, front, back) * amplitude;
                return;
            }

            int lastY = -1;
            double frontBottom = 0;
            double frontTop = 0;
            double backBottom = 0;
            double backTop = 0;
            for (int row = 0; row < result.length; row++) {
                double y = row * stepY + offsetY;
                int latticeY = classicFloor(y);
                y -= latticeY;
                int iy = latticeY & 255;
                // Old bulk sampler retains these gradient lerps within the same Y cell.
                if (iy != lastY) {
                    frontBottom = row(ix, iy, iz, x, y, z, u);
                    frontTop = row(ix, iy + 1, iz, x, y - 1, z, u);
                    backBottom = row(ix, iy, iz + 1, x, y, z - 1, u);
                    backTop = row(ix, iy + 1, iz + 1, x, y - 1, z - 1, u);
                    lastY = iy;
                }
                double v = fade(y);
                result[row] += lerp(w, lerp(v, frontBottom, frontTop), lerp(v, backBottom, backTop)) * amplitude;
            }
        }

        private double row(int ix, int iy, int iz, double x, double y, double z, double u) {
            int a = permutation[permutation[ix] + iy] + iz;
            int b = permutation[permutation[ix + 1] + iy] + iz;
            int ga = permutation[a] & 15, gb = permutation[b] & 15;
            return lerp(u, GRAD_X[ga] * x + GRAD_Y[ga] * y + GRAD_Z[ga] * z,
                    GRAD_X[gb] * (x - 1) + GRAD_Y[gb] * y + GRAD_Z[gb] * z);

        }

        void addExactColumn(BigDecimal[] result, BigDecimal sampleX, BigDecimal sampleZ,
                            double stepY, double amplitude) {
            BigDecimal x = sampleX.add(new BigDecimal(offsetX));
            BigDecimal z = sampleZ.add(new BigDecimal(offsetZ));
            int latticeX = classicFloor(x);
            int latticeZ = classicFloor(z);
            x = x.subtract(BigDecimal.valueOf(latticeX));
            z = z.subtract(BigDecimal.valueOf(latticeZ));
            BigDecimal u = exactFade(x);
            BigDecimal w = exactFade(z);
            BigDecimal xm = x.subtract(BigDecimal.ONE);
            BigDecimal zm = z.subtract(BigDecimal.ONE);
            BigDecimal weight = BigDecimal.valueOf(amplitude);
            int ix = latticeX & 255;
            int iz = latticeZ & 255;

            if (result.length == 1) {
                BigDecimal front = exactRow(ix, 0, iz, x, xm, BigDecimal.ZERO, z, u);
                BigDecimal back = exactRow(ix, 0, iz + 1, x, xm, BigDecimal.ZERO, zm, u);
                result[0] = result[0].add(exactLerp(w, front, back).multiply(weight));
                return;
            }

            int lastY = -1;
            BigDecimal bottom = BigDecimal.ZERO;
            BigDecimal top = BigDecimal.ZERO;
            for (int row = 0; row < result.length; row++) {
                double y = row * stepY + offsetY;
                int latticeY = classicFloor(y);
                y -= latticeY;
                int iy = latticeY & 255;
                // Keep the legacy bulk sampler's Y-cell cache. XZ and Y lerps commute in exact arithmetic.
                if (iy != lastY) {
                    BigDecimal dy = new BigDecimal(y);
                    BigDecimal ym = dy.subtract(BigDecimal.ONE);
                    bottom = exactLerp(w, exactRow(ix, iy, iz, x, xm, dy, z, u),
                            exactRow(ix, iy, iz + 1, x, xm, dy, zm, u));
                    top = exactLerp(w, exactRow(ix, iy + 1, iz, x, xm, ym, z, u),
                            exactRow(ix, iy + 1, iz + 1, x, xm, ym, zm, u));
                    lastY = iy;
                }
                result[row] = result[row].add(exactLerp(exactFade(new BigDecimal(y)), bottom, top).multiply(weight));
            }
        }

        private BigDecimal exactRow(int ix, int iy, int iz, BigDecimal x, BigDecimal xm,
                                    BigDecimal y, BigDecimal z, BigDecimal u) {
            int a = permutation[permutation[ix] + iy] + iz;
            int b = permutation[permutation[ix + 1] + iy] + iz;
            return exactLerp(u, gradient(permutation[a] & 15, x, y, z),
                    gradient(permutation[b] & 15, xm, y, z));
        }

        private static BigDecimal gradient(int i, BigDecimal x, BigDecimal y, BigDecimal z) {
            return component(GRAD_X[i], x).add(component(GRAD_Y[i], y)).add(component(GRAD_Z[i], z));
        }

        private static BigDecimal component(int coefficient, BigDecimal offset) {
            return switch (coefficient) {
                case 1 -> offset;
                case -1 -> offset.negate();
                default -> BigDecimal.ZERO;
            };
        }
    }

    private static double fold(double coordinate) {
        long integer = (long) Math.floor(coordinate);
        return coordinate - integer + integer % 16_777_216L;
    }

    static int[] noisePermutation(Random random) {
        int[] permutation = new int[512];
        for (int i = 0; i < 256; i++) {
            permutation[i] = i;
        }
        for (int i = 0; i < 256; i++) {
            int swap = i + random.nextInt(256 - i);
            int entry = permutation[swap];
            permutation[swap] = permutation[i];
            permutation[i] = entry;
            permutation[i + 256] = entry;
        }
        return permutation;
    }

    private static int classicFloor(double value) {
        int narrowed = (int) value;
        return value < narrowed ? narrowed - 1 : narrowed;
    }

    private static int classicFloor(BigDecimal value) {
        // Match the saturating Java cast and subsequent int subtraction, including MIN_VALUE wrap.
        int narrowed = value.max(BigDecimal.valueOf(Integer.MIN_VALUE))
                .min(BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
        return value.compareTo(BigDecimal.valueOf(narrowed)) < 0 ? narrowed - 1 : narrowed;
    }

    private static BigDecimal exactFade(BigDecimal value) {
        BigDecimal square = value.multiply(value);
        return square.multiply(value).multiply(value.multiply(BigDecimal.valueOf(6))
                .subtract(BigDecimal.valueOf(15)).multiply(value).add(BigDecimal.TEN));
    }

    private static BigDecimal exactLerp(BigDecimal t, BigDecimal a, BigDecimal b) {
        return a.add(t.multiply(b.subtract(a)));
    }

    private static double fade(double fraction) {
        return fraction * fraction * fraction * (fraction * (fraction * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }
}
