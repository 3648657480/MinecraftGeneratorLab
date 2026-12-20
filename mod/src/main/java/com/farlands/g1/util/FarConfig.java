package com.farlands.g1.util;

import com.farlands.g1.worldgen.generatorlab.GeneratorLabRuntime;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.bundle.LoadedGenerator;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;

/**
 * Configuration model, split into two disjoint scopes:
 *
 * <ul>
 *   <li><b>world</b> ({@code <world>/farlands.properties}): settings that belong
 *       to one world - {@code mode}, {@code fluid_tick_limit};</li>
 *   <li><b>global</b> ({@code config/farlands-g1.properties}): machine-level
 *       settings - logging level and the whole test harness, all of it under the
 *       {@code testgen} family.</li>
 * </ul>
 *
 * <p>JVM properties override both files. A world file that still carries a
 * global key is ignored with a warning (never silently honored), so the two
 * sources cannot fight each other.</p>
 */
public final class FarConfig {

    public enum TerrainMode { VANILLA, CWG }

    public static final String NOISE = "noise";
    public static final String DEFAULT_NOISE = "mc263";

    public static final String REPLACE_DEFAULT_FLUID = "replaceDefaultFluid";
    public static final String DEFAULT_FLUID_BLOCK = "replaceDefaultFluidBlock";
    public static final String REPLACE_UNDERGROUND_LAVA = "replaceUndergroundLava";
    public static final String UNDERGROUND_LAVA_BLOCK = "replaceUndergroundLavaBlock";
    public static final String DISABLED_STRUCTURE_SPAWN = "disabledStructureSpawn";
    public static final String DISABLED_ENTITY_SPAWN = "disabledEntitySpawn";
    public static final String EXACT_TERRAIN = "exact_terrain";
    private static final String AIR_ID = "minecraft:air";
    private static final String[] GENERATION_KEYS = {
        REPLACE_DEFAULT_FLUID, DEFAULT_FLUID_BLOCK, REPLACE_UNDERGROUND_LAVA, UNDERGROUND_LAVA_BLOCK,
        DISABLED_STRUCTURE_SPAWN, DISABLED_ENTITY_SPAWN, EXACT_TERRAIN
    };

    public record GenerationOptions(BlockState waterReplacement, BlockState lavaReplacement,
            boolean disabledStructureSpawn, boolean disabledEntitySpawn, boolean exactTerrain) {}

    private static volatile GenerationOptions generation = new GenerationOptions(null, null, false, false, false);
    private static Properties configuredWorld = worldDefaults();

    private record NoiseSettings(String mode, String fold, String sampling, String labId, String labHash) {}

    private static volatile NoiseSettings noise = new NoiseSettings(DEFAULT_NOISE, DEFAULT_NOISE, DEFAULT_NOISE, "", "");
    private static String configuredNoise = DEFAULT_NOISE;

    private static final String TERRAIN_MODE = "terrain.mode";
    private static final String TERRAIN_CACHE_KEYS = "terrain.cacheKeys";
    private static final String VANILLA_TERRAIN = "vanilla";
    private static volatile String configuredTerrainMode = VANILLA_TERRAIN;
    private static String configuredCacheKeys = VANILLA_TERRAIN;
    private static volatile boolean wideTerrainCacheKeys;
    private static volatile String mode = "aligned";
    private static volatile int fluidTickLimit = 2000;
    private static volatile int debug = 0;
    private static volatile String testgen = null;
    private static volatile boolean testgenStop = false;
    private static volatile int testgenSettle = 200;
    private static volatile boolean testgenSpawn = false;
    private static volatile boolean wideChunkSave = false;
    private static volatile boolean f3Farlands = true;
    private static volatile boolean f3V264 = true;
    private static volatile double f3Scale = 0.6;
    private static volatile boolean f3HwInfo = true;
    private static volatile String f3Lang = "auto";
    private static volatile boolean f3Sidecar = true;
    private static volatile boolean f3Bookmarks = true;
    private static volatile boolean f3Copy = true;
    private static volatile boolean f3Generator = true;
    private static volatile boolean f3GroupEnvironment = false;
    private static volatile boolean f3GroupOptions = false;
    private static volatile boolean f3SplitXyz = true;
    private static volatile boolean f3ExactCoords = true;
    private static volatile boolean farBlockForward = true;
    private static volatile boolean farAttackFallback = true;
    private static volatile boolean farItemPickup = true;
    private static volatile boolean farBorderFix = true;

    private static volatile Path file;
    private static volatile Path globalFile;
    private static volatile Properties globalTemplate;
    private static volatile Properties draft;

    /** Per-world keys: written to the world file only. */
    private static final String[] WORLD_KEYS = {
        "mode",
        NOISE,
        TERRAIN_MODE,
        TERRAIN_CACHE_KEYS,
        "fluid_tick_limit",
        "wide_chunk_save",
        REPLACE_DEFAULT_FLUID, DEFAULT_FLUID_BLOCK, REPLACE_UNDERGROUND_LAVA, UNDERGROUND_LAVA_BLOCK,
        DISABLED_STRUCTURE_SPAWN, DISABLED_ENTITY_SPAWN, EXACT_TERRAIN
    };

    /** Global keys: written to the global template only. */
    private static final String[] GLOBAL_KEYS = {
        "debug", "f3_v264", "f3_scale", "f3_split_xyz", "f3_hw_info", "f3_lang",
        "f3_sidecar", "f3_bookmarks", "f3_copy", "f3_generator",
        "f3_group_environment", "f3_group_options", "f3_farlands", "f3_exact_coords",
        "far_block_forward", "far_attack_fallback", "far_item_pickup", "far_border_fix",
        "testgen", "testgen_stop", "testgen_settle", "testgen_spawn", "worldgen_max_batches"
    };

