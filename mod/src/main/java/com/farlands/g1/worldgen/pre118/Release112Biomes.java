package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

/** Default 1.12.2 biome layers, evaluated per cell with a cache local to each chunk request. */
final class Release112Biomes {
    record Biome(float depth, float scale, float temperature, boolean snowy, int top, int filler,
                 String family, int mutation) {}

    private static final int OCEAN = 0, PLAINS = 1, DESERT = 2, HILLS = 3, FOREST = 4, TAIGA = 5,
            SWAMP = 6, RIVER = 7, FROZEN_OCEAN = 10, FROZEN_RIVER = 11, ICE = 12, ICE_HILLS = 13,
            MUSHROOM = 14, MUSHROOM_SHORE = 15, BEACH = 16, DESERT_HILLS = 17, FOREST_HILLS = 18,
            TAIGA_HILLS = 19, HILLS_EDGE = 20, JUNGLE = 21, JUNGLE_HILLS = 22, JUNGLE_EDGE = 23,
            DEEP_OCEAN = 24, STONE_BEACH = 25, COLD_BEACH = 26, BIRCH = 27, BIRCH_HILLS = 28,
            ROOFED = 29, COLD_TAIGA = 30, COLD_TAIGA_HILLS = 31, REDWOOD = 32, REDWOOD_HILLS = 33,
            WOODED_HILLS = 34, SAVANNA = 35, SAVANNA_PLATEAU = 36, MESA = 37, MESA_WOODED = 38,
            MESA_PLATEAU = 39, SUNFLOWER_PLAINS = 129;
    private static final Biome[] BIOMES = createBiomes();

    private final Map<Layer, Map<Long, Integer>> cache = new HashMap<>();
    private final Layer generation;
    private final Layer surface;
    private final long seed;

    Release112Biomes(long seed) {
        this.seed = seed;
        Layer land = layer(1, (x, z, rng) -> rng.next(10) == 0 || (x == 0 && z == 0) ? 1 : 0);
        land = addIsland(1, zoom(2000, land, true, true));
        land = addIsland(2, zoom(2001, land, false, true));
        land = addIsland(70, addIsland(50, land));
        land = neighbors(2, land, (c, n, rng) -> c == 0 && all(n, id -> id == 0) && rng.next(2) == 0 ? 1 : c);
        land = map(2, land, (c, rng) -> c == 0 ? 0 : switch (rng.next(6)) {
            case 0 -> 4;
            case 1 -> 3;
            default -> 1;
        });
        land = addIsland(3, land);
        land = neighbors(2, land, (c, n, rng) -> c == 1 && any(n, id -> id == 3 || id == 4) ? 2 : c);
        land = neighbors(2, land, (c, n, rng) -> c == 4 && any(n, id -> id == 1 || id == 2) ? 3 : c);
        land = map(3, land, (c, rng) -> c != 0 && rng.next(13) == 0 ? c | (1 + rng.next(15)) << 8 : c);
        land = addIsland(4, zoom(2003, zoom(2002, land, false, true), false, true));
        Layer mushroomParent = land;
        land = layer(5, (x, z, rng) -> {
            int center = mushroomParent.get(x, z);
            return center == 0 && all(diagonals(mushroomParent, x, z), id -> id == 0)
                    && rng.next(100) == 0 ? MUSHROOM : center;
        });
        land = neighbors(4, land, (c, n, rng) -> c == 0 && all(n, id -> id == 0) ? DEEP_OCEAN : c);

        Layer riverNoise = map(100, land, (c, rng) -> c > 0 ? rng.next(299999) + 2 : 0);
        Layer biomes = neighbors(1000, zooms(map(200, land, Release112Biomes::climateBiome), 2, true),
                (c, n, rng) -> biomeEdge(c, n));
        // The Hills secondary zooms have no world seed initialization in 1.12.2.
        Layer hillNoise = zooms(riverNoise, 2, false);
        Layer hillParent = biomes;
        biomes = layer(1000, (x, z, rng) -> hill(hillParent, hillNoise, x, z, rng));
        biomes = map(1001, biomes, (c, rng) -> rng.next(57) == 0 && c == PLAINS ? SUNFLOWER_PLAINS : c);
        for (int i = 0; i < 4; i++) {
            biomes = zoom(1000 + i, biomes, false, true);
            if (i == 0) biomes = addIsland(3, biomes);
            if (i == 1) biomes = neighbors(1000, biomes, (c, n, rng) -> shore(c, n));
        }
        Layer smoothBiomes = smooth(biomes);
        Layer rivers = smooth(neighbors(1, zooms(zooms(riverNoise, 2, true), 4, true),
                (c, n, rng) -> all(n, id -> riverClass(id) == riverClass(c)) ? -1 : RIVER));
        generation = layer(100, (x, z, rng) -> {
            int id = smoothBiomes.get(x, z);
            if (id == OCEAN || id == DEEP_OCEAN || rivers.get(x, z) != RIVER) return id;
            return switch (id) {
                case ICE -> FROZEN_RIVER;
                case MUSHROOM, MUSHROOM_SHORE -> MUSHROOM_SHORE;
                default -> RIVER;
            };
        });
        surface = layer(10, this::voronoi);
    }

