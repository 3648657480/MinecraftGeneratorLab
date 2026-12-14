package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.SenderSample;
import com.farlands.g1.window.VerticalSpawn;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public class PlayerListVerticalFrameMixin {
    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addNewPlayer(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void farlands$sendJoinWindow(Connection connection, ServerPlayer player, CommonListenerCookie cookie,
            CallbackInfo ci) {
        var level = player.level();
        var origin = FrameCoordinates.of(level).sectionOrigin();
        if (origin.y().signum() == 0) return;
        long epoch = ((SenderSample.EpochAccess) level).farlands$senderSampleEpoch();
        player.connection.send(new ClientboundCustomPayloadPacket(new FrameChangePayload(epoch,
                origin.x().toByteArray(), origin.y().toByteArray(), origin.z().toByteArray())));
    }

    @Inject(method = "respawn", at = @At("RETURN"))
    private void farlands$selectRespawnWindow(ServerPlayer original, boolean keepEverything,
            Entity.RemovalReason reason, CallbackInfoReturnable<ServerPlayer> cir) {
        VerticalSpawn.select(cir.getReturnValue(), original.getRespawnConfig(), !keepEverything);
    }
}
