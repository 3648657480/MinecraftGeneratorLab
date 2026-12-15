package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.logging.LogUtils;
import net.minecraft.server.Main;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Main.class)
abstract class DedicatedTerrainModeMixin {
    @Inject(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/"
            + "LevelStorageSource$LevelStorageAccess;hasWorldData()Z"), cancellable = true)
    private static void farlands$checkTerrainMode(String[] args, CallbackInfo ci, @Local LevelStorageAccess access) {
        try {
            FarConfig.checkTerrainConfig(access.getLevelPath(LevelResource.ROOT));
        } catch (UnsupportedOperationException e) {
            LogUtils.getLogger().error("[TerrainMode] World load rejected: {}", e.toString());
            access.safeClose();
            ci.cancel();
        }
    }
}