    void startChunk() {
        cache.clear();
    }

    int generation(int x, int z) {
        return generation.get(x, z);
    }

    int surface(int x, int z) {
        return surface.get(x, z);
    }

    int[] quartBiomes(BigInteger chunkX, BigInteger chunkZ) {
        int blockX = chunkX.intValue() << 4, blockZ = chunkZ.intValue() << 4;
        startChunk();
        int[] result = new int[16];
        for (int z = 0; z < 4; z++) {
            for (int x = 0; x < 4; x++) {
                result[x + z * 4] = surface(blockX + x * 4, blockZ + z * 4);
            }
        }
        return result;
    }

    static Biome biome(int id) {
        return BIOMES[id];
    }

    private Layer layer(long salt, Cell rule) {
        return new Layer(salt, rule, true);
    }

    private Layer map(long salt, Layer parent, Value rule) {
        return layer(salt, (x, z, rng) -> rule.apply(parent.get(x, z), rng));
    }

    private Layer neighbors(long salt, Layer parent, Neighborhood rule) {
        return layer(salt, (x, z, rng) -> rule.apply(parent.get(x, z), cardinals(parent, x, z), rng));
    }

    private Layer addIsland(long salt, Layer parent) {
        return layer(salt, (x, z, rng) -> {
            int c = parent.get(x, z);
            int[] n = diagonals(parent, x, z);
            if (c == 0 && any(n, id -> id != 0)) {
                int choice = 1;
                int candidates = 0;
                for (int id : n) {
                    if (id != 0 && rng.next(++candidates) == 0) choice = id;
                }
                return rng.next(3) == 0 || choice == 4 ? choice : 0;
            }
            return c > 0 && any(n, id -> id == 0) && rng.next(5) == 0 && c != 4 ? 0 : c;
        });
    }

    private Layer zooms(Layer parent, int count, boolean seeded) {
        for (int i = 0; i < count; i++) parent = zoom(1000 + i, parent, false, seeded);
        return parent;
    }

    private Layer zoom(long salt, Layer parent, boolean fuzzy, boolean seeded) {
        return new Layer(salt, (x, z, rng) -> {
            int px = x >> 1, pz = z >> 1;
            int a = parent.get(px, pz);
            if ((x & 1) == 0 && (z & 1) == 0) return a;
            rng.reset(px << 1, pz << 1);
            int c = parent.get(px, pz + 1);
            int left = rng.pick(a, c);
            if ((x & 1) == 0) return left;
            int b = parent.get(px + 1, pz);
            int top = rng.pick(a, b);
            if ((z & 1) == 0) return top;
            int d = parent.get(px + 1, pz + 1);
            return fuzzy ? rng.pick(a, b, c, d) : mode(a, b, c, d, rng);
        }, seeded);
    }

    private static int mode(int a, int b, int c, int d, LayerRandom rng) {
        if (b == c && c == d) return b;
        if (a == b && (a == c || a == d || c != d) || a == c && (a == d || b != d)
                || a == d && b != c) return a;
        if (b == c && a != d || b == d && a != c) return b;
        return c == d && a != b ? c : rng.pick(a, b, c, d);
    }

