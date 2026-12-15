package com.farlands.g1.worldgen.cwg;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/**
 * Standalone CWG precision probe. From the repository root in PowerShell:
 *   $cwg = 'mod/src/main/java/com/farlands/g1/worldgen/cwg'
 *   javac -d build/cwg-precision "$cwg/FlowNoise.java" "$cwg/CwgNoise.java" tools/CwgPrecisionProbe.java
 *   java -Xms512m -Xmx512m -cp build/cwg-precision com.farlands.g1.worldgen.cwg.CwgPrecisionProbe baseline
 *   java -Xms512m -Xmx512m -cp build/cwg-precision com.farlands.g1.worldgen.cwg.CwgPrecisionProbe
 */
public final class CwgPrecisionProbe {
    private static final MathContext MC = new MathContext(400, RoundingMode.HALF_EVEN);
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TWO = decimal("2");
    private static final BigDecimal HALF = decimal("0.5");
    private static final BigDecimal THREE = decimal("3");
    private static final BigDecimal FOLD = BigDecimal.valueOf((long) FlowNoise.FOLD_LIMIT);
    private static final BigDecimal MIN_INT = BigDecimal.valueOf(Integer.MIN_VALUE);
    private static final BigDecimal MAX_INT = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final int POINTS = 1225;
    private static final int BATCH = 32;
    private static final int ROUNDS = 7;
    private static final int FRACTION_BITS = 1329;
    private static final BigInteger FIXED_ONE = BigInteger.ONE.shiftLeft(FRACTION_BITS);
    private static final BigInteger FIXED_HALF = FIXED_ONE.shiftRight(1);
    private static final long SEED = 1729;
    private static final int[][] GRADIENTS = gradients();
    private static volatile Object sink;
    private static volatile double doubleSink;

    private record Point(BigDecimal x, BigDecimal y, BigDecimal z) {}
    private record DoublePoint(double x, double y, double z) {}

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static int[][] gradients() {
        int[] x = {1,-1,1,-1,1,-1,1,-1,0,0,0,0,1,0,-1,0};
        int[] y = {1,1,-1,-1,0,0,0,0,1,-1,1,-1,1,-1,1,-1};
        int[] z = {0,0,0,0,1,1,-1,-1,1,1,-1,-1,0,1,0,-1};
        int[][] result = new int[256][];
        Random random = new Random(123456789);
        for (int i = 0; i < result.length; i++) {
            int index = random.nextInt(x.length);
            result[i] = new int[] {x[index], y[index], z[index]};
        }
        return result;
    }

    private record Noise(BigDecimal xz, BigDecimal y, int octaves, int seed,
                         boolean folded, BigDecimal normalization) {
        Noise(double xz, double y, int octaves, int seed, boolean folded) {
            // Promote the exact binary64 constants used by the production constructor.
            this(new BigDecimal(xz), new BigDecimal(y), octaves, seed, folded,
                    ONE.divide(ONE.subtract(ONE.divide(TWO.pow(octaves))), MC));
        }

        BigDecimal normalized(Point point) {
            BigDecimal x = point.x.multiply(xz, MC);
            BigDecimal py = point.y.multiply(y, MC);
            BigDecimal z = point.z.multiply(xz, MC);
            BigDecimal sum = BigDecimal.ZERO;
            BigDecimal amplitude = ONE;
            for (int octave = 0; octave < octaves; octave++) {
                BigDecimal sample = coherent(folded ? fold(x) : x, folded ? fold(py) : py,
                        folded ? fold(z) : z, seed + octave);
                sum = sum.add(sample.multiply(amplitude, MC), MC);
                x = x.multiply(TWO, MC);
                py = py.multiply(TWO, MC);
                z = z.multiply(TWO, MC);
                amplitude = amplitude.multiply(HALF, MC);
            }
            return sum.multiply(normalization, MC).subtract(ONE, MC);
        }
    }

