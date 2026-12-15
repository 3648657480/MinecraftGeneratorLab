package com.farlands.g1.worldgen.pre118;

import java.util.Arrays;
import java.util.Random;

import static java.lang.Math.max;

/** Biome surface replacement and bedrock, using legacy block IDs plus metadata. */
final class Release112Surface {
    private static final int AIR = Release112Terrain.AIR, STONE = Release112Terrain.STONE,
            WATER = Release112Terrain.WATER, SEA = Release112Terrain.SEA_LEVEL;
    private static final int GRASS = 2, DIRT = 3, BEDROCK = 7, SAND = 12, GRAVEL = 13,
            SANDSTONE = 24, ICE = 79, LILY = 111, COLORED_CLAY = 159, CLAY = 172, RED_SANDSTONE = 179;
    private static final int COARSE_DIRT = DIRT | (1 << 12), PODZOL = DIRT | (2 << 12);
    private static final int ORANGE_CLAY = COLORED_CLAY | (1 << 12);
    private static final Release112Simplex SWAMP_NOISE = new Release112Simplex(new Random(2345), 1);
    private final long seed;
    private final Release112Simplex noise;
    private Mesa mesa;

    Release112Surface(long seed, Release112Simplex noise) {
        this.seed = seed;
        this.noise = noise;
    }

    void apply(int[] blocks, int id, int x, int z, int primerX, int primerZ, Random random) {
        var biome = Release112Biomes.biome(id);
        double value = noise.surface(primerX, primerZ);
        if (biome.family().equals("mesa")) {
            if (mesa == null) mesa = new Mesa(seed);
            mesa.apply(blocks, id, biome, x, z, value, random);
            return;
        }
        int defaultTop = biome.top(), defaultFiller = biome.filler();
        if (biome.family().equals("hills")) {
            if ((id == 131 || id == 162) && (value < -1.0 || value > 2.0)) defaultTop = defaultFiller = GRAVEL;
            else if (value > 1.0 && id != 34) defaultTop = defaultFiller = STONE;
        } else if (id == 32 || id == 33 || id == 160 || id == 161) {
            if (value > 1.75) defaultTop = COARSE_DIRT;
            else if (value > -0.95) defaultTop = PODZOL;
        } else if (id == 163 || id == 164) {
            if (value > 1.75) defaultTop = defaultFiller = STONE;
            else if (value > -0.5) defaultTop = COARSE_DIRT;
        } else if (biome.family().equals("swamp")) {
            swampWater(blocks, x, z);
        }

        int top = defaultTop, filler = defaultFiller, remaining = -1;
        int thickness = thickness(value, random);
        for (int y = blocks.length - 1; y >= 0; y--) {
            if (y <= random.nextInt(5)) {
                blocks[y] = BEDROCK;
            } else if (blocks[y] == AIR) {
                remaining = -1;
            } else if (blocks[y] == STONE) {
                if (remaining == -1) {
                    if (thickness <= 0) {
                        top = AIR;
                        filler = STONE;
                    } else if (y >= SEA - 4 && y <= SEA + 1) {
                        top = defaultTop;
                        filler = defaultFiller;
                    }
                    if (y < SEA && top == AIR) top = biome.temperature() < 0.15f ? ICE : WATER;
                    remaining = thickness;
                    if (y >= SEA - 1) {
                        blocks[y] = top;
                    } else if (y < SEA - 7 - thickness) {
                        top = AIR;
                        filler = STONE;
                        blocks[y] = GRAVEL;
                    } else {
                        blocks[y] = filler;
                    }
                } else if (remaining > 0) {
                    remaining--;
                    blocks[y] = filler;
                    if (remaining == 0 && (filler & 0xfff) == SAND && thickness > 1) {
                        remaining = random.nextInt(4) + max(0, y - 63);
                        filler = (filler >> 12) == 1 ? RED_SANDSTONE : SANDSTONE;
                    }
                }
            }
        }
    }

    private static void swampWater(int[] blocks, int x, int z) {
        double swamp = SWAMP_NOISE.value(x * 0.25, z * 0.25);
        if (swamp <= 0) return;
        for (int y = blocks.length - 1; y >= 0; y--) {
            if (blocks[y] == AIR) continue;
            if (y == 62 && blocks[y] != WATER) {
                blocks[y] = WATER;
                if (swamp < 0.12) blocks[y + 1] = LILY;
            }
            return;
        }
    }

