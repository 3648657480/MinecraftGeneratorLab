package com.generatorlab.api.terrain;

/** World-wide terrain bounds passed to optional spawn logic. */
public record TerrainWorld(long seed, int minY, int maxYExclusive) {
    public TerrainWorld {
        if (minY >= maxYExclusive || ((maxYExclusive - minY) % 16) != 0) {
            throw new IllegalArgumentException("terrain height must be a positive multiple of 16");
        }
    }
}
