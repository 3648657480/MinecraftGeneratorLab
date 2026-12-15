package com.farlands.g1.mixin;

import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GradientNoise.class)
public interface GradientNoiseSamplingAccessor {
    @Accessor("perms") byte[] farlands$permutations();
    @Accessor("offsetX") double farlands$offsetX();
    @Accessor("offsetY") double farlands$offsetY();
    @Accessor("offsetZ") double farlands$offsetZ();
}
