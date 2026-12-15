package com.farlands.g1.worldgen.pre118;

import java.util.ArrayList;
import java.util.Random;
import java.util.function.IntUnaryOperator;

/** Replays the legacy tree shapes against the population block view. */
final class Release112Trees {
    static final int LOG = 17, LEAVES = 18, LOG2 = 162, LEAVES2 = 161, VINE = 106, COCOA = 127;
    private static final int OAK = 0, SPRUCE = 1, BIRCH = 2, JUNGLE = 3, ACACIA = 4, DARK_OAK = 5;
    private static final int[][] SIDES = {{-1, 0, 8}, {1, 0, 2}, {0, -1, 1}, {0, 1, 4}};
    private static final int[][] HORIZONTAL = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final int[][] TRUNK = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};

    private record Pos(int x, int y, int z) {
        Pos add(int dx, int dy, int dz) {
            return new Pos(x + dx, y + dy, z + dz);
        }

        Pos up(int dy) {
            return add(0, dy, 0);
        }
    }

    private record Branch(Pos leaves, int trunkY) {}

    private final Release112Lakes.Terrain terrain;
    // The original shared large-oak generator retains its height between attempts.
    // Keep that state within a single deterministic population replay.
    private int oakHeight;

    Release112Trees(Release112Lakes.Terrain terrain) {
        this.terrain = terrain;
    }

    void decorate(Random random, int biome, int x, int z) {
        int count = switch (biome) {
            case 2, 16, 17, 25, 26, 29, 37, 39, 130, 157, 165, 167 -> -999;
            case 14, 15 -> -100;
            case 35, 36 -> 1;
            case 6, 23, 134, 151, 163, 164 -> 2;
            case 20, 34 -> 3;
            case 38, 166 -> 5;
            case 132 -> 6;
            case 4, 5, 18, 19, 27, 28, 30, 31, 32, 33, 133, 155, 156, 158, 160, 161 -> 10;
            case 21, 22, 149 -> 50;
            default -> 0;
        };
        if (random.nextFloat() < (biome == 1 || biome == 129 ? 0.05F : 0.1F)) count++;
        for (int i = 0; i < count; i++) {
            int bx = x + 8 + random.nextInt(16);
            int bz = z + 8 + random.nextInt(16);
            place(random, biome, bx, bz);
        }
    }

    void place(Random random, int biome, int x, int z) {
        switch (biome) {
            case 1, 129 -> oak(random, x, z, 3);
            case 3, 20, 34, 131, 162 -> {
                if (random.nextInt(3) > 0) spruce(random, top(x, z), false);
                else oak(random, x, z, 10);
            }
            case 4, 18, 27, 28, 29, 132, 157 -> {
                if ((biome == 29 || biome == 157) && random.nextInt(3) > 0) {
                    darkOak(random, top(x, z));
                } else if (biome == 27 || biome == 28 || random.nextInt(5) == 0) {
                    birch(random, top(x, z), false);
                } else {
                    oak(random, x, z, 10);
                }
            }
            case 155, 156 -> {
                boolean tall = random.nextBoolean();
                birch(random, top(x, z), tall);
            }
            case 5, 19, 30, 31, 32, 33, 133, 158, 160, 161 -> {
                if (megaTaiga(biome) && random.nextInt(3) == 0) {
                    boolean spruce = biome == 160 || biome == 161 || random.nextInt(13) == 0;
                    megaSpruce(random, top(x, z), spruce);
                } else {
                    boolean pine = random.nextInt(3) == 0;
                    spruce(random, top(x, z), pine);
                }
            }
            case 6, 134 -> flatCrown(random, top(x, z), OAK, 5 + random.nextInt(4), false, true);
            case 12, 13, 140 -> spruce(random, top(x, z), false);
            case 21, 22, 23, 149, 151 -> {
                if (random.nextInt(10) == 0) {
                    largeOak(random, top(x, z));
                } else if (random.nextInt(2) == 0) {
                    jungleShrub(random, top(x, z));
                } else if (biome != 23 && biome != 151 && random.nextInt(3) == 0) {
                    megaJungle(random, top(x, z));
                } else {
                    int minHeight = 4 + random.nextInt(7);
                    flatCrown(random, top(x, z), JUNGLE, minHeight + random.nextInt(3), true, false);
                }
            }
            case 35, 36, 163, 164 -> {
                if (random.nextInt(5) > 0) acacia(random, top(x, z));
                else flatCrown(random, top(x, z), OAK, 4 + random.nextInt(3), false, false);
            }
            case 37, 38, 39, 165, 166, 167 ->
                flatCrown(random, top(x, z), OAK, 4 + random.nextInt(3), false, false);
            default -> oak(random, x, z, 10);
        }
    }

    static boolean megaTaiga(int biome) {
        return biome == 32 || biome == 33 || biome == 160 || biome == 161;
    }

    int height(int x, int z) {
        for (int y = 255; y >= 0; y--) {
            if (blocksSkylight(terrain.get(x, y, z) & 0xfff)) return y + 1;
        }
        return 0;
    }

    static boolean blocksSkylight(int block) {
        return switch (block) {
            case 0, 6, 10, 11, 50, 52, 54, 78, 81, 106, 111, 127, 175 -> false;
            default -> !Release112Flora.isSmallPlant(block);
        };
    }

    private Pos top(int x, int z) {
        return new Pos(x, height(x, z), z);
    }

    private void oak(Random random, int x, int z, int chance) {
        boolean large = random.nextInt(chance) == 0;
        Pos base = top(x, z);
        if (large) largeOak(random, base);
        else flatCrown(random, base, OAK, 4 + random.nextInt(3), false, false);
    }

    private void birch(Random random, Pos base, boolean tall) {
        int height = 5 + random.nextInt(3);
        if (tall) height += random.nextInt(7);
        flatCrown(random, base, BIRCH, height, false, false);
    }

    private void flatCrown(Random random, Pos base, int wood, int height, boolean jungle, boolean swamp) {
        if (swamp) {
            while (water(block(base.up(-1)))) base = base.up(-1);
        }
        int crown = swamp ? 3 : 2;
        if (!clear(base, height, dy -> dy == 0 ? 0 : dy >= height - 1 ? crown : 1, swamp, false)
                || !soil(base, !swamp)) return;
        dirt(base.up(-1));
        for (int dy = -3; dy <= 0; dy++) {
            int radius = (swamp ? 2 : 1) - dy / 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (corner(dx, dz, radius) && (random.nextInt(2) == 0 || dy == 0)) continue;
                    Pos p = base.add(dx, height + dy, dz);
                    int block = block(p);
                    if (swamp ? !opaqueCube(block) : airOrLeaves(block) || wood != BIRCH && vineMaterial(block)) {
                        set(p, leaves(wood));
                    }
                }
            }
        }
        for (int dy = 0; dy < height; dy++) {
            Pos p = base.up(dy);
            int block = block(p);
            if (airOrLeaves(block) || swamp && water(block) || wood != BIRCH && !swamp && vineMaterial(block)) {
                set(p, log(wood));
                if (jungle && dy > 0) for (int[] side : SIDES) {
                    vine(random, p.add(side[0], 0, side[1]), side[2], 3, false);
                }
            }
        }
        if (swamp || jungle) hangingVines(random, base.up(height));
        if (jungle && random.nextInt(5) == 0 && height > 5) {
            for (int dy = 0; dy < 2; dy++) {
                for (int dir = 0; dir < HORIZONTAL.length; dir++) {
                    if (random.nextInt(4 - dy) == 0) {
                        int meta = ((dir + 2) & 3) + 4 * random.nextInt(3);
                        int[] side = HORIZONTAL[dir];
                        set(base.add(-side[0], height - 5 + dy, -side[1]), COCOA | (meta << 12));
                    }
                }
            }
        }
    }

    private void hangingVines(Random random, Pos top) {
        for (int dy = -3; dy <= 0; dy++) {
            int radius = 2 - dy / 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    Pos p = top.add(dx, dy, dz);
                    if (isLeaves(block(p))) for (int[] side : SIDES) {
                        vine(random, p.add(side[0], 0, side[1]), side[2], 4, true);
                    }
                }
            }
        }
    }

    private void vine(Random random, Pos p, int side, int bound, boolean hanging) {
        int draw = random.nextInt(bound);
        if ((hanging ? draw != 0 : draw == 0) || block(p) != 0) return;
        int state = VINE | (side << 12);
        set(p, state);
        for (int i = 1; hanging && i <= 4 && block(p.up(-i)) == 0; i++) set(p.up(-i), state);
    }

    private void spruce(Random random, Pos base, boolean pine) {
        int height = pine ? 7 + random.nextInt(5) : 6 + random.nextInt(4);
        int bare = pine ? height - random.nextInt(2) - 3 : 1 + random.nextInt(2);
        int layers = height - bare;
        int maxRadius = pine ? 1 + random.nextInt(layers + 1) : 2 + random.nextInt(2);
        if (!clear(base, height, dy -> dy < bare ? 0 : maxRadius, false, !pine) || !soil(base, !pine)) return;
        dirt(base.up(-1));
        int radius = pine ? 0 : random.nextInt(2);
        int limit = 1, reset = 0;
        for (int layer = 0; layer <= layers; layer++) {
            Pos center = base.up(height - layer);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    Pos p = center.add(dx, 0, dz);
                    if ((radius == 0 || !corner(dx, dz, radius)) && !opaqueCube(block(p))) {
                        set(p, leaves(SPRUCE));
                    }
                }
            }
            if (pine) {
                if (radius >= 1 && layer == layers - 1) radius--;
                else if (radius < maxRadius) radius++;
            } else if (radius >= limit) {
                radius = reset;
                reset = 1;
                limit = Math.min(maxRadius, limit + 1);
            } else {
                radius++;
            }
        }
        int trim = pine ? 1 : random.nextInt(3);
        for (int dy = 0; dy < height - trim; dy++) logIfAir(base.up(dy), SPRUCE);
    }

    private void jungleShrub(Random random, Pos base) {
        while (airOrLeaves(block(base)) && base.y() > 0) base = base.up(-1);
        if (!grassOrDirt(block(base))) return;
        base = base.up(1);
        set(base, log(JUNGLE));
        for (int dy = 0; dy <= 2; dy++) {
            int radius = 2 - dy;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (corner(dx, dz, radius) && random.nextInt(2) == 0) continue;
                    leafIfAir(base.add(dx, dy, dz), OAK);
                }
            }
        }
    }

    private void acacia(Random random, Pos base) {
        int height = 5 + random.nextInt(3) + random.nextInt(3);
        if (!clear(base, height, dy -> dy == 0 ? 0 : dy >= height - 1 ? 2 : 1, false, false)
                || !soil(base, false)) return;
        dirt(base.up(-1));
        int dir = random.nextInt(4);
        int bendAt = height - random.nextInt(4) - 1;
        int steps = 3 - random.nextInt(3);
        Pos tip = bentBranch(base, height, dir, bendAt, steps);
        square(tip, 3, true, ACACIA);
        square(tip.up(1), 1, false, ACACIA);
        for (int[] side : HORIZONTAL) leafIfAir(tip.add(2 * side[0], 1, 2 * side[1]), ACACIA);

        int other = random.nextInt(4);
        if (other == dir) return;
        int start = bendAt - random.nextInt(2) - 1;
        int length = 1 + random.nextInt(3);
        int x = base.x(), z = base.z(), y = 0;
        for (int dy = start; dy < height && length > 0; dy++, length--) {
            if (dy < 1) continue;
            x += HORIZONTAL[other][0];
            z += HORIZONTAL[other][1];
            Pos p = new Pos(x, base.y() + dy, z);
            if (logIfAir(p, ACACIA)) y = p.y();
        }
        if (y > 0) {
            Pos branch = new Pos(x, y, z);
            square(branch, 2, true, ACACIA);
            square(branch.up(1), 1, false, ACACIA);
        }
    }

    private Pos bentBranch(Pos base, int height, int dir, int start, int steps) {
        int x = base.x(), z = base.z(), y = 0;
        for (int dy = 0; dy < height; dy++) {
            if (dy >= start && steps > 0) {
                x += HORIZONTAL[dir][0];
                z += HORIZONTAL[dir][1];
                steps--;
            }
            Pos p = new Pos(x, base.y() + dy, z);
            if (logIfAir(p, ACACIA)) y = p.y();
        }
        return new Pos(x, y, z);
    }

    private void darkOak(Random random, Pos base) {
        int height = 6 + random.nextInt(3) + random.nextInt(2);
        if (!soil(base, false) || !clear(base, height, dy -> dy == 0 ? 0 : dy >= height - 1 ? 2 : 1,
                false, false)) return;
        for (int[] corner : TRUNK) dirt(base.add(corner[0], -1, corner[1]));
        int[] side = HORIZONTAL[random.nextInt(4)];
        int bendAt = height - random.nextInt(4);
        int steps = 2 - random.nextInt(3);
        int x = base.x(), z = base.z();
        for (int dy = 0; dy < height; dy++) {
            if (dy >= bendAt && steps > 0) {
                x += side[0];
                z += side[1];
                steps--;
            }
            Pos p = new Pos(x, base.y() + dy, z);
            if (airOrLeaves(block(p))) for (int[] corner : TRUNK) {
                logIfReplaceable(p.add(corner[0], 0, corner[1]), DARK_OAK);
            }
        }
        Pos top = new Pos(x, base.y() + height - 1, z);
        for (int dx = -2; dx <= 0; dx++) {
            for (int dz = -2; dz <= 0; dz++) {
                darkMirrored(top.up(-1), dx, dz);
                if ((dx > -2 || dz > -1) && (dx != -1 || dz != -2)) darkMirrored(top.up(1), dx, dz);
            }
        }
        if (random.nextBoolean()) for (int[] corner : TRUNK) {
            darkLeaf(top.add(corner[0], 2, corner[1]));
        }
        for (int dx = -3; dx <= 4; dx++) {
            for (int dz = -3; dz <= 4; dz++) {
                if (Math.abs(dx) < 3 || Math.abs(dz) < 3) darkLeaf(top.add(dx, 0, dz));
            }
        }
        for (int dx = -1; dx <= 2; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                if (dx >= 0 && dx <= 1 && dz >= 0 && dz <= 1 || random.nextInt(3) != 0) continue;
                int length = 2 + random.nextInt(3);
                for (int i = 0; i < length; i++) logIfReplaceable(base.add(dx, height - 2 - i, dz), DARK_OAK);
                Pos branch = top.add(dx, 0, dz);
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                    if (Math.abs(a) <= 1 && Math.abs(b) <= 1) darkLeaf(branch.add(a, 0, b));
                    if (!corner(a, b, 2)) darkLeaf(branch.add(a, -1, b));
                }
            }
        }
    }

    private void darkMirrored(Pos center, int x, int z) {
        darkLeaf(center.add(x, 0, z));
        darkLeaf(center.add(1 - x, 0, z));
        darkLeaf(center.add(x, 0, 1 - z));
        darkLeaf(center.add(1 - x, 0, 1 - z));
    }

    private void darkLeaf(Pos p) {
        if (block(p) == 0) set(p, leaves(DARK_OAK));
    }

    private void megaSpruce(Random random, Pos base, boolean spruce) {
        int height = 13 + random.nextInt(3) + random.nextInt(15);
        if (!megaSoil(base, height)) return;
        int layers = random.nextInt(5) + (spruce ? 13 : 3);
        int previous = 0;
        for (int dy = layers; dy >= 0; dy--) {
            Pos center = base.up(height - dy);
            int radius = (int) Math.floor((float) dy / layers * 3.5F);
            round(center, radius + (dy > 0 && radius == previous && (center.y() & 1) == 0 ? 1 : 0), SPRUCE, true);
            previous = radius;
        }
        for (int dy = 0; dy < height; dy++) {
            logIfAir(base.up(dy), SPRUCE);
            if (dy < height - 1) for (int i = 1; i < TRUNK.length; i++) {
                logIfAir(base.add(TRUNK[i][0], dy, TRUNK[i][1]), SPRUCE);
            }
        }
        podzol(base.add(-1, 0, -1));
        podzol(base.add(2, 0, -1));
        podzol(base.add(-1, 0, 2));
        podzol(base.add(2, 0, 2));
        for (int i = 0; i < 5; i++) {
            int index = random.nextInt(64);
            int dx = index % 8, dz = index / 8;
            if (dx == 0 || dx == 7 || dz == 0 || dz == 7) podzol(base.add(dx - 3, 0, dz - 3));
        }
    }

    private void podzol(Pos center) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (corner(dx, dz, 2)) continue;
            for (int dy = 2; dy >= -3; dy--) {
                Pos p = center.add(dx, dy, dz);
                int block = block(p);
                if (grassOrDirt(block)) {
                    set(p, 3 | (2 << 12));
                    break;
                }
                if (block != 0 && dy < 0) break;
            }
        }
    }

    private void megaJungle(Random random, Pos base) {
        int height = 10 + random.nextInt(3) + random.nextInt(20);
        if (!megaSoil(base, height)) return;
        for (int dy = -2; dy <= 0; dy++) round(base.up(height + dy), 3 - dy, JUNGLE, true);
        for (int dy = height - 2 - random.nextInt(4); dy > height / 2; dy -= 2 + random.nextInt(4)) {
            float angle = random.nextFloat() * (float) (2 * Math.PI);
            float sin = Release112Carvers.sin(angle), cos = Release112Carvers.cos(angle);
            Pos end = base;
            for (int i = 0; i < 5; i++) {
                end = base.add((int) (1.5F + cos * i), dy - 3 + i / 2, (int) (1.5F + sin * i));
                set(end, log(JUNGLE));
            }
            int layers = 1 + random.nextInt(2);
            for (int layer = -layers; layer <= 0; layer++) {
                round(new Pos(end.x(), base.y() + dy + layer, end.z()), 1 - layer, JUNGLE, false);
            }
        }
        for (int dy = 0; dy < height; dy++) {
            for (int i = 0; i < (dy < height - 1 ? 4 : 1); i++) {
                int[] corner = TRUNK[i];
                Pos p = base.add(corner[0], dy, corner[1]);
                if (!replaceable(block(p))) continue;
                set(p, log(JUNGLE));
                if (dy > 0) {
                    int[] a = SIDES[corner[0]], b = SIDES[2 + corner[1]];
                    vine(random, p.add(a[0], 0, a[1]), a[2], 3, false);
                    vine(random, p.add(b[0], 0, b[1]), b[2], 3, false);
                }
            }
        }
    }

    private boolean megaSoil(Pos base, int height) {
        if (base.y() < 2 || !clear(base, height, dy -> dy == 0 ? 1 : 2, false, false)
                || !grassOrDirt(block(base.up(-1)))) return false;
        for (int[] corner : TRUNK) dirt(base.add(corner[0], -1, corner[1]));
        return true;
    }

    private void largeOak(Random random, Pos base) {
        Random branches = new Random(random.nextLong());
        if (oakHeight == 0) oakHeight = 5 + branches.nextInt(12);
        if (!soil(base, true)) return;
        int obstruction = line(base, base.up(oakHeight - 1), false);
        if (obstruction >= 0) {
            if (obstruction < 6) return;
            oakHeight = obstruction;
        }
        int trunk = (int) (oakHeight * 0.618);
        int attempts = Math.max(1, (int) (1.382 + Math.pow(oakHeight / 13.0, 2)));
        int top = base.y() + trunk;
        int foliage = 5;
        var ends = new ArrayList<Branch>();
        ends.add(new Branch(base.up(oakHeight - foliage), top));
        for (int dy = oakHeight - foliage; dy >= 0; dy--) {
            if (dy < oakHeight * 0.3F) continue;
            float half = oakHeight / 2.0F, offset = half - dy;
            float radius = (float) Math.sqrt(half * half - offset * offset) * 0.5F;
            for (int i = 0; i < attempts; i++) {
                double distance = radius * (branches.nextFloat() + 0.328);
                double angle = branches.nextFloat() * 2.0F * Math.PI;
                Pos end = new Pos(base.x() + (int) Math.floor(distance * Math.sin(angle) + 0.5), base.y() + dy - 1,
                        base.z() + (int) Math.floor(distance * Math.cos(angle) + 0.5));
                if (line(end, end.up(foliage), false) >= 0) continue;
                int trunkY = (int) Math.min(top, end.y() - Math.sqrt(horizontalDistance(end, base)) * 0.381);
                if (line(new Pos(base.x(), trunkY, base.z()), end, false) < 0) ends.add(new Branch(end, trunkY));
            }
        }
        for (Branch branch : ends) for (int dy = 0; dy < foliage; dy++) {
            int radius = dy == 0 || dy == foliage - 1 ? 2 : 3;
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.pow(Math.abs(dx) + 0.5, 2) + Math.pow(Math.abs(dz) + 0.5, 2) <= radius * radius) {
                    leafIfAir(branch.leaves().add(dx, dy, dz), OAK);
                }
            }
        }
        line(base, base.up(trunk), true);
        for (Branch branch : ends) {
            Pos start = new Pos(base.x(), branch.trunkY(), base.z());
            if (!start.equals(branch.leaves()) && start.y() - base.y() >= oakHeight * 0.2) {
                line(start, branch.leaves(), true);
            }
        }
    }

    private static int horizontalDistance(Pos a, Pos b) {
        int x = a.x() - b.x(), z = a.z() - b.z();
        return x * x + z * z;
    }

    private int line(Pos start, Pos end, boolean write) {
        int dx = end.x() - start.x(), dy = end.y() - start.y(), dz = end.z() - start.z();
        int steps = Math.max(Math.abs(dy), Math.max(Math.abs(dx), Math.abs(dz)));
        if (steps == 0) return -1;
        float sx = (float) dx / steps, sy = (float) dy / steps, sz = (float) dz / steps;
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.floor(0.5F + i * sx);
            int y = (int) Math.floor(0.5F + i * sy);
            int z = (int) Math.floor(0.5F + i * sz);
            Pos p = start.add(x, y, z);
            if (write) {
                int axis = x == 0 && z == 0 ? 0 : Math.abs(x) >= Math.abs(z) ? 4 : 8;
                set(p, log(OAK) | (axis << 12));
            } else if (!replaceable(block(p))) {
                return i;
            }
        }
        return -1;
    }

    private void square(Pos center, int radius, boolean trim, int wood) {
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (!trim || !corner(dx, dz, radius)) leafIfAir(center.add(dx, 0, dz), wood);
        }
    }

    private void round(Pos center, int radius, int wood, boolean wide) {
        int limit = radius + (wide ? 1 : 0);
        for (int dx = -radius; dx <= limit; dx++) for (int dz = -radius; dz <= limit; dz++) {
            int x = wide ? Math.min(Math.abs(dx), Math.abs(dx - 1)) : dx;
            int z = wide ? Math.min(Math.abs(dz), Math.abs(dz - 1)) : dz;
            if (x * x + z * z <= radius * radius) leafIfAir(center.add(dx, 0, dz), wood);
        }
    }

    private boolean clear(Pos base, int height, IntUnaryOperator radiusAt, boolean swamp, boolean airOnly) {
        if (base.y() < 1 || base.y() + height + 1 >= 256) return false;
        for (int dy = 0; dy <= height + 1; dy++) {
            int radius = radiusAt.applyAsInt(dy);
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                int block = block(base.add(dx, dy, dz));
                if (swamp ? !airOrLeaves(block) && !(dy == 0 && water(block))
                        : airOnly ? !airOrLeaves(block) : !replaceable(block)) return false;
            }
        }
        return true;
    }

    private boolean soil(Pos base, boolean farmland) {
        int block = block(base.up(-1));
        return grassOrDirt(block) || farmland && block == 60;
    }

    private void dirt(Pos p) {
        if (block(p) != 3) set(p, 3);
    }

    private boolean logIfAir(Pos p, int wood) {
        if (!airOrLeaves(block(p))) return false;
        set(p, log(wood));
        return true;
    }

    private void logIfReplaceable(Pos p, int wood) {
        if (replaceable(block(p))) set(p, log(wood));
    }

    private void leafIfAir(Pos p, int wood) {
        if (airOrLeaves(block(p))) set(p, leaves(wood));
    }

    private int block(Pos p) {
        return terrain.get(p.x(), p.y(), p.z()) & 0xfff;
    }

    private void set(Pos p, int block) {
        terrain.set(p.x(), p.y(), p.z(), block);
    }

    private static int log(int wood) {
        return (wood < 4 ? LOG : LOG2) | ((wood & 3) << 12);
    }

    private static int leaves(int wood) {
        return (wood < 4 ? LEAVES : LEAVES2) | ((wood & 3) << 12);
    }

    private static boolean corner(int x, int z, int radius) {
        return Math.abs(x) == radius && Math.abs(z) == radius;
    }

    private static boolean grassOrDirt(int block) {
        return block == 2 || block == 3;
    }

    private static boolean water(int block) {
        return block == 8 || block == 9;
    }

    private static boolean isLeaves(int block) {
        return block == LEAVES || block == LEAVES2;
    }

    private static boolean airOrLeaves(int block) {
        return block == 0 || isLeaves(block);
    }

    private static boolean vineMaterial(int block) {
        return switch (block) {
            case VINE, Release112BiomePrefix.DOUBLE_PLANT, Release112Flora.GRASS, Release112Flora.DEAD_BUSH -> true;
            default -> false;
        };
    }

    private static boolean replaceable(int block) {
        return airOrLeaves(block) || grassOrDirt(block) || block == LOG || block == LOG2 || block == 6 || block == VINE;
    }

    static boolean opaqueCube(int block) {
        return Release112Lakes.solid(block) && switch (block) {
            case 6, 44, 50, 52, 54, 60, 78, 79, 81, VINE, COCOA, 175 -> false;
            default -> true;
        };
    }
}
