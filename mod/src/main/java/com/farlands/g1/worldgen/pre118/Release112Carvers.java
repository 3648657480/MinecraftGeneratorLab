package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.Random;

import static com.farlands.g1.worldgen.pre118.Release112Terrain.AIR;
import static com.farlands.g1.worldgen.pre118.Release112Terrain.HEIGHT;
import static com.farlands.g1.worldgen.pre118.Release112Terrain.STONE;
import static com.farlands.g1.worldgen.pre118.Release112Terrain.WATER;

/** The 1.12.2 overworld carvers, with a separately seeded ravine side branch. */
final class Release112Carvers {
    static final int FLOWING_LAVA = 10, LAVA = 11;
    private static final int RANGE = 8;
    private static final int WALK_LENGTH = (RANGE - 1) * 16;
    private static final float PI = (float) Math.PI;
    private static final float[] SIN = new float[65536];
    private static final long RAVINE_BRANCH_SALT = 0xAC82F983BA3D11D5L;

    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float) Math.sin(i * Math.PI * 2.0 / SIN.length);
        }
    }

    private final long worldSeed, xMultiplier, zMultiplier;

    Release112Carvers(long worldSeed) {
        this.worldSeed = worldSeed;
        Random random = new Random(worldSeed);
        xMultiplier = random.nextLong();
        zMultiplier = random.nextLong();
    }

    void caves(BigInteger chunkX, BigInteger chunkZ, int[][] blocks, int[] biomes) {
        generate(chunkX, chunkZ, blocks, biomes, false, false);
    }

    void ravines(BigInteger chunkX, BigInteger chunkZ, int[][] blocks, int[] biomes, boolean branches) {
        generate(chunkX, chunkZ, blocks, biomes, true, branches);
    }

    private void generate(BigInteger chunkX, BigInteger chunkZ, int[][] blocks, int[] biomes,
            boolean ravine, boolean branches) {
        // Only the low 48 bits of the absolute-coordinate products enter Java Random.
        // Keep walk positions relative to the target chunk to retain sub-block precision at any address.
        long targetX = chunkX.longValue(), targetZ = chunkZ.longValue();
        Random random = new Random();
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                random.setSeed((targetX + dx) * xMultiplier ^ (targetZ + dz) * zMultiplier ^ worldSeed);
                if (ravine) {
                    startRavine(random, dx * 16, dz * 16, blocks, biomes, branches);
                } else {
                    startCaves(random, dx * 16, dz * 16, blocks, biomes);
                }
            }
        }
    }

    private static void startCaves(Random random, int sourceX, int sourceZ, int[][] blocks, int[] biomes) {
        int starts = random.nextInt(random.nextInt(random.nextInt(15) + 1) + 1);
        if (random.nextInt(7) != 0) return;
        for (int i = 0; i < starts; i++) {
            double x = sourceX + random.nextInt(16);
            double y = random.nextInt(random.nextInt(120) + 8);
            double z = sourceZ + random.nextInt(16);
            int tunnels = 1;
            if (random.nextInt(4) == 0) {
                long roomSeed = random.nextLong();
                cave(roomSeed, blocks, biomes, x, y, z, 1.0f + random.nextFloat() * 6.0f,
                        0, 0, -1, 0, 0.5);
                tunnels += random.nextInt(4);
            }
            for (int tunnel = 0; tunnel < tunnels; tunnel++) {
                float yaw = random.nextFloat() * (2 * PI);
                float pitch = (random.nextFloat() - 0.5f) * 2.0f / 8.0f;
                float width = random.nextFloat() * 2.0f + random.nextFloat();
                if (random.nextInt(10) == 0) {
                    width *= random.nextFloat() * random.nextFloat() * 3.0f + 1.0f;
                }
                cave(random.nextLong(), blocks, biomes, x, y, z, width, yaw, pitch, 0, 0, 1.0);
            }
        }
    }

    private static void cave(long seed, int[][] blocks, int[] biomes, double x, double y, double z,
            float width, float yaw, float pitch, int start, int length, double verticalScale) {
        Random random = new Random(seed);
        if (length == 0) length = WALK_LENGTH - random.nextInt(WALK_LENGTH / 4);
        boolean room = start == -1;
        if (room) start = length / 2;
        int fork = random.nextInt(length / 2) + length / 4;
        float pitchDamping = random.nextInt(6) == 0 ? 0.92f : 0.7f;
        float turn = 0, tilt = 0;
        for (int step = start; step < length; step++) {
            double radius = 1.5 + sin(step * PI / length) * width;
            float horizontal = cos(pitch);
            x += cos(yaw) * horizontal;
            y += sin(pitch);
            z += sin(yaw) * horizontal;
            pitch *= pitchDamping;
            pitch += tilt * 0.1f;
            yaw += turn * 0.1f;
            tilt *= 0.9f;
            turn *= 0.75f;
            tilt += drift(random) * 2.0f;
            turn += drift(random) * 4.0f;
            if (!room && step == fork && width > 1.0f) {
                cave(random.nextLong(), blocks, biomes, x, y, z, random.nextFloat() * 0.5f + 0.5f,
                        yaw - PI / 2, pitch / 3, step, length, 1.0);
                cave(random.nextLong(), blocks, biomes, x, y, z, random.nextFloat() * 0.5f + 0.5f,
                        yaw + PI / 2, pitch / 3, step, length, 1.0);
                return;
            }
            if (!room && random.nextInt(4) == 0) continue;
            if (outOfReach(x, z, length - step, width)) return;
            if (carveStep(blocks, biomes, x, y, z, radius, radius * verticalScale, null) && room) return;
        }
    }

    private static void startRavine(Random random, int sourceX, int sourceZ, int[][] blocks,
            int[] biomes, boolean branches) {
        if (random.nextInt(50) != 0) return;
        double x = sourceX + random.nextInt(16);
        double y = random.nextInt(random.nextInt(40) + 8) + 20;
        double z = sourceZ + random.nextInt(16);
        float yaw = random.nextFloat() * (2 * PI);
        float pitch = (random.nextFloat() - 0.5f) * 2.0f / 8.0f;
        float width = (random.nextFloat() * 2.0f + random.nextFloat()) * 2.0f;
        ravine(random.nextLong(), blocks, biomes, x, y, z, width, yaw, pitch, 0, branches);
    }

    private static void ravine(long seed, int[][] blocks, int[] biomes, double x, double y, double z,
            float width, float yaw, float pitch, int length, boolean branches) {
        Random random = new Random(seed);
        if (length == 0) length = WALK_LENGTH - random.nextInt(WALK_LENGTH / 4);
        float[] wallShape = new float[HEIGHT];
        float scale = 1;
        for (int yIndex = 0; yIndex < wallShape.length; yIndex++) {
            if (yIndex == 0 || random.nextInt(3) == 0) {
                scale = 1.0f + random.nextFloat() * random.nextFloat();
            }
            wallShape[yIndex] = scale * scale;
        }
        // This RNG leaves the original ravine's random sequence intact.
        Random branch = branches ? new Random(seed ^ RAVINE_BRANCH_SALT) : null;
        int fork = branch != null && branch.nextInt(8) == 0 ? length / 3 : -1;
        boolean reachable = true;
        float turn = 0, tilt = 0;
        for (int step = 0; step < length; step++) {
            double radius = 1.5 + sin(step * PI / length) * width;
            double height = radius * 3.0;
            radius *= random.nextFloat() * 0.25 + 0.75;
            height *= random.nextFloat() * 0.25 + 0.75;
            float horizontal = cos(pitch);
            x += cos(yaw) * horizontal;
            y += sin(pitch);
            z += sin(yaw) * horizontal;
            pitch *= 0.7f;
            pitch += tilt * 0.05f;
            yaw += turn * 0.05f;
            tilt *= 0.8f;
            turn *= 0.5f;
            tilt += drift(random) * 2.0f;
            turn += drift(random) * 4.0f;
            if (step == fork) {
                float side = branch.nextBoolean() ? PI / 3 : -PI / 3;
                ravine(branch.nextLong(), blocks, biomes, x, y, z,
                        Math.max(1, width * 0.6f), yaw + side, pitch / 2, 24, false);
            }
            if (random.nextInt(4) == 0) continue;
            if (reachable && outOfReach(x, z, length - step, width)) reachable = false;
            if (!reachable && step >= fork) return;
            if (reachable) carveStep(blocks, biomes, x, y, z, radius, height, wallShape);
        }
    }

    private static boolean carveStep(int[][] blocks, int[] biomes, double x, double y, double z,
            double radius, double height, float[] ravineShape) {
        double margin = 16 + radius * 2;
        if (Math.abs(x - 8) > margin || Math.abs(z - 8) > margin) return false;
        int minX = Math.max(0, (int) Math.floor(x - radius) - 1);
        int maxX = Math.min(16, (int) Math.floor(x + radius) + 1);
        int minZ = Math.max(0, (int) Math.floor(z - radius) - 1);
        int maxZ = Math.min(16, (int) Math.floor(z + radius) + 1);
        int minY = Math.max(1, (int) Math.floor(y - height) - 1);
        int maxY = Math.min(248, (int) Math.floor(y + height) + 1);
        if (touchesWater(blocks, minX, maxX, minY, maxY, minZ, maxZ)) return false;
        boolean ravine = ravineShape != null;
        for (int bx = minX; bx < maxX; bx++) {
            double nx = (bx + 0.5 - x) / radius;
            for (int bz = minZ; bz < maxZ; bz++) {
                double nz = (bz + 0.5 - z) / radius;
                double horizontal = nx * nx + nz * nz;
                if (horizontal >= 1.0) continue;
                int column = bx + bz * 16;
                int[] states = blocks[column];
                boolean removedTop = false;
                for (int by = maxY; by > minY; by--) {
                    // The legacy carvers test the center one block below the block being written.
                    double ny = (by - 0.5 - y) / height;
                    boolean inside = ravine
                            ? horizontal * ravineShape[by - 1] + ny * ny / 6.0 < 1.0
                            : ny > -0.7 && nx * nx + ny * ny + nz * nz < 1.0;
                    if (!inside) continue;
                    int id = states[by] & 0xfff;
                    removedTop |= id == 2 || (!ravine && id == 110);
                    if (ravine ? id != STONE && id != 2 && id != 3 : !replaceable(id, states[by + 1])) continue;
                    if (by <= 10) {
                        states[by] = ravine ? FLOWING_LAVA : LAVA;
                    } else {
                        states[by] = AIR;
                        if (removedTop && (states[by - 1] & 0xfff) == 3) {
                            int top = Release112Biomes.biome(biomes[column]).top();
                            states[by - 1] = ravine ? top : top & 0xfff;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean replaceable(int id, int above) {
        return switch (id) {
            case 1, 2, 3, 24, 78, 110, 159, 172, 179 -> true;
            case 12, 13 -> above != WATER;
            default -> false;
        };
    }

    private static boolean touchesWater(int[][] blocks, int minX, int maxX, int minY, int maxY,
            int minZ, int maxZ) {
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                int[] column = blocks[x + z * 16];
                boolean side = x == minX || x == maxX - 1 || z == minZ || z == maxZ - 1;
                for (int y = maxY + 1; y >= minY - 1; y--) {
                    if (column[y] == WATER) return true;
                    if (!side && y > minY - 1) y = minY;
                }
            }
        }
        return false;
    }

    private static boolean outOfReach(double x, double z, int remaining, float width) {
        double dx = x - 8, dz = z - 8, reach = width + 2.0f + 16.0f;
        return dx * dx + dz * dz - remaining * remaining > reach * reach;
    }

    private static float drift(Random random) {
        return (random.nextFloat() - random.nextFloat()) * random.nextFloat();
    }

    private static float sin(float angle) {
        return SIN[(int) (angle * 10430.378f) & 65535];
    }

    private static float cos(float angle) {
        return SIN[(int) (angle * 10430.378f + 16384.0f) & 65535];
    }
}
