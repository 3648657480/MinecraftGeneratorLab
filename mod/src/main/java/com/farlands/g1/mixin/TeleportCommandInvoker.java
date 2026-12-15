package com.farlands.g1.mixin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.LookAt;
import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TeleportCommand.class)
public interface TeleportCommandInvoker {
    @Invoker("performTeleport")
    static void farlands$performTeleport(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt)
            throws CommandSyntaxException {
        throw new AssertionError();
    }
}
