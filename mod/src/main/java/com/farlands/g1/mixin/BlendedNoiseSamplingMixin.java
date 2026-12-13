package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.LegacyBlendedSampler;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlendedNoise.class)
abstract class BlendedNoiseSamplingMixin {
    @ModifyReturnValue(method = "compileSampler(Lnet/minecraft/util/RandomSource;)"
            + "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler;", at = @At("RETURN"))
    private DensitySampler farlands$selectSampling(DensitySampler original,
            @Local BlendedNoise.FbmSet octaves) {
        return LegacyBlendedSampler.wrap(original, (BlendedNoise) (Object) this, octaves);
    }
}
