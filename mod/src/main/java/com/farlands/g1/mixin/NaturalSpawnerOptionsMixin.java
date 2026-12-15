package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerOptionsMixin {
    @Inject(method = {"spawnForChunk", "spawnMobsForChunkGeneration"}, at = @At("HEAD"),
            cancellable = true, require = 2)
    private static void farlands$disableNaturalSpawns(CallbackInfo ci) {
        if (FarConfig.generationOptions().disabledEntitySpawn()) {
            ci.cancel();
        }
    }
}
