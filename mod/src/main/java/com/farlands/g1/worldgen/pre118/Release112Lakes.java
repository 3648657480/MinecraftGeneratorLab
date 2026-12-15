package com.farlands.g1.worldgen.pre118;

import java.util.Random;

/** Legacy lake placement in block coordinates relative to a population region. */
final class Release112Lakes {
    static final int ICE = 79;

    private Release112Lakes() {}

    interface Terrain {
        int get(int x, int y, int z);
        void set(int x, int y, int z, int state);
        boolean skylit(int x, int y, int z);
        boolean mushroomBiome(int x, int z);
        boolean canFreeze(int x, int y, int z);
    }

    static void water(Terrain terrain, Random random, int biome, int x, int z) {
        if (biome != 2 && biome != 17 && random.nextInt(4) == 0) {
            int startX = x + random.nextInt(16);
            int startY = random.nextInt(256);
            int startZ = z + random.nextInt(16);
            generate(terrain, random, startX, startY, startZ, Release112Terrain.WATER);
        }
    }

    static void lava(Terrain terrain, Random random, int x, int z) {
        if (random.nextInt(8) == 0) {
            int startX = x + random.nextInt(16);
            int startY = random.nextInt(random.nextInt(248) + 8);
            int startZ = z + random.nextInt(16);
            if (startY < Release112Terrain.SEA_LEVEL || random.nextInt(10) == 0) {
                generate(terrain, random, startX, startY, startZ, Release112Carvers.LAVA);
            }
        }
    }

    private static void generate(Terrain terrain, Random random, int x, int y, int z, int liquid) {
        while (y > 5 && terrain.get(x, y, z) == Release112Terrain.AIR) y--;
        if (y <= 4) return;
        int baseY = y - 4;
        boolean[] cavity = shape(random);
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                for (int dy = 0; dy < 8; dy++) {
                    int index = index(dx, dy, dz);
                    if (cavity[index] || !borders(cavity, dx, dy, dz)) continue;
                    int block = terrain.get(x + dx, baseY + dy, z + dz) & 0xfff;
                    if (dy >= 4 ? liquid(block) : !solid(block) && block != liquid) return;
                }
            }
        }

        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                for (int dy = 0; dy < 8; dy++) {
                    if (cavity[index(dx, dy, dz)]) {
                        terrain.set(x + dx, baseY + dy, z + dz, dy < 4 ? liquid : Release112Terrain.AIR);
                    }
                }
            }
        }
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                for (int dy = 4; dy < 8; dy++) {
                    if (!cavity[index(dx, dy, dz)]) continue;
                    int blockX = x + dx, blockY = baseY + dy, blockZ = z + dz;
                    if ((terrain.get(blockX, blockY - 1, blockZ) & 0xfff) == 3
                            && terrain.skylit(blockX, blockY, blockZ)) {
                        terrain.set(blockX, blockY - 1, blockZ, terrain.mushroomBiome(blockX, blockZ) ? 110 : 2);
                    }
                }
            }
        }
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (liquid == Release112Terrain.WATER) {
                    if (terrain.canFreeze(x + dx, baseY + 4, z + dz)) {
                        terrain.set(x + dx, baseY + 4, z + dz, ICE);
                    }
                } else {
                    for (int dy = 0; dy < 8; dy++) {
                        if (!cavity[index(dx, dy, dz)] && borders(cavity, dx, dy, dz)
                                && (dy < 4 || random.nextInt(2) != 0)
                                && solid(terrain.get(x + dx, baseY + dy, z + dz) & 0xfff)) {
                            terrain.set(x + dx, baseY + dy, z + dz, Release112Terrain.STONE);
                        }
                    }
                }
            }
        }
    }

    private static boolean[] shape(Random random) {
        boolean[] cavity = new boolean[16 * 16 * 8];
        int ellipsoids = 4 + random.nextInt(4);
        for (int n = 0; n < ellipsoids; n++) {
            double width = random.nextDouble() * 6 + 3;
            double height = random.nextDouble() * 4 + 2;
            double depth = random.nextDouble() * 6 + 3;
            double cx = random.nextDouble() * (16 - width - 2) + 1 + width / 2;
            double cy = random.nextDouble() * (8 - height - 4) + 2 + height / 2;
            double cz = random.nextDouble() * (16 - depth - 2) + 1 + depth / 2;
            for (int dx = 1; dx < 15; dx++) {
                double nx = (dx - cx) / (width / 2);
                for (int dz = 1; dz < 15; dz++) {
                    double nz = (dz - cz) / (depth / 2);
                    for (int dy = 1; dy < 7; dy++) {
                        double ny = (dy - cy) / (height / 2);
                        if (nx * nx + ny * ny + nz * nz < 1) cavity[index(dx, dy, dz)] = true;
                    }
                }
            }
        }
        return cavity;
    }

    private static boolean borders(boolean[] cavity, int x, int y, int z) {
        int index = index(x, y, z);
        return x > 0 && cavity[index - 128] || x < 15 && cavity[index + 128]
                || z > 0 && cavity[index - 8] || z < 15 && cavity[index + 8]
                || y > 0 && cavity[index - 1] || y < 7 && cavity[index + 1];
    }

    private static int index(int x, int y, int z) {
        return (x * 16 + z) * 8 + y;
    }

    static boolean liquid(int block) {
        return block >= 8 && block <= 11;
    }

    static boolean solid(int block) {
        return block != Release112Terrain.AIR && !liquid(block) && block != Release112Flora.LILY_PAD
                && !Release112Flora.isSmallPlant(block);
    }
}
