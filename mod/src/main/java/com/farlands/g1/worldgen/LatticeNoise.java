package com.farlands.g1.worldgen;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

final class LatticeNoise {
    private static final BigInteger MASK = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
    private static final BigInteger GAMMA = new BigInteger("9e3779b97f4a7c15", 16);
    private static final BigInteger MIX_1 = new BigInteger("bf58476d1ce4e5b9", 16);
    private static final BigInteger MIX_2 = new BigInteger("94d049bb133111eb", 16);
    private static final int COARSE_SIZE = 32;
    private static final int FINE_SIZE = COARSE_SIZE / 2;
    private final LatticeCache coarseCache;
    private final LatticeCache fineCache;

    LatticeNoise(long seed) {
        coarseCache = new LatticeCache(seed);
        fineCache = new LatticeCache(seed + 1);
    }

    ColumnSampler column(BigInteger x, int firstY, BigInteger z) {
        Axis ax = split(x);
        Axis ay = split(BigInteger.valueOf(firstY));
        Axis az = split(z);
        return new ColumnSampler(new OctaveColumn(ax, ay, az, coarseCache, COARSE_SIZE),
                new OctaveColumn(fineAxis(ax), fineAxis(ay), fineAxis(az), fineCache, FINE_SIZE));
    }

    static final class ColumnSampler {
        private final OctaveColumn coarse;
        private final OctaveColumn fine;

        private ColumnSampler(OctaveColumn coarse, OctaveColumn fine) {
            this.coarse = coarse;
            this.fine = fine;
        }

        double sample() {
            return 6.0 * coarse.sample() + fine.sample();
        }

        void advance(int blocks) {
            coarse.advance(blocks);
            fine.advance(blocks);
        }
    }

    private static final class OctaveColumn {
        private final double cellSize;
        private final LatticeColumn x0z0;
        private final LatticeColumn x1z0;
        private final LatticeColumn x0z1;
        private final LatticeColumn x1z1;
        private final double weightX;
        private final double weightZ;
        private BigInteger y0;
        private BigInteger y1;
        private double fractionY;

        OctaveColumn(Axis ax, Axis ay, Axis az, LatticeCache cache, int cellSize) {
            this.cellSize = cellSize;
            BigInteger x1 = ax.cell.add(BigInteger.ONE);
            BigInteger z1 = az.cell.add(BigInteger.ONE);
            x0z0 = cache.column(ax.cell, az.cell);
            x1z0 = cache.column(x1, az.cell);
            x0z1 = cache.column(ax.cell, z1);
            x1z1 = cache.column(x1, z1);
            weightX = smooth(ax.fraction / this.cellSize);
            weightZ = smooth(az.fraction / this.cellSize);
            y0 = ay.cell;
            y1 = y0.add(BigInteger.ONE);
            fractionY = ay.fraction;
        }

        double sample() {
            double weightY = smooth(fractionY / cellSize);
            double z0y0 = lerp(x0z0.value(y0), x1z0.value(y0), weightX);
            double z0y1 = lerp(x0z0.value(y1), x1z0.value(y1), weightX);
            double z1y0 = lerp(x0z1.value(y0), x1z1.value(y0), weightX);
            double z1y1 = lerp(x0z1.value(y1), x1z1.value(y1), weightX);
            return lerp(lerp(z0y0, z0y1, weightY), lerp(z1y0, z1y1, weightY), weightZ);
        }

        void advance(int blocks) {
            // The vertical sampling step fits within a lattice cell.
            fractionY += blocks;
            if (fractionY >= cellSize) {
                fractionY -= cellSize;
                y0 = y1;
                y1 = y1.add(BigInteger.ONE);
            }
        }
    }

    private static final class LatticeCache {
        private final long seed;
        private final Map<HorizontalCell, LatticeColumn> columns = new HashMap<>();

        LatticeCache(long seed) {
            this.seed = seed;
        }

        LatticeColumn column(BigInteger x, BigInteger z) {
            return columns.computeIfAbsent(new HorizontalCell(x, z), cell -> new LatticeColumn(cell, seed));
        }
    }

    private static final class LatticeColumn {
        private final HorizontalCell cell;
        private final long seed;
        private final Map<BigInteger, Double> values = new HashMap<>();

        LatticeColumn(HorizontalCell cell, long seed) {
            this.cell = cell;
            this.seed = seed;
        }

        double value(BigInteger y) {
            return values.computeIfAbsent(y, cellY -> LatticeNoise.value(cell.x, cellY, cell.z, seed));
        }
    }

    private record HorizontalCell(BigInteger x, BigInteger z) {}

    private static Axis split(BigInteger coordinate) {
        BigInteger cellSize = BigInteger.valueOf(COARSE_SIZE);
        BigInteger[] parts = coordinate.divideAndRemainder(cellSize);
        BigInteger cell = parts[0];
        BigInteger frac = parts[1];
        // Adjust truncating division so frac = coordinate - cell * cellSize is nonnegative.
        if (frac.signum() < 0) {
            cell = cell.subtract(BigInteger.ONE);
            frac = frac.add(cellSize);
        }
        // The remainder is in [0, 32), so conversion to double is exact.
        return new Axis(cell, frac.doubleValue());
    }

    private static Axis fineAxis(Axis coarse) {
        BigInteger cell = coarse.cell.shiftLeft(1);
        if (coarse.fraction >= FINE_SIZE) {
            return new Axis(cell.add(BigInteger.ONE), coarse.fraction - FINE_SIZE);
        }
        return new Axis(cell, coarse.fraction);
    }

    static double smooth(double u) {
        return u * u * (3.0 - 2.0 * u);
    }

    static BigInteger hash(BigInteger x, BigInteger y, BigInteger z, long seed) {
        BigInteger state = mix(BigInteger.valueOf(seed).and(MASK));
        state = fold(state, x, GAMMA);
        state = fold(state, y, MIX_1);
        return fold(state, z, MIX_2);
    }

    private static BigInteger fold(BigInteger state, BigInteger coordinate, BigInteger axisTag) {
        // Mix the sign, every 64-bit word, and a final axis boundary.
        boolean negative = coordinate.signum() < 0;
        state = mix(negative ? state.xor(MASK) : state);
        BigInteger remaining = negative ? coordinate.not() : coordinate;
        while (remaining.signum() != 0) {
            state = mix(state.xor(remaining.and(MASK)));
            remaining = remaining.shiftRight(64);
        }
        return mix(state.xor(axisTag));
    }

    private static BigInteger mix(BigInteger bits) {
        bits = bits.add(GAMMA).and(MASK);
        bits = bits.xor(bits.shiftRight(30)).multiply(MIX_1).and(MASK);
        bits = bits.xor(bits.shiftRight(27)).multiply(MIX_2).and(MASK);
        return bits.xor(bits.shiftRight(31));
    }

    private static double value(BigInteger x, BigInteger y, BigInteger z, long seed) {
        return hash(x, y, z, seed).shiftRight(11).doubleValue() * 0x1.0p-52 - 1.0;
    }

    static double lerp(double a, double b, double weight) {
        return a + (b - a) * weight;
    }

    private record Axis(BigInteger cell, double fraction) {}
}
