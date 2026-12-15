package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.Random;
import java.util.function.IntFunction;

/** Biome-specific work after the common 1.12.2 decorator returns. */
final class Release112BiomeSuffix {
    static final int INFESTED_STONE = 97, MELON = 103, BONE_BLOCK = 216;
    static final int SANDSTONE_SLAB = 44 | 1 << 12;
    private static final int SANDSTONE = 24;

    private final Release112Lakes.Terrain terrain;
    private final Release112Trees trees;
    private final IntFunction<Release112Fossils.Template> templates;

    Release112BiomeSuffix(Release112Lakes.Terrain terrain, Release112Trees trees,
            IntFunction<Release112Fossils.Template> templates) {
        this.terrain = terrain;
        this.trees = trees;
        this.templates = templates;
    }

    void decorate(Random random, int biome, long seed, BigInteger sourceX, BigInteger sourceZ, int x, int z) {
        if (Release112Ores.mountain(biome)) {
            Release112Ores.emeralds(random, x, z, this::replaceStone);
            Release112Ores.infestedStone(random, sourceX, sourceZ, x, z, this::replaceNaturalStone);
            return;
        }
        switch (biome) {
            case 21, 22, 23, 149, 151 -> {
                melons(random, x, z);
                vines(random);
            }
            case 2, 17, 130 -> {
                desertWell(random, x, z);
                fossil(random, seed, sourceX, sourceZ, x, z);
            }
            case 6, 134 -> fossil(random, seed, sourceX, sourceZ, x, z);
            default -> { }
        }
    }

    void replaceStone(int x, int y, int z, int block) {
        if ((terrain.get(x, y, z) & 0xfff) == Release112Terrain.STONE) terrain.set(x, y, z, block);
    }

    void replaceNaturalStone(int x, int y, int z, int block) {
        switch (terrain.get(x, y, z)) {
            case Release112Terrain.STONE, Release112Ores.GRANITE, Release112Ores.DIORITE, Release112Ores.ANDESITE ->
                terrain.set(x, y, z, block);
            default -> { }
        }
    }

    void melons(Random random, int x, int z) {
        int bx = x + 8 + random.nextInt(16);
        int bz = z + 8 + random.nextInt(16);
        int y = random.nextInt(trees.height(bx, bz) * 2);
        for (int i = 0; i < 64; i++) {
            int px = bx + random.nextInt(8) - random.nextInt(8);
            int py = y + random.nextInt(4) - random.nextInt(4);
            int pz = bz + random.nextInt(8) - random.nextInt(8);
            if (terrain.get(px, py - 1, pz) != 2) continue;
            int block = terrain.get(px, py, pz) & 0xfff;
            switch (block) {
                case 0, 8, 9, 10, 11, 31, 32, 51, 78, 106, 175 -> terrain.set(px, py, pz, MELON);
                default -> { }
            }
        }
    }

    void vines(Random random) {
        // The biome passes Y=128, which is already the generator's exclusive upper bound.
        for (int i = 0; i < 50; i++) {
            random.nextInt(16); // X
            random.nextInt(16); // Z
        }
    }

    void desertWell(Random random, int x, int z) {
        if (random.nextInt(1000) != 0) return;
        int bx = x + 8 + random.nextInt(16);
        int bz = z + 8 + random.nextInt(16);
        int y = trees.height(bx, bz) + 1;
        while (y > 2 && terrain.get(bx, y, bz) == 0) y--;
        if (terrain.get(bx, y, bz) != 12) return;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (terrain.get(bx + dx, y - 1, bz + dz) == 0 && terrain.get(bx + dx, y - 2, bz + dz) == 0) return;
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int px = bx + dx, pz = bz + dz;
                terrain.set(px, y - 1, pz, SANDSTONE);
                terrain.set(px, y, pz, Math.abs(dx) + Math.abs(dz) <= 1 ? Release112Flora.FLOWING_WATER : SANDSTONE);
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    terrain.set(px, y + 1, pz, dx == 0 || dz == 0 ? SANDSTONE_SLAB : SANDSTONE);
                } else {
                    terrain.set(px, y + 4, pz, dx == 0 && dz == 0 ? SANDSTONE : SANDSTONE_SLAB);
                    if (dx != 0 && dz != 0) {
                        for (int dy = 1; dy <= 3; dy++) terrain.set(px, y + dy, pz, SANDSTONE);
                    }
                }
            }
        }
    }

    void fossil(Random random, long seed, BigInteger sourceX, BigInteger sourceZ, int x, int z) {
        if (random.nextInt(64) == 0) {
            Release112Fossils.place(terrain, trees, templates,
                    new Random(Release112Fossils.seed(seed, sourceX.intValue(), sourceZ.intValue())), x, z);
        }
    }
}
