package com.farlands.g1.mixin;

import com.farlands.g1.window.VerticalSpawn;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ServerPlayer.class)
public class ServerPlayerVerticalSpawnMixin {
    @ModifyVariable(method = "setRespawnPosition", at = @At("HEAD"), argsOnly = true)
    private RespawnConfig farlands$absoluteRespawn(RespawnConfig config) {
        if (config == null) return null;
        var player = (ServerPlayer) (Object) this;
        var level = player.level().getServer().getLevel(config.respawnData().dimension());
        return new RespawnConfig(VerticalSpawn.absolute(level, config.respawnData()), config.forced());
    }

    @ModifyVariable(method = "findRespawnAndUseSpawnBlock", at = @At("HEAD"), argsOnly = true)
    private static RespawnConfig farlands$localRespawn(RespawnConfig config, ServerLevel level,
            RespawnConfig original, boolean useSpawnBlock) {
        return new RespawnConfig(VerticalSpawn.local(level, config.respawnData(), false), config.forced());
    }
}
