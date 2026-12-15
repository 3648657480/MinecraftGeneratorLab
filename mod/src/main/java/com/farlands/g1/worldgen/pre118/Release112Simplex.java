package com.farlands.g1.worldgen.pre118;

import java.util.Arrays;
import java.util.Random;

/** The surface, biome temperature and clay fields use 2D Simplex octaves. */
final class Release112Simplex {
    private static final int[] GRAD_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0};
    private static final int[] GRAD_Z = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1};
    private static final double SKEW = (Math.sqrt(3) - 1) / 2;
    private static final double UNSKEW = (3 - Math.sqrt(3)) / 6;
    private final Layer[] layers;

    Release112Simplex(Random random, int count) {
        layers = new Layer[count];
        Arrays.setAll(layers, i -> new Layer(random));
    }

    double surface(int x, int z) {
        double result = 0, frequency = 1;
        for (Layer layer : layers) {
            double step = 0.0625 * frequency;
            result += layer.sample(x * step + layer.offsetX, z * step + layer.offsetZ) * (0.55 / frequency);
            frequency *= 0.5;
        }
        return result;
    }

    double value(double x, double z) {
        double result = 0, frequency = 1;
        for (Layer layer : layers) {
            result += layer.sample(x * frequency, z * frequency) / frequency;
            frequency *= 0.5;
        }
        return result;
    }

    private static final class Layer {
        private final int[] permutation;
        private final double offsetX, offsetZ;

        Layer(Random random) {
            offsetX = random.nextDouble() * 256;
            offsetZ = random.nextDouble() * 256;
            random.nextDouble(); // Third offset belongs to the original noise state.
            permutation = Release112Octaves.noisePermutation(random);
        }

        double sample(double x, double z) {
            double skew = (x + z) * SKEW;
            int ix = fastFloor(x + skew), iz = fastFloor(z + skew);
            double unskew = (ix + iz) * UNSKEW;
            double dx = x - (ix - unskew), dz = z - (iz - unskew);
            int stepX = dx > dz ? 1 : 0, stepZ = 1 - stepX;
            ix &= 255;
            iz &= 255;
            double first = corner(ix, iz, dx, dz);
            double second = corner(ix + stepX, iz + stepZ, dx - stepX + UNSKEW, dz - stepZ + UNSKEW);
            double third = corner(ix + 1, iz + 1, dx - 1 + 2 * UNSKEW, dz - 1 + 2 * UNSKEW);
            return 70 * (first + second + third);
        }

        private double corner(int x, int z, double dx, double dz) {
            double weight = 0.5 - dx * dx - dz * dz;
            if (weight < 0) return 0;
            weight *= weight;
            int gradient = permutation[x + permutation[z]] % 12;
            return weight * weight * (GRAD_X[gradient] * dx + GRAD_Z[gradient] * dz);
        }

        private static int fastFloor(double value) {
            return value > 0 ? (int) value : (int) value - 1;
        }
    }
}
