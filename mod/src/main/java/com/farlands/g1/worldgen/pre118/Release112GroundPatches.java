package com.farlands.g1.worldgen.pre118;

import java.util.Random;

/** The underwater discs at the start of the 1.12.2 biome decorator. */
final class Release112GroundPatches {
    static final int CLAY = 82;

    private Release112GroundPatches() {}

    static void sand(Release112Lakes.Terrain terrain, Random random, int biome, int x, int z) {
        if (biome != 6 && biome != 134) {
            place(terrain, random, x, z, 3, 7, 2, 12, 2);
        }
    }

    static void clay(Release112Lakes.Terrain terrain, Random random, int x, int z) {
        place(terrain, random, x, z, 1, 4, 1, CLAY, CLAY);
    }

    static void gravel(Release112Lakes.Terrain terrain, Random random, int biome, int x, int z) {
        if (biome != 6 && biome != 134) {
            place(terrain, random, x, z, 1, 6, 2, 13, 2);
        }
    }

    private static void place(Release112Lakes.Terrain terrain, Random random, int x, int z,
            int attempts, int size, int depth, int replacement, int otherSoil) {
        for (int attempt = 0; attempt < attempts; attempt++) {
            int centerX = x + random.nextInt(16) + 8;
            int centerZ = z + random.nextInt(16) + 8;
            int centerY = floor(terrain, centerX, centerZ);
            int block = terrain.get(centerX, centerY, centerZ) & 0xfff;
            if (block != 8 && block != 9) continue;
            int radius = random.nextInt(size - 2) + 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) continue;
                    for (int y = centerY - depth; y <= centerY + depth; y++) {
                        int old = terrain.get(centerX + dx, y, centerZ + dz) & 0xfff;
                        if (old == 3 || old == otherSoil) {
                            terrain.set(centerX + dx, y, centerZ + dz, replacement);
                        }
                    }
                }
            }
        }
    }

    private static int floor(Release112Lakes.Terrain terrain, int x, int z) {
        for (int y = Release112Terrain.HEIGHT - 1; y >= 0; y--) {
            int block = terrain.get(x, y, z) & 0xfff;
            if (Release112Lakes.solid(block) && switch (block) {
                case 6, 18, 50, 78, 106, 127, 161, 175 -> false;
                default -> true;
            }) return y + 1;
        }
        return -1;
    }
}
