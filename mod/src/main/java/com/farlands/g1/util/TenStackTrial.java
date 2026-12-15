package com.farlands.g1.util;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/** Opt-in preset for the client integration trial, including its integrated server. */
public final class TenStackTrial {
    private static final boolean LEGACY_ENABLED = legacyMarkerPresent();
    private static final boolean ENABLED = load();

    private TenStackTrial() {}

    private static boolean legacyMarkerPresent() {
        var loader = FabricLoader.getInstance();
        return loader.getEnvironmentType() == EnvType.CLIENT
                && Files.isRegularFile(loader.getGameDir().resolve("config/farlands-ten-stack.enabled"));
    }

    private static boolean load() {
        boolean enabled = FarConfig.PerformanceOption.TEN_STACK.enabled() || LEGACY_ENABLED;
        LogUtils.getLogger().info("[FarLands] ten-stack-profile-v1 enabled={} legacyMarker={}", enabled, LEGACY_ENABLED);
        return enabled;
    }

    public static boolean flag(String key) {
        return Boolean.parseBoolean(System.getProperty(key, Boolean.toString(ENABLED)));
    }

    public static int uploadBudgetMs() {
        return Integer.getInteger("farlands.perf.terrainUploadBudgetMs", LEGACY_ENABLED ? 2 : 0);
    }
}
