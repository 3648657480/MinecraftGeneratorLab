package com.farlands.g1.mixin;

import com.farlands.g1.util.GenerationCoordinateProbe;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SmearedPerlinNoise.class)
abstract class SmearedPerlinCoordinateProbeMixin {
    @Redirect(method = "addToVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;floor(D)I", ordinal = 1))
    private int farlands$traceFloorX(double x) {
        int result = Mth.floor(x);
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.lattice(x, result);
        }
        return result;
    }

    @Redirect(method = "addToVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;smoothstep(F)F", ordinal = 1))
    private float farlands$traceFadeX(float x) {
        float result = Mth.smoothstep(x);
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.fade(x, result);
        }
        return result;
    }

    @Redirect(method = "addToVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensityBuffer;addTo(IF)V"))
    private void farlands$traceDensity(DensityBuffer buffer, int index, float value) {
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.density(value);
        }
        buffer.addTo(index, value);
    }
}
