package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Export/import a single TerrainPack as a ZIP (zip root is the pack directory contents). */
public final class TerrainPackZip {
    private static final int MAX_ENTRIES = 512;
    private static final long MAX_TOTAL_BYTES = 32L * 1024 * 1024;

    private TerrainPackZip() {
    }

    public static int export(TerrainPack pack, Path zip) throws IOException {
        Path root = pack.directory().toAbsolutePath().normalize();
        Path target = zip.toAbsolutePath().normalize();
        if (target.getParent() != null) Files.createDirectories(target.getParent());
        ArrayList<Path> files = new ArrayList<>();
        try (var walk = Files.walk(root)) {
            for (Path file : walk.toList()) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) files.add(file);
            }
        }
        files.sort(Comparator.comparing(p -> root.relativize(p).toString().replace('\\', '/')));
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target), StandardCharsets.UTF_8)) {
            for (Path file : files) {
                String name = root.relativize(file).toString().replace('\\', '/');
                ZipEntry entry = new ZipEntry(name);
                entry.setTime(0L);
                out.putNextEntry(entry);
                Files.copy(file, out);
                out.closeEntry();
            }
        }
        return files.size();
    }

    public static TerrainPack importZip(Path zip, Path versionDir) throws IOException {
        Path version = versionDir.toAbsolutePath().normalize();
        Path terrains = version.resolve("generatorlab/terrains");
        Files.createDirectories(terrains);
        Path staging = Files.createTempDirectory(terrains, ".terrain-import-");
        try {
            Set<String> seen = new HashSet<>();
            int entries = 0;
            long total = 0;
            try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip), StandardCharsets.UTF_8)) {
                byte[] buffer = new byte[8192];
                ZipEntry entry;
                while ((entry = in.getNextEntry()) != null) {
                    if (++entries > MAX_ENTRIES) throw new GeneratorLabException("terrain ZIP has too many entries");
                    String name = entry.getName();
                    if (name.endsWith("/")) continue;
                    if (name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains(":")
                            || !seen.add(name.toLowerCase(Locale.ROOT))) {
                        throw new GeneratorLabException("unsafe or duplicate terrain ZIP entry: " + name);
                    }
                    for (String part : name.split("/")) {
                        if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                            throw new GeneratorLabException("unsafe terrain ZIP entry: " + name);
                        }
                    }
                    Path destination = staging.resolve(name).normalize();
                    if (!destination.startsWith(staging)) {
                        throw new GeneratorLabException("terrain ZIP entry escapes destination: " + name);
                    }
                    Files.createDirectories(destination.getParent());
                    try (OutputStream out = Files.newOutputStream(destination)) {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            total += read;
                            if (total > MAX_TOTAL_BYTES) throw new GeneratorLabException("terrain ZIP is too large");
                            out.write(buffer, 0, read);
                        }
                    }
                }
            }
            TerrainPack pack = TerrainPack.read(staging);
            Path target = terrains.resolve(pack.id()).resolve(pack.hash());
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                TerrainPack existing = TerrainPack.read(target);
                if (!existing.hash().equals(pack.hash())) {
                    throw new GeneratorLabException("terrain library target has a different pack: " + target);
                }
                return existing;
            }
            if (target.getParent() != null) Files.createDirectories(target.getParent());
            try {
                Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(staging, target);
            }
            return TerrainPack.read(target);
        } finally {
            if (Files.exists(staging, LinkOption.NOFOLLOW_LINKS)) {
                try (var walk = Files.walk(staging)) {
                    for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
                }
            }
        }
    }
}
