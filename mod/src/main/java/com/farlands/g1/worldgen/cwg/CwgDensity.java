package com.farlands.g1.worldgen.cwg;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import java.math.BigDecimal;
import java.math.BigInteger;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Double CWG arithmetic at each interpolation corner. The engine stores the result as float. */
record CwgDensity(CwgNoise selector, CwgNoise low, CwgNoise high, CwgNoise depth,
        DensityFunction offset, DensityFunction factor) implements DensityFunction {

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        DensitySampler heightOffset = offset.compileSampler(context);
        DensitySampler heightFactor = factor.compileSampler(context);
        return new DensitySampler() {
            @Override
            public void sampleVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume) {
                DensitySampler.sampleVolumeNaive(context, buffer, volume, this);
            }

            @Override
            public float sampleValue(SamplerContext context, int x, int y, int z) {
                double offsetValue = heightOffset.sampleValue(context, x, y, z);
                double factorValue = heightFactor.sampleValue(context, x, y, z);
                if (FarConfig.exactCwgTerrain()) {
                    BigInteger ex = FarProjection.exactSamplerX(x);
                    BigInteger ey = FarProjection.exactCwgY(y);
                    BigInteger ez = FarProjection.exactSamplerZ(z);
                    if (CwgExact.mayNeed(CwgDensity.this, ex, ey, ez)) {
                        return CwgExact.density(CwgDensity.this, new BigDecimal(ex),
                                new BigDecimal(ey), new BigDecimal(ez), offsetValue, factorValue);
                    }
                }
                double density = compute(FarProjection.samplerX(x), FarProjection.cwgSamplerY(y),
                        FarProjection.samplerZ(z), offsetValue, factorValue);
                // A positive power-of-two scale preserves the zero crossing and
                // leaves room for unfurled octaves at the int32 block boundary.
                // Reserve headroom for subtracting endpoints during float interpolation.
                double scaled = Math.scalb(density, -32);
                return (float) Math.clamp(scaled, -Float.MAX_VALUE / 4.0, Float.MAX_VALUE / 4.0);
            }
        };
    }

    private double compute(double x, double y, double z, double offsetValue, double factorValue) {
        double select = Math.clamp(selector.normalized(x, y, z) * 12.75 + 0.5, 0.0, 1.0);
        double lowValue = low.normalized(x, y, z);
        double highValue = high.normalized(x, y, z);
        double depthValue = depth.normalized(x, y, z) * 1.024;
        if (depthValue < 0.0) {
            depthValue *= -0.3;
        }
        depthValue = Math.clamp(depthValue * 3.0 - 2.0, -2.0, 1.0);
        if (depthValue < 0.0) {
            depthValue /= 2.0 * 2.0 * 1.4;
        } else if (depthValue > 0.0) {
            depthValue /= 8.0;
        }
        depthValue *= 0.2 * 17.0 / 64.0;

        double height = offsetValue * 64.0 + 64.0;
        double variation = Math.abs(factorValue);
        if (height > y) {
            variation *= 0.25;
        }
        double volatility = variation * 64.0;
        double blended = lowValue + select * (highValue - lowValue);
        return (blended + depthValue) * volatility + height - Math.signum(volatility) * y;
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction newOffset = rule.rewrite(offset);
        DensityFunction newFactor = rule.rewrite(factor);
        return newOffset == offset && newFactor == factor ? this
                : new CwgDensity(selector, low, high, depth, newOffset, newFactor);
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
