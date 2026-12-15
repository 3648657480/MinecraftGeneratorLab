package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.logging.LogUtils;
import java.util.Collection;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.LookAt;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import net.minecraft.server.commands.TeleportCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportCommand.class)
public class TeleportCommandMixin {
    @Unique private static final Logger FARLANDS_TELEPORT_LOGGER = LogUtils.getLogger();
    @Unique private static final boolean FARLANDS_CHECK_TELEPORT =
            Boolean.parseBoolean(System.getProperty("farlands.frame.teleport.check", "true"));
    @Unique private static final double FARLANDS_TELEPORT_EPSILON = 1e-6;
    @Unique private static final ThreadLocal<Boolean> FARLANDS_TP_STAGED = ThreadLocal.withInitial(() -> false);
    @Unique private static final DynamicCommandExceptionType FARLANDS_OUTSIDE_FRAME =
            new DynamicCommandExceptionType(detail -> Component.literal(
                    "Teleport target is outside the current frame's local generation bounds: " + detail));

    @Shadow
    private static void performTeleport(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt)
            throws CommandSyntaxException {
        throw new AssertionError();
    }

    @Redirect(method = "teleportToPos", require = 2, allow = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/commands/TeleportCommand;performTeleport("
                    + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF"
                    + "Lnet/minecraft/server/commands/LookAt;)V"))
    private static void farlands$teleportToPosition(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt,
            CommandSourceStack commandSource, Collection<? extends Entity> targets, ServerLevel destination,
            Coordinates position, Coordinates rotation, LookAt facing) throws CommandSyntaxException {
        FarTeleport.requireActive(entity);
        Vec3 target = farlands$absoluteTarget(position, new Vec3(x, y, z), source.getLevel());
        FrameCoordinates frame = FrameCoordinates.of(level);
        Vec3 local = target.subtract(farlands$blockOffset(frame));
        farlands$teleport(source, entity, level, target, local, frame, relatives, yaw, pitch, lookAt);
    }

