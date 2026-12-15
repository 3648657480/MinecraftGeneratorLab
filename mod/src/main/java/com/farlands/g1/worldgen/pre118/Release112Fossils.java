package com.farlands.g1.worldgen.pre118;

import java.util.List;
import java.util.Random;
import java.util.function.IntFunction;

final class Release112Fossils {
    record Cell(int x, int y, int z, int state) {}
    record Template(int width, int depth, List<Cell> cells) {}

    private Release112Fossils() {}

    static long seed(long worldSeed, int cx, int cz) {
        // The original chunk seed includes these int overflows before widening to long.
        return (worldSeed + (long) (cx * cx * 4987142) + (long) (cx * 5947611)
                + (long) (cz * cz) * 4392871L + (long) (cz * 389711)) ^ 987234911L;
    }

    static void place(Release112Lakes.Terrain terrain, Release112Trees trees,
            IntFunction<Template> templates, Random random, int x, int z) {
        int rotation = random.nextInt(4);
        int index = random.nextInt(8);
        Template bones = templates.apply(index);
        int width = (rotation & 1) == 0 ? bones.width() : bones.depth();
        int depth = (rotation & 1) == 0 ? bones.depth() : bones.width();
        int bx = x + random.nextInt(16 - width);
        int bz = z + random.nextInt(16 - depth);
        int surface = 256;
        for (int dx = 0; dx < width; dx++) {
            // The old generator uses the rotated X extent on both axes for this height scan.
            for (int dz = 0; dz < width; dz++) surface = Math.min(surface, trees.height(bx + dx, bz + dz));
        }
        int y = Math.max(surface - 15 - random.nextInt(10), 10);
        placeTemplate(terrain, random, bones, rotation, bx, y, bz, x, z, 0.9F);
        placeTemplate(terrain, random, templates.apply(index + 8), rotation, bx, y, bz, x, z, 0.1F);
    }

    private static void placeTemplate(Release112Lakes.Terrain terrain, Random random, Template template,
            int rotation, int x, int y, int z, int minX, int minZ, float integrity) {
        boolean quarterTurn = (rotation & 1) != 0;
        for (Cell cell : template.cells()) {
            int dx = switch (rotation) {
                case 1 -> template.depth() - 1 - cell.z();
                case 2 -> template.width() - 1 - cell.x();
                case 3 -> cell.z();
                default -> cell.x();
            };
            int dz = switch (rotation) {
                case 1 -> cell.x();
                case 2 -> template.depth() - 1 - cell.z();
                case 3 -> template.width() - 1 - cell.x();
                default -> cell.z();
            };
            int px = x + dx, pz = z + dz;
            if (random.nextFloat() > integrity || px < minX || px >= minX + 16 || pz < minZ || pz >= minZ + 16) continue;
            int state = cell.state();
            if (quarterTurn && (state >>> 12) != 0) state ^= 12 << 12; // Bone axis X (4) ↔ Z (8).
            terrain.set(px, y + cell.y(), pz, state);
        }
    }
}
