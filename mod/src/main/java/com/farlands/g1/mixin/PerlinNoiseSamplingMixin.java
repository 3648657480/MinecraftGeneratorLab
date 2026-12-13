package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.farlands.g1.worldgen.LegacyBlendedSampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PerlinNoise.class)
abstract class PerlinNoiseSamplingMixin {
    @Inject(method = "get(DD)F", at = @At("HEAD"), cancellable = true)
    private void farlands$plane(double x, double z, CallbackInfoReturnable<Float> cir) {
        farlands$point(x, 0.0, z, cir);
    }

    @Inject(method = "get(DDD)F", at = @At("HEAD"), cancellable = true)
    private void farlands$point(double x, double y, double z, CallbackInfoReturnable<Float> cir) {
        if (LegacyBlendedSampler.usesLegacyLattice(x, y, z)) {
            var octave = new LegacyBlendedSampler.Octave((GradientNoiseSamplingAccessor) this);
            double density = octave.sampleFolded(x, y, z);
            float result = LegacyBlendedSampler.narrow(density);
            GenerationCoordinateProbe.legacyPerlin(x, y, z, density, result);
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "addToVolume", at = @At("HEAD"), cancellable = true)
    private void farlands$volume(DensityBuffer buffer, DensityVolume volume,
            double xzScale, double yScale, float amplitude, CallbackInfo ci) {
        if (!LegacyBlendedSampler.enabled()) {
            return;
        }
        if (!farlands$cornerNeedsLegacy(volume.minBlockX(), volume.minBlockY(), volume.minBlockZ(), xzScale, yScale)
                && !farlands$cornerNeedsLegacy(volume.maxBlockX(), volume.maxBlockY(), volume.maxBlockZ(),
                        xzScale, yScale)) {
            return;
        }
        var octave = new LegacyBlendedSampler.Octave((GradientNoiseSamplingAccessor) this);
        var original = (PerlinNoise) (Object) this;
        for (int iz = 0; iz < volume.sizeZ(); iz++) {
            double z = FarProjection.samplerZ(volume.blockZ(iz)) * xzScale;
            for (int ix = 0; ix < volume.sizeX(); ix++) {
                double x = FarProjection.samplerX(volume.blockX(ix)) * xzScale;
                for (int iy = 0; iy < volume.sizeY(); iy++) {
                    double y = FarProjection.samplerY(volume.blockY(iy)) * yScale;
                    float result;
                    if (LegacyBlendedSampler.usesLegacyLattice(x, y, z)) {
                        double density = octave.sampleFolded(x, y, z) * amplitude;
                        result = LegacyBlendedSampler.narrow(density);
                        GenerationCoordinateProbe.legacyPerlin(x, y, z, density, result);
                    } else {
                        result = original.get(x, y, z) * amplitude;
                    }
                    buffer.addTo(volume.indexUnchecked(ix, iy, iz), result);
                }
            }
        }
        ci.cancel();
    }

    @Unique
    private static boolean farlands$cornerNeedsLegacy(int x, int y, int z, double xzScale, double yScale) {
        return LegacyBlendedSampler.usesLegacyLattice(FarProjection.samplerX(x) * xzScale,
                FarProjection.samplerY(y) * yScale, FarProjection.samplerZ(z) * xzScale);
    }
}