    @Redirect(method = "teleportToEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/commands/TeleportCommand;performTeleport("
                    + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF"
                    + "Lnet/minecraft/server/commands/LookAt;)V"))
    private static void farlands$teleportToEntity(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt)
            throws CommandSyntaxException {
        FarTeleport.requireActive(entity);
        FrameCoordinates frame = FrameCoordinates.of(level);
        Vec3 local = new Vec3(x, y, z);
        farlands$teleport(source, entity, level, local.add(farlands$blockOffset(frame)), local, frame,
                relatives, yaw, pitch, lookAt);
    }

    @Unique
    private static void farlands$teleport(CommandSourceStack source, Entity entity, ServerLevel level,
            Vec3 target, Vec3 local, FrameCoordinates frame, Set<Relative> relatives,
            float yaw, float pitch, LookAt lookAt) throws CommandSyntaxException {
        long start = System.nanoTime();
        FARLANDS_TP_STAGED.set(false);
        // Teleport can enqueue destination chunks before a tick can publish a new frame.
        boolean shiftXz = !LocalGenerationBounds.contains(local.x, local.z);
        boolean shiftY = level.getHeight() == 384 && (local.y < level.getMinY() || local.y >= level.getMaxY() + 1);
        if (shiftXz || shiftY) {
            if (!Double.isFinite(target.x) || !Double.isFinite(target.y) || !Double.isFinite(target.z)) {
                throw FARLANDS_OUTSIDE_FRAME.create("non-finite target");
            }
            var previous = frame.sectionOrigin();
            var origin = new com.farlands.g1.window.MovingOrigin.Address(
                    shiftXz ? farlands$section(target.x) : previous.x(),
                    shiftY ? farlands$section(target.y) : previous.y(),
                    shiftXz ? farlands$section(target.z) : previous.z());
            Vec3 from = entity.position().add(farlands$blockOffset(FrameCoordinates.of((ServerLevel) entity.level())));
            LookAt deferredLookAt = lookAt instanceof LookAt.LookAtPosition at
                    ? new LookAt.LookAtPosition(at.position().add(farlands$blockOffset(FrameCoordinates.of(source.getLevel())))
                            .subtract(farlands$blockOffset(new FrameCoordinates(origin)))) : lookAt;
            java.util.EnumSet<Relative> absoluteRelatives = java.util.EnumSet.noneOf(Relative.class);
            absoluteRelatives.addAll(relatives);
            absoluteRelatives.remove(Relative.X);
            absoluteRelatives.remove(Relative.Y);
            absoluteRelatives.remove(Relative.Z);
            var destination = new FrameCoordinates(origin);
            ((FarTeleport.Access) level).farlands$requestTeleport(
                    new FarTeleport(source, entity, level,
                            destination, target.subtract(farlands$blockOffset(destination)), start, () -> {
                        FrameCoordinates next = FrameCoordinates.of(level);
                        Vec3 nextLocal = target.subtract(farlands$blockOffset(next));
                        double landingY = level.dimension() == Level.OVERWORLD && FarConfig.cwgNoise()
                                && entity instanceof ServerPlayer player && !player.isSpectator()
                                ? FarTeleport.clearLandingY(level, player, nextLocal) : nextLocal.y;
                        Vec3 landing = new Vec3(nextLocal.x, landingY, nextLocal.z);
                        Vec3 expected = landingY == nextLocal.y ? target
                                : new Vec3(target.x, landingY + farlands$blockOffset(next).y, target.z);
                        if (landingY == level.getMaxY() + 1 && landingY != nextLocal.y) {
                            // Clearance may put the player's feet just above the loaded terrain.
                            // The destination frame has already been published.
                            performTeleport(source, entity, level, landing.x, landing.y, landing.z,
                                    absoluteRelatives, yaw, pitch, deferredLookAt);
                        } else {
                            farlands$teleport(source, entity, level, expected, landing, next,
                                    absoluteRelatives, yaw, pitch, deferredLookAt);
                        }
                        Entity actual = entity.isRemoved() ? level.getEntityInAnyDimension(entity.getUUID()) : entity;
                        Vec3 offset = farlands$blockOffset(next);
                        if (actual == null || actual.level() != level
                                || !(Math.abs(actual.getX() + offset.x - expected.x) < FARLANDS_TELEPORT_EPSILON
                                && Math.abs(actual.getY() + offset.y - expected.y) < FARLANDS_TELEPORT_EPSILON
                                && Math.abs(actual.getZ() + offset.z - expected.z) < FARLANDS_TELEPORT_EPSILON)) {
                            throw new IllegalStateException("[Frame] far teleport mismatch target=" + expected);
                        }
                        String adjustment = landingY == nextLocal.y ? "" : " (raised from Y=" + target.y + " to clear blocks)";
                        source.sendSuccess(() -> Component.literal("Teleported " + actual.getName().getString()
                                + " to absolute " + expected + adjustment), true);
                        FARLANDS_TELEPORT_LOGGER.info(
                                "[Frame] tp-far from=({},{},{}) to=({},{},{}) origin=({},{},{}) staged=true ms={}",
                                from.x, from.y, from.z, expected.x, expected.y, expected.z,
                                origin.x(), origin.y(), origin.z(), (System.nanoTime() - start) / 1_000_000.0);
                    }));
            FARLANDS_TP_STAGED.set(true);
            return;
        }
        performTeleport(source, entity, level, local.x, local.y, local.z, relatives, yaw, pitch, lookAt);
        if (!(entity instanceof ServerPlayer player) || player.isRemoved()) {
            return;
        }
        var origin = frame.sectionOrigin();
        FARLANDS_TELEPORT_LOGGER.info("[Frame] teleport target=({},{},{}) local=({},{},{}) origin=({},{},{})",
                target.x, target.y, target.z, local.x, local.y, local.z, origin.x(), origin.y(), origin.z());
        if (FARLANDS_CHECK_TELEPORT) {
            Vec3 actualLocal = new Vec3(player.getX(), player.getY(), player.getZ());
            Vec3 actual = actualLocal.add(farlands$blockOffset(frame));
            if (!(Math.abs(actual.x - target.x) < FARLANDS_TELEPORT_EPSILON
                    && Math.abs(actual.y - target.y) < FARLANDS_TELEPORT_EPSILON
                    && Math.abs(actual.z - target.z) < FARLANDS_TELEPORT_EPSILON)) {
                throw new IllegalStateException("[Frame] teleport mismatch actual=" + actual
                        + " target=" + target + " actualLocal=" + actualLocal + " origin=(" + origin.x() + "," + origin.y() + "," + origin.z() + ")");
            }
        }
    }

    @Redirect(method = {"teleportToPos", "teleportToEntity"}, require = 2, allow = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/CommandResponseTracker;track(Ljava/lang/Object;)V"))
    private static void farlands$trackCompletedTeleport(
            net.minecraft.server.commands.CommandResponseTracker<Object> tracker, Object entity) {
        boolean staged = FARLANDS_TP_STAGED.get();
        FARLANDS_TP_STAGED.remove();
        if (!staged) tracker.track(entity);
    }

    @Redirect(method = {"teleportToPos", "teleportToEntity"}, require = 2, allow = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/CommandResponseTracker;sendFeedback("
                    + "Lnet/minecraft/commands/CommandSourceStack;Z"
                    + "Lnet/minecraft/server/commands/CommandResponseTracker$MessagesWithArg;Ljava/lang/Object;)I"))
    private static <T> int farlands$feedbackAfterTeleport(
            net.minecraft.server.commands.CommandResponseTracker<Object> tracker,
            CommandSourceStack source, boolean broadcast,
            net.minecraft.server.commands.CommandResponseTracker.MessagesWithArg<? super Object, T> messages,
            T target) throws CommandSyntaxException {
        if (tracker.totalValue() == 0) {
            source.sendSuccess(() -> Component.literal("Teleport queued; waiting for destination frame"), false);
            return 1;
        }
        return tracker.sendFeedback(source, broadcast, messages, target);
    }

    @Redirect(method = "lambda$register$6", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/arguments/coordinates/Vec3Argument;getVec3("
                    + "Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)"
                    + "Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 farlands$facingPosition(CommandContext<CommandSourceStack> context, String argument) {
        CommandSourceStack source = context.getSource();
        Coordinates position = Vec3Argument.getCoordinates(context, argument);
        Vec3 target = farlands$absoluteTarget(position, position.getPosition(source), source.getLevel());
        return target.subtract(farlands$blockOffset(FrameCoordinates.of(source.getLevel())));
    }

    @Unique
    private static Vec3 farlands$absoluteTarget(Coordinates position, Vec3 resolved, ServerLevel sourceLevel) {
        Vec3 origin = farlands$blockOffset(FrameCoordinates.of(sourceLevel));
        return resolved.add(position.isXRelative() ? origin.x : 0,
                position.isYRelative() ? origin.y : 0, position.isZRelative() ? origin.z : 0);
    }

    @Unique
    private static java.math.BigInteger farlands$section(double block) {
        return java.math.BigDecimal.valueOf(block).setScale(0, java.math.RoundingMode.FLOOR)
                .toBigIntegerExact().shiftRight(4);
    }

    @Unique
    private static Vec3 farlands$blockOffset(FrameCoordinates frame) {
        return new Vec3(frame.blocks().blockXFromLocal(0).doubleValue(),
                frame.blocks().blockYFromLocal(0).doubleValue(), frame.blocks().blockZFromLocal(0).doubleValue());
    }

    /** Horizontal bounds are checked after projecting the target into the destination frame. */
    @Redirect(
        method = "performTeleport",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isInSpawnableBounds(Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean farlands$spawnableBounds(BlockPos pos) {
        return true;
    }
}
