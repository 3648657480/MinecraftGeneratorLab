package com.generatorlab.api.terrain;

/** Coordinates and vertical bounds for one generated chunk. */
public record TerrainChunk(int chunkX, int chunkZ, int minY, int maxYExclusive, long seed) {
    public TerrainChunk {
        if (minY >= maxYExclusive || ((maxYExclusive - minY) % 16) != 0) {
            throw new IllegalArgumentException("terrain height must be a positive multiple of 16");
        }
    }
}
