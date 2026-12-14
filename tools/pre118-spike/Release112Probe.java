package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Scanner;
import java.util.Set;

import static com.farlands.g1.worldgen.pre118.Release112Terrain.AIR;
import static com.farlands.g1.worldgen.pre118.Release112Terrain.WATER;

/** Standalone reference runner for the production terrain sampler. */
public final class Release112Probe {
    public static void main(String[] args) {
        if (args.length != 2 || !Set.of("vanilla-order", "unbranched", "folded", "unfolded").contains(args[0])) {
            throw new IllegalArgumentException("Usage: Release112Probe vanilla-order|unbranched|folded|unfolded seed < points.txt");
        }
        String mode = args[0];
        boolean surfaceFirst = !mode.equals("unbranched");
        boolean productionCarvers = mode.equals("unfolded") || mode.equals("folded");
        long seed = Long.parseLong(args[1]);
        var probe = new Release112Terrain(seed, !mode.equals("unfolded"));
        var carvers = new Release112Carvers(seed);
        Release112Terrain.Chunk base = null, surface = null, caves = null, carved = null;
        int previousX = 0, previousZ = 0;
        System.out.printf("pre118-1122-carvers-v1 mode=%s seed=%d%n", mode, seed);
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNext()) {
                int x = points.nextInt(), z = points.nextInt();
                int chunkX = x >> 4, chunkZ = z >> 4;
                if (base == null || chunkX != previousX || chunkZ != previousZ) {
                    BigInteger cx = BigInteger.valueOf(chunkX), cz = BigInteger.valueOf(chunkZ);
                    base = probe.fill(cx, cz);
                    surface = copy(base);
                    probe.applySurface(cx, cz, surface);
                    caves = copy(surfaceFirst ? surface : base);
                    carvers.caves(cx, cz, caves.blocks(), caves.biomes());
                    if (productionCarvers) {
                        carved = probe.carvedChunk(cx, cz);
                    } else {
                        carved = copy(caves);
                        carvers.ravines(cx, cz, carved.blocks(), carved.biomes(), false);
                        if (!surfaceFirst) probe.applySurface(cx, cz, carved);
                    }
                    if (!surfaceFirst) probe.applySurface(cx, cz, caves);
                    previousX = chunkX;
                    previousZ = chunkZ;
                }
                int column = (x & 15) + (z & 15) * 16;
                System.out.printf("%d,%d,%d,%s,%s,%s,%s%n", x, z, base.biomes()[column],
                        encode(base.blocks()[column]), encode(surface.blocks()[column]),
                        encode(caves.blocks()[column]), encode(carved.blocks()[column]));
            }
        }
    }

    private static Release112Terrain.Chunk copy(Release112Terrain.Chunk chunk) {
        int[][] blocks = Arrays.stream(chunk.blocks()).map(int[]::clone).toArray(int[][]::new);
        return new Release112Terrain.Chunk(blocks, chunk.biomes());
    }

    private static String encode(int[] column) {
        StringBuilder cells = new StringBuilder();
        for (int state : column) {
            if (!cells.isEmpty()) cells.append(' ');
            int id = state & 0xfff;
            boolean solid = id != AIR && id != WATER && id != 111
                    && id != Release112Carvers.LAVA && id != Release112Carvers.FLOWING_LAVA;
            cells.append((state << 1) | (solid ? 1 : 0));
        }
        return cells.toString();
    }
}
