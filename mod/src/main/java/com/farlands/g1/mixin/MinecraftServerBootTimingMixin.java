package com.farlands.g1.mixin;

import com.farlands.g1.window.BootTiming;
import com.farlands.g1.window.BootTiming.Phase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerBootTimingMixin implements BootTiming.Access {
    @Unique private BootTiming farlands$boot;

    @Override
    public BootTiming farlands$bootTiming() {
        return farlands$boot != null && farlands$boot.active() ? farlands$boot : null;
    }

    @Inject(method = "loadLevel", at = @At("HEAD"))
    private void farlands$startBoot(CallbackInfo ci) {
        if (BootTiming.ENABLED && ((MinecraftServer) (Object) this).isSingleplayer()) {
            farlands$boot = new BootTiming();
        }
    }

    @Inject(method = "loadLevel", at = @At("RETURN"))
    private void farlands$finishBoot(CallbackInfo ci) {
        if (farlands$boot != null) {
            farlands$boot.prepared();
        }
    }

    @Inject(method = "createLevels", at = @At(value = "NEW",
            target = "net/minecraft/server/level/ServerLevel"), require = 2)
    private void farlands$levelStart(CallbackInfo ci) {
        if (farlands$boot != null) {
            farlands$boot.start(Phase.LEVEL_CONSTRUCTION);
        }
    }

    @Inject(method = "createLevels", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/level/ServerLevel;<init>(Lnet/minecraft/server/MinecraftServer;"
                    + "Ljava/util/concurrent/Executor;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;"
                    + "Lnet/minecraft/world/level/storage/ServerLevelData;Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/world/level/dimension/LevelStem;ZJLjava/util/List;Z)V"), require = 2)
    private void farlands$levelEnd(CallbackInfo ci) {
        if (farlands$boot != null) {
            farlands$boot.end(Phase.LEVEL_CONSTRUCTION);
        }
    }

    @Inject(method = "prepareLevels", at = @At("HEAD"))
    private void farlands$prepareStart(CallbackInfo ci) {
        if (farlands$boot != null) {
            farlands$boot.start(Phase.PREPARE_LEVELS);
        }
    }

    @Inject(method = "prepareLevels", at = @At("RETURN"))
    private void farlands$prepareEnd(CallbackInfo ci) {
        if (farlands$boot != null) {
            farlands$boot.end(Phase.PREPARE_LEVELS);
        }
    }

    @Inject(method = "setInitialSpawn", at = @At("HEAD"))
    private static void farlands$initialSpawnStart(ServerLevel level, ServerLevelData data, boolean bonusChest,
            boolean debug, LevelLoadListener listener, CallbackInfo ci) {
        BootTiming boot = BootTiming.of(level.getServer());
        if (boot != null) {
            boot.start(Phase.INITIAL_SPAWN);
        }
    }

    @Inject(method = "setInitialSpawn", at = @At("RETURN"))
    private static void farlands$initialSpawnEnd(ServerLevel level, ServerLevelData data, boolean bonusChest,
            boolean debug, LevelLoadListener listener, CallbackInfo ci) {
        BootTiming boot = BootTiming.of(level.getServer());
        if (boot != null) {
            boot.end(Phase.INITIAL_SPAWN);
        }
    }
}
