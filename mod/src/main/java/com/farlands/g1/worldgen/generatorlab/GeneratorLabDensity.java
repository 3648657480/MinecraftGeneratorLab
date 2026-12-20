package com.farlands.g1.worldgen.generatorlab;

import com.farlands.g1.util.FarProjection;
import com.generatorlab.api.exact.ExactGradientNoise;
import com.generatorlab.core.compile.CompiledGenerator;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * The GeneratorLab density function: the portable generator's value is the
 * final density at every absolute block position (v1 has no extra interpolation
 * wrapper, so the sampler used for preview is exactly the sampler used here).
 */
final class GeneratorLabDensity implements DensityFunction {
    private final CompiledGenerator generator;
    private final long seed;

    GeneratorLabDensity(CompiledGenerator generator, long seed) {
        this.generator = generator;
        this.seed = seed;
    }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new DensitySampler() {
            @Override
            public void sampleVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume) {
                ExactGradientNoise.sampleVolume(() -> DensitySampler.sampleVolumeNaive(context, buffer, volume, this));
            }

            @Override
            public float sampleValue(SamplerContext context, int x, int y, int z) {
                return generator.sample(FarProjection.exactSamplerX(x), FarProjection.exactCwgY(y),
                        FarProjection.exactSamplerZ(z), seed);
            }
        };
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    @Override
    public Interval range() {
        return Interval.INFINITE;
    }

    @Override
    public int domainAxes() {
        return ALL_AXES;
    }

    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return MapCodec.unit(this);
    }
}