    private Layer smooth(Layer parent) {
        return neighbors(1000, parent, (c, n, rng) -> {
            boolean horizontal = n[1] == n[2], vertical = n[0] == n[3];
            if (horizontal && vertical) return rng.pick(n[2], n[0]);
            if (horizontal) return n[2];
            return vertical ? n[0] : c;
        });
    }

    private int voronoi(int x, int z, LayerRandom rng) {
        x -= 2;
        z -= 2;
        int px = x >> 2, pz = z >> 2;
        double[] distance = new double[4];
        for (int i = 0; i < distance.length; i++) {
            int dx = i & 1, dz = i >> 1;
            rng.reset((px + dx) << 2, (pz + dz) << 2);
            double ox = (rng.next(1024) / 1024.0 - 0.5) * 3.6 + dx * 4.0;
            double oz = (rng.next(1024) / 1024.0 - 0.5) * 3.6 + dz * 4.0;
            double vx = (x & 3) - ox, vz = (z & 3) - oz;
            distance[i] = vz * vz + vx * vx;
        }
        for (int i = 0; i < 3; i++) {
            double d = distance[i];
            if (d < distance[(i + 1) & 3] && d < distance[(i + 2) & 3] && d < distance[(i + 3) & 3]) {
                return generation.get(px + (i & 1), pz + (i >> 1));
            }
        }
        return generation.get(px + 1, pz + 1);
    }

    private static int climateBiome(int climate, LayerRandom rng) {
        boolean special = (climate & 0xf00) != 0;
        int id = climate & ~0xf00;
        return switch (id) {
            case OCEAN, FROZEN_OCEAN, DEEP_OCEAN, MUSHROOM -> id;
            case 1 -> special ? (rng.next(3) == 0 ? MESA_PLATEAU : MESA_WOODED)
                    : rng.pick(DESERT, DESERT, DESERT, SAVANNA, SAVANNA, PLAINS);
            case 2 -> special ? JUNGLE : rng.pick(FOREST, ROOFED, HILLS, PLAINS, BIRCH, SWAMP);
            case 3 -> special ? REDWOOD : rng.pick(FOREST, HILLS, TAIGA, PLAINS);
            case 4 -> rng.pick(ICE, ICE, ICE, COLD_TAIGA);
            default -> MUSHROOM;
        };
    }

    private static int biomeEdge(int c, int[] n) {
        if (same(c, HILLS)) return all(n, id -> compatible(id, HILLS)) ? c : HILLS_EDGE;
        if (c == MESA_WOODED || c == MESA_PLATEAU || c == REDWOOD) {
            if (all(n, id -> same(id, c))) return c;
            return c == REDWOOD ? TAIGA : MESA;
        }
        if (c == DESERT && any(n, id -> id == ICE)) return WOODED_HILLS;
        if (c == SWAMP) {
            if (any(n, id -> id == DESERT || id == COLD_TAIGA || id == ICE)) return PLAINS;
            if (any(n, id -> id == JUNGLE)) return JUNGLE_EDGE;
        }
        return c;
    }

    private static int hill(Layer biomes, Layer noise, int x, int z, LayerRandom rng) {
        int c = biomes.get(x, z), variation = noise.get(x, z) - 2;
        if (c != OCEAN && c < 128 && variation >= 0 && variation % 29 == 1) return mutate(c, c);
        boolean mutateHill = variation % 29 == 0;
        if (rng.next(3) != 0 && !mutateHill) return c;
        int hill = switch (c) {
            case DESERT -> DESERT_HILLS;
            case FOREST -> FOREST_HILLS;
            case BIRCH -> BIRCH_HILLS;
            case ROOFED -> PLAINS;
            case TAIGA -> TAIGA_HILLS;
            case REDWOOD -> REDWOOD_HILLS;
            case COLD_TAIGA -> COLD_TAIGA_HILLS;
            case PLAINS -> rng.next(3) == 0 ? FOREST_HILLS : FOREST;
            case ICE -> ICE_HILLS;
            case JUNGLE -> JUNGLE_HILLS;
            case OCEAN -> DEEP_OCEAN;
            case HILLS -> WOODED_HILLS;
            case SAVANNA -> SAVANNA_PLATEAU;
            case DEEP_OCEAN -> rng.next(3) == 0 ? rng.pick(PLAINS, FOREST) : c;
            default -> same(c, MESA_WOODED) ? MESA : c;
        };
        if (mutateHill && hill != c) hill = mutate(hill, c);
        if (hill == c) return c;
        int matches = 0;
        for (int neighbor : cardinals(biomes, x, z)) {
            if (same(neighbor, c)) matches++;
        }
        return matches >= 3 ? hill : c;
    }

