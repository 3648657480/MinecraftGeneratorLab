package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Per-world runtime overrides for supported generation switches. The frozen
 * pack manifest and its hash are never rewritten; overrides are stored beside
 * the binding so an in-game toggle survives restarts.
 */
public final class TerrainWorldSwitches {
    public static final Set<String> KEYS = Set.of("features", "structures", "mobs");
    public static final String FILE = "generatorlab-export/terrain/runtime-switches.properties";

    private TerrainWorldSwitches() {
    }

    public static Map<String, Boolean> read(Path worldDir) throws IOException {
        Path file = worldDir.resolve(FILE);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Map.of();
        Properties properties = new Properties();
        try (var in = Files.newInputStream(file)) {
            properties.load(in);
        }
        Map<String, Boolean> result = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            if (!KEYS.contains(key)) {
                throw new GeneratorLabException("unknown terrain runtime switch: " + key);
            }
            String value = properties.getProperty(key, "").trim();
            if (!value.equals("true") && !value.equals("false")) {
                throw new GeneratorLabException("terrain runtime switch must be true/false: " + key);
            }
            result.put(key, Boolean.parseBoolean(value));
        }
        return Collections.unmodifiableMap(result);
    }

    public static void write(Path worldDir, Map<String, Boolean> switches) throws IOException {
        Path file = worldDir.resolve(FILE);
        if (switches.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        Files.createDirectories(file.getParent());
        StringBuilder text = new StringBuilder("# GeneratorLab runtime switch overrides (not part of pack hash)\n");
        for (String key : KEYS.stream().sorted().toList()) {
            Boolean value = switches.get(key);
            if (value != null) text.append(key).append('=').append(value).append('\n');
        }
        Path temp = Files.createTempFile(file.getParent(), ".runtime-switches-", ".tmp");
        try {
            Files.writeString(temp, text.toString(), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static boolean effective(TerrainPack pack, Map<String, Boolean> overrides, String key) {
        if (overrides.containsKey(key)) return Boolean.TRUE.equals(overrides.get(key));
        return switch (key) {
            case "features" -> pack.featuresEnabled();
            case "structures" -> pack.structuresEnabled();
            case "mobs" -> pack.mobsEnabled();
            default -> throw new IllegalArgumentException("unknown terrain runtime switch: " + key);
        };
    }
}