    private static BigDecimal fold(BigDecimal value) {
        if (value.abs().compareTo(FOLD) < 0) {
            return value;
        }
        // Exact remainder avoids the MathContext quotient digit limit.
        return value.multiply(TWO).remainder(FOLD).subtract(FOLD.multiply(
                BigDecimal.valueOf(value.signum())), MC);
    }

    private record Axis(int lower, int upper, BigDecimal u, BigDecimal upperU, BigDecimal s) {
        Axis(BigDecimal coordinate) {
            this(coordinate, CwgPrecisionProbe.lower(coordinate));
        }

        private Axis(BigDecimal coordinate, int lower) {
            this(lower, lower + 1, coordinate.subtract(BigDecimal.valueOf(lower), MC),
                    coordinate.subtract(BigDecimal.valueOf(lower + 1), MC),
                    smooth(coordinate.subtract(BigDecimal.valueOf(lower), MC)));
        }
    }

    private static int lower(BigDecimal coordinate) {
        int truncated = coordinate.compareTo(MIN_INT) <= 0 ? Integer.MIN_VALUE
                : coordinate.compareTo(MAX_INT) >= 0 ? Integer.MAX_VALUE : coordinate.intValue();
        // Legacy floor selects the preceding cell at zero and at negative integers.
        return coordinate.signum() > 0 ? truncated : truncated - 1;
    }

    private static BigDecimal smooth(BigDecimal u) {
        return u.multiply(u, MC).multiply(THREE.subtract(TWO.multiply(u, MC), MC), MC);
    }

    private static BigDecimal mix(BigDecimal a, BigDecimal b, BigDecimal weight) {
        return ONE.subtract(weight, MC).multiply(a, MC).add(weight.multiply(b, MC), MC);
    }

    private static BigDecimal coherent(BigDecimal x, BigDecimal y, BigDecimal z, int seed) {
        Axis ax = new Axis(x);
        Axis ay = new Axis(y);
        Axis az = new Axis(z);
        return mix(plane(ax, ay, az.lower, az.u, seed),
                plane(ax, ay, az.upper, az.upperU, seed), az.s);
    }

    private static BigDecimal plane(Axis x, Axis y, int z, BigDecimal dz, int seed) {
        return mix(row(x, y.lower, y.u, z, dz, seed),
                row(x, y.upper, y.upperU, z, dz, seed), y.s);
    }

    private static BigDecimal row(Axis x, int y, BigDecimal dy, int z, BigDecimal dz, int seed) {
        return mix(gradient(x.lower, y, z, x.u, dy, dz, seed),
                gradient(x.upper, y, z, x.upperU, dy, dz, seed), x.s);
    }

    private static BigDecimal gradient(int x, int y, int z,
            BigDecimal dx, BigDecimal dy, BigDecimal dz, int seed) {
        int hash = FlowNoise.X_NOISE_GEN * x + FlowNoise.Y_NOISE_GEN * y
                + FlowNoise.Z_NOISE_GEN * z + FlowNoise.SEED_NOISE_GEN * seed;
        int[] gradient = GRADIENTS[(hash ^ (hash >> FlowNoise.SHIFT_NOISE_GEN)) & 255];
        return component(dx, gradient[0]).add(component(dy, gradient[1]), MC)
                .add(component(dz, gradient[2]), MC).multiply(HALF, MC).add(HALF, MC);
    }

    private static BigDecimal component(BigDecimal delta, int direction) {
        return switch (direction) {
            case -1 -> delta.negate();
            case 0 -> BigDecimal.ZERO;
            case 1 -> delta;
            default -> throw new AssertionError(direction);
        };
    }

    private static final class Route {
        final Noise[] precise = new Noise[4];
        final CwgNoise[] standard = new CwgNoise[4];

