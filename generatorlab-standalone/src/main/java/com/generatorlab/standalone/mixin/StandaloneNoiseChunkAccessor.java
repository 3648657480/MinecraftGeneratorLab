package com.generatorlab.standalone.mixin;

import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NoiseChunk.class)
public interface StandaloneNoiseChunkAccessor {
    @Accessor("randomState")
    RandomState glab$randomState();
}
