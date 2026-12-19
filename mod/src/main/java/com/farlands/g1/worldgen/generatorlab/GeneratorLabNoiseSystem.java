package com.farlands.g1.worldgen.generatorlab;

import com.farlands.g1.mixin.RandomStateRouterAccessor;
import com.generatorlab.core.bundle.LoadedGenerator;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

/** Replaces only the overworld {@code finalDensity} with a GeneratorLab generator. */
public final class GeneratorLabNoiseSystem {
    public static final String VERSION = "generatorlab-noise-v1";

    private GeneratorLabNoiseSystem() {
    }

    public static NoiseRouter createRouter(NoiseRouter vanilla, long seed) {
        LoadedGenerator active = GeneratorLabRuntime.active();
        if (active == null) {
            throw new IllegalStateException("no GeneratorLab generator is active");
        }
        return new NoiseRouter(vanilla.temperature(), vanilla.vegetation(), vanilla.continents(),
                vanilla.erosion(), vanilla.depth(), vanilla.ridges(), vanilla.chunkSurfaceLevel(),
                new GeneratorLabDensity(active.compiled(), seed));
    }

    public static boolean uses(RandomState state) {
        return state != null && router(state).finalDensity() instanceof GeneratorLabDensity;
    }

    public static NoiseRouter router(RandomState state) {
        return ((RandomStateRouterAccessor) (Object) state).farlands$router();
    }
}
