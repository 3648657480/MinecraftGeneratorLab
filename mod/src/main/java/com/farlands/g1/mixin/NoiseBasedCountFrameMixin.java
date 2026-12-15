package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.NoiseBasedCountPlacement;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NoiseBasedCountPlacement.class)
abstract class NoiseBasedCountFrameMixin {
    @Shadow @Final private double noiseFactor;

    @Redirect(method = "count", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DD)F"))
    private float farlands$sampleAbsolute(Noise noise, double x, double z, RandomSource random, BlockPos origin) {
        return noise.get(FarProjection.samplerX(origin.getX()) / noiseFactor,
                FarProjection.samplerZ(origin.getZ()) / noiseFactor);
    }
}
