package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = {
        "net.minecraft.world.level.levelgen.LegacyRandomSource$LegacyPositionalRandomFactory",
        "net.minecraft.world.level.levelgen.XoroshiroRandomSource$XoroshiroPositionalRandomFactory"
})
abstract class PositionalRandomFrameMixin {
    @Redirect(method = "at(III)Lnet/minecraft/util/RandomSource;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;getSeed(III)J"))
    private long farlands$positionSeed(int x, int y, int z) {
        return FarRandom.blockSeed(x, y, z);
    }
}
