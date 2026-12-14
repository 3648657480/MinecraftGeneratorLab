package com.farlands.g1.worldgen.pre118;

import java.util.Random;

/** Eight legacy dungeon attempts using the population random stream. */
final class Release112Dungeons {
    static final int COBBLESTONE = 4, MOSSY_COBBLESTONE = 48, SPAWNER = 52, CHEST = 54;
    // Legacy facings: north, east, south, west.
    private static final int[] FACING = {2, 5, 3, 4};
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};

    interface Terrain {
        int get(int x, int y, int z);
        void set(int x, int y, int z, int state);
        void chest(int x, int y, int z, int state, long lootSeed);
        void spawner(int x, int y, int z, int mob);
    }

    private Release112Dungeons() {}

    static void populate(Terrain terrain, Random random, int baseX, int baseZ) {
        for (int i = 0; i < 8; i++) {
            int x = baseX + 8 + random.nextInt(16);
            int y = random.nextInt(256);
            int z = baseZ + 8 + random.nextInt(16);
            generate(terrain, random, x, y, z);
        }
    }

    private static void generate(Terrain terrain, Random random, int x, int y, int z) {
        int width = 2 + random.nextInt(2), depth = 2 + random.nextInt(2);
        int left = x - width - 1, right = x + width + 1;
        int front = z - depth - 1, back = z + depth + 1;
        int openings = 0;
        for (int bx = left; bx <= right; bx++) {
            for (int bz = front; bz <= back; bz++) {
                if (!solid(terrain, bx, y - 1, bz) || !solid(terrain, bx, y + 4, bz)) return;
                if ((bx == left || bx == right || bz == front || bz == back)
                        && terrain.get(bx, y, bz) == Release112Terrain.AIR
                        && terrain.get(bx, y + 1, bz) == Release112Terrain.AIR) openings++;
            }
        }
        if (openings < 1 || openings > 5) return;

        // The X, descending Y, Z iteration order determines the mossy floor pattern.
        for (int bx = left; bx <= right; bx++) {
            for (int by = y + 3; by >= y - 1; by--) {
                for (int bz = front; bz <= back; bz++) {
                    int block = terrain.get(bx, by, bz) & 0xfff;
                    boolean wall = bx == left || bx == right || bz == front || bz == back || by == y - 1;
                    if ((!wall && block != CHEST) || (wall && !solid(terrain, bx, by - 1, bz))) {
                        terrain.set(bx, by, bz, Release112Terrain.AIR);
                    } else if (wall && block != CHEST && Release112Lakes.solid(block)) {
                        int floor = by == y - 1 && random.nextInt(4) != 0 ? MOSSY_COBBLESTONE : COBBLESTONE;
                        terrain.set(bx, by, bz, floor);
                    }
                }
            }
        }
        for (int chest = 0; chest < 2; chest++) {
            for (int attempt = 0; attempt < 3; attempt++) {
                int bx = x + random.nextInt(width * 2 + 1) - width;
                int bz = z + random.nextInt(depth * 2 + 1) - depth;
                if (terrain.get(bx, y, bz) != Release112Terrain.AIR) continue;

                int[] neighbors = new int[4];
                int solidCount = 0;
                for (int dir = 0; dir < 4; dir++) {
                    neighbors[dir] = terrain.get(bx + DX[dir], y, bz + DZ[dir]) & 0xfff;
                    if (Release112Lakes.solid(neighbors[dir])) solidCount++;
                }
                if (solidCount == 1) {
                    int state = CHEST | FACING[chestFacing(neighbors)] << 12;
                    terrain.chest(bx, y, bz, state, random.nextLong());
                    break;
                }
            }
        }
        terrain.spawner(x, y, z, random.nextInt(4));
    }

    private static int chestFacing(int[] neighbors) {
        int facing = 0;
        for (int dir = 0; dir < 4; dir++) {
            if (neighbors[dir] == CHEST) return 0;
            if (neighbors[dir] != SPAWNER && Release112Lakes.solid(neighbors[dir])) facing = (dir + 2) % 4;
        }
        return facing;
    }

    private static boolean solid(Terrain terrain, int x, int y, int z) {
        return Release112Lakes.solid(terrain.get(x, y, z) & 0xfff);
    }
}
