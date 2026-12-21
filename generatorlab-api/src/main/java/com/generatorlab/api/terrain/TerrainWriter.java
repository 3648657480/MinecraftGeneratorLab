package com.generatorlab.api.terrain;

/**
 * Block sink for one chunk. Local X/Z are in [0, 15]; Y is an absolute
 * coordinate in the chunk's minY..maxYExclusive range. A block state is a
 * namespaced id, optionally followed by bracket properties, for example
 * {@code minecraft:oak_log[axis=x]}. Later writes replace earlier writes.
 */
public interface TerrainWriter {
    void setBlock(int localX, int y, int localZ, String blockState);
}
