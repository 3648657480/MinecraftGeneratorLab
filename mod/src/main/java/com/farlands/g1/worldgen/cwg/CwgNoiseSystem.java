package com.farlands.g1.worldgen.cwg;

import com.farlands.g1.mixin.RandomStateRouterAccessor;
import java.util.Random;
import net.minecraft.data.worldgen.TerrainProvider;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.op.InterpolatedFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.SplineFunction.Coordinate;

/** Fixed defaults from infs-noise 508c6ee for the first double backend. */
public final class CwgNoiseSystem {
    public static final String VERSION = "cwg-double-v1";
    private static final double SELECTOR_XZ = (684.412 / 80.0 / 128.0) / 4.0;
    private static final double SELECTOR_Y = (684.412 / 80.0 / 128.0) / 8.0;
    private static final double LOW_HIGH_XZ = (684.412 / 32768.0) / 4.0;
    private static final double LOW_HIGH_Y = (684.412 / 32768.0) / 8.0;
    private static final double DEPTH_XZ = (200.0 / 32768.0) / 4.0;

    private CwgNoiseSystem() {}

    /** Runtime state owns the seeded route. Registry settings remain serializable vanilla data. */
    public static NoiseRouter createRouter(NoiseRouter vanilla, long seed) {
        Random random = new Random(seed);
        CwgNoise selector = noise(random, SELECTOR_XZ, SELECTOR_Y, 8);
        CwgNoise low = noise(random, LOW_HIGH_XZ, LOW_HIGH_Y, 16);
        CwgNoise high = noise(random, LOW_HIGH_XZ, LOW_HIGH_Y, 16);
        CwgNoise depth = noise(random, DEPTH_XZ, 0.0, 16);

        DensityFunction ridges = vanilla.ridges();
        DensityFunction foldedRidges = ridges.abs().add(-2.0f / 3.0f).abs()
                .add(-1.0f / 3.0f).mul(-3.0f);
        Coordinate continents = new Coordinate(vanilla.continents());
        Coordinate erosion = new Coordinate(vanilla.erosion());
        Coordinate folded = new Coordinate(foldedRidges);
        DensityFunction offset = DensityFunctions.spline(
                TerrainProvider.overworldOffset(continents, erosion, folded, false));
        DensityFunction factor = DensityFunctions.spline(
                TerrainProvider.overworldFactor(continents, erosion, new Coordinate(ridges), folded, false));
        DensityFunction density = DensityFunctions.interpolated(
                new CwgDensity(selector, low, high, depth, offset, factor), 4, 8);
        return new NoiseRouter(vanilla.temperature(), vanilla.vegetation(), vanilla.continents(),
                vanilla.erosion(), vanilla.depth(), ridges, vanilla.chunkSurfaceLevel(), density);
    }

    public static boolean uses(RandomState state) {
        return router(state).finalDensity() instanceof InterpolatedFunction interpolated
                && interpolated.input() instanceof CwgDensity;
    }

    public static NoiseRouter router(RandomState state) {
        return ((RandomStateRouterAccessor) (Object) state).farlands$router();
    }

    private static CwgNoise noise(Random random, double xz, double y, int octaves) {
        return new CwgNoise(xz, y, xz, octaves, CwgNoise.foldSeed(random.nextLong()), false);
    }
}