    private static int thickness(double value, Random random) {
        return (int) (value / 3.0 + 3.0 + random.nextDouble() * 0.25);
    }

    private static final class Mesa {
        private final int[] bands = new int[64];
        private final Release112Simplex bandOffset;
        private final Release112Simplex pillar, pillarRoof;

        Mesa(long seed) {
            Random bandsRandom = new Random(seed);
            bandOffset = new Release112Simplex(bandsRandom, 1);
            // The vanilla biome's stored seed is initially zero on a fresh run.
            Random pillarRandom = new Random(0);
            pillar = new Release112Simplex(pillarRandom, 4);
            pillarRoof = new Release112Simplex(pillarRandom, 1);
            Arrays.fill(bands, CLAY);
            for (int i = 0; i < bands.length; i++) {
                i += bandsRandom.nextInt(5) + 1;
                if (i < bands.length) bands[i] = ORANGE_CLAY;
            }
            coloredBands(bandsRandom, 4, 1);
            coloredBands(bandsRandom, 12, 2);
            coloredBands(bandsRandom, 14, 1);
            int count = bandsRandom.nextInt(3) + 3, start = 0;
            for (int i = 0; i < count; i++) {
                start += bandsRandom.nextInt(16) + 4;
                if (start >= bands.length) continue;
                bands[start] = COLORED_CLAY;
                if (start > 1 && bandsRandom.nextBoolean()) bands[start - 1] = COLORED_CLAY | (8 << 12);
                if (start < 63 && bandsRandom.nextBoolean()) bands[start + 1] = COLORED_CLAY | (8 << 12);
            }
        }

        private void coloredBands(Random random, int color, int minWidth) {
            int count = random.nextInt(4) + 2;
            for (int i = 0; i < count; i++) {
                int width = random.nextInt(3) + minWidth;
                int start = random.nextInt(bands.length);
                Arrays.fill(bands, start, Math.min(start + width, bands.length), COLORED_CLAY | (color << 12));
            }
        }

        private int band(int x, int y) {
            int offset = (int) Math.round(bandOffset.value(x / 512.0, x / 512.0) * 2);
            return bands[(y + offset + 64) % 64];
        }

        private int pillarTop(int x, int z, double value) {
            int px = (x & -16) + (z & 15), pz = (z & -16) + (x & 15);
            double height = Math.min(Math.abs(value), pillar.value(px * 0.25, pz * 0.25));
            if (height <= 0) return 0;
            double roof = Math.abs(pillarRoof.value(px / 512.0, pz / 512.0));
            return (int) (64 + Math.min(height * height * 2.5, Math.ceil(roof * 50) + 14));
        }

        void apply(int[] blocks, int id, Release112Biomes.Biome biome, int x, int z, double value, Random random) {
            boolean bryce = id == 165, forested = id == 38 || id == 166;
            int pillarHeight = bryce ? pillarTop(x, z, value) : 0;
            int filler = biome.filler(), thickness = thickness(value, random);
            boolean plainClay = Math.cos(value / 3.0 * Math.PI) > 0;
            int remaining = -1, visited = 0;
            boolean sandCap = false;
            for (int y = blocks.length - 1; y >= 0; y--) {
                if (blocks[y] == AIR && y < pillarHeight) blocks[y] = STONE;
                if (y <= random.nextInt(5)) {
                    blocks[y] = BEDROCK;
                } else if (visited < 15 || bryce) {
                    if (blocks[y] == AIR) {
                        remaining = -1;
                    } else if (blocks[y] == STONE) {
                        if (remaining == -1) {
                            sandCap = false;
                            if (thickness <= 0) filler = STONE;
                            else if (y >= SEA - 4 && y <= SEA + 1) filler = biome.filler();
                            remaining = thickness + max(0, y - SEA);
                            if (y < SEA - 1) {
                                blocks[y] = filler == COLORED_CLAY ? ORANGE_CLAY : filler;
                            } else if (forested && y > 86 + thickness * 2) {
                                blocks[y] = plainClay ? COARSE_DIRT : GRASS;
                            } else if (y <= SEA + 3 + thickness) {
                                blocks[y] = biome.top();
                                sandCap = true;
                            } else {
                                blocks[y] = y < 64 || y > 127 ? ORANGE_CLAY : plainClay ? CLAY : band(x, y);
                            }
                        } else if (remaining > 0) {
                            remaining--;
                            blocks[y] = sandCap ? ORANGE_CLAY : band(x, y);
                        }
                        visited++;
                    }
                }
            }
        }
    }
}
