package com.generatorlab.core;

import com.generatorlab.core.bundle.GeneratorPackageSelection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratorPackageSelectionTest {
    @TempDir Path root;

    @Test
    void explicitSelectionNeverFallsBackAndMultipleRevisionsRequireHash() throws IOException {
        String old = "a".repeat(64);
        String current = "b".repeat(64);
        Path first = Files.createDirectories(root.resolve("demo").resolve(old));
        Files.createDirectories(root.resolve("demo").resolve(old + ".tmp-123"));
        Files.createDirectories(root.resolve("demo").resolve(old + ".bak-123"));
        Files.createDirectories(root.resolve(".trash").resolve(old));

        List<Path> packages = GeneratorPackageSelection.discover(root);
        assertEquals(List.of(first), packages);
        assertEquals(first, GeneratorPackageSelection.select(packages, "").orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> GeneratorPackageSelection.select(packages, "other"));
        assertThrows(IllegalArgumentException.class, () -> GeneratorPackageSelection.select(packages, "demo@" + current));
        assertThrows(IllegalArgumentException.class, () -> GeneratorPackageSelection.select(List.of(), "demo"));
        assertTrue(GeneratorPackageSelection.select(List.of(), "").isEmpty());

        Path latest = Files.createDirectories(root.resolve("demo").resolve(current));
        List<Path> revisions = GeneratorPackageSelection.discover(root);
        assertThrows(IllegalArgumentException.class, () -> GeneratorPackageSelection.select(revisions, "demo"));
        assertEquals(latest, GeneratorPackageSelection.select(revisions, "demo@" + current).orElseThrow());
    }
}
