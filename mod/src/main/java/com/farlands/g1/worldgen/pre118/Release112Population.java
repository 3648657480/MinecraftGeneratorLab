package com.farlands.g1.worldgen.pre118;

import com.farlands.g1.util.FarConfig;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;

/** Replays population from absolute source chunks without mutating adjacent game chunks. */
final class Release112Population implements Release112Flora.Terrain, Release112Dungeons.Terrain,
        Release112Weather.Terrain {
    private static final Release112Simplex TEMPERATURE = new Release112Simplex(new Random(1234), 1);
    private static final int[][] NEIGHBORS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    interface Target extends Release112Spawns.Target {
        void set(int x, int y, int z, int state);
        void chest(int x, int y, int z, int state, long lootSeed);
        void spawner(int x, int y, int z, int mob);
    }

    private record Cell(int x, int y, int z) {}
    private record LightSearch(Cell cell, int remaining) {}

    private final Release112Terrain terrain;
    private final Release112Biomes biomes;
    private final BigInteger chunkX, chunkZ;
    private final Map<Long, Release112Terrain.Chunk> chunks = new HashMap<>();
    private final Target target;

    private Release112Population(long seed, BigInteger chunkX, BigInteger chunkZ, Target target) {
        terrain = new Release112Terrain(seed, false, FarConfig.exactPre118Terrain());
        biomes = new Release112Biomes(seed);
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.target = target;
    }

    static void decorate(long seed, BigInteger chunkX, BigInteger chunkZ,
            IntFunction<Release112Fossils.Template> fossilTemplates, Target target) {
        var region = new Release112Population(seed, chunkX, chunkZ, target);
        var trees = new Release112Trees(region);
        var prefix = new Release112BiomePrefix(region, trees);
        var flora = new Release112Flora(region, trees);
        var suffix = new Release112BiomeSuffix(region, trees, fossilTemplates);
        var random = new Random(seed);
        var selection = new Random(0);
        long xSalt = random.nextLong() / 2 * 2 + 1;
        long zSalt = random.nextLong() / 2 * 2 + 1;

        // These features stay within the source and its positive X/Z neighbors.
        // Keep source order fixed so frame changes or parallel chunk requests cannot reorder writes.
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                BigInteger sourceX = chunkX.add(BigInteger.valueOf(dx));
                BigInteger sourceZ = chunkZ.add(BigInteger.valueOf(dz));
                long populationSeed = (sourceX.longValue() * xSalt + sourceZ.longValue() * zSalt) ^ seed;
                random.setSeed(populationSeed);
                int x = dx * 16, z = dz * 16;
                int biome = region.biome(x + 16, z + 16);
                Release112Lakes.water(region, random, biome, x, z);
                Release112Lakes.lava(region, random, x, z);
                Release112Dungeons.populate(region, random, x, z);
                int absoluteX = sourceX.intValue() << 4, absoluteZ = sourceZ.intValue() << 4;
                prefix.decorate(random, biome, x, z, absoluteX, absoluteZ);
                Release112Ores.decorateSource(random, biome, sourceX, sourceZ, dx, dz, region::replaceStone);
                Release112GroundPatches.sand(region, random, biome, x, z);
                Release112GroundPatches.clay(region, random, x, z);
                Release112GroundPatches.gravel(region, random, biome, x, z);
                trees.decorate(random, biome, x, z);
                flora.decorate(random, biome, x, z, absoluteX, absoluteZ);
                suffix.decorate(random, biome, seed, sourceX, sourceZ, x, z);
                selection.setSeed(Release112Spawns.selectionSeed(populationSeed));
                Release112Spawns.populate(region, random, selection, biome, x + 8, z + 8, region::spawn);
                Release112Weather.populate(region, x + 8, z + 8);
            }
        }
    }

    @Override
    public int get(int x, int y, int z) {
        if (y < 0 || y >= Release112Terrain.HEIGHT) return Release112Terrain.AIR;
        return column(x, z)[y];
    }

    @Override
    public void set(int x, int y, int z, int state) {
        if (y < 0 || y >= Release112Terrain.HEIGHT) return;
        int[] column = column(x, z);
        if (column[y] == state) return;
        column[y] = state;
        if (inTarget(x, z)) target.set(x, y, z, state);
    }

    @Override
    public void chest(int x, int y, int z, int state, long lootSeed) {
        column(x, z)[y] = state;
        if (inTarget(x, z)) target.chest(x, y, z, state, lootSeed);
    }

    @Override
    public void spawner(int x, int y, int z, int mob) {
        column(x, z)[y] = Release112Dungeons.SPAWNER;
        if (inTarget(x, z)) target.spawner(x, y, z, mob);
    }

    private void spawn(Release112Spawns.Mob mob, int x, int y, int z, float yaw, int woolColor) {
        if (inTarget(x, z)) target.spawn(mob, x, y, z, yaw, woolColor);
    }

    private void replaceStone(int x, int y, int z, int block) {
        if ((get(x, y, z) & 0xfff) == Release112Terrain.STONE) set(x, y, z, block);
    }

    private static boolean inTarget(int x, int z) {
        return x >= 0 && x < 16 && z >= 0 && z < 16;
    }

    private int[] column(int x, int z) {
        int dx = x >> 4, dz = z >> 4;
        long key = (long) dx << 32 | (dz & 0xffffffffL);
        return chunks.computeIfAbsent(key, ignored -> terrain.carvedChunk(
                chunkX.add(BigInteger.valueOf(dx)), chunkZ.add(BigInteger.valueOf(dz))))
                .blocks()[(x & 15) + (z & 15) * 16];
    }

    private int biome(int x, int z) {
        return biomes.surface((chunkX.intValue() << 4) + x, (chunkZ.intValue() << 4) + z);
    }

    @Override
    public boolean mushroomBiome(int x, int z) {
        return Release112Biomes.biome(biome(x, z)).top() == 110;
    }

    @Override
    public boolean canFreeze(int x, int y, int z) {
        int state = get(x, y, z);
        return (state == Release112Terrain.WATER || state == Release112Flora.FLOWING_WATER)
                && cold(x, y, z) && !hasLight(x, y, z, 5, false, false);
    }

    @Override
    public boolean canSnow(int x, int y, int z) {
        return cold(x, y, z) && !hasLight(x, y, z, 5, false, false);
    }

    private boolean cold(int x, int y, int z) {
        float temperature = Release112Biomes.biome(biome(x, z)).temperature();
        if (y > 64) {
            float bx = ((chunkX.intValue() << 4) + x) / 8.0f;
            float bz = ((chunkZ.intValue() << 4) + z) / 8.0f;
            float offset = (float) (TEMPERATURE.value(bx, bz) * 4);
            temperature -= (offset + y - 64.0f) * 0.05f / 30.0f;
        }
        return temperature < 0.15f;
    }

    @Override
    public boolean skylit(int x, int y, int z) {
        return hasLight(x, y, z, 14, true, false);
    }

    @Override
    public boolean mushroomShade(int x, int y, int z) {
        return !hasLight(x, y, z, 2, true, true) && !hasLight(x, y, z, 2, false, true);
    }

    // FEATURES replay has no live light engine. Test the required light thresholds
    // from the same carved blocks and preceding population writes as the placement itself.
    private boolean hasLight(int x, int y, int z, int range, boolean sky, boolean mushroom) {
        var queue = new ArrayDeque<LightSearch>();
        var visited = new HashMap<Cell, Integer>();
        queue.add(new LightSearch(new Cell(x, y, z), range));
        while (!queue.isEmpty()) {
            LightSearch step = queue.remove();
            Cell p = step.cell();
            if (visited.getOrDefault(p, -1) >= step.remaining()) continue;
            visited.put(p, step.remaining());
            int block = get(p.x(), p.y(), p.z()) & 0xfff;
            boolean lit = sky ? openToSky(p, mushroom)
                    : block == 10 || block == 11 || mushroom && block == 50 && step.remaining() >= 1;
            if (lit) return true;
            int cost = switch (block) {
                case 8, 9, Release112Lakes.ICE -> 3;
                case Release112Trees.LEAVES, Release112Trees.LEAVES2 -> mushroom ? 1 : 15;
                default -> (mushroom ? Release112Trees.blocksSkylight(block) : Release112Lakes.solid(block)) ? 15 : 1;
            };
            int remaining = step.remaining() - cost;
            if (remaining < 0) continue;
            for (int[] offset : NEIGHBORS) {
                queue.add(new LightSearch(new Cell(p.x() + offset[0], p.y() + offset[1], p.z() + offset[2]), remaining));
            }
        }
        return false;
    }

    private boolean openToSky(Cell p, boolean mushroom) {
        int[] column = column(p.x(), p.z());
        for (int y = column.length - 1; y >= Math.max(0, p.y()); y--) {
            int block = column[y] & 0xfff;
            if (mushroom ? Release112Trees.blocksSkylight(block)
                    : block != Release112Terrain.AIR && block != Release112Flora.LILY_PAD) return false;
        }
        return true;
    }
}
