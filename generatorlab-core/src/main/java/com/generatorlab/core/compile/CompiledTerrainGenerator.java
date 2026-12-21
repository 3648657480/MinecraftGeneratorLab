package com.generatorlab.core.compile;

import com.generatorlab.api.terrain.TerrainGenerator;
import com.generatorlab.core.terrain.TerrainDocument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A compiled, ready-to-run block-level terrain generator. */
public final class CompiledTerrainGenerator {
    private final TerrainDocument document;
    private final String documentHash;
    private final Map<String, byte[]> classFiles;
    private final ClassLoader classLoader;
    private final TerrainGenerator generator;

    CompiledTerrainGenerator(TerrainDocument document, Map<String, byte[]> classFiles,
            ClassLoader classLoader, TerrainGenerator generator) {
        this.document = document;
        this.documentHash = document.documentHash();
        Map<String, byte[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        this.classFiles = Collections.unmodifiableMap(copy);
        this.classLoader = classLoader;
        this.generator = generator;
    }

    public TerrainDocument document() {
        return document;
    }

    public String documentHash() {
        return documentHash;
    }

    public Map<String, byte[]> classFiles() {
        Map<String, byte[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        return copy;
    }

    public ClassLoader classLoader() {
        return classLoader;
    }

    public TerrainGenerator generator() {
        return generator;
    }

    public void writeClasses(Path root) throws IOException {
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            Path target = root.resolve(entry.getKey().replace('.', '/') + ".class");
            Files.createDirectories(target.getParent());
            Files.write(target, entry.getValue());
        }
    }
}
