package com.generatorlab.standalone;

import net.fabricmc.api.ModInitializer;

/** Standalone Fabric entrypoint for an exported GeneratorLab generator. */
public final class GeneratorLabStandaloneMod implements ModInitializer {
    @Override
    public void onInitialize() {
        StandaloneGeneratorRuntime.initialize();
        StandaloneTerrainRuntime.initialize();
    }
}