    private static final String[] RETIRED_KEYS = {
        "epoch_x", "epoch_z",
        "auto_relocate", "relocate_margin", "archive_dir",
        "worldgen_sample_mode", "worldgen_sample_clamp", "worldgen_far_threshold",
        "pro_sample_offset_x", "pro_sample_offset_z", "pro_sample_scale",
        "spawnset", "testspawn"
    };

    private FarConfig() {
    }

    /** Loads the config for a world. */
    public static void load(Path worldDir) {
        mode = "aligned";
        fluidTickLimit = 2000;
        debug = 0;
        testgen = null;
        testgenStop = false;
        testgenSettle = 200;
        testgenSpawn = false;
        wideChunkSave = false;
        f3Farlands = true;
        f3V264 = true;
        f3Scale = 0.6;
        f3HwInfo = true;
        f3Lang = "auto";
        f3Sidecar = true;
        f3Bookmarks = true;
        f3Copy = true;
        f3Generator = true;
        f3GroupEnvironment = false;
        f3GroupOptions = false;
        f3SplitXyz = true;
        f3ExactCoords = true;
        farBlockForward = true;
        farAttackFallback = true;
        farItemPickup = true;
        farBorderFix = true;
        GeneratorLabRuntime.clear();
        file = worldDir.resolve("farlands.properties");

        Properties world = worldDefaults();
        boolean staleGlobalKeys = false;
        boolean fresh = !Files.isRegularFile(file);
        if (fresh) {
            Properties seed = draft;
            if (seed != null) {
                for (String k : WORLD_KEYS) {
                    String v = seed.getProperty(k);
                    if (v != null) {
                        world.setProperty(k, v);
                    }
                }
            }
        } else {
            try (InputStream in = Files.newInputStream(file)) {
                Properties loaded = readProperties(in);
                for (String k : WORLD_KEYS) {
                    String v = loaded.getProperty(k);
                    if (v != null) {
                        world.setProperty(k, v);
                    }
                }
                for (String k : RETIRED_KEYS) {
                    if (loaded.containsKey(k)) {
                        policyViolation("configuration key '" + k
                            + "' belongs to the retired architecture; remove it from "
                            + file + " (old worlds are not migrated).");
                    }
                }
                if (loaded.containsKey("generatorlab.generator")) {
                    policyViolation("configuration key 'generatorlab.generator' is retired; use "
                            + "noise=lab:<id>@<bundleHash> and remove the old key from " + file);
                }
                for (String k : globalDefaults().stringPropertyNames()) {
                    if (loaded.containsKey(k)) {
                        staleGlobalKeys = true;
                        System.out.println("[FarLands-G1] ignoring global-only key '" + k
                            + "' in world config " + file
                            + " (set it in config/farlands-g1.properties)");
                    }
                }
            } catch (Exception e) {
                policyViolation("world config exists but cannot be read: " + file + " (" + e + ")");
            }
        }

        override(world, "farlands.mode", "mode");
        override(world, "farlands.exact_terrain", EXACT_TERRAIN);
        NoiseSettings selectedNoise = readNoise(world);
        GenerationOptions selectedGeneration = readGenerationOptions(world);
        override(world, "farlands.fluid_tick_limit", "fluid_tick_limit");
        override(world, "farlands.wide_chunk_save", "wide_chunk_save");
        configuredTerrainMode = world.getProperty(TERRAIN_MODE);
        requireSupportedTerrainMode(world);
        boolean wideCacheKeys = parseTerrainCacheKeys(world);

        Properties global = globalDefaults();
        if (globalTemplate != null) {
            for (String k : GLOBAL_KEYS) {
                String v = globalTemplate.getProperty(k);
                if (v != null) {
                    global.setProperty(k, v);
                }
            }
        }
        override(global, "farlands.debug", "debug");
        override(global, "farlands.testgen", "testgen");
        override(global, "farlands.testgen.stop", "testgen_stop");
        override(global, "farlands.testgen.settle", "testgen_settle");
        override(global, "farlands.testgen.spawn", "testgen_spawn");
        override(global, "farlands.f3_v264", "f3_v264");
        override(global, "farlands.f3_scale", "f3_scale");
        override(global, "farlands.f3_split_xyz", "f3_split_xyz");
        override(global, "farlands.f3_hw_info", "f3_hw_info");
        override(global, "farlands.f3_lang", "f3_lang");
        override(global, "farlands.f3_sidecar", "f3_sidecar");
        override(global, "farlands.f3_bookmarks", "f3_bookmarks");
        override(global, "farlands.f3_copy", "f3_copy");
        override(global, "farlands.f3_generator", "f3_generator");
        override(global, "farlands.f3_group_environment", "f3_group_environment");
        override(global, "farlands.f3_group_options", "f3_group_options");
        override(global, "farlands.f3_farlands", "f3_farlands");
        override(global, "farlands.f3_exact_coords", "f3_exact_coords");
        override(global, "farlands.far_block_forward", "far_block_forward");
        override(global, "farlands.far_attack_fallback", "far_attack_fallback");
        override(global, "farlands.far_item_pickup", "far_item_pickup");
        override(global, "farlands.far_border_fix", "far_border_fix");

        try {
            mode = world.getProperty("mode", "aligned").trim();
            if (!"vanilla".equals(mode) && !"native".equals(mode) && !"aligned".equals(mode)) {
                policyViolation("mode must be vanilla/native/aligned, got '" + mode + "'");
            }
            fluidTickLimit = Integer.parseInt(world.getProperty("fluid_tick_limit",
                    Unlock.enabled() ? "0" : "2000"));
            debug = Integer.parseInt(global.getProperty("debug", "0"));
            testgen = trimOrNull(global.getProperty("testgen"));
            testgenStop = Boolean.parseBoolean(global.getProperty("testgen_stop", "false"));
            testgenSettle = Integer.parseInt(global.getProperty("testgen_settle", "200"));
            testgenSpawn = Boolean.parseBoolean(global.getProperty("testgen_spawn", "false"));
            wideChunkSave = Boolean.parseBoolean(world.getProperty("wide_chunk_save", "false"));
            f3V264 = Boolean.parseBoolean(global.getProperty("f3_v264", "true"));
            f3Scale = Double.parseDouble(global.getProperty("f3_scale", "0.6"));
            f3SplitXyz = Boolean.parseBoolean(global.getProperty("f3_split_xyz", "true"));
            f3HwInfo = Boolean.parseBoolean(global.getProperty("f3_hw_info", "true"));
            f3Lang = global.getProperty("f3_lang", "auto").trim();
            f3Sidecar = Boolean.parseBoolean(global.getProperty("f3_sidecar", "true"));
            f3Bookmarks = Boolean.parseBoolean(global.getProperty("f3_bookmarks", "true"));
            f3Copy = Boolean.parseBoolean(global.getProperty("f3_copy", "true"));
            f3Generator = Boolean.parseBoolean(global.getProperty("f3_generator", "true"));
            f3GroupEnvironment = Boolean.parseBoolean(global.getProperty("f3_group_environment", "false"));
            f3GroupOptions = Boolean.parseBoolean(global.getProperty("f3_group_options", "false"));
            f3Farlands = Boolean.parseBoolean(global.getProperty("f3_farlands", "true"));
            f3ExactCoords = Boolean.parseBoolean(global.getProperty("f3_exact_coords", "true"));
            farBlockForward = Boolean.parseBoolean(global.getProperty("far_block_forward", "true"));
            farAttackFallback = Boolean.parseBoolean(global.getProperty("far_attack_fallback", "true"));
            farItemPickup = Boolean.parseBoolean(global.getProperty("far_item_pickup", "true"));
            farBorderFix = Boolean.parseBoolean(global.getProperty("far_border_fix", "true"));
            if (fluidTickLimit < 0) {
                policyViolation("fluid_tick_limit must be >= 0 (0 = unlimited), got " + fluidTickLimit);
            }
            if (debug < 0 || debug > 3) {
                policyViolation("debug must be 0-3, got " + debug);
            }
            if (testgenSettle < 0) {
                policyViolation("testgen_settle must be >= 0, got " + testgenSettle);
            }
        } catch (NumberFormatException e) {
            policyViolation("config parse failed: " + e.getMessage());
        }

        configuredCacheKeys = world.getProperty(TERRAIN_CACHE_KEYS);
        wideTerrainCacheKeys = wideCacheKeys;
        configuredNoise = world.getProperty(NOISE);
        noise = selectedNoise;
        generation = selectedGeneration;
        configuredWorld = world;
        Path bindingFile = worldDir.resolve("generatorlab").resolve("bound.json");
        if (Files.isRegularFile(bindingFile) && selectedNoise.labId().isEmpty()) {
            policyViolation("world is bound to a GeneratorLab generator (" + bindingFile
                    + "); noise=" + selectedNoise.mode() + " is not allowed for this world. "
                    + "Use noise=lab:<id>@<bundleHash> matching the binding, or create a new world.");
        }
        if (!selectedNoise.labId().isEmpty()) {
            try {
                LoadedGenerator loaded = GeneratorLabRuntime.activate(worldDir,
                        selectedNoise.labId(), selectedNoise.labHash());
                System.out.println("[FarLands] lab-provider-v1 id=" + loaded.document().id()
                        + " documentHash=" + loaded.documentHash()
                        + " bundleHash=" + loaded.bundleHash()
                        + " capability=" + loaded.document().capability()
                        + " entryClass=" + loaded.document().entryClass());
            } catch (GeneratorLabException e) {
                policyViolation("noise=" + selectedNoise.mode() + ": " + e.getMessage());
            }
        }
        System.out.println("[FarLands] world-generation-options-v1 " + generation);
        if (Unlock.enabled()) {
            System.out.println("[FarLands] unlock-v1 fluid_tick_limit=" + fluidTickLimit);
        }
        if (fresh) {
            // Persist the effective provider (including a JVM override used to
            // create the world) so a reload selects the same provider.
            world.setProperty(NOISE, selectedNoise.mode());
            writeWorldConfig(world);
            draft = null;
        } else if (staleGlobalKeys) {
            save();
        }
        System.out.println("[TerrainMode] terrain-mode-v1 mode=vanilla");
        System.out.println("[TerrainCacheKeys] generation-cache-keys-v1 mode="
                + (wideTerrainCacheKeys ? "wide" : VANILLA_TERRAIN));
        System.out.println("[FarLands] world-noise-v1 noise=" + noise.mode()
                + " fold=" + noise.fold() + " sampling=" + noise.sampling());
        System.out.println("[FarLands] blended-noise-sampling-v1 mode=" + noise.sampling());
        System.out.println("[FarLands] exact-terrain-v1 enabled=" + generation.exactTerrain()
                + " pre118=" + exactPre118Terrain() + " cwg=" + exactCwgTerrain());
        System.out.flush();
    }

