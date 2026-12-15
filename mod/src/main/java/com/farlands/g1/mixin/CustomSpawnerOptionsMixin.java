package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class CustomSpawnerOptionsMixin {
    @Inject(method = "tickCustomSpawners", at = @At("HEAD"), cancellable = true)
    private void farlands$disableCustomSpawners(CallbackInfo ci) {
        if (FarConfig.generationOptions().disabledEntitySpawn()) {
            ci.cancel();
        }
    }
}
