package com.generatorlab.core.compile;

import com.generatorlab.api.DensityGenerator;
import com.generatorlab.api.SamplePoint;
import com.generatorlab.core.doc.GeneratorDocument;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A compiled, ready-to-sample GeneratorLab generator. */
public final class CompiledGenerator {
    private final GeneratorDocument document;
    private final String documentHash;
    private final Map<String, byte[]> classFiles;
    private final ClassLoader classLoader;
    private final DensityGenerator generator;

    CompiledGenerator(GeneratorDocument document, String documentHash, Map<String, byte[]> classFiles,
            ClassLoader classLoader, DensityGenerator generator) {
        this.document = document;
        this.documentHash = documentHash;
        Map<String, byte[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        this.classFiles = Collections.unmodifiableMap(copy);
        this.classLoader = classLoader;
        this.generator = generator;
    }

    public GeneratorDocument document() {
        return document;
    }

    public String documentHash() {
        return documentHash;
    }

    /** Binary class name to class file bytes. Returned arrays are copies. */
    public Map<String, byte[]> classFiles() {
        Map<String, byte[]> copy = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().clone());
        }
        return copy;
    }

    public float sample(long x, long y, long z, long seed) {
        return sample(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z), seed);
    }

    public float sample(BigInteger x, BigInteger y, BigInteger z, long seed) {
        return generator.density(new SamplePoint(x, y, z, seed));
    }

    /** Writes {@code <binaryName>.class} below {@code root}. */
    public void writeClasses(Path root) throws IOException {
        for (Map.Entry<String, byte[]> entry : classFiles.entrySet()) {
            Path target = root.resolve(entry.getKey().replace('.', '/') + ".class");
            Files.createDirectories(target.getParent());
            Files.write(target, entry.getValue());
        }
    }

    public ClassLoader classLoader() {
        return classLoader;
    }

    /** The instantiated generator, exposed to runtimes that load a neutral package. */
    public DensityGenerator generator() {
        return generator;
    }
}
