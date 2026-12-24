package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Version-library enumeration for generatorlab/terrains/<id>/<hash>/ packs. */
public final class TerrainLibrary {
    private TerrainLibrary() {
    }

    /** Accept either a version directory or its generatorlab library root. */
    private static Path terrainsRoot(Path root) {
        Path normalized = root.toAbsolutePath().normalize();
        return Files.isDirectory(normalized.resolve("terrains"), LinkOption.NOFOLLOW_LINKS)
                ? normalized.resolve("terrains") : normalized.resolve("generatorlab/terrains");
    }

    public static List<TerrainPack> list(Path versionDir) {
        Path root = terrainsRoot(versionDir);
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        List<TerrainPack> result = new ArrayList<>();
        try (Stream<Path> ids = Files.list(root)) {
            for (Path idDir : ids.sorted(Comparator.comparing(Path::getFileName)).toList()) {
                if (!Files.isDirectory(idDir, LinkOption.NOFOLLOW_LINKS)) continue;
                try (Stream<Path> hashes = Files.list(idDir)) {
                    for (Path hashDir : hashes.sorted(Comparator.comparing(Path::getFileName)).toList()) {
                        if (!Files.isDirectory(hashDir, LinkOption.NOFOLLOW_LINKS)) continue;
                        try {
                            TerrainPack pack = TerrainPack.read(hashDir);
                            if (!idDir.getFileName().toString().equals(pack.id())
                                    || !hashDir.getFileName().toString().equals(pack.hash())) {
                                throw new GeneratorLabException("terrain library path does not match pack id/hash: " + hashDir);
                            }
                            result.add(pack);
                        } catch (RuntimeException invalid) {
                            // The picker must still list valid packs when one old/broken entry is present.
                            System.err.println("[GeneratorLab] skipping invalid terrain pack " + hashDir + ": " + invalid);
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new GeneratorLabException("cannot enumerate terrain library " + root + ": " + e.getMessage(), e);
        }
        return List.copyOf(result);
    }

    /** Exact lookup by id and full hash; never picks a different hash automatically. */
    public static TerrainPack find(Path versionDir, String id, String hash) {
        Path dir = terrainsRoot(versionDir).resolve(id).resolve(hash);
        TerrainPack pack = TerrainPack.read(dir);
        if (!dir.getParent().getFileName().toString().equals(id)
                || !dir.getFileName().toString().equals(pack.hash())
                || !pack.id().equals(id)) {
            throw new GeneratorLabException("terrain library lookup id/hash mismatch: " + id + "@" + hash);
        }
        return pack;
    }
}
