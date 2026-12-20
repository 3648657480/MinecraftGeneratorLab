package com.generatorlab.standalone;

import com.generatorlab.api.DensityGenerator;
import com.generatorlab.api.SamplePoint;
import com.generatorlab.api.exact.ExactGradientNoise;
import com.mojang.serialization.MapCodec;
import java.math.BigInteger;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** The exported generator as the overworld's finalDensity (portable coordinates only). */
final class StandaloneGeneratorDensity implements DensityFunction {
    private final DensityGenerator generator;
    private final long seed;

    StandaloneGeneratorDensity(DensityGenerator generator, long seed) {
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
                return generator.density(new SamplePoint(BigInteger.valueOf(x), BigInteger.valueOf(y),
                        BigInteger.valueOf(z), seed));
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