        Route() {
            double selector = 684.412 / 80.0 / 128.0;
            double lowHigh = 684.412 / 32768.0;
            double depth = 200.0 / 32768.0;
            double[] xz = {selector / 4, lowHigh / 4, lowHigh / 4, depth / 4};
            double[] y = {selector / 8, lowHigh / 8, lowHigh / 8, 0};
            Random random = new Random(SEED);
            for (int i = 0; i < xz.length; i++) {
                int octaves = i == 0 ? 8 : 16;
                int seed = CwgNoise.foldSeed(random.nextLong());
                precise[i] = new Noise(xz[i], y[i], octaves, seed, false);
                standard[i] = new CwgNoise(xz[i], y[i], xz[i], octaves, seed, false);
            }
        }

        double density(DoublePoint p) {
            double select = Math.clamp(sample(0, p) * 12.75 + 0.5, 0, 1);
            double low = sample(1, p);
            double high = sample(2, p);
            double depth = sample(3, p) * 1.024;
            if (depth < 0) {
                depth *= -0.3;
            }
            depth = Math.clamp(depth * 3 - 2, -2, 1);
            depth /= depth < 0 ? 2 * 2 * 1.4 : 8;
            depth *= 0.2 * 17 / 64;
            double volatility = p.y < 64 ? 16 : 64;
            return (low + select * (high - low) + depth) * volatility + 64 - p.y;
        }

        double sample(int channel, DoublePoint p) {
            return standard[channel].normalized(p.x, p.y, p.z);
        }

        BigDecimal density(Point p) {
            BigDecimal select = clamp(precise[0].normalized(p).multiply(decimal("12.75"), MC)
                    .add(HALF, MC), BigDecimal.ZERO, ONE);
            BigDecimal low = precise[1].normalized(p);
            BigDecimal high = precise[2].normalized(p);
            BigDecimal depth = precise[3].normalized(p).multiply(decimal("1.024"), MC);
            if (depth.signum() < 0) {
                depth = depth.multiply(decimal("-0.3"), MC);
            }
            depth = clamp(depth.multiply(THREE, MC).subtract(TWO, MC), decimal("-2"), ONE);
            depth = depth.divide(decimal(depth.signum() < 0 ? "5.6" : "8"), MC)
                    .multiply(decimal("0.053125"), MC);
            BigDecimal height = decimal("64");
            BigDecimal volatility = p.y.compareTo(height) < 0 ? decimal("16") : height;
            BigDecimal blend = low.add(select.multiply(high.subtract(low, MC), MC), MC);
            return blend.add(depth, MC).multiply(volatility, MC).add(height, MC).subtract(p.y, MC);
        }
    }

    private static BigDecimal clamp(BigDecimal value, BigDecimal low, BigDecimal high) {
        return value.max(low).min(high);
    }

    private static DoublePoint asDouble(Point point) {
        return new DoublePoint(point.x.doubleValue(), point.y.doubleValue(), point.z.doubleValue());
    }

    private static double compare(Route route, boolean baseline, boolean nearSurface) {
        Random random = new Random(SEED);
        int positive = 0;
        int negative = 0;
        int mismatch = 0;
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        double maxError = 0;
        double minAbs = Double.POSITIVE_INFINITY;
        int count = 1024;
        for (int i = 0; i < count; i++) {
            long x = random.nextInt(-1_000_000, 1_000_001);
            long z = random.nextInt(-1_000_000, 1_000_001);
            long y = nearSurface ? random.nextInt(32, 97) : random.nextInt(-1_000_000, 1_000_001);
            Point point = new Point(BigDecimal.valueOf(x), BigDecimal.valueOf(y), BigDecimal.valueOf(z));
            double standard = route.density(asDouble(point));
            positive += standard > 0 ? 1 : 0;
            negative += standard < 0 ? 1 : 0;
            minimum = Math.min(minimum, standard);
            maximum = Math.max(maximum, standard);
            minAbs = Math.min(minAbs, Math.abs(standard));
            if (!baseline) {
                BigDecimal precise = route.density(point);
                mismatch += precise.signum() == Math.signum(standard) ? 0 : 1;
                maxError = Math.max(maxError, precise.subtract(new BigDecimal(standard)).abs().doubleValue());
            }
        }
        System.out.printf("sign surface=%s n=%d positive=%d negative=%d min=%g max=%g minAbs=%g",
                nearSurface, count, positive, negative, minimum, maximum, minAbs);
        if (!baseline) {
            System.out.printf(" mismatches=%d maxAbsError=%g", mismatch, maxError);
        }
        System.out.println();
        return (count - mismatch) / (double) count;
    }

