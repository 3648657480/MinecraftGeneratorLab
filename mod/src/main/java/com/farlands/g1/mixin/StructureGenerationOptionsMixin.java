package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
abstract class StructureGenerationOptionsMixin {
    @Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
    private void farlands$disableNewStructureStarts(CallbackInfo ci) {
        if (FarConfig.generationOptions().disabledStructureSpawn()) {
            ci.cancel();
        }
    }
}
