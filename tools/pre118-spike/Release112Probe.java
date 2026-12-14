package com.farlands.g1.worldgen.pre118;

import java.math.BigInteger;
import java.util.Scanner;

import static com.farlands.g1.worldgen.pre118.Release112Terrain.AIR;
import static com.farlands.g1.worldgen.pre118.Release112Terrain.WATER;

/** Standalone reference runner for the production terrain sampler. */
public final class Release112Probe {
    public static void main(String[] args) {
        if (args.length != 2 || !(args[0].equals("folded") || args[0].equals("unfolded"))) {
            throw new IllegalArgumentException("Usage: Release112Probe folded|unfolded seed < points.txt");
        }
        long seed = Long.parseLong(args[1]);
        var probe = new Release112Terrain(seed, args[0].equals("folded"));
        Release112Terrain.Chunk chunk = null;
        int previousX = 0, previousZ = 0;
        System.out.printf("pre118-1122-terrain-v1 mode=%s seed=%d%n", args[0], seed);
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNext()) {
                int x = points.nextInt(), z = points.nextInt();
                int chunkX = x >> 4, chunkZ = z >> 4;
                if (chunk == null || chunkX != previousX || chunkZ != previousZ) {
                    chunk = probe.chunk(BigInteger.valueOf(chunkX), BigInteger.valueOf(chunkZ), true);
                    previousX = chunkX;
                    previousZ = chunkZ;
                }
                int column = (x & 15) + (z & 15) * 16;
                System.out.printf("%d,%d,%d,%s,%s%n", x, z, chunk.biomes()[column],
                        encode(chunk.base()[column]), encode(chunk.surface()[column]));
            }
        }
    }

    private static String encode(int[] column) {
        StringBuilder cells = new StringBuilder();
        for (int state : column) {
            if (!cells.isEmpty()) cells.append(' ');
            int id = state & 0xfff;
            boolean solid = id != AIR && id != WATER && id != 111; // Water lily uses a plant material.
            cells.append((state << 1) | (solid ? 1 : 0));
        }
        return cells.toString();
    }
}
