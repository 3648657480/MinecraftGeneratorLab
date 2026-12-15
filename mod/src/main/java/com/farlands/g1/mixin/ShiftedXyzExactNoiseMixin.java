package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.ExactTerrainNoise;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction$ShiftedXyzSampler")
abstract class ShiftedXyzExactNoiseMixin {
    @Shadow public abstract double xzScale();
    @Shadow public abstract double yScale();
    @Shadow public abstract DensitySampler shiftX();
    @Shadow public abstract DensitySampler shiftY();
    @Shadow public abstract DensitySampler shiftZ();

    @WrapOperation(method = "sampleValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$exactPoint(Noise noise, double sx, double sy, double sz, Operation<Float> original,
            SamplerContext context, int x, int y, int z) {
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(sx, sy, sz) && ExactTerrainNoise.supports(noise)) {
            var pos = ExactTerrainNoise.Position.scaled(x, y, z, xzScale(), yScale())
                    .shift(shiftX().sampleValue(context, x, y, z), shiftY().sampleValue(context, x, y, z),
                            shiftZ().sampleValue(context, x, y, z));
            if (pos.exceedsThreshold()) {
                return ExactTerrainNoise.sample(noise, pos);
            }
        }
        return original.call(noise, sx, sy, sz);
    }

    @WrapOperation(method = "sampleVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$exactVolume(Noise noise, double sx, double sy, double sz, Operation<Float> original,
            SamplerContext context, DensityBuffer output, DensityVolume volume,
            @Local(name = "shiftYBuffer") ScopedDensityBuffer shiftYBuffer,
            @Local(name = "shiftZBuffer") ScopedDensityBuffer shiftZBuffer,
            @Local(name = "index") int index, @Local(name = "x") int x,
            @Local(name = "y") int y, @Local(name = "z") int z) {
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(sx, sy, sz) && ExactTerrainNoise.supports(noise)) {
            var pos = ExactTerrainNoise.Position.scaled(volume.blockX(x), volume.blockY(y), volume.blockZ(z),
                    xzScale(), yScale()).shift(output.get(index), shiftYBuffer.get(index), shiftZBuffer.get(index));
            if (pos.exceedsThreshold()) {
                return ExactTerrainNoise.sample(noise, pos);
            }
        }
        return original.call(noise, sx, sy, sz);
    }
}
