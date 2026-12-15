package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.mojang.logging.LogUtils;
import java.math.BigDecimal;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {
    @Unique private static final Logger FARLANDS_PLAYER_LOGGER = LogUtils.getLogger();
    @Unique private static final boolean FARLANDS_PLAYER_DIAGNOSTICS =
            Boolean.parseBoolean(System.getProperty("farlands.player.diagnostics", "true"));
    @Unique private static final BigDecimal FARLANDS_DOUBLE_LIMIT = BigDecimal.valueOf(1L << 53);

    @Inject(method = "tick", at = @At("TAIL"))
    private void farlands$samplePlayer(CallbackInfo ci) {
        if (!FARLANDS_PLAYER_DIAGNOSTICS) {
            return;
        }
        ServerPlayer player = (ServerPlayer) (Object) this;
        var level = player.level();
        if (level.getServer().getTickCount() % 20 != 0) {
            return;
        }
        var frame = FrameCoordinates.of(level);
        if (frame.isIdentity()) {
            return;
        }
        var local = player.position();
        var blocks = frame.blocks();
        var x = new BigDecimal(blocks.blockXFromLocal(0)).add(BigDecimal.valueOf(local.x));
        var y = new BigDecimal(blocks.blockYFromLocal(0)).add(BigDecimal.valueOf(local.y));
        var z = new BigDecimal(blocks.blockZFromLocal(0)).add(BigDecimal.valueOf(local.z));
        if (x.abs().compareTo(FARLANDS_DOUBLE_LIMIT) <= 0
                && y.abs().compareTo(FARLANDS_DOUBLE_LIMIT) <= 0
                && z.abs().compareTo(FARLANDS_DOUBLE_LIMIT) <= 0) {
            return;
        }
        var chunk = player.chunkPosition();
        var delta = player.getDeltaMovement();
        FARLANDS_PLAYER_LOGGER.info(
                "[FarPlayer] pos=({},{},{}) local={} chunk={} loaded={} fallFlying={} pose={} onGround={} inWall={} noGravity={} delta=({},{},{}) gamemode={}",
                x.toPlainString(), y.toPlainString(), z.toPlainString(), local, chunk,
                level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null,
                player.isFallFlying(), player.getPose(), player.onGround(), player.isInWall(), player.isNoGravity(),
                delta.x, delta.y, delta.z, player.gameMode.getGameModeForPlayer());
    }

    @Overwrite
    public void teleportTo(double x, double y, double z) {
        ServerPlayer self = (ServerPlayer)(Object)this;
        self.connection.teleport(x, y, z, self.getYRot(), self.getXRot());
    }
}