    private static int shore(int id, int[] n) {
        boolean oceanNearby = any(n, Release112Biomes::ocean);
        if (id == MUSHROOM) return any(n, c -> c == OCEAN) ? MUSHROOM_SHORE : id;
        if (biome(id).family.equals("jungle")) {
            if (!all(n, c -> biome(c).family.equals("jungle") || c == FOREST || c == TAIGA || ocean(c))) {
                return JUNGLE_EDGE;
            }
            return oceanNearby ? BEACH : id;
        }
        if (id == HILLS || id == WOODED_HILLS || id == HILLS_EDGE) return oceanNearby ? STONE_BEACH : id;
        if (biome(id).snowy) return !ocean(id) && oceanNearby ? COLD_BEACH : id;
        if (id == MESA || id == MESA_WOODED) {
            return oceanNearby || all(n, c -> biome(c).family.equals("mesa")) ? id : DESERT;
        }
        return id != OCEAN && id != DEEP_OCEAN && id != RIVER && id != SWAMP && oceanNearby ? BEACH : id;
    }

    private static boolean same(int a, int b) {
        if (a == b) return true;
        if (a == MESA_WOODED || a == MESA_PLATEAU) return b == MESA_WOODED || b == MESA_PLATEAU;
        return biome(a).family.equals(biome(b).family);
    }

    private static boolean compatible(int a, int b) {
        int first = temperatureCategory(a), second = temperatureCategory(b);
        return same(a, b) || first == second || first == 1 || second == 1;
    }

    private static int temperatureCategory(int id) {
        float temperature = biome(id).temperature;
        return temperature < 0.2f ? 0 : temperature < 1.0f ? 1 : 2;
    }

    private static int mutate(int id, int fallback) {
        return biome(id).mutation >= 0 ? biome(id).mutation : fallback;
    }

    private static boolean ocean(int id) {
        return id == OCEAN || id == DEEP_OCEAN || id == FROZEN_OCEAN;
    }

    private static int riverClass(int id) {
        return id >= 2 ? 2 + (id & 1) : id;
    }

    private static int[] cardinals(Layer parent, int x, int z) {
        return new int[]{parent.get(x, z - 1), parent.get(x + 1, z), parent.get(x - 1, z), parent.get(x, z + 1)};
    }

    private static int[] diagonals(Layer parent, int x, int z) {
        return new int[]{parent.get(x - 1, z - 1), parent.get(x + 1, z - 1),
                parent.get(x - 1, z + 1), parent.get(x + 1, z + 1)};
    }

    private static boolean all(int[] cells, IntPredicate check) {
        for (int cell : cells) {
            if (!check.test(cell)) return false;
        }
        return true;
    }

    private static boolean any(int[] cells, IntPredicate check) {
        return !all(cells, check.negate());
    }

    private interface Cell { int apply(int x, int z, LayerRandom rng); }
    private interface Value { int apply(int center, LayerRandom rng); }
    private interface Neighborhood { int apply(int center, int[] neighbors, LayerRandom rng); }

    private final class Layer {
        private final long worldSeed;
        private final Cell rule;

        Layer(long salt, Cell rule, boolean seeded) {
            this.rule = rule;
            long base = mix(mix(mix(salt, salt), salt), salt);
            worldSeed = seeded ? mix(mix(mix(seed, base), base), base) : 0;
        }

