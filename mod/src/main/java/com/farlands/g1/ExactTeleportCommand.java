package com.farlands.g1;

import com.farlands.g1.mixin.TeleportCommandInvoker;
import com.farlands.g1.window.ExactPosition;
import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import java.math.BigDecimal;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

public final class ExactTeleportCommand {
    private static final SimpleCommandExceptionType INVALID_POSITION =
            new SimpleCommandExceptionType(Component.translatable("commands.teleport.invalidPosition"));

    private ExactTeleportCommand() {}

    public static int teleport(CommandSourceStack source, Entity entity, ExactPosition target, String raw)
            throws CommandSyntaxException {
        long start = System.nanoTime();
        FarTeleport.requireActive(entity);
        if (!Double.isFinite(target.x().doubleValue()) || !Double.isFinite(target.z().doubleValue())
                || !Double.isFinite(target.y().doubleValue())) {
            throw INVALID_POSITION.create();
        }

        var level = source.getLevel();
        var current = FrameCoordinates.of(level);
        var currentLocal = target.local(current);
        boolean shiftXz = !LocalGenerationBounds.contains(currentLocal.x, currentLocal.z);
        boolean shiftY = level.getHeight() == 384
                && (currentLocal.y < level.getMinY() || currentLocal.y >= level.getMaxY() + 1);
        boolean needsFrame = shiftXz || shiftY;
        var destination = needsFrame ? target.destinationFrame(current, shiftXz, shiftY) : current;
        var local = needsFrame ? target.local(destination) : currentLocal;
        if (!LocalGenerationBounds.contains(local.x, local.z)) throw INVALID_POSITION.create();

        FarTeleport.Completion complete = () -> {
            double landingY = needsFrame && entity instanceof ServerPlayer player && !player.isSpectator()
                    ? clearLandingY(level, player, local) : local.y;
            Vec3 landing = new Vec3(local.x, landingY, local.z);
            TeleportCommandInvoker.farlands$performTeleport(source, entity, level, landing.x, landing.y, landing.z,
                    Set.of(Relative.Y_ROT, Relative.X_ROT), entity.getYRot(), entity.getXRot(), null);
            Entity actual = entity.isRemoved() ? level.getEntityInAnyDimension(entity.getUUID()) : entity;
            var origin = FrameCoordinates.of(level).sectionOrigin();
            if (actual == null || actual.level() != level || !origin.equals(destination.sectionOrigin())
                    || !samePosition(actual.position(), landing)) {
                throw new IllegalStateException("[Frame] exact teleport mismatch target=" + target
                        + " local=" + landing + " origin=" + origin);
            }
            ExactPosition arrived = landingY == local.y
                    ? target : new ExactPosition(target.x(),
                            new BigDecimal(destination.blocks().blockYFromLocal(0)).add(BigDecimal.valueOf(landingY)),
                            target.z());
            String adjustment = landingY == local.y ? "" : " (raised from Y=" + target.y() + " to clear blocks)";
            source.sendSuccess(() -> Component.literal("Teleported " + actual.getName().getString()
                    + " to absolute " + arrived + adjustment), true);
            LogUtils.getLogger().info("[Frame] tp-exact raw={} absolute={} origin=({},{},{}) local=({},{},{}) ms={}",
                    raw, arrived, origin.x(), origin.y(), origin.z(), actual.getX(), actual.getY(), actual.getZ(),
                    (System.nanoTime() - start) / 1_000_000.0);
        };
        if (needsFrame) {
            ((FarTeleport.Access) level).farlands$requestTeleport(
                    new FarTeleport(source, entity, level, destination, local, start, complete));
            source.sendSuccess(() -> Component.literal("Teleport queued; waiting for destination frame"), false);
        } else {
            complete.run();
        }
        return 1;
    }

    private static double clearLandingY(ServerLevel level, ServerPlayer player, Vec3 target) {
        // Destination columns are ready here. Leave room for the player to stand after gliding.
        var box = player.getDimensions(Pose.STANDING).makeBoundingBox(target);
        if (!level.getBlockCollisions(player, box).iterator().hasNext()) {
            return target.y;
        }
        for (int y = Math.max(level.getMinY(), Mth.floor(target.y) + 1); y <= level.getMaxY() + 1; y++) {
            if (!level.getBlockCollisions(player, box.move(0, y - target.y, 0)).iterator().hasNext()) {
                LogUtils.getLogger().info("[Frame] tp-player-clearance-v1 requestedY={} landingY={}", target.y, y);
                return y;
            }
        }
        return target.y;
    }

    private static boolean samePosition(Vec3 actual, Vec3 expected) {
        return actual.x == expected.x && actual.y == expected.y && actual.z == expected.z;
    }
}
