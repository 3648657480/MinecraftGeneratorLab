package com.farlands.g1.worldgen.pre118;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** WorldEntitySpawner.performWorldGenSpawning in population-region coordinates. */
final class Release112Spawns {
    enum Mob { SHEEP, PIG, CHICKEN, COW, HORSE, DONKEY, LLAMA, WOLF, RABBIT, POLAR_BEAR, MOOSHROOM, PARROT }

    interface Target {
        void spawn(Mob mob, int x, int y, int z, float yaw, int woolColor);
    }

    private record Entry(Mob mob, int weight, int min, int max) {}

    private static final List<Entry> FARM = List.of(
            new Entry(Mob.SHEEP, 12, 4, 4), new Entry(Mob.PIG, 10, 4, 4),
            new Entry(Mob.CHICKEN, 10, 4, 4), new Entry(Mob.COW, 8, 4, 4));
    private static final List<Entry> PLAINS = withFarm(new Entry(Mob.HORSE, 5, 2, 6), new Entry(Mob.DONKEY, 1, 1, 3));
    private static final List<Entry> DESERT = List.of(new Entry(Mob.RABBIT, 4, 2, 3));
    private static final List<Entry> HILLS = withFarm(new Entry(Mob.LLAMA, 5, 4, 6));
    private static final List<Entry> FOREST = withFarm(new Entry(Mob.WOLF, 5, 4, 4));
    private static final List<Entry> TAIGA = withFarm(new Entry(Mob.WOLF, 8, 4, 4), DESERT.getFirst());
    private static final List<Entry> SNOWY = List.of(new Entry(Mob.RABBIT, 10, 2, 3), new Entry(Mob.POLAR_BEAR, 1, 1, 2));
    private static final List<Entry> MUSHROOM = List.of(new Entry(Mob.MOOSHROOM, 8, 4, 8));
    private static final List<Entry> JUNGLE = withFarm(new Entry(Mob.PARROT, 40, 1, 2), FARM.get(2));
    private static final Entry SAVANNA_HORSE = new Entry(Mob.HORSE, 1, 2, 6);
    private static final Entry SAVANNA_DONKEY = new Entry(Mob.DONKEY, 1, 1, 1);
    private static final List<Entry> SAVANNA = withFarm(SAVANNA_HORSE, SAVANNA_DONKEY);
    private static final List<Entry> PLATEAU = withFarm(SAVANNA_HORSE, SAVANNA_DONKEY, new Entry(Mob.LLAMA, 8, 4, 4));
    private static final List<Entry> FLOWER_FOREST = withFarm(DESERT.getFirst());

    private Release112Spawns() {}

    private static List<Entry> withFarm(Entry... extra) {
        var entries = new ArrayList<>(FARM);
        entries.addAll(List.of(extra));
        return List.copyOf(entries);
    }

    private static List<Entry> entries(int biome) {
        return switch (biome) {
            case 0, 7, 8, 9, 10, 11, 16, 24, 25, 26, 37, 38, 39, 127, 165, 166, 167 -> List.of();
            case 1, 129 -> PLAINS;
            case 2, 17, 130 -> DESERT;
            case 3, 20, 34, 131, 162 -> HILLS;
            case 4, 18 -> FOREST;
            case 5, 19, 30, 31, 32, 33, 133, 158, 160, 161 -> TAIGA;
            case 12, 13, 140 -> SNOWY;
            case 14, 15 -> MUSHROOM;
            case 21, 22, 23, 149, 151 -> JUNGLE;
            case 35, 163, 164 -> SAVANNA;
            case 36 -> PLATEAU;
            case 132 -> FLOWER_FOREST;
            default -> FARM;
        };
    }

    static long selectionSeed(long populationSeed) {
        // 1.12.2 selects the entry with World.rand. Keep that stream separate,
        // seeded by the absolute source so independent chunk replays agree.
        return populationSeed ^ 0x53A9B4FC5973L;
    }

    static void populate(Release112Lakes.Terrain terrain, Random random, Random selection, int biome,
            int startX, int startZ, Target target) {
        List<Entry> entries = entries(biome);
        if (entries.isEmpty()) return;
        float chance = entries == SNOWY ? 0.07f : 0.1f;
        int totalWeight = entries.stream().mapToInt(Entry::weight).sum();
        while (random.nextFloat() < chance) {
            int weight = selection.nextInt(totalWeight);
            int index = 0;
            while ((weight -= entries.get(index).weight()) >= 0) index++;
            Entry entry = entries.get(index);
            int size = entry.min() + random.nextInt(1 + entry.max() - entry.min());
            int anchorX = startX + random.nextInt(16), anchorZ = startZ + random.nextInt(16);
            int x = anchorX, z = anchorZ;
            for (int member = 0; member < size; member++) {
                boolean placed = false;
                for (int attempt = 0; !placed && attempt < 4; attempt++) {
                    int y = spawnHeight(terrain, x, z);
                    int below = terrain.get(x, y - 1, z);
                    placed = (below & 0xfff) != 7 && topSolid(below)
                            && spawnSpace(terrain.get(x, y, z)) && spawnSpace(terrain.get(x, y + 1, z));
                    if (placed) {
                        float yaw = random.nextFloat() * 360.0f;
                        int woolColor = entry.mob() == Mob.SHEEP ? sheepColor(selection) : 0;
                        target.spawn(entry.mob(), x, y, z, yaw, woolColor);
                    }
                    x += step(random);
                    z += step(random);
                    while (x < startX || x >= startX + 16 || z < startZ || z >= startZ + 16) {
                        x = anchorX + step(random);
                        z = anchorZ + step(random);
                    }
                }
            }
        }
    }

    private static int step(Random random) {
        return random.nextInt(5) - random.nextInt(5);
    }

    // Sheep initialization consumes the same World.rand as the weighted list.
    private static int sheepColor(Random random) {
        int roll = random.nextInt(100);
        if (roll < 5) return 15; // black
        if (roll < 10) return 7; // gray
        if (roll < 15) return 8; // light gray
        if (roll < 18) return 12; // brown
        return random.nextInt(500) == 0 ? 6 : 0; // pink or white
    }

    private static int spawnHeight(Release112Lakes.Terrain terrain, int x, int z) {
        for (int y = Release112Terrain.HEIGHT - 1; y >= 0; y--) {
            int block = terrain.get(x, y, z) & 0xfff;
            if (Release112Weather.blocksPrecipitation(block) && !Release112Lakes.liquid(block)
                    && block != Release112Trees.LEAVES && block != Release112Trees.LEAVES2) return y + 1;
        }
        return 0;
    }

    private static boolean topSolid(int state) {
        int block = state & 0xfff;
        return switch (block) {
            case 44 -> (state >>> 12 & 8) != 0;
            case Release112Weather.SNOW_LAYER -> state >>> 12 == 7;
            case 8, 9, 10, 11, 18, 54, 79, 81, 161 -> false;
            default -> Release112Weather.blocksPrecipitation(block);
        };
    }

    private static boolean spawnSpace(int state) {
        int block = state & 0xfff;
        return !Release112Weather.blocksPrecipitation(block) || block == 44 || block == 54 || block == 81;
    }
}
