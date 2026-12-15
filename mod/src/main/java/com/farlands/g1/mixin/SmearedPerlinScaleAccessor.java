package com.farlands.g1.mixin;

import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SmearedPerlinNoise.class)
public interface SmearedPerlinScaleAccessor {
    @Accessor("fudgeYScale") double farlands$fudgeYScale();
}
