package com.farlands.g1.worldgen.pre118;

import java.util.Random;
import java.math.BigInteger;

/** Default 1.12.2 overworld density and surface, with pre118 carvers. */
final class Release112Terrain {
    static final int HEIGHT = 256, SEA_LEVEL = 63, AIR = 0, STONE = 1, WATER = 9;
    private static final int LEVELS = 33;
    private static final float COORDINATE_SCALE = 684.412f;
    private static final float[] BIOME_WEIGHTS = new float[25];

    static {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BIOME_WEIGHTS[x + 2 + (z + 2) * 5] = 10.0f / (float) Math.sqrt(x * x + z * z + 0.2f);
            }
        }
    }

    private final boolean folded;
    private final Release112Biomes biomes;
    private final Release112Octaves lower, upper, main, depth;
    private final Release112Surface surface;
    private final Release112Carvers carvers;

    Release112Terrain(long seed, boolean folded) {
        this.folded = folded;
        carvers = new Release112Carvers(seed);
        biomes = new Release112Biomes(seed);
        Random random = new Random(seed);
        lower = new Release112Octaves(random, 16);
        upper = new Release112Octaves(random, 16);
        main = new Release112Octaves(random, 8);
        surface = new Release112Surface(seed, new Release112Simplex(random, 4));
        // The unused scale octaves still consume the original random sequence.
        new Release112Octaves(random, 10);
        depth = new Release112Octaves(random, 16);
    }

    record Chunk(int[][] blocks, int[] biomes) {}

    Chunk carvedChunk(BigInteger chunkX, BigInteger chunkZ) {
        Chunk chunk = fill(chunkX, chunkZ);
        carvers.caves(chunkX, chunkZ, chunk.blocks(), chunk.biomes());
        carvers.ravines(chunkX, chunkZ, chunk.blocks(), chunk.biomes(), true);
        applySurface(chunkX, chunkZ, chunk);
        return chunk;
    }

    Chunk fill(BigInteger chunkX, BigInteger chunkZ) {
        // GenLayer uses legacy signed 32-bit block coordinates.
        int blockX = chunkX.intValue() << 4, blockZ = chunkZ.intValue() << 4;
        double sampleX = latticeOrigin(chunkX), sampleZ = latticeOrigin(chunkZ);
        biomes.startChunk();
        double[][][] density = new double[5][5][];
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                density[x][z] = density(sampleX, sampleZ, blockX >> 2, blockZ >> 2, x, z);
            }
        }
        int[][] blocks = new int[256][];
        int[] surfaceBiomes = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int index = x + z * 16;
                surfaceBiomes[index] = biomes.surface(blockX + x, blockZ + z);
                blocks[index] = interpolate(density, x, z);
            }
        }
        return new Chunk(blocks, surfaceBiomes);
    }

    void applySurface(BigInteger chunkX, BigInteger chunkZ, Chunk chunk) {
        int blockX = chunkX.intValue() << 4, blockZ = chunkZ.intValue() << 4;
        Random random = new Random(chunkX.longValue() * 341873128712L + chunkZ.longValue() * 132897987541L);
        // The surface pass visits local X first within each Z row. Its biome routine
        // receives transposed local offsets and reverses them when indexing the primer.
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int index = x + z * 16;
                surface.apply(chunk.blocks()[index], chunk.biomes()[index],
                        blockX + z, blockZ + x, blockX + x, blockZ + z, random);
            }
        }
    }

    private static double latticeOrigin(BigInteger chunk) {
        // At extreme distances bound the input to keep the extrapolated fade polynomial finite
        // even when both axes exceed the legacy lattice's signed int range.
        double limit = 0x1.0p48;
        return Math.clamp(chunk.shiftLeft(2).doubleValue(), -limit, limit);
    }

    private double[] density(double startX, double startZ, int biomeX, int biomeZ, int x, int z) {
        float totalWeight = 0, totalDepth = 0, totalScale = 0;
        int gx = biomeX + x, gz = biomeZ + z;
        float center = generationBiome(gx, gz).depth();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                var biome = generationBiome(gx + dx, gz + dz);
                float weight = BIOME_WEIGHTS[dx + 2 + (dz + 2) * 5] / (biome.depth() + 2.0f);
                if (biome.depth() > center) weight /= 2.0f;
                totalWeight += weight;
                totalDepth += biome.depth() * weight;
                totalScale += biome.scale() * weight;
            }
        }
        double biomeDepth = (totalDepth / totalWeight * 4.0f - 1.0f) / 8.0f;
        double biomeScale = totalScale / totalWeight * 0.9f + 0.1f;
        double depthOffset = depth.release112Column(startX, startZ, x, z, 200, 1, 1, folded)[0] / 8000;
        if (depthOffset < 0) depthOffset = -depthOffset * 0.3;
        depthOffset = depthOffset * 3 - 2;
        depthOffset = depthOffset < 0 ? Math.max(-1, depthOffset / 2) / 1.4 / 2 : Math.min(1, depthOffset) / 8;
        double middle = 8.5 + (biomeDepth + depthOffset * 0.2) * 8.5 / 8 * 4;

        double[] lo = lower.release112Column(startX, startZ, x, z, COORDINATE_SCALE, COORDINATE_SCALE, LEVELS, folded);
        double[] hi = upper.release112Column(startX, startZ, x, z, COORDINATE_SCALE, COORDINATE_SCALE, LEVELS, folded);
        double[] mix = main.release112Column(startX, startZ, x, z, COORDINATE_SCALE / 80f,
                COORDINATE_SCALE / 160f, LEVELS, folded);
        for (int y = 0; y < LEVELS; y++) {
            double stretch = (y - middle) * 12 * 128 / 256 / biomeScale;
            if (stretch < 0) stretch *= 4;
            double a = lo[y] / 512, b = hi[y] / 512, t = (mix[y] / 10 + 1) / 2;
            double value = (t < 0 ? a : t > 1 ? b : a + (b - a) * t) - stretch;
            if (y > 29) {
                double slide = (float) (y - 29) / 3.0f;
                value = value * (1 - slide) - 10 * slide;
            }
            lo[y] = value;
        }
        return lo;
    }

    private Release112Biomes.Biome generationBiome(int x, int z) {
        return Release112Biomes.biome(biomes.generation(x, z));
    }

    private static int[] interpolate(double[][][] density, int x, int z) {
        int[] blocks = new int[HEIGHT];
        int gx = x >> 2, gz = z >> 2;
        double[] near = density[gx][gz], far = density[gx][gz + 1];
        double[] nextNear = density[gx + 1][gz], nextFar = density[gx + 1][gz + 1];
        for (int y = 0; y < LEVELS - 1; y++) {
            double a = near[y], b = far[y], c = nextNear[y], d = nextFar[y];
            double da = (near[y + 1] - a) * 0.125, db = (far[y + 1] - b) * 0.125;
            double dc = (nextNear[y + 1] - c) * 0.125, dd = (nextFar[y + 1] - d) * 0.125;
            for (int dy = 0; dy < 8; dy++) {
                double start = a, end = b, startStep = (c - a) * 0.25, endStep = (d - b) * 0.25;
                for (int dx = 0; dx < (x & 3); dx++) {
                    start += startStep;
                    end += endStep;
                }
                double step = (end - start) * 0.25;
                double value = start - step;
                for (int dz = 0; dz <= (z & 3); dz++) value += step;
                int blockY = y * 8 + dy;
                blocks[blockY] = value > 0 ? STONE : blockY < SEA_LEVEL ? WATER : AIR;
                a += da;
                b += db;
                c += dc;
                d += dd;
            }
        }
        return blocks;
    }

}
