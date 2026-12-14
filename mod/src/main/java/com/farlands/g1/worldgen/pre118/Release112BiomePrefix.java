package com.farlands.g1.worldgen.pre118;

import java.util.Random;

/** Biome overrides that run ahead of the common mineral and surface decorator. */
final class Release112BiomePrefix {
    static final int DOUBLE_PLANT = 175, PACKED_ICE = 174, BROWN_MUSHROOM = 99, RED_MUSHROOM = 100;
    private static final Release112Simplex GRASS_NOISE = new Release112Simplex(new Random(2345), 1);
    private static final int[] FOREST_FLOWERS = {1, 4, 5};

    private final Release112Lakes.Terrain terrain;
    private final Release112Trees trees;

    Release112BiomePrefix(Release112Lakes.Terrain terrain, Release112Trees trees) {
        this.terrain = terrain;
        this.trees = trees;
    }

    void decorate(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        switch (biome) {
            case 1, 129 -> {
                if (GRASS_NOISE.value((absoluteX + 8) / 200.0, (absoluteZ + 8) / 200.0) >= -0.8) {
                    doublePlants(random, x, z, 2, 7);
                }
                if (biome == 129) doublePlants(random, x, z, 0, 10);
            }
            case 4, 18, 27, 28, 29, 132, 155, 156, 157 -> {
                if (biome == 29 || biome == 157) canopy(random, biome, x, z);
                int patches = random.nextInt(5) - (biome == 132 ? 1 : 3);
                for (int i = 0; i < patches; i++) {
                    int plant = FOREST_FLOWERS[random.nextInt(3)];
                    for (int attempt = 0; attempt < 5; attempt++) {
                        if (doublePlantAttempt(random, x, z, plant)) break;
                    }
                }
            }
            case 5, 19, 30, 31, 32, 33, 133, 158, 160, 161 -> {
                if (Release112Trees.megaTaiga(biome)) {
                    int count = random.nextInt(3);
                    for (int i = 0; i < count; i++) {
                        int bx = x + 8 + random.nextInt(16);
                        int bz = z + 8 + random.nextInt(16);
                        boulder(random, bx, trees.height(bx, bz), bz);
                    }
                }
                doublePlants(random, x, z, 3, 7);
            }
            case 35, 36 -> doublePlants(random, x, z, 2, 7);
            case 140 -> {
                for (int i = 0; i < 3; i++) {
                    int bx = x + 8 + random.nextInt(16);
                    int bz = z + 8 + random.nextInt(16);
                    iceSpike(random, bx, snowSurface(bx, bz), bz);
                }
                for (int i = 0; i < 2; i++) {
                    int bx = x + 8 + random.nextInt(16);
                    int bz = z + 8 + random.nextInt(16);
                    icePatch(random, bx, snowSurface(bx, bz), bz);
                }
            }
            default -> { }
        }
    }

    private void doublePlants(Random random, int x, int z, int plant, int count) {
        for (int i = 0; i < count; i++) doublePlantAttempt(random, x, z, plant);
    }

    private boolean doublePlantAttempt(Random random, int x, int z, int plant) {
        int bx = x + 8 + random.nextInt(16);
        int bz = z + 8 + random.nextInt(16);
        int by = random.nextInt(trees.height(bx, bz) + 32);
        boolean placed = false;
        for (int i = 0; i < 64; i++) {
            int px = bx + random.nextInt(8) - random.nextInt(8);
            int py = by + random.nextInt(4) - random.nextInt(4);
            int pz = bz + random.nextInt(8) - random.nextInt(8);
            if (py < 1 || py >= 255 || block(px, py, pz) != 0 || block(px, py + 1, pz) != 0) continue;
            int soil = block(px, py - 1, pz);
            if (soil == 2 || soil == 3 || soil == 60) {
                terrain.set(px, py, pz, DOUBLE_PLANT | (plant << 12));
                terrain.set(px, py + 1, pz, DOUBLE_PLANT | ((8 | plant) << 12));
                placed = true;
            }
        }
        return placed;
    }

    private void canopy(Random random, int biome, int x, int z) {
        for (int dx = 0; dx < 4; dx++) for (int dz = 0; dz < 4; dz++) {
            int bx = x + 9 + dx * 4 + random.nextInt(3);
            int bz = z + 9 + dz * 4 + random.nextInt(3);
            if (random.nextInt(20) == 0) mushroom(random, bx, trees.height(bx, bz), bz);
            else trees.place(random, biome, bx, bz);
        }
    }

