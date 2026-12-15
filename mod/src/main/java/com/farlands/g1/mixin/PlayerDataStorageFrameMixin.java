package com.farlands.g1.mixin;

import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.storage.FrameEntityPositions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.minecraft.world.level.storage.TagValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PlayerDataStorage.class)
public class PlayerDataStorageFrameMixin {
    @Redirect(method = "save", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/TagValueOutput;buildResult()Lnet/minecraft/nbt/CompoundTag;"),
            require = 1, allow = 1)
    private CompoundTag farlands$saveAbsolute(TagValueOutput output, Player player) {
        CompoundTag tag = output.buildResult();
        if (player instanceof ServerPlayer serverPlayer) {
            FrameEntityPositions.player(tag, serverPlayer.level(), FarTeleport.playerSaveFrame(serverPlayer), true);
        }
        return tag;
    }
}
