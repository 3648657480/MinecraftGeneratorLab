package com.farlands.g1.runtime;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

/** Link target for the continuity-patched aquifer. */
public final class FarAquiferHelper {
    private FarAquiferHelper() {
    }

    public static RandomSource at(PositionalRandomFactory factory, int x, int y, int z) {
        return FarRandom.atAquiferGrid(factory, x, y, z);
    }
}