    private void mushroom(Random random, int x, int y, int z) {
        boolean brown = random.nextBoolean();
        int height = 4 + random.nextInt(3);
        if (random.nextInt(12) == 0) height *= 2;
        if (y < 1 || y + height + 1 >= 256) return;
        for (int dy = 0; dy <= height + 1; dy++) {
            int r = dy <= 3 ? 0 : 3;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                int b = block(x + dx, y + dy, z + dz);
                if (b != 0 && b != Release112Trees.LEAVES && b != Release112Trees.LEAVES2) return;
            }
        }
        int soil = block(x, y - 1, z);
        if (soil != 2 && soil != 3 && soil != 110) return;
        int material = brown ? BROWN_MUSHROOM : RED_MUSHROOM;
        for (int dy = brown ? height : height - 3; dy <= height; dy++) {
            int r = brown ? 3 : dy < height ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                int faceX = Integer.compare(dx, 0) * (Math.abs(dx) == r ? 1 : 0);
                int faceZ = Integer.compare(dz, 0) * (Math.abs(dz) == r ? 1 : 0);
                if (brown || dy < height) {
                    if (faceX != 0 && faceZ != 0) continue;
                    if (faceX != 0 && Math.abs(dz) == r - 1) faceZ = Integer.signum(dz);
                    if (faceZ != 0 && Math.abs(dx) == r - 1) faceX = Integer.signum(dx);
                }
                int meta = 5 + faceX + 3 * faceZ;
                if (dy < height && meta == 5) continue;
                if (!Release112Trees.opaqueCube(block(x + dx, y + dy, z + dz))) {
                    terrain.set(x + dx, y + dy, z + dz, material | (meta << 12));
                }
            }
        }
        for (int dy = 0; dy < height; dy++) {
            if (!Release112Trees.opaqueCube(block(x, y + dy, z))) {
                terrain.set(x, y + dy, z, material | (10 << 12));
            }
        }
    }

    private void boulder(Random random, int x, int y, int z) {
        while (y > 3) {
            int b = block(x, y - 1, z);
            if (b == 1 || b == 2 || b == 3) break;
            y--;
        }
        if (y <= 3) return;
        for (int i = 0; i < 3; i++) {
            int rx = random.nextInt(2), ry = random.nextInt(2), rz = random.nextInt(2);
            float radius = (rx + ry + rz) * 0.333F + 0.5F;
            for (int dz = -rz; dz <= rz; dz++) for (int dy = -ry; dy <= ry; dy++) {
                for (int dx = -rx; dx <= rx; dx++) {
                    if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                        terrain.set(x + dx, y + dy, z + dz, Release112Dungeons.MOSSY_COBBLESTONE);
                    }
                }
            }
            x += random.nextInt(2) - 1;
            y -= random.nextInt(2);
            z += random.nextInt(2) - 1;
        }
    }

    private int snowSurface(int x, int z) {
        int y = trees.height(x, z);
        while (y > 2 && block(x, y, z) == 0) y--;
        return y;
    }

    private void icePatch(Random random, int x, int y, int z) {
        if (block(x, y, z) != 80) return;
        int radius = 2 + random.nextInt(2);
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            for (int dy = -1; dy <= 1; dy++) {
                int b = block(x + dx, y + dy, z + dz);
                if (b == 3 || b == 79 || b == 80) terrain.set(x + dx, y + dy, z + dz, PACKED_ICE);
            }
        }
    }

    private void iceSpike(Random random, int x, int y, int z) {
        if (block(x, y, z) != 80) return;
        y += random.nextInt(4);
        int height = 7 + random.nextInt(4);
        int baseRadius = height / 4 + random.nextInt(2);
        if (baseRadius > 1 && random.nextInt(60) == 0) y += 10 + random.nextInt(30);
        for (int dy = 0; dy < height; dy++) {
            float radius = (1.0F - (float) dy / height) * baseRadius;
            int r = (int) Math.ceil(radius);
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                float xx = Math.abs(dx) - 0.25F, zz = Math.abs(dz) - 0.25F;
                if ((dx != 0 || dz != 0) && xx * xx + zz * zz > radius * radius) continue;
                if ((Math.abs(dx) == r || Math.abs(dz) == r) && random.nextFloat() > 0.75F) continue;
                ice(x + dx, y + dy, z + dz);
                if (dy != 0 && r > 1) ice(x + dx, y - dy, z + dz);
            }
        }
        int roots = Math.min(1, Math.max(0, baseRadius - 1));
        for (int dx = -roots; dx <= roots; dx++) for (int dz = -roots; dz <= roots; dz++) {
            int budget = Math.abs(dx) == 1 && Math.abs(dz) == 1 ? random.nextInt(5) : 50;
            for (int rootY = y - 1; rootY > 50; rootY--) {
                int b = block(x + dx, rootY, z + dz);
                if (!iceReplaceable(b) && b != PACKED_ICE) break;
                terrain.set(x + dx, rootY, z + dz, PACKED_ICE);
                if (--budget <= 0) {
                    rootY -= 1 + random.nextInt(5);
                    budget = random.nextInt(5);
                }
            }
        }
    }

    private void ice(int x, int y, int z) {
        if (iceReplaceable(block(x, y, z))) terrain.set(x, y, z, PACKED_ICE);
    }

    private static boolean iceReplaceable(int b) {
        return b == 0 || b == 3 || b == 79 || b == 80;
    }

    private int block(int x, int y, int z) {
        return terrain.get(x, y, z) & 0xfff;
    }
}
