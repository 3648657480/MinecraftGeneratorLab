package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.ExactTerrainNoise;
import java.math.BigDecimal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.ShiftNoiseFunction$ShiftB$1")
abstract class ShiftBNoiseFrameMixin {
    @WrapOperation(method = "sampleVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;addToVolume("
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityBuffer;"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;DDF)V"))
    private void farlands$permutedVolume(Noise noise, DensityBuffer buffer, DensityVolume volume,
            double horizontalScale, double verticalScale, float amplitude, Operation<Void> original) {
        FarProjection.withShiftBVolume(() -> {
            if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(volume, horizontalScale, verticalScale)
                    && ExactTerrainNoise.supports(noise)) {
                ExactTerrainNoise.addToVolume(noise, buffer, volume, horizontalScale, verticalScale, amplitude);
            } else {
                original.call(noise, buffer, volume, horizontalScale, verticalScale, amplitude);
            }
        });
    }

    @WrapOperation(method = "sampleValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$permutedPoint(Noise noise, double x, double y, double z, Operation<Float> original,
            SamplerContext context, int blockX, int blockY, int blockZ) {
        double sx = FarProjection.samplerZ(blockZ) * 0.25;
        double sy = FarProjection.samplerX(blockX) * 0.25;
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(sx, sy, z) && ExactTerrainNoise.supports(noise)) {
            BigDecimal scale = BigDecimal.valueOf(0.25);
            var pos = new ExactTerrainNoise.Position(new BigDecimal(FarProjection.exactSamplerZ(blockZ)).multiply(scale),
                    new BigDecimal(FarProjection.exactSamplerX(blockX)).multiply(scale), BigDecimal.ZERO);
            if (pos.exceedsThreshold()) {
                return ExactTerrainNoise.sample(noise, pos);
            }
        }
        return original.call(noise, sx, sy, z);
    }
}
