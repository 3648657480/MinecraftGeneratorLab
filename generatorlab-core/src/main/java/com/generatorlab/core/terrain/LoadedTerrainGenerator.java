package com.generatorlab.core.terrain;

import com.generatorlab.core.compile.CompiledTerrainGenerator;
import java.nio.file.Path;

/** A verified terrain bundle loaded from disk. */
public record LoadedTerrainGenerator(TerrainDocument document, CompiledTerrainGenerator compiled,
        String documentHash, String bundleHash, Path directory) {
}