    /** Validates the create-world draft with the same rules used at world load. */
    public static void checkWorldDraft(Properties world) {
        readNoise(world);
        readGenerationOptions(world);
    }

    public static GenerationOptions generationOptions() {
        return generation;
    }

    private static GenerationOptions readGenerationOptions(Properties world) {
        BlockState water = readBlock(world, DEFAULT_FLUID_BLOCK);
        BlockState lava = readBlock(world, UNDERGROUND_LAVA_BLOCK);
        return new GenerationOptions(readSwitch(world, REPLACE_DEFAULT_FLUID) ? water : null,
                readSwitch(world, REPLACE_UNDERGROUND_LAVA) ? lava : null,
                readSwitch(world, DISABLED_STRUCTURE_SPAWN), readSwitch(world, DISABLED_ENTITY_SPAWN),
                readSwitch(world, EXACT_TERRAIN));
    }

    private static boolean readSwitch(Properties world, String key) {
        String value = System.getProperty("farlands." + key, world.getProperty(key, "false")).trim();
        return switch (value) {
            case "true" -> true;
            case "false" -> false;
            default -> throw configViolation(key + " must be true/false, got '" + value + "'");
        };
    }

    private static BlockState readBlock(Properties world, String key) {
        String value = System.getProperty("farlands." + key, world.getProperty(key, AIR_ID)).trim();
        BlockState state = blockState(value);
        if (state == null) {
            throw configViolation(key + " must name a registered block, got '" + value + "'");
        }
        return state;
    }

