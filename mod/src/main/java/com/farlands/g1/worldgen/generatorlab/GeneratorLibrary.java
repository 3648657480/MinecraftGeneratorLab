package com.farlands.g1.worldgen.generatorlab;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Version-scoped GeneratorLab package library:
 * {@code <versionDir>/generatorlab/packages/<id>/<bundleHash>/}.
 *
 * <p>The version directory is deliberately independent from the launcher's
 * gameDir/version-isolation option. An explicit {@code -Dfarlands.generatorlab.home}
 * (or {@code -Dgeneratorlab.home}) points directly at the {@code generatorlab}
 * directory and is used for dedicated servers, tests and unusual launchers.</p>
 */
public final class GeneratorLibrary {
    public static final String OVERRIDE = "farlands.generatorlab.home";
    public static final String OVERRIDE_SHORT = "generatorlab.home";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private GeneratorLibrary() {
    }

    public static Path root() {
        String override = System.getProperty(OVERRIDE);
        if (override == null || override.isBlank()) {
            override = System.getProperty(OVERRIDE_SHORT);
        }
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim()).toAbsolutePath().normalize();
        }
        try {
            // In a normal launcher installation the patched game jar and this mod
            // live under versions/<id>/; walk from Minecraft's own code source so
            // this does not depend on gameDir (and therefore not on isolation).
            var location = net.minecraft.SharedConstants.class.getProtectionDomain().getCodeSource().getLocation();
            Path path = Path.of(location.toURI()).toAbsolutePath().normalize();
            Path directory = Files.isRegularFile(path) ? path.getParent() : path;
            if (directory != null && directory.getParent() != null
                    && "versions".equals(directory.getParent().getFileName().toString())) {
                return directory.resolve("generatorlab");
            }
        } catch (RuntimeException | URISyntaxException ignored) {
            // fall through to gameDir below
        }
        try {
            Path gameDir = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
            if (gameDir != null) {
                return gameDir.toAbsolutePath().normalize().resolve("generatorlab");
            }
        } catch (RuntimeException | LinkageError ignored) {
            // fall through to cwd
        }
        return Path.of("generatorlab").toAbsolutePath().normalize();
    }

    public static Path packageDir(String id, String bundleHash) {
        validate(id, bundleHash);
        return root().resolve("packages").resolve(id).resolve(bundleHash);
    }

    /** Selectable lab:<id>@<hash> value plus the friendly generator name shown in the picker. */
    public record ProviderOption(String value, String label) {
    }

    /** Selectable lab:<id>@<hash> values for the create-world noise picker. */
    public static List<String> providerSelections() {
        return providerOptions().stream().map(ProviderOption::value).toList();
    }

    /** Provider values with generator display names (short hash only when names collide). */
    public static List<ProviderOption> providerOptions() {
        Path packages = root().resolve("packages");
        if (!Files.isDirectory(packages)) {
            return List.of();
        }
        List<Path> directories = new ArrayList<>();
        try (Stream<Path> ids = Files.list(packages)) {
            ids.filter(Files::isDirectory)
                    .filter(dir -> ID.matcher(dir.getFileName().toString()).matches())
                    .forEach(idDir -> {
                        try (Stream<Path> hashes = Files.list(idDir)) {
                            hashes.filter(Files::isDirectory)
                                    .filter(hashDir -> HASH.matcher(hashDir.getFileName().toString()).matches())
                                    .filter(hashDir -> Files.isRegularFile(hashDir.resolve(GeneratorBundle.MANIFEST)))
                                    .forEach(directories::add);
                        } catch (IOException ignored) {
                            // unreadable id directory: skip it
                        }
                    });
        } catch (IOException e) {
            return List.of();
        }
        Map<String, String> names = new HashMap<>();
        Map<String, Integer> nameCounts = new HashMap<>();
        for (Path directory : directories) {
            String id = directory.getParent().getFileName().toString();
            String hash = directory.getFileName().toString();
            String value = "lab:" + id + "@" + hash;
            String name = readGeneratorName(directory, id);
            names.put(value, name);
            nameCounts.merge(name, 1, Integer::sum);
        }
        return directories.stream().map(directory -> {
            String id = directory.getParent().getFileName().toString();
            String hash = directory.getFileName().toString();
            String value = "lab:" + id + "@" + hash;
            String name = names.get(value);
            String label = nameCounts.getOrDefault(name, 0) > 1
                    ? name + " · " + hash.substring(0, 8) : name;
            return new ProviderOption(value, label);
        }).sorted(Comparator.comparing(ProviderOption::value)).toList();
    }

    private static String readGeneratorName(Path packageDir, String fallbackId) {
        try {
            Path document = packageDir.resolve("generator.json");
            if (!Files.isRegularFile(document)) {
                return fallbackId;
            }
            JsonElement parsed = JsonParser.parseString(Files.readString(document, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                JsonElement name = parsed.getAsJsonObject().get("name");
                if (name != null && name.isJsonPrimitive()) {
                    String text = name.getAsString().trim();
                    if (!text.isEmpty()) {
                        return text;
                    }
                }
            }
        } catch (RuntimeException | IOException ignored) {
            // Corrupt package: fall back to id; loading/binding still verifies it later.
        }
        return fallbackId;
    }

    /** Loads and verifies an installed package; does not modify any world. */
    public static LoadedGenerator loadVerified(String id, String bundleHash) {
        Path directory = packageDir(id, bundleHash);
        if (!Files.isDirectory(directory)) {
            throw new GeneratorLabException("generator package is not installed: " + id + "@" + bundleHash
                    + " (expected " + directory + ")");
        }
        LoadedGenerator loaded = GeneratorBundle.read(directory);
        verify(id, bundleHash, loaded);
        return loaded;
    }

    /** Copies a verified library package into the world's frozen snapshot. */
    public static LoadedGenerator snapshot(String id, String bundleHash, Path destination) {
        LoadedGenerator sourceLoaded = loadVerified(id, bundleHash);
        if (Files.exists(destination)) {
            throw new GeneratorLabException("world generator snapshot already exists: " + destination);
        }
        Path source = sourceLoaded.directory();
        Path staging = destination.resolveSibling(destination.getFileName() + ".tmp-"
                + ProcessHandle.current().pid() + "-" + System.nanoTime());
        try {
            Files.createDirectories(staging);
            try (Stream<Path> walk = Files.walk(source)) {
                List<Path> entries = walk.sorted().toList();
                for (Path entry : entries) {
                    if (entry.equals(source)) {
                        continue;
                    }
                    Path relative = source.relativize(entry);
                    Path target = staging.resolve(relative.toString());
                    if (Files.isSymbolicLink(entry)) {
                        throw new IOException("generator package contains a symbolic link: " + relative);
                    }
                    if (Files.isDirectory(entry)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(entry, target, StandardCopyOption.COPY_ATTRIBUTES);
                    }
                }
            }
            LoadedGenerator copied = GeneratorBundle.read(staging);
            verify(id, bundleHash, copied);
            try {
                Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(staging, destination);
            }
            LoadedGenerator published = GeneratorBundle.read(destination);
            verify(id, bundleHash, published);
            return published;
        } catch (IOException e) {
            deleteQuietly(staging);
            throw new GeneratorLabException("cannot snapshot generator package " + id + "@" + bundleHash
                    + " from " + source + " to " + destination + ": " + e.getMessage(), e);
        } catch (RuntimeException e) {
            deleteQuietly(staging);
            throw e;
        }
    }

    private static void deleteQuietly(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException ignored) {
            // a leftover .tmp-* directory is ignored by all readers; best effort cleanup
        }
    }

    public static void verify(String id, String bundleHash, LoadedGenerator loaded) {
        if (!id.equals(loaded.document().id())) {
            throw new GeneratorLabException("generator package directory '" + id + "' contains generator '"
                    + loaded.document().id() + "'");
        }
        if (!bundleHash.equals(loaded.bundleHash())) {
            throw new GeneratorLabException("generator package " + id + " expected bundleHash " + bundleHash
                    + " but contents are " + loaded.bundleHash());
        }
    }

    private static void validate(String id, String bundleHash) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new GeneratorLabException("invalid generator id '" + id
                    + "' (must match [a-z][a-z0-9_]{1,31})");
        }
        if (bundleHash == null || !HASH.matcher(bundleHash).matches()) {
            throw new GeneratorLabException("invalid generator bundleHash '" + bundleHash
                    + "' (must be 64 lowercase hex digits)");
        }
    }
}
