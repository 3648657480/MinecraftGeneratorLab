package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.Random;

/** Default 1.12.2 mineral decoration, replayed into one target chunk. */
final class Release112Ores {
    static final int GRANITE = 1 | 1 << 12, DIORITE = 1 | 3 << 12, ANDESITE = 1 | 5 << 12;
    static final int GOLD = 14, IRON = 15, COAL = 16, LAPIS = 21, DIAMOND = 56, REDSTONE = 73, EMERALD = 129;

    private record Deposit(int block, int size, int count, int minY, int maxY) {}

    // Decorator order matters: veins can replace only the stone left by earlier deposits.
    private static final Deposit[] DEPOSITS = {
        new Deposit(3, 33, 10, 0, 256), new Deposit(13, 33, 8, 0, 256),
        new Deposit(DIORITE, 33, 10, 0, 80), new Deposit(GRANITE, 33, 10, 0, 80),
        new Deposit(ANDESITE, 33, 10, 0, 80), new Deposit(COAL, 17, 20, 0, 128),
        new Deposit(IRON, 9, 20, 0, 64), new Deposit(GOLD, 9, 2, 0, 32),
        new Deposit(REDSTONE, 8, 8, 0, 16), new Deposit(DIAMOND, 8, 1, 0, 16)
    };
    private static final Deposit MESA_GOLD = new Deposit(GOLD, 9, 20, 32, 80);
    private static final BigInteger FLOAT_LIMIT = BigInteger.valueOf((1 << 24) - 32);

    interface Target {
        void replaceStone(int x, int y, int z, int block);
    }

    private Release112Ores() {}

    static void decorateSource(Random random, int biome, BigInteger sourceX, BigInteger sourceZ,
            int dx, int dz, Target target) {
        int baseX = geometryBase(sourceX);
        int baseZ = geometryBase(sourceZ);
        int targetX = baseX - dx * 16;
        int targetZ = baseZ - dz * 16;
        for (Deposit deposit : DEPOSITS) {
            scatter(random, target, deposit, baseX, baseZ, targetX, targetZ);
        }
        int lapisX = baseX + random.nextInt(16);
        int lapisY = random.nextInt(16) + random.nextInt(16);
        int lapisZ = baseZ + random.nextInt(16);
        vein(random, target, LAPIS, 7, lapisX, lapisY, lapisZ, targetX, targetZ);
        if ((biome >= 37 && biome <= 39) || (biome >= 165 && biome <= 167)) {
            scatter(random, target, MESA_GOLD, baseX, baseZ, targetX, targetZ);
        }
    }

    private static int geometryBase(BigInteger sourceChunk) {
        // Preserve legacy float endpoint rounding where a float still resolves individual blocks.
        // At greater distances evaluate the shape relative to its source, using the same seed.
        BigInteger block = sourceChunk.shiftLeft(4);
        return block.abs().compareTo(FLOAT_LIMIT) <= 0 ? block.intValue() : 0;
    }

    static boolean mountain(int biome) {
        return switch (biome) {
            case 3, 20, 34, 131, 162 -> true;
            default -> false;
        };
    }

    private static void scatter(Random random, Target target, Deposit deposit,
            int baseX, int baseZ, int targetX, int targetZ) {
        for (int i = 0; i < deposit.count; i++) {
            int x = baseX + random.nextInt(16);
            int y = deposit.minY + random.nextInt(deposit.maxY - deposit.minY);
            int z = baseZ + random.nextInt(16);
            vein(random, target, deposit.block, deposit.size, x, y, z, targetX, targetZ);
        }
    }

    static void emeralds(Random random, int x, int z, Target target) {
        int count = 3 + random.nextInt(6);
        for (int i = 0; i < count; i++) {
            int bx = x + random.nextInt(16);
            int y = 4 + random.nextInt(28);
            int bz = z + random.nextInt(16);
            target.replaceStone(bx, y, bz, EMERALD);
        }
    }

    static void infestedStone(Random random, BigInteger sourceX, BigInteger sourceZ, int x, int z, Target target) {
        int baseX = geometryBase(sourceX), baseZ = geometryBase(sourceZ);
        for (int i = 0; i < 7; i++) {
            int bx = baseX + random.nextInt(16);
            int y = random.nextInt(64);
            int bz = baseZ + random.nextInt(16);
            vein(random, target, Release112BiomeSuffix.INFESTED_STONE, 9, bx, y, bz, baseX - x, baseZ - z);
        }
    }

    private static void vein(Random random, Target target, int block, int size,
            int x, int y, int z, int targetX, int targetZ) {
        float angle = random.nextFloat() * (float) Math.PI;
        float deltaX = Release112Carvers.sin(angle) * size / 8;
        float deltaZ = Release112Carvers.cos(angle) * size / 8;
        double startX = x + 8 + deltaX, endX = x + 8 - deltaX;
        double startZ = z + 8 + deltaZ, endZ = z + 8 - deltaZ;
        int startY = y + random.nextInt(3) - 2, endY = y + random.nextInt(3) - 2;
        for (int i = 0; i < size; i++) {
            float progress = (float) i / size;
            double cx = startX + (endX - startX) * progress - targetX;
            double cy = startY + (endY - startY) * (double) progress;
            double cz = startZ + (endZ - startZ) * progress - targetZ;
            double scale = random.nextDouble() * size / 16;
            double radius = ((Release112Carvers.sin((float) Math.PI * progress) + 1) * scale + 1) / 2;
            fillEllipsoid(target, block, cx, cy, cz, radius);
        }
    }

    private static void fillEllipsoid(Target target, int block, double cx, double cy, double cz, double radius) {
        int minX = (int) Math.floor(cx - radius);
        int maxX = (int) Math.floor(cx + radius);
        int minY = Math.max(0, (int) Math.floor(cy - radius));
        int maxY = Math.min(255, (int) Math.floor(cy + radius));
        int minZ = (int) Math.floor(cz - radius);
        int maxZ = (int) Math.floor(cz + radius);
        for (int x = minX; x <= maxX; x++) {
            double dx = (x + 0.5 - cx) / radius;
            for (int y = minY; y <= maxY; y++) {
                double dy = (y + 0.5 - cy) / radius;
                double distance = dx * dx + dy * dy;
                if (distance >= 1) continue;
                for (int z = minZ; z <= maxZ; z++) {
                    double dz = (z + 0.5 - cz) / radius;
                    if (distance + dz * dz < 1) target.replaceStone(x, y, z, block);
                }
            }
        }
    }
}
