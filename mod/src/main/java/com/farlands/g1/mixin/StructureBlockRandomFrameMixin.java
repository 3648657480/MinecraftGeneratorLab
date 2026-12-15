package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({RuleProcessor.class, StructurePlaceSettings.class})
abstract class StructureBlockRandomFrameMixin {
    @Redirect(method = {"processBlock", "getRandom"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;getSeed(Lnet/minecraft/core/Vec3i;)J"))
    private long farlands$absoluteBlockSeed(Vec3i pos) {
        return FarRandom.blockSeed(pos.getX(), pos.getY(), pos.getZ());
    }
}