    private static void bench(String label, int count, Runnable batch) {
        for (int i = 0; i < ROUNDS; i++) {
            batch.run();
        }
        double[] micros = new double[ROUNDS];
        for (int i = 0; i < ROUNDS; i++) {
            long start = System.nanoTime();
            batch.run();
            micros[i] = (System.nanoTime() - start) / (1000.0 * count);
        }
        Arrays.sort(micros);
        double median = micros[ROUNDS / 2];
        System.out.printf("%s n=%d us/op median=%.4f min=%.4f max=%.4f",
                label, count * ROUNDS, median, micros[0], micros[ROUNDS - 1]);
        if (label.endsWith(" density")) {
            System.out.printf(" chunk_ms=%.4f", median * POINTS / 1000);
        }
        System.out.println();
    }

    private static void distances(Route route) {
        for (String scale : new String[] {"0", "1e7", "1e15", "1e307"}) {
            BigDecimal base = decimal(scale);
            Point[] precise = new Point[BATCH];
            DoublePoint[] standard = new DoublePoint[BATCH];
            for (int i = 0; i < BATCH; i++) {
                precise[i] = new Point(base.add(BigDecimal.valueOf(4L * i)), BigDecimal.valueOf(64 + 8L * (i % 5)),
                        base.negate().add(BigDecimal.valueOf(4L * ((i * 11) % BATCH))));
                standard[i] = asDouble(precise[i]);
            }
            Point anchor = new Point(base, BigDecimal.ZERO, base.negate());
            BigDecimal anchorDensity = route.density(anchor);
            BigDecimal neighborDelta = route.density(new Point(base.add(BigDecimal.valueOf(4)),
                    anchor.y, anchor.z)).subtract(anchorDensity);
            require(neighborDelta.signum() != 0, "adjacent lattice sample at " + scale);
            System.out.printf("scale=%s anchor selector=%s / %s density=%s / %s distinctDoubleX=%d%n", scale,
                    route.sample(0, asDouble(anchor)), route.precise[0].normalized(anchor).round(MathContext.DECIMAL64),
                    route.density(asDouble(anchor)), anchorDensity.round(MathContext.DECIMAL64),
                    Arrays.stream(standard).mapToDouble(DoublePoint::x).distinct().count());
            System.out.printf("scale=%s precise density delta at anchor x+4: %s%n",
                    scale, neighborDelta.round(MathContext.DECIMAL64));
            bench(scale + " double normalized selector", BATCH * 32, () -> {
                for (int repeat = 0; repeat < 32; repeat++) {
                    for (DoublePoint p : standard) {
                        doubleSink = route.sample(0, p);
                    }
                }
            });
            bench(scale + " double density", BATCH * 32, () -> {
                for (int repeat = 0; repeat < 32; repeat++) {
                    for (DoublePoint p : standard) {
                        doubleSink = route.density(p);
                    }
                }
            });
            bench(scale + " decimal normalized selector", BATCH, () -> {
                for (Point p : precise) {
                    sink = route.precise[0].normalized(p);
                }
            });
            bench(scale + " decimal normalized low", BATCH, () -> {
                for (Point p : precise) {
                    sink = route.precise[1].normalized(p);
                }
            });
            bench(scale + " decimal density", BATCH, () -> {
                for (Point p : precise) {
                    sink = route.density(p);
                }
            });
        }
    }

