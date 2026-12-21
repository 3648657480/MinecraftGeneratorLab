package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.compile.CompiledTerrainGenerator;
import com.generatorlab.core.compile.JavaTerrainCompiler;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.stream.Stream;

/** Builds a sealed version-library TerrainPack from a document and an embedded datapack folder. */
public final class TerrainPackBuilder {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private TerrainPackBuilder() {
    }

    public static TerrainPack build(TerrainDocument document, Path datapackDir, Path versionDir) throws IOException {
        Path datapack = datapackDir.toAbsolutePath().normalize();
        if (!Files.isRegularFile(datapack.resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS)) {
            throw new GeneratorLabException("terrain datapack needs pack.mcmeta: " + datapack);
        }
        CompiledTerrainGenerator compiled = JavaTerrainCompiler.compile(document);
        Path version = versionDir.toAbsolutePath().normalize();
        Path idRoot = version.resolve("generatorlab/terrains").resolve(document.id());
        Files.createDirectories(idRoot);
        Path staging = Files.createTempDirectory(idRoot, ".terrain-build-");
        try {
            TerrainBundle.write(staging, compiled);
            copyTree(datapack, staging.resolve(TerrainPack.DATAPACK));
            String digest = TerrainPack.datapackDigest(staging);
            LoadedTerrainGenerator loaded = TerrainBundle.read(staging);
            String hash = TerrainPack.computeHash(document.id(), loaded.bundleHash(), digest);
            JsonObject manifest = new JsonObject();
            manifest.addProperty("schema", TerrainPack.SCHEMA);
            manifest.addProperty("id", document.id());
            manifest.addProperty("name", document.name());
            manifest.addProperty("hash", hash);
            manifest.addProperty("bundleHash", loaded.bundleHash());
            manifest.addProperty("documentHash", loaded.documentHash());
            manifest.addProperty("dataPackDigest", digest);
            Files.writeString(staging.resolve(TerrainPack.MANIFEST), GSON.toJson(manifest) + "\n",
                    StandardCharsets.UTF_8);
            TerrainPack.read(staging);
            Path target = idRoot.resolve(hash);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                TerrainPack existing = TerrainPack.read(target);
                if (!existing.hash().equals(hash)) {
                    throw new GeneratorLabException("terrain library target already has a different pack: " + target);
                }
                return existing;
            }
            try {
                Files.move(staging, target);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return TerrainPack.read(target);
        } finally {
            deleteRecursively(staging);
        }
    }

    private static void copyTree(Path from, Path to) throws IOException {
        Path source = from.toAbsolutePath().normalize();
        Path target = to.toAbsolutePath().normalize();
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path entry : walk.sorted(Comparator.naturalOrder()).toList()) {
                Path relative = source.relativize(entry);
                Path destination = target.resolve(relative.toString());
                if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination);
                } else if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination.getParent());
                    Files.copy(entry, destination);
                } else {
                    throw new GeneratorLabException("terrain datapack contains a link or special file: " + entry);
                }
            }
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (path == null || !Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path entry : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(entry);
        }
    }
}
