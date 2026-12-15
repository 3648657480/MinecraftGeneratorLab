package com.farlands.g1.worldgen.pre118;

import java.util.Random;

/** The common 1.12.2 biome decorator after the tree stage. */
final class Release112Flora {
    interface Terrain extends Release112Lakes.Terrain {
        boolean mushroomShade(int x, int y, int z);
    }

    static final int GRASS = 31, DEAD_BUSH = 32, DANDELION = 37, FLOWER = 38,
            BROWN_MUSHROOM = 39, RED_MUSHROOM = 40, CACTUS = 81, REEDS = 83, PUMPKIN = 86, LILY_PAD = 111;
    static final int FLOWING_WATER = 8, FLOWING_LAVA = 10;
    private static final int FROSTED_ICE = 212;
    private static final int[] TULIPS = {6, 5, 8, 7};
    private static final int[] PLAINS_FLOWERS = {1, 4, 9};
    private static final int[][] SIDES = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};

    private record Position(int x, int y, int z) {
        Position above(int dy) {
            return new Position(x, y + dy, z);
        }

        Position scatter(Random random, int spread, boolean vertical) {
            int dx = random.nextInt(spread) - random.nextInt(spread);
            int dy = vertical ? random.nextInt(4) - random.nextInt(4) : 0;
            int dz = random.nextInt(spread) - random.nextInt(spread);
            return new Position(x + dx, y + dy, z + dz);
        }
    }

    private final Terrain terrain;
    private final Release112Trees trees;

    Release112Flora(Terrain terrain, Release112Trees trees) {
        this.terrain = terrain;
        this.trees = trees;
    }

    void decorate(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        hugeMushrooms(random, biome, x, z, absoluteX, absoluteZ);
        flowers(random, biome, x, z, absoluteX, absoluteZ);
        grass(random, biome, x, z, absoluteX, absoluteZ);
        deadBushes(random, biome, x, z, absoluteX, absoluteZ);
        lilyPads(random, biome, x, z, absoluteX, absoluteZ);
        smallMushrooms(random, biome, x, z, absoluteX, absoluteZ);
        reeds(random, biome, x, z, absoluteX, absoluteZ);
        pumpkins(random, biome, x, z, absoluteX, absoluteZ);
        cacti(random, biome, x, z, absoluteX, absoluteZ);
        waterSprings(random, biome, x, z, absoluteX, absoluteZ);
        lavaSprings(random, biome, x, z, absoluteX, absoluteZ);
    }

    void hugeMushrooms(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        if (biome == 14 || biome == 15) {
            int bx = x + 8 + random.nextInt(16);
            int bz = z + 8 + random.nextInt(16);
            hugeMushroom(terrain, random, bx, trees.height(bx, bz), bz);
        }
    }

    static void hugeMushroom(Release112Lakes.Terrain terrain, Random random, int x, int y, int z) {
        boolean brown = random.nextBoolean();
        int height = 4 + random.nextInt(3);
        if (random.nextInt(12) == 0) height *= 2;
        if (y < 1 || y + height + 1 >= 256) return;
        for (int dy = 0; dy <= height + 1; dy++) {
            int r = dy <= 3 ? 0 : 3;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                int b = block(terrain, x + dx, y + dy, z + dz);
                if (b != 0 && b != Release112Trees.LEAVES && b != Release112Trees.LEAVES2) return;
            }
        }
        int soil = block(terrain, x, y - 1, z);
        if (soil != 2 && soil != 3 && soil != 110) return;
        int material = brown ? Release112BiomePrefix.BROWN_MUSHROOM : Release112BiomePrefix.RED_MUSHROOM;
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
                if (!Release112Trees.opaqueCube(block(terrain, x + dx, y + dy, z + dz))) {
                    terrain.set(x + dx, y + dy, z + dz, material | (meta << 12));
                }
            }
        }
        for (int dy = 0; dy < height; dy++) {
            if (!Release112Trees.opaqueCube(block(terrain, x, y + dy, z))) {
                terrain.set(x, y + dy, z, material | (10 << 12));
            }
        }
    }

    void flowers(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int count = switch (biome) {
            case 1, 129 -> plainsPatch(absoluteX, absoluteZ) ? 15 : 4;
            case 6, 134 -> 1;
            case 14, 15, 37, 38, 39, 165, 166, 167 -> 0;
            case 21, 22, 23, 35, 36, 149, 151 -> 4;
            case 132 -> 100;
            default -> 2;
        };
        for (int i = 0; i < count; i++) {
            Position start = randomHeight(random, x, z, 1, 32);
            if (start == null) continue;
            int flower = flowerType(random, biome, absoluteX + (start.x - x), absoluteZ + (start.z - z));
            int state = flower == 0 ? DANDELION : FLOWER | ((flower - 1) << 12);
            scatterPlant(random, start, 64, state);
        }
    }

    private static int flowerType(Random random, int biome, int x, int z) {
        return switch (biome) {
            case 1, 129 -> Release112BiomePrefix.grassNoise(x, z, 200.0) < -0.8
                    ? TULIPS[random.nextInt(4)]
                    : random.nextInt(3) > 0 ? PLAINS_FLOWERS[random.nextInt(3)] : 0;
            case 6, 134 -> 2;
            case 132 -> {
                double noise = (1.0 + Release112BiomePrefix.grassNoise(x, z, 48.0)) / 2.0;
                int flower = (int) (Math.max(0.0, Math.min(0.9999, noise)) * 10);
                yield flower == 2 ? 1 : flower;
            }
            default -> random.nextInt(3) > 0 ? 0 : 1;
        };
    }

    void grass(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int count = switch (biome) {
            case 1, 129 -> plainsPatch(absoluteX, absoluteZ) ? 5 : 10;
            case 4, 18, 27, 28, 29, 155, 156, 157 -> 2;
            case 6, 134, 163, 164 -> 5;
            case 14, 15 -> 0;
            case 21, 22, 23, 149, 151 -> 25;
            case 32, 33, 160, 161 -> 7;
            case 35, 36 -> 20;
            default -> 1;
        };
        for (int i = 0; i < count; i++) {
            Position start = randomHeight(random, x, z, 2, 0);
            if (start == null) continue;
            boolean fern = switch (biome) {
                case 5, 19, 30, 31, 32, 33, 133, 158, 160, 161 -> random.nextInt(5) > 0;
                case 21, 22, 23, 149, 151 -> random.nextInt(4) == 0;
                default -> false;
            };
            scatterPlant(random, descendThroughLeaves(start), 128, GRASS | ((fern ? 2 : 1) << 12));
        }
    }

    void deadBushes(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int count = switch (biome) {
            case 2, 17, 130 -> 2;
            case 6, 32, 33, 134, 160, 161 -> 1;
            case 37, 38, 39, 165, 166, 167 -> 20;
            default -> 0;
        };
        for (int i = 0; i < count; i++) {
            Position start = randomHeight(random, x, z, 2, 0);
            if (start != null) scatterPlant(random, descendThroughLeaves(start), 4, DEAD_BUSH);
        }
    }

    void lilyPads(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        if (biome != 6 && biome != 134) return;
        for (int i = 0; i < 4; i++) {
            Position start = randomHeight(random, x, z, 2, 0);
            if (start == null) continue;
            while (start.y > 0 && block(start.above(-1)) == 0) start = start.above(-1);
            for (int j = 0; j < 10; j++) {
                Position p = start.scatter(random, 8, true);
                if (p.y < 0 || p.y >= 256 || block(p) != 0) continue;
                int below = terrain.get(p.x, p.y - 1, p.z);
                if (below == Release112Terrain.WATER || below == FLOWING_WATER
                        || below == Release112Lakes.ICE || below == FROSTED_ICE) {
                    set(p, LILY_PAD);
                }
            }
        }
    }

    void smallMushrooms(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int count = switch (biome) {
            case 6, 134 -> 8;
            case 32, 33, 160, 161 -> 3;
            case 5, 14, 15, 19, 30, 31, 133, 158 -> 1;
            default -> 0;
        };
        for (int i = 0; i < count; i++) {
            if (random.nextInt(4) == 0) {
                int bx = x + 8 + random.nextInt(16);
                int bz = z + 8 + random.nextInt(16);
                scatterPlant(random, new Position(bx, trees.height(bx, bz), bz), 64, BROWN_MUSHROOM);
            }
            if (random.nextInt(8) == 0) scatterMushroom(random, x, z, RED_MUSHROOM);
        }
        if (random.nextInt(4) == 0) scatterMushroom(random, x, z, BROWN_MUSHROOM);
        if (random.nextInt(8) == 0) scatterMushroom(random, x, z, RED_MUSHROOM);
    }

    private void scatterMushroom(Random random, int x, int z, int state) {
        Position start = randomHeight(random, x, z, 2, 0);
        if (start != null) scatterPlant(random, start, 64, state);
    }

    private boolean mushroomSoil(Position p, int soil) {
        if (p.y < 0 || p.y >= 256) return false;
        if (soil == 110 || terrain.get(p.x, p.y - 1, p.z) == (3 | (2 << 12))) return true;
        return Release112Trees.opaqueCube(soil) && terrain.mushroomShade(p.x, p.y, p.z);
    }

    void reeds(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int extra = switch (biome) {
            case 2, 17, 130 -> 50;
            case 6, 134 -> 10;
            case 37, 38, 39, 165, 166, 167 -> 3;
            default -> 0;
        };
        for (int i = 0; i < 10 + extra; i++) {
            Position start = randomHeight(random, x, z, 2, 0);
            if (start == null) continue;
            for (int j = 0; j < 20; j++) {
                Position p = start.scatter(random, 4, false);
                if (block(p) != 0 || !adjacentWater(p.above(-1), false)) continue;
                int height = 2 + random.nextInt(random.nextInt(3) + 1);
                int soil = block(p.above(-1));
                if (soil == REEDS || ((soil == 2 || soil == 3 || soil == 12) && adjacentWater(p.above(-1), true))) {
                    for (int dy = 0; dy < height; dy++) set(p.above(dy), REEDS);
                }
            }
        }
    }

    private boolean adjacentWater(Position p, boolean frostedIce) {
        for (int[] side : SIDES) {
            int b = block(terrain, p.x + side[0], p.y, p.z + side[1]);
            if (water(b) || (frostedIce && b == FROSTED_ICE)) return true;
        }
        return false;
    }

    private static boolean water(int block) {
        return block == FLOWING_WATER || block == Release112Terrain.WATER;
    }

    void pumpkins(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        if (random.nextInt(32) != 0) return;
        Position start = randomHeight(random, x, z, 2, 0);
        if (start == null) return;
        for (int i = 0; i < 64; i++) {
            Position p = start.scatter(random, 8, true);
            if (block(p) == 0 && block(p.above(-1)) == 2) set(p, PUMPKIN | (((random.nextInt(4) + 2) & 3) << 12));
        }
    }

    void cacti(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        int count = switch (biome) {
            case 2, 17, 130 -> 10;
            case 37, 38, 39, 165, 166, 167 -> 5;
            default -> 0;
        };
        for (int i = 0; i < count; i++) {
            Position start = randomHeight(random, x, z, 2, 0);
            if (start == null) continue;
            for (int j = 0; j < 10; j++) {
                Position p = start.scatter(random, 8, true);
                if (block(p) != 0) continue;
                int height = 1 + random.nextInt(random.nextInt(3) + 1);
                int soil = block(p.above(-1));
                if (soil != CACTUS && (soil != 12 || Release112Lakes.liquid(block(p.above(1))))) continue;
                boolean clear = true;
                for (int[] side : SIDES) {
                    int neighbor = block(terrain, p.x + side[0], p.y, p.z + side[1]);
                    if (isSolidMaterial(neighbor) || neighbor == FLOWING_LAVA || neighbor == Release112Carvers.LAVA) {
                        clear = false;
                        break;
                    }
                }
                if (clear) for (int dy = 0; dy < height; dy++) set(p.above(dy), CACTUS);
            }
        }
    }

    void waterSprings(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        for (int i = 0; i < 50; i++) {
            int bx = x + 8 + random.nextInt(16);
            int bz = z + 8 + random.nextInt(16);
            int y = random.nextInt(random.nextInt(248) + 8);
            spring(new Position(bx, y, bz), FLOWING_WATER, 1);
        }
    }

    void lavaSprings(Random random, int biome, int x, int z, int absoluteX, int absoluteZ) {
        for (int i = 0; i < 20; i++) {
            int bx = x + 8 + random.nextInt(16);
            int bz = z + 8 + random.nextInt(16);
            int y = random.nextInt(random.nextInt(random.nextInt(240) + 8) + 8);
            spring(new Position(bx, y, bz), FLOWING_LAVA, 2);
        }
    }

    private void spring(Position p, int flowing, int level) {
        if (block(p.above(-1)) != 1 || block(p.above(1)) != 1) return;
        int current = block(p);
        if (current != 0 && current != 1) return;

        Position outlet = null;
        for (int[] side : SIDES) {
            var neighbor = new Position(p.x + side[0], p.y, p.z + side[1]);
            int id = block(neighbor);
            if (id == 1) continue;
            if (id != 0 || outlet != null) return;
            outlet = neighbor;
        }
        if (outlet == null) return;
        // The generator places a flowing source and immediately ticks it. The floor
        // and the three stone sides leave one outlet, and a source tick draws no RNG.
        set(p, flowing);
        set(p, flowing + 1);
        set(outlet, flowing | (level << 12));
        if (flowing == FLOWING_LAVA && (water(block(outlet.above(1))) || adjacentWater(outlet, false))) {
            set(outlet, Release112Dungeons.COBBLESTONE);
        }
    }

    static boolean isSmallPlant(int block) {
        return switch (block) {
            case GRASS, DEAD_BUSH, DANDELION, FLOWER, BROWN_MUSHROOM, RED_MUSHROOM, REEDS -> true;
            default -> false;
        };
    }

    private static boolean isSolidMaterial(int id) {
        return switch (id) {
            case 0, 6, 8, 9, 10, 11, 50, 78, 106, LILY_PAD, 127, 175 -> false;
            default -> !isSmallPlant(id);
        };
    }

    private Position descendThroughLeaves(Position start) {
        int id = block(start);
        while (start.y > 0 && (id == 0 || id == Release112Trees.LEAVES || id == Release112Trees.LEAVES2)) {
            start = start.above(-1);
            id = block(start);
        }
        return start;
    }

    private static boolean plainsPatch(int absoluteX, int absoluteZ) {
        return Release112BiomePrefix.grassNoise(absoluteX + 8, absoluteZ + 8, 200.0) < -0.8;
    }

    private Position randomHeight(Random random, int x, int z, int scale, int offset) {
        int bx = x + 8 + random.nextInt(16);
        int bz = z + 8 + random.nextInt(16);
        int bound = trees.height(bx, bz) * scale + offset;
        return bound > 0 ? new Position(bx, random.nextInt(bound), bz) : null;
    }

    private void scatterPlant(Random random, Position start, int count, int state) {
        int id = state & 0xfff;
        for (int i = 0; i < count; i++) {
            Position p = start.scatter(random, 8, true);
            if (block(p) != 0) continue;
            int soil = block(p.above(-1));
            boolean supported = switch (id) {
                case BROWN_MUSHROOM, RED_MUSHROOM -> mushroomSoil(p, soil);
                case DEAD_BUSH -> soil == 12 || soil == 159 || soil == 172 || soil == 3;
                default -> soil == 2 || soil == 3 || soil == 60;
            };
            if (supported) set(p, state);
        }
    }

    private int block(Position p) {
        return block(terrain, p.x, p.y, p.z);
    }

    private void set(Position p, int state) {
        terrain.set(p.x, p.y, p.z, state);
    }

    private static int block(Release112Lakes.Terrain terrain, int x, int y, int z) {
        return terrain.get(x, y, z) & 0xfff;
    }
}
