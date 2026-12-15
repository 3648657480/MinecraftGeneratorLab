package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.worldgen.ExactTerrainNoise;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.math.BigDecimal;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MaterialSystem.class)
abstract class MaterialNoiseFrameMixin {
    @WrapOperation(method = {"getSurfaceDepth", "getSurfaceSecondary", "getBand"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"),
            require = 3)
    private float farlands$absoluteColumn(Noise noise, double x, double y, double z, Operation<Float> original) {
        return farlands$sampleColumn(noise, (int) x, y, (int) z, 1.0, original);
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 1))
    private float farlands$badlandsPillar(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return farlands$sampleColumn(noise, blockX, y, blockZ, 0.2, original);
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 0))
    private float farlands$badlandsSurface(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return farlands$sampleColumn(noise, blockX, y, blockZ, 1.0, original);
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 2))
    private float farlands$badlandsRoof(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return farlands$sampleColumn(noise, blockX, y, blockZ, 0.75, original);
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 0))
    private float farlands$icebergSurface(Noise noise, double x, double y, double z, Operation<Float> original) {
        return farlands$sampleColumn(noise, (int) x, y, (int) z, 1.0, original);
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 1))
    private float farlands$icebergPillar(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 1) int blockX, @Local(argsOnly = true, ordinal = 2) int blockZ) {
        return farlands$sampleColumn(noise, blockX, y, blockZ, 1.28, original);
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 2))
    private float farlands$icebergRoof(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 1) int blockX, @Local(argsOnly = true, ordinal = 2) int blockZ) {
        return farlands$sampleColumn(noise, blockX, y, blockZ, 1.17, original);
    }

    @Unique
    private static float farlands$sampleColumn(Noise noise, int x, double y, int z, double scale,
            Operation<Float> original) {
        double sx = FarProjection.samplerX(x) * scale;
        double sz = FarProjection.samplerZ(z) * scale;
        if (FarConfig.exactTerrain() && ExactTerrainNoise.mayNeed(sx, y, sz) && ExactTerrainNoise.supports(noise)) {
            BigDecimal multiplier = new BigDecimal(scale);
            var pos = new ExactTerrainNoise.Position(new BigDecimal(FarProjection.exactSamplerX(x)).multiply(multiplier),
                    new BigDecimal(y), new BigDecimal(FarProjection.exactSamplerZ(z)).multiply(multiplier));
            if (pos.exceedsThreshold()) {
                return ExactTerrainNoise.sample(noise, pos);
            }
        }
        return original.call(noise, sx, y, sz);
    }
}
