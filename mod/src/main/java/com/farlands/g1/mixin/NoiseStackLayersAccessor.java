package com.farlands.g1.mixin;

import net.minecraft.world.level.levelgen.synth.NoiseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseStack.class)
public interface NoiseStackLayersAccessor {
    @Accessor("layers") NoiseStack.Layer[] farlands$layers();
}