        int get(int x, int z) {
            Map<Long, Integer> cells = cache.computeIfAbsent(this, unused -> new HashMap<>());
            long key = ((long) x << 32) | (z & 0xffffffffL);
            Integer result = cells.get(key);
            if (result != null) return result;
            int value = rule.apply(x, z, new LayerRandom(worldSeed, x, z));
            cells.put(key, value);
            return value;
        }
    }

    private static long mix(long value, long add) {
        return value * (value * 6364136223846793005L + 1442695040888963407L) + add;
    }

    private static final class LayerRandom {
        private final long worldSeed;
        private long state;

        LayerRandom(long worldSeed, int x, int z) {
            this.worldSeed = worldSeed;
            reset(x, z);
        }

        void reset(int x, int z) {
            state = mix(mix(mix(mix(worldSeed, x), z), x), z);
        }

        int next(int bound) {
            int value = (int) Math.floorMod(state >> 24, (long) bound);
            state = mix(state, worldSeed);
            return value;
        }

        int pick(int... choices) {
            return choices[next(choices.length)];
        }
    }

    private static Biome[] createBiomes() {
        Biome[] values = new Biome[168];
        values[0] = new Biome(-1.0f, 0.1f, 0.5f, false, 2, 3, "ocean", -1);
        values[1] = new Biome(0.125f, 0.05f, 0.8f, false, 2, 3, "plains", 129);
        values[2] = new Biome(0.125f, 0.05f, 2.0f, false, 12, 12, "desert", 130);
        values[3] = new Biome(1.0f, 0.5f, 0.2f, false, 2, 3, "hills", 131);
        values[4] = new Biome(0.1f, 0.2f, 0.7f, false, 2, 3, "forest", 132);
        values[5] = new Biome(0.2f, 0.2f, 0.25f, false, 2, 3, "taiga", 133);
        values[6] = new Biome(-0.2f, 0.1f, 0.8f, false, 2, 3, "swamp", 134);
        values[7] = new Biome(-0.5f, 0.0f, 0.5f, false, 2, 3, "river", -1);
        values[8] = new Biome(0.1f, 0.2f, 2.0f, false, 2, 3, "nether", -1);
        values[9] = new Biome(0.1f, 0.2f, 0.5f, false, 3, 3, "end", -1);
        values[10] = new Biome(-1.0f, 0.1f, 0.0f, true, 2, 3, "ocean", -1);
        values[11] = new Biome(-0.5f, 0.0f, 0.0f, true, 2, 3, "river", -1);
        values[12] = new Biome(0.125f, 0.05f, 0.0f, true, 2, 3, "snow", 140);
        values[13] = new Biome(0.45f, 0.3f, 0.0f, true, 2, 3, "snow", -1);
        values[14] = new Biome(0.2f, 0.3f, 0.9f, false, 110, 3, "mushroom", -1);
        values[15] = new Biome(0.0f, 0.025f, 0.9f, false, 110, 3, "mushroom", -1);
        values[16] = new Biome(0.0f, 0.025f, 0.8f, false, 12, 12, "beach", -1);
        values[17] = new Biome(0.45f, 0.3f, 2.0f, false, 12, 12, "desert", -1);
        values[18] = new Biome(0.45f, 0.3f, 0.7f, false, 2, 3, "forest", -1);
        values[19] = new Biome(0.45f, 0.3f, 0.25f, false, 2, 3, "taiga", -1);
        values[20] = new Biome(0.8f, 0.3f, 0.2f, false, 2, 3, "hills", -1);
        values[21] = new Biome(0.1f, 0.2f, 0.95f, false, 2, 3, "jungle", 149);
        values[22] = new Biome(0.45f, 0.3f, 0.95f, false, 2, 3, "jungle", -1);
        values[23] = new Biome(0.1f, 0.2f, 0.95f, false, 2, 3, "jungle", 151);
        values[24] = new Biome(-1.8f, 0.1f, 0.5f, false, 2, 3, "ocean", -1);
        values[25] = new Biome(0.1f, 0.8f, 0.2f, false, 1, 1, "stone_beach", -1);
        values[26] = new Biome(0.0f, 0.025f, 0.05f, true, 12, 12, "beach", -1);
        values[27] = new Biome(0.1f, 0.2f, 0.6f, false, 2, 3, "forest", 155);
        values[28] = new Biome(0.45f, 0.3f, 0.6f, false, 2, 3, "forest", 156);
        values[29] = new Biome(0.1f, 0.2f, 0.7f, false, 2, 3, "forest", 157);
        values[30] = new Biome(0.2f, 0.2f, -0.5f, true, 2, 3, "taiga", 158);
        values[31] = new Biome(0.45f, 0.3f, -0.5f, true, 2, 3, "taiga", -1);
        values[32] = new Biome(0.2f, 0.2f, 0.3f, false, 2, 3, "taiga", 160);
        values[33] = new Biome(0.45f, 0.3f, 0.3f, false, 2, 3, "taiga", 161);
        values[34] = new Biome(1.0f, 0.5f, 0.2f, false, 2, 3, "hills", 162);
        values[35] = new Biome(0.125f, 0.05f, 1.2f, false, 2, 3, "savanna", 163);
        values[36] = new Biome(1.5f, 0.025f, 1.0f, false, 2, 3, "savanna", 164);
        values[37] = new Biome(0.1f, 0.2f, 2.0f, false, 4108, 159, "mesa", 165);
        values[38] = new Biome(1.5f, 0.025f, 2.0f, false, 4108, 159, "mesa", 166);
        values[39] = new Biome(1.5f, 0.025f, 2.0f, false, 4108, 159, "mesa", 167);
        values[127] = new Biome(0.1f, 0.2f, 0.5f, false, 2, 3, "void", -1);
        values[129] = new Biome(0.125f, 0.05f, 0.8f, false, 2, 3, "plains", -1);
        values[130] = new Biome(0.225f, 0.25f, 2.0f, false, 12, 12, "desert", -1);
        values[131] = new Biome(1.0f, 0.5f, 0.2f, false, 2, 3, "hills", -1);
        values[132] = new Biome(0.1f, 0.4f, 0.7f, false, 2, 3, "forest", -1);
        values[133] = new Biome(0.3f, 0.4f, 0.25f, false, 2, 3, "taiga", -1);
        values[134] = new Biome(-0.1f, 0.3f, 0.8f, false, 2, 3, "swamp", -1);
        values[140] = new Biome(0.425f, 0.45000002f, 0.0f, true, 80, 3, "snow", -1);
        values[149] = new Biome(0.2f, 0.4f, 0.95f, false, 2, 3, "jungle", -1);
        values[151] = new Biome(0.2f, 0.4f, 0.95f, false, 2, 3, "jungle", -1);
        values[155] = new Biome(0.2f, 0.4f, 0.6f, false, 2, 3, "forest", -1);
        values[156] = new Biome(0.55f, 0.5f, 0.6f, false, 2, 3, "forest", -1);
        values[157] = new Biome(0.2f, 0.4f, 0.7f, false, 2, 3, "forest", -1);
        values[158] = new Biome(0.3f, 0.4f, -0.5f, true, 2, 3, "taiga", -1);
        values[160] = new Biome(0.2f, 0.2f, 0.25f, false, 2, 3, "taiga", -1);
        values[161] = new Biome(0.2f, 0.2f, 0.25f, false, 2, 3, "taiga", -1);
        values[162] = new Biome(1.0f, 0.5f, 0.2f, false, 2, 3, "hills", -1);
        values[163] = new Biome(0.3625f, 1.225f, 1.1f, false, 2, 3, "savanna", -1);
        values[164] = new Biome(1.05f, 1.2125001f, 1.0f, false, 2, 3, "savanna", -1);
        values[165] = new Biome(0.1f, 0.2f, 2.0f, false, 4108, 159, "mesa", -1);
        values[166] = new Biome(0.45f, 0.3f, 2.0f, false, 4108, 159, "mesa", -1);
        values[167] = new Biome(0.45f, 0.3f, 2.0f, false, 4108, 159, "mesa", -1);
        return values;
    }
}
