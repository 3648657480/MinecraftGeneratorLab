package com.farlands.g1.mixin;

import com.farlands.g1.ExactTeleportCommand;
import com.farlands.g1.WideCommands;
import com.farlands.g1.worldgen.terrain.TerrainCommands;
import com.farlands.g1.window.ExactPosition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.context.StringRange;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registers the S-line {@code /farlands wide ...} commands without Fabric API. */
@Mixin(Commands.class)
public class CommandsWideMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void farlands$registerWideCommands(CallbackInfo ci) {
        var dispatcher = ((Commands) (Object) this).getDispatcher();
        WideCommands.registerInto(dispatcher);
        TerrainCommands.registerInto(dispatcher);
    }

    @WrapOperation(method = "performCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/Commands;finishParsing(Lcom/mojang/brigadier/ParseResults;"
                    + "Ljava/lang/String;Lnet/minecraft/commands/CommandSourceStack;)"
                    + "Lcom/mojang/brigadier/context/ContextChain;"))
    private ContextChain<CommandSourceStack> farlands$parseExactTeleport(ParseResults<CommandSourceStack> parsed,
            String raw, CommandSourceStack source, Operation<ContextChain<CommandSourceStack>> original) {
        var exact = ExactPosition.parseTeleport(raw);
        if (exact != null && source.getEntity() != null) {
            var dispatcher = ((Commands) (Object) this).getDispatcher();
            var node = dispatcher.getRoot().getChild(exact.command());
            if (node != null && node.canUse(source)) {
                // Keep the original command execution context and its feedback and error handling.
                var context = new CommandContextBuilder<>(dispatcher, source, dispatcher.getRoot(), 0)
                        .withNode(node, StringRange.between(0, exact.command().length()))
                        .withCommand(command -> {
                            var executor = command.getSource();
                            var entity = exact.explicitSelf()
                                    ? EntityArgument.entities().parse(new StringReader("@s"), executor).findSingleEntity(executor)
                                    : executor.getEntityOrException();
                            return ExactTeleportCommand.teleport(executor, entity, exact.position(), raw);
                        });
                return ContextChain.tryFlatten(context.build(raw)).orElseThrow();
            }
        }
        return original.call(parsed, raw, source);
    }
}