    private static BigInteger fixedMultiplyAdd(BigInteger a, BigInteger b, BigInteger c) {
        BigInteger product = a.multiply(b);
        BigInteger truncated = product.shiftRight(FRACTION_BITS);
        BigInteger remainder = product.subtract(truncated.shiftLeft(FRACTION_BITS));
        int comparison = remainder.compareTo(FIXED_HALF);
        if (comparison > 0 || comparison == 0 && truncated.testBit(0)) {
            truncated = truncated.add(BigInteger.ONE);
        }
        return truncated.add(c);
    }

    private static void multiplyAdd() {
        Random random = new Random(SEED);
        int size = 1024;
        BigInteger[][] fixed = new BigInteger[3][size];
        BigDecimal[][] decimals = new BigDecimal[3][size];
        BigDecimal denominator = new BigDecimal(FIXED_ONE);
        for (int operand = 0; operand < 3; operand++) {
            for (int i = 0; i < size; i++) {
                BigInteger bits = new BigInteger(FRACTION_BITS, random).setBit(FRACTION_BITS - 1);
                fixed[operand][i] = (i & (1 << operand)) == 0 ? bits : bits.negate();
                decimals[operand][i] = new BigDecimal(fixed[operand][i]).divide(denominator, MC);
            }
        }
        BigDecimal maxError = BigDecimal.ZERO;
        for (int i = 0; i < size; i++) {
            BigDecimal binary = new BigDecimal(fixedMultiplyAdd(fixed[0][i], fixed[1][i], fixed[2][i]))
                    .divide(denominator);
            BigDecimal result = decimals[0][i].multiply(decimals[1][i], MC).add(decimals[2][i], MC);
            maxError = maxError.max(binary.subtract(result).abs());
        }
        System.out.printf("multiply-add maxAbsDifference=%s%n", maxError.round(MathContext.DECIMAL64));
        // Outputs can exceed 1, where a 400-digit decimal has a 1e-399 ULP.
        require(maxError.compareTo(decimal("1e-399")) < 0, "multiply-add error");
        bench("decimal multiply-add", size * 16, () -> {
            for (int repeat = 0; repeat < 16; repeat++) {
                for (int i = 0; i < size; i++) {
                    sink = decimals[0][i].multiply(decimals[1][i], MC).add(decimals[2][i], MC);
                }
            }
        });
        bench("Q1329 multiply-add", size * 16, () -> {
            for (int repeat = 0; repeat < 16; repeat++) {
                for (int i = 0; i < size; i++) {
                    sink = fixedMultiplyAdd(fixed[0][i], fixed[1][i], fixed[2][i]);
                }
            }
        });
    }

    private static void require(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        boolean baseline = args.length == 1 && args[0].equals("baseline");
        System.out.printf("cwg-precision-probe-v1 baseline=%s java=%s seed=%d MC=%s offset=0 factor=1%n",
                baseline, System.getProperty("java.runtime.version"), SEED, MC);
        Route route = new Route();
        require(compare(route, baseline, false) >= 0.999, "near-domain signs");
        require(compare(route, baseline, true) >= 0.999, "surface signs");
        if (!baseline) {
            require(lower(decimal("-0.25")) == -1 && lower(ONE.negate()) == -2 && lower(BigDecimal.ZERO) == -1,
                    "legacy floor");
            require(new Axis(decimal("1e307")).upper == Integer.MIN_VALUE
                    && lower(decimal("-1e307")) == Integer.MAX_VALUE, "saturation and wrap");
            require(fold(FOLD).equals(FOLD.negate()) && fold(FOLD.negate()).equals(FOLD), "fold boundary");
            require(fixedMultiplyAdd(BigInteger.ONE.negate(), FIXED_HALF, BigInteger.ZERO).signum() == 0
                    && fixedMultiplyAdd(BigInteger.valueOf(3), FIXED_HALF, BigInteger.ZERO)
                            .equals(BigInteger.TWO), "fixed-point half-even ties");
            distances(route);
            multiplyAdd();
            System.out.println("PASS cwg-precision-probe-v1");
        }
    }
}