    public static boolean validBlockId(String value) {
        return blockState(value.trim()) != null;
    }

    private static BlockState blockState(String value) {
        if (value.isEmpty()) {
            return null;
        }
        Identifier id = Identifier.tryParse(value);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            return null;
        }
        return BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
    }

    /** Copies persisted generation values, including defaults for untouched controls. */
    public static void appendGenerationOptions(StringBuilder output, Properties values) {
        Properties defaults = worldDefaults();
        for (String key : GENERATION_KEYS) {
            output.append(key).append('=').append(values.getProperty(key, defaults.getProperty(key))).append('\n');
        }
    }

    private static NoiseSettings readNoise(Properties world) {
        String selection = System.getProperty("farlands.noise", world.getProperty(NOISE, DEFAULT_NOISE)).trim();
        String base;
        String labId = "";
        String labHash = "";
        if (selection.startsWith("lab:")) {
            String rest = selection.substring(4);
            int at = rest.indexOf('@');
            if (at <= 0 || at != rest.lastIndexOf('@')) {
                throw configViolation("invalid lab provider '" + selection
                        + "'; expected noise=lab:<id>@<bundleHash>");
            }
            labId = rest.substring(0, at);
            labHash = rest.substring(at + 1);
            if (!labId.matches("[a-z][a-z0-9_]{1,31}")) {
                throw configViolation("invalid lab provider id '" + labId
                        + "' (must match [a-z][a-z0-9_]{1,31})");
            }
            if (!labHash.matches("[0-9a-f]{64}")) {
                throw configViolation("invalid lab provider bundleHash '" + labHash
                        + "' (must be 64 lowercase hex digits)");
            }
            base = DEFAULT_NOISE;
        } else {
            base = switch (selection) {
                case "post118" -> "mc262";
                case DEFAULT_NOISE, "mc263_debug", "pre118", "cwg" -> DEFAULT_NOISE;
                case "generatorlab" -> throw configViolation(
                        "noise=generatorlab is retired; use noise=lab:<id>@<bundleHash> "
                                + "(remove generatorlab.generator)");
                default -> throw configViolation("invalid noise mode '" + selection
                        + "'. Choose pre118, post118, mc263, mc263_debug, cwg or lab:<id>@<bundleHash>.");
            };
        }
        boolean official = net.minecraft.SharedConstants.DEBUG_ENABLED
                && net.minecraft.SharedConstants.DEBUG_ENABLE_FARLANDS;
        if ("mc263_debug".equals(selection) && !official) {
            throw configViolation("noise=mc263_debug requires -DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true");
        }
        String fold = readNoiseBackend("farlands.noise.fold", base);
        String sampling = readNoiseBackend("farlands.noise.sampling", base);
        if ("mc262".equals(sampling) && !"mc262".equals(fold)) {
            throw configViolation("farlands.noise.sampling=mc262 requires farlands.noise.fold=mc262");
        }
        if (!labId.isEmpty() && (!"mc263".equals(fold) || !"mc263".equals(sampling))) {
            throw configViolation("noise=" + selection + " requires mc263 noise folding and sampling");
        }
        if (official && ("mc262".equals(fold)
                || (!"mc263_debug".equals(selection)
                    && !"native".equals(System.getProperty("farlands.mode", world.getProperty("mode", "aligned")).trim())))) {
            throw configViolation("official Far Lands flags require noise=mc263_debug or mode=native, with mc263 folding");
        }
        return new NoiseSettings(selection, fold, sampling, labId, labHash);
    }

    private static String readNoiseBackend(String property, String fallback) {
        String value = System.getProperty(property, fallback);
        if (!DEFAULT_NOISE.equals(value) && !"mc262".equals(value)) {
            throw configViolation(property + " must be mc263 or mc262");
        }
        return value;
    }

    public static boolean legacyNoiseFold() {
        return "mc262".equals(noise.fold());
    }

    public static boolean pre118Noise() {
        return "pre118".equals(noise.mode());
    }

    public static boolean cwgNoise() {
        return "cwg".equals(noise.mode());
    }

    public static boolean generatorLabNoise() {
        return !noise.labId().isEmpty();
    }

    public static String generatorLabGenerator() {
        return noise.labId();
    }

    public static String generatorLabBundleHash() {
        return noise.labHash();
    }

    public static boolean legacyNoiseSampling() {
        return "mc262".equals(noise.sampling());
    }

    public static boolean exactTerrain() {
        return generation.exactTerrain() && !pre118Noise() && !cwgNoise();
    }

    public static boolean exactPre118Terrain() {
        return generation.exactTerrain() && pre118Noise();
    }

    public static boolean exactCwgTerrain() {
        return generation.exactTerrain() && cwgNoise();
    }

    /** Validates terrain settings before either launcher starts a server thread. */
    public static void checkTerrainConfig(Path worldDir) {
        Path config = worldDir.resolve("farlands.properties");
        Properties world = draft == null ? worldDefaults() : draft;
        if (Files.isRegularFile(config)) {
            try (InputStream in = Files.newInputStream(config)) {
                world = readProperties(in);
            } catch (Exception e) {
                policyViolation("world config exists but cannot be read: " + config + " (" + e + ")");
            }
        }
        requireSupportedTerrainMode(world);
        parseTerrainCacheKeys(world);
    }

    private static boolean parseTerrainCacheKeys(Properties world) {
        String value = System.getProperty("farlands." + TERRAIN_CACHE_KEYS,
                world.getProperty(TERRAIN_CACHE_KEYS, VANILLA_TERRAIN));
        return switch (value.trim()) {
            case VANILLA_TERRAIN -> false;
            case "wide" -> true;
            default -> throw configViolation(TERRAIN_CACHE_KEYS + " must be vanilla/wide, got '" + value + "'");
        };
    }

    public static boolean wideTerrainCacheKeys() {
        return wideTerrainCacheKeys;
    }

    private static Properties readProperties(InputStream in) throws java.io.IOException {
        Properties properties = new Properties();
        properties.load(in);
        return properties;
    }

    private static void requireSupportedTerrainMode(Properties world) {
        String value = world.getProperty(TERRAIN_MODE, VANILLA_TERRAIN);
        String override = System.getProperty("farlands.terrain.mode");
        if (override != null && !override.isEmpty()) {
            value = override;
        }
        TerrainMode selected = switch (value.trim()) {
            case VANILLA_TERRAIN -> TerrainMode.VANILLA;
            case "cwg" -> TerrainMode.CWG;
            default -> throw configViolation("terrain.mode must be vanilla/cwg, got '" + value + "'");
        };
        if (selected == TerrainMode.CWG) {
            throw new UnsupportedOperationException("farlands.terrain.mode=cwg is not implemented. Set terrain.mode=vanilla to load this world.");
        }
    }

    private static void writeWorldConfig(Properties p) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# FarLands G1 - world configuration\n");
            sb.append("# Only per-world settings live here; logging and the test\n");
            sb.append("# harness are global: config/farlands-g1.properties.\n");
            for (String k : WORLD_KEYS) {
                String v = p.getProperty(k);
                if (v != null) {
                    sb.append(k).append('=').append(v).append('\n');
                }
            }
            Files.writeString(file, sb.toString());
            System.out.println("[FarLands-G1] created world config: " + file);
        } catch (Exception e) {
            System.out.println("[FarLands-G1] config write FAILED: " + e);
        }
    }

    private static String trimOrNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static void override(Properties p, String jvmKey, String fileKey) {
        String v = System.getProperty(jvmKey);
        if (v != null && !v.isEmpty()) {
            p.setProperty(fileKey, v);
        }
    }

    /** World-scope defaults (also used by the create-world UI). */
    public static Properties worldDefaults() {
        Properties p = new Properties();
        p.setProperty("mode", "aligned");
        p.setProperty(NOISE, DEFAULT_NOISE);
        p.setProperty(TERRAIN_MODE, VANILLA_TERRAIN);
        p.setProperty(TERRAIN_CACHE_KEYS, VANILLA_TERRAIN);
        p.setProperty("fluid_tick_limit", Unlock.enabled() ? "0" : "2000");
        p.setProperty("wide_chunk_save", "false");
        p.setProperty(REPLACE_DEFAULT_FLUID, "false");
        p.setProperty(DEFAULT_FLUID_BLOCK, AIR_ID);
        p.setProperty(REPLACE_UNDERGROUND_LAVA, "false");
        p.setProperty(UNDERGROUND_LAVA_BLOCK, AIR_ID);
        p.setProperty(DISABLED_STRUCTURE_SPAWN, "false");
        p.setProperty(DISABLED_ENTITY_SPAWN, "false");
        p.setProperty(EXACT_TERRAIN, "false");
        return p;
    }

    /** Global-scope defaults (seed for the global template). */
    private static Properties globalDefaults() {
        Properties p = new Properties();
        p.setProperty("debug", "0");
        p.setProperty("f3_farlands", "true");
        p.setProperty("f3_v264", "true");
        p.setProperty("f3_scale", "0.6");
        p.setProperty("f3_split_xyz", "true");
        p.setProperty("f3_hw_info", "true");
        p.setProperty("f3_lang", "auto");
        p.setProperty("f3_sidecar", "true");
        p.setProperty("f3_bookmarks", "true");
        p.setProperty("f3_copy", "true");
        p.setProperty("f3_generator", "true");
        p.setProperty("f3_group_environment", "false");
        p.setProperty("f3_group_options", "false");
        p.setProperty("f3_exact_coords", "true");
        p.setProperty("far_block_forward", "true");
        p.setProperty("far_attack_fallback", "true");
        p.setProperty("far_item_pickup", "true");
        p.setProperty("far_border_fix", "true");
        p.setProperty("testgen", "");
        p.setProperty("testgen_stop", "false");
        p.setProperty("testgen_settle", "200");
        p.setProperty("testgen_spawn", "false");
        for (PerformanceOption option : PerformanceOption.values()) {
            p.setProperty(option.key(), option.defaultValue());
        }
        p.setProperty("worldgen_max_batches", "0");
        return p;
    }

    private static volatile Properties performanceAtStartup;

    private static String globalOverride(String jvmKey, String key, String fallback) {
        ensureGlobalTemplate();
        Properties template = globalTemplate;
        return System.getProperty(jvmKey, template == null ? fallback : template.getProperty(key, fallback)).trim();
    }

    public enum PerformanceOption {
        WORLDGEN_PARALLEL("worldgen_parallel", "false", "farlands.worldgen.parallel"),
        WORLDGEN_THREADS("worldgen_threads", "0", null, 0, 64),
        WORLDGEN_MAX_TASKS("worldgen_max_tasks_per_tick", "2000", null, 1, Integer.MAX_VALUE),
        LOAD_COLUMNS("load_columns", "96", "farlands.load.columns", 0, Integer.MAX_VALUE),
        LOAD_BUDGET_MS("load_budget_ms", "12", "farlands.load.budgetMs", 0, Integer.MAX_VALUE),
        SECTION_PRECOMPILE("section_precompile", "true", "farlands.perf.sectionPrecompile"),
        TEN_STACK("ten_stack", "false", null);

        private final String key;
        private final String defaultValue;
        private final String legacyJvmKey;
        private final int min;
        private final int max;

        PerformanceOption(String key, String defaultValue, String legacyJvmKey) {
            this(key, defaultValue, legacyJvmKey, 0, 0);
        }

        PerformanceOption(String key, String defaultValue, String legacyJvmKey, int min, int max) {
            this.key = key;
            this.defaultValue = defaultValue;
            this.legacyJvmKey = legacyJvmKey;
            this.min = min;
            this.max = max;
        }

        public String key() { return key; }
        public String defaultValue() { return defaultValue; }
        public boolean isBoolean() { return max == 0; }

        public String jvmOverride() {
            String canonical = System.getProperty("farlands." + key);
            return legacyJvmKey == null ? canonical : System.getProperty(legacyJvmKey, canonical);
        }

        public void validate(String raw) {
            String value = raw.trim();
            if (isBoolean()) {
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    policyViolation(key + " must be true or false");
                }
                return;
            }
            try {
                int number = Integer.parseInt(value);
                if (number >= min && number <= max) return;
            } catch (NumberFormatException ignored) {
                // Report invalid integers through the same policy as out-of-range values.
            }
            policyViolation(key + " must be an integer in " + min + ".." + max);
        }

        private String effectiveValue(Properties template) {
            String override = jvmOverride();
            return override == null ? template.getProperty(key, defaultValue) : override;
        }

        private String startupValue() {
            ensureGlobalTemplate();
            return performanceAtStartup.getProperty(key);
        }

        public boolean enabled() { return Boolean.parseBoolean(startupValue()); }
        public int intValue() { return Integer.parseInt(startupValue()); }
    }

    public static boolean worldgenParallel() {
        return PerformanceOption.WORLDGEN_PARALLEL.enabled();
    }

    public static int worldgenThreads() {
        int configured = PerformanceOption.WORLDGEN_THREADS.intValue();
        return configured == 0 ? Math.max(2, Runtime.getRuntime().availableProcessors() / 2) : configured;
    }

    // A mixin's static fields can be initialized before Fabric calls the mod entry point.
    public static synchronized void ensureGlobalTemplate() {
        if (globalTemplate == null) {
            loadGlobalTemplate(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
        }
    }

    public static int worldgenMaxBatches(int automatic) {
        String value = globalOverride("farlands.worldgen.maxBatches", "worldgen_max_batches", "0");
        try {
            int configured = Integer.parseInt(value);
            if (configured >= 0) {
                return configured == 0 ? automatic : configured;
            }
        } catch (NumberFormatException ignored) {
            // Report both invalid numbers and negative values through the config policy.
        }
        policyViolation("worldgen_max_batches must be a nonnegative integer (0 = automatic)");
        return automatic;
    }

    public static synchronized void loadGlobalTemplate(Path configDir) {
        Path file = configDir.resolve("farlands-g1.properties");
        Properties p = globalDefaults();
        boolean existing = Files.exists(file);
        try {
            Files.createDirectories(configDir);
            if (existing) {
                Properties loaded = new Properties();
                try (InputStream in = Files.newInputStream(file)) {
                    loaded.load(in);
                }
                for (String key : p.stringPropertyNames()) {
                    String value = loaded.getProperty(key);
                    if (value != null) p.setProperty(key, value);
                }
                for (String key : WORLD_KEYS) {
                    if (loaded.containsKey(key)) {
                        System.out.println("[FarLands-G1] ignoring world-only key '" + key
                            + "' in global template (set it per world)");
                    }
                }
            }
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw configViolation("cannot read global template " + file + ": " + e);
        }
        Properties startup = new Properties();
        for (PerformanceOption option : PerformanceOption.values()) {
            String value = option.effectiveValue(p);
            option.validate(value);
            startup.setProperty(option.key(), value.trim());
        }
        performanceAtStartup = startup;
        globalFile = file;
        if (!existing) saveGlobalTemplate(p);
        globalTemplate = p;
        System.out.println("[FarLands-G1] global template loaded: " + file);
    }

    public static Properties globalTemplate() {
        ensureGlobalTemplate();
        Properties copy = new Properties();
        copy.putAll(globalTemplate);
        return copy;
    }

    public static Properties draft() {
        return draft;
    }

    public static void setDraft(Properties p) {
        draft = p;
    }

    public static void saveGlobalTemplate(Properties p) {
        Path f = globalFile;
        if (f == null) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# ============================================================\n");
            sb.append("#  FarLands G1 - GLOBAL SETTINGS\n");
            sb.append("#  Machine-level settings: logging and the test harness.\n");
            sb.append("#  Per-world settings (mode, fluid_tick_limit) live in\n");
            sb.append("#  <world>/farlands.properties instead.\n");
            sb.append("#  JVM flags override this file: -Dfarlands.<key>=<value>\n");
            sb.append("# ============================================================\n");
            sb.append('\n');
            sb.append("# ---- debug ----\n");
            sb.append("# 0 = off, 1 = basic events, 2 = detailed, 3 = EVERYTHING\n");
            sb.append("debug=").append(p.getProperty("debug", "0")).append('\n');
            sb.append("# show the FarLands group in F3\n");
            sb.append("f3_farlands=").append(p.getProperty("f3_farlands", "true")).append('\n');
            sb.append("# 26.4-style two-column debug screen\n");
            sb.append("f3_v264=").append(p.getProperty("f3_v264", "true")).append('\n');
            sb.append("# global scale of the 26.4-style screen (0.5 - 1.0)\n");
            sb.append("f3_scale=").append(p.getProperty("f3_scale", "0.6")).append('\n');
            sb.append("# show CPU/GPU/resolution instead of OS/Java\n");
            sb.append("f3_hw_info=").append(p.getProperty("f3_hw_info", "true")).append('\n');
            sb.append("# F3 language: auto | zh | en\n");
            sb.append("f3_lang=").append(p.getProperty("f3_lang", "auto")).append('\n');
            sb.append("# sidecar status / recent far bookmarks / F3+C copy\n");
            sb.append("f3_sidecar=").append(p.getProperty("f3_sidecar", "true")).append('\n');
            sb.append("f3_bookmarks=").append(p.getProperty("f3_bookmarks", "true")).append('\n');
            sb.append("f3_copy=").append(p.getProperty("f3_copy", "true")).append('\n');
            sb.append("f3_generator=").append(p.getProperty("f3_generator", "true")).append('\n');
            sb.append("# optional groups (default off to save space)\n");
            sb.append("f3_group_environment=").append(p.getProperty("f3_group_environment", "false")).append('\n');
            sb.append("f3_group_options=").append(p.getProperty("f3_group_options", "false")).append('\n');
            sb.append("# split X/Y/Z (and exact values) onto separate lines\n");
            sb.append("f3_split_xyz=").append(p.getProperty("f3_split_xyz", "true")).append('\n');
            sb.append("# exact decimal coordinates + precision estimate in F3\n");
            sb.append("f3_exact_coords=").append(p.getProperty("f3_exact_coords", "true")).append('\n');
            sb.append('\n');
            sb.append("# ---- far-domain workarounds (set false to reproduce vanilla breakage) ----\n");
            sb.append("far_block_forward=").append(p.getProperty("far_block_forward", "true")).append('\n');
            sb.append("far_attack_fallback=").append(p.getProperty("far_attack_fallback", "true")).append('\n');
            sb.append("far_item_pickup=").append(p.getProperty("far_item_pickup", "true")).append('\n');
            sb.append("far_border_fix=").append(p.getProperty("far_border_fix", "true")).append('\n');
            sb.append('\n');
            sb.append("# ---- test harness ----\n");
            sb.append("# testgen: cx,cz,n;cx,cz,n forces generation and prints a\n");
            sb.append("# deterministic fingerprint. testgen_stop settles, saves and\n");
            sb.append("# halts. testgen_spawn runs the spawn-search path.\n");
            sb.append("testgen=").append(p.getProperty("testgen", "")).append('\n');
            sb.append("testgen_stop=").append(p.getProperty("testgen_stop", "false")).append('\n');
            sb.append("testgen_settle=").append(p.getProperty("testgen_settle", "200")).append('\n');
            sb.append("testgen_spawn=").append(p.getProperty("testgen_spawn", "false")).append('\n');
            sb.append("worldgen_max_batches=").append(p.getProperty("worldgen_max_batches", "0")).append('\n');
            sb.append("\n# ---- performance (restart Minecraft or the dedicated server after editing) ----\n");
            sb.append("# worldgen_threads: 0 = automatic, or 1..64\n");
            sb.append("# load_columns / load_budget_ms: 0 disables window prefetch\n");
            sb.append("# ten_stack: experimental, not accepted\n");
            for (PerformanceOption option : PerformanceOption.values()) {
                sb.append(option.key()).append('=').append(p.getProperty(option.key(), option.defaultValue())).append('\n');
            }
            Files.writeString(f, sb.toString());
            Properties saved = new Properties();
            saved.putAll(p);
            globalTemplate = saved;
        } catch (Exception e) {
            System.out.println("[FarLands-G1] global template write FAILED: " + e);
        }
    }

    public static String buildVersion() {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer("farlands-g1")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");
        } catch (Throwable t) {
            return "dev";
        }
    }

    public static final class ConfigException extends RuntimeException {
        public ConfigException(String message) {
            super(message);
        }
    }

    private static void policyViolation(String message) {
        throw configViolation(message);
    }

    private static ConfigException configViolation(String message) {
        System.out.println("[FarLands-G1] POLICY VIOLATION: " + message);
        System.out.println("[FarLands-G1] configuration rejected; world load aborted.");
        System.out.flush();
        return new ConfigException("FarLands-G1 policy violation: " + message);
    }

    public static void log(int level, String message) {
        if (level <= debug) {
            System.out.println("[FarLands-G1] " + message);
            System.out.flush();
        }
    }

    /** Persists the per-world values (annotated). */
    public static void save() {
        Path f = file;
        if (f == null) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# ============================================================\n");
            sb.append("#  FarLands G1 - world configuration\n");
            sb.append("#  Per-world settings only; logging and test harness are\n");
            sb.append("#  global (config/farlands-g1.properties).\n");
            sb.append("#  Epoch keys are retired and rejected at load.\n");
            sb.append("# ============================================================\n");
            sb.append('\n');
            sb.append("# ---- mode: vanilla | native | aligned ----\n");
            sb.append("mode=").append(mode).append('\n');
            sb.append(NOISE).append('=').append(configuredNoise).append('\n');
            sb.append(TERRAIN_MODE).append('=').append(configuredTerrainMode).append('\n');
            sb.append(TERRAIN_CACHE_KEYS).append('=').append(configuredCacheKeys).append('\n');
            sb.append('\n');
            sb.append("# ---- performance: max fluid ticks per game tick ----\n");
            sb.append("fluid_tick_limit=").append(fluidTickLimit).append('\n');
            sb.append("# auto-save far chunk sidecars when they reach FULL\n");
            sb.append("wide_chunk_save=").append(wideChunkSave).append('\n');
            appendGenerationOptions(sb, configuredWorld);
            Files.writeString(f, sb.toString());
        } catch (Exception e) {
            System.out.println("[FarLands-G1] config write FAILED: " + e);
        }
    }

    public static String mode() {
        return mode;
    }

    public static boolean nativeMode() {
        return "native".equals(mode);
    }

    public static boolean vanillaMode() {
        return "vanilla".equals(mode);
    }

    public static int fluidTickLimit() {
        return fluidTickLimit;
    }

    public static int debug() {
        return debug;
    }

    public static String testgen() {
        return testgen;
    }

    public static ResourceKey<Level> testgenDimension() {
        return switch (System.getProperty("farlands.testgen.dim", "overworld")) {
            case "the_end", "end", "ender" -> Level.END;
            case "the_nether", "nether" -> Level.NETHER;
            default -> Level.OVERWORLD;
        };
    }

    public static boolean testgenStop() {
        return testgenStop;
    }

    public static int testgenSettle() {
        return testgenSettle;
    }

    public static boolean testgenSpawn() {
        return testgenSpawn;
    }

    /** World: auto-save far chunk sidecars when they reach FULL. */
    public static boolean wideChunkSave() {
        return wideChunkSave;
    }

    /** Global: show the FarLands F3 group. */
    public static boolean f3Farlands() {
        return f3Farlands;
    }

    /** Global: use the 26.4-style debug screen. */
    public static boolean f3V264() {
        return f3V264;
    }

    /** Global: show the environment group (rain/thunder). */
    public static boolean f3GroupEnvironment() {
        String v = System.getProperty("farlands.f3_group_environment");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_group_environment");
        }
        return v == null ? f3GroupEnvironment : Boolean.parseBoolean(v.trim());
    }

    /** Global: show the FarLands options group. */
    public static boolean f3GroupOptions() {
        String v = System.getProperty("farlands.f3_group_options");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_group_options");
        }
        return v == null ? f3GroupOptions : Boolean.parseBoolean(v.trim());
    }

    /** Global: show the worldgen (generator) group. */
    public static boolean f3Generator() {
        String v = System.getProperty("farlands.f3_generator");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_generator");
        }
        return v == null ? f3Generator : Boolean.parseBoolean(v.trim());
    }

    /** Global: show sidecar status for the current chunk. */
    public static boolean f3Sidecar() {
        String v = System.getProperty("farlands.f3_sidecar");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_sidecar");
        }
        return v == null ? f3Sidecar : Boolean.parseBoolean(v.trim());
    }

    /** Global: record and show recent far-coordinate bookmarks. */
    public static boolean f3Bookmarks() {
        String v = System.getProperty("farlands.f3_bookmarks");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_bookmarks");
        }
        return v == null ? f3Bookmarks : Boolean.parseBoolean(v.trim());
    }

    /** Global: F3+C copies teleport command and identity keys. */
    public static boolean f3Copy() {
        String v = System.getProperty("farlands.f3_copy");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_copy");
        }
        return v == null ? f3Copy : Boolean.parseBoolean(v.trim());
    }

    /** Global: language for the F3 screen: auto | zh | en. */
    public static String f3Lang() {
        String v = System.getProperty("farlands.f3_lang");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_lang");
        }
        return v == null ? f3Lang : v.trim();
    }

    /** Global: show CPU/GPU/resolution instead of OS/Java. */
    public static boolean f3HwInfo() {
        String v = System.getProperty("farlands.f3_hw_info");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_hw_info");
        }
        return v == null ? f3HwInfo : Boolean.parseBoolean(v.trim());
    }

    /** Global: split XYZ into one line per axis. */
    public static boolean f3SplitXyz() {
        String v = System.getProperty("farlands.f3_split_xyz");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_split_xyz");
        }
        return v == null ? f3SplitXyz : Boolean.parseBoolean(v.trim());
    }

    /** Global: scale of the 26.4-style debug screen (clamped 0.5 - 1.0). */
    public static double f3Scale() {
        String v = System.getProperty("farlands.f3_scale");
        if (v == null && globalTemplate != null) {
            v = globalTemplate.getProperty("f3_scale");
        }
        double d = f3Scale;
        if (v != null) {
            try {
                d = Double.parseDouble(v.trim());
            } catch (NumberFormatException ignored) {
                // keep last known value
            }
        }
        return Math.max(0.5, Math.min(1.0, d));
    }

    /** Global: show exact decimal coordinates in F3. */
    public static boolean f3ExactCoords() {
        return f3ExactCoords;
    }

    /** Global: forward far block updates to nearby players. */
    public static boolean farBlockForward() {
        return farBlockForward;
    }

    /** Global: client-side far entity attack fallback. */
    public static boolean farAttackFallback() {
        return farAttackFallback;
    }

    /** Global: far item pickup fallback. */
    public static boolean farItemPickup() {
        return farItemPickup;
    }

    /** Global: treat far positions as inside the world border. */
    public static boolean farBorderFix() {
        return farBorderFix;
    }
}
