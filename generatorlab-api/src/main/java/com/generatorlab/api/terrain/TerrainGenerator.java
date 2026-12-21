package com.generatorlab.api.terrain;

import java.util.Optional;

/**
 * A GeneratorLab block-level terrain generator.
 *
 * <p>Implementations must be deterministic and pure: the same chunk input
 * and seed always produce the same writes. They must not use static mutable
 * state, threads, I/O, clocks or ambient randomness. A new instance is
 * instantiated for each chunk by the runtime.</p>
 */
public interface TerrainGenerator {
    /** Writes the blocks for one chunk. Unwritten positions are air. */
    void generate(TerrainChunk chunk, TerrainWriter writer);

    /**
     * Optional safe spawn point for a new world. Coordinates are block
     * coordinates; y is the feet block and the point is horizontally centered.
     */
    default Optional<SpawnPoint> spawn(TerrainWorld world) {
        return Optional.empty();
    }
}
