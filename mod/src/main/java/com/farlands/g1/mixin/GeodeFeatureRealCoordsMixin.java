package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep geode noise in absolute coordinates while placement uses the local frame. */
@Mixin(GeodeFeature.class)
public class GeodeFeatureRealCoordsMixin {

    @Redirect(method = "place",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$realGeodeNoise(Noise noise, double x, double y, double z) {
        return noise.get(FarProjection.samplerX((int) x), y, FarProjection.samplerZ((int) z));
    }
}
