package com.generatorlab.core.bundle;

import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.doc.GeneratorDocument;
import java.nio.file.Path;

/** A generator bundle loaded and verified from disk. */
public record LoadedGenerator(GeneratorDocument document, CompiledGenerator compiled,
        String documentHash, String bundleHash, Path directory) {
}
