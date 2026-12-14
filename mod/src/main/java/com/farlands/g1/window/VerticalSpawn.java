package com.farlands.g1.window;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.phys.Vec3;

/** World and personal spawn records keep their absolute Y in the vanilla spawn codec. */
public final class VerticalSpawn {
    private VerticalSpawn() {}

    public static RespawnData absolute(ServerLevel level, RespawnData data) {
        if (level == null || level.getHeight() != 384 || !level.dimension().equals(data.dimension())) return data;
        var y = FrameCoordinates.of(level).blocks().blockYFromLocal(data.pos().getY());
        return withY(data, y.intValueExact());
    }

    public static RespawnData local(ServerLevel level, RespawnData data, boolean shared) {
        if (level.getHeight() != 384 || !level.dimension().equals(data.dimension())) return data;
        var y = localY(level, data.pos());
        if (inside(level, y)) return withY(data, y.intValueExact());
        return withY(data, shared ? 0 : level.getMinY() - 1);
    }

    public static void select(ServerPlayer player, ServerPlayer.RespawnConfig personal, boolean useSpawnBlock) {
        var server = player.level().getServer();
        var data = personal == null ? server.getWorldData().overworldData().getRespawnData() : personal.respawnData();
        var level = server.getLevel(data.dimension());
        if (level == null || level.getHeight() != 384 || inside(level, localY(level, data.pos()))) return;
        var source = player.createCommandSourceStack();
        var origin = FrameCoordinates.of(level).sectionOrigin();
        var frame = new FrameCoordinates(new MovingOrigin.Address(origin.x(),
                BigInteger.valueOf(data.pos().getY()).shiftRight(4), origin.z()));
        var target = Vec3.atBottomCenterOf(data.pos()).subtract(0, frame.blocks().blockYFromLocal(0).doubleValue(), 0);
        try {
            ((FarTeleport.Access) level).farlands$requestTeleport(new FarTeleport(source, player, level, frame,
                    target, System.nanoTime(), () -> {
                        if (personal != null) {
                            player.teleport(player.findRespawnPositionAndUseSpawnBlock(useSpawnBlock,
                                    TeleportTransition.DO_NOTHING));
                        } else {
                            var local = local(level, data, true);
                            BlockPos position = player.adjustSpawnLocation(level, local.pos());
                            player.teleport(new TeleportTransition(level, Vec3.atBottomCenterOf(position),
                                    Vec3.ZERO, local.yaw(), local.pitch(), TeleportTransition.DO_NOTHING));
                        }
                    }));
        } catch (CommandSyntaxException failure) {
            source.sendFailure(Component.literal(failure.getMessage()));
        }
    }

    private static BigInteger localY(ServerLevel level, BlockPos absolute) {
        return BigInteger.valueOf(absolute.getY()).subtract(FrameCoordinates.of(level).blocks().blockYFromLocal(0));
    }

    private static boolean inside(ServerLevel level, BigInteger y) {
        return y.bitLength() <= 31 && level.isInsideBuildHeight(y.intValueExact());
    }

    private static RespawnData withY(RespawnData data, int y) {
        if (data.pos().getY() == y) return data;
        return RespawnData.of(data.dimension(), new BlockPos(data.pos().getX(), y, data.pos().getZ()),
                data.yaw(), data.pitch());
    }
}
