package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.ExactTerrainNoise;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction$Sampler")
abstract class NoiseFunctionExactMixin {
    @Shadow public abstract Noise noise();
    @Shadow public abstract double xzScale();
    @Shadow public abstract double yScale();

    @Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
    private void farlands$exactPoint(SamplerContext context, int x, int y, int z,
            CallbackInfoReturnable<Float> cir) {
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(x, y, z, xzScale(), yScale())
                && ExactTerrainNoise.supports(noise())) {
            var pos = ExactTerrainNoise.Position.scaled(x, y, z, xzScale(), yScale());
            if (pos.exceedsThreshold()) {
                cir.setReturnValue(ExactTerrainNoise.sample(noise(), pos));
            }
        }
    }

    @Inject(method = "sampleVolume", at = @At("HEAD"), cancellable = true)
    private void farlands$exactVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume,
            CallbackInfo ci) {
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(volume, xzScale(), yScale())
                && ExactTerrainNoise.supports(noise())) {
            buffer.fill(0.0f);
            ExactTerrainNoise.addToVolume(noise(), buffer, volume, xzScale(), yScale(), 1.0f);
            ci.cancel();
        }
    }
}
