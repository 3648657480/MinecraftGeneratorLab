package com.generatorlab.standalone;

import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainWorldSwitches;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** In-game Runtime terrain status and per-world runtime switch toggles. */
public final class StandaloneTerrainCommands {
    private StandaloneTerrainCommands() {
    }

    public static void registerInto(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("generatorlab")
                .then(Commands.literal("terrain")
                        .then(Commands.literal("status").executes(StandaloneTerrainCommands::status))
                        .then(Commands.literal("switch")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .then(Commands.literal("off")
                                                .executes(ctx -> change(ctx, false)))
                                        .then(Commands.literal("default")
                                                .executes(StandaloneTerrainCommands::reset))
                                        .then(Commands.literal("on")
                                                .then(Commands.literal("confirm")
                                                        .executes(ctx -> change(ctx, true))))))));
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        TerrainPack pack = StandaloneTerrainRuntime.activePack();
        CommandSourceStack source = ctx.getSource();
        if (pack == null) {
            source.sendFailure(Component.literal("GeneratorLab terrain is not active in this world"));
            return 0;
        }
        StringBuilder message = new StringBuilder("terrain ").append(pack.id()).append('@').append(pack.hash())
                .append(" | manifest features=").append(pack.featuresEnabled())
                .append(" structures=").append(pack.structuresEnabled())
                .append(" mobs=").append(pack.mobsEnabled());
        for (String key : List.of("features", "structures", "mobs")) {
            boolean effective = TerrainWorldSwitches.effective(pack,
                    StandaloneTerrainRuntime.runtimeSwitches(), key);
            message.append(" | effective ").append(key).append('=').append(effective);
            if (StandaloneTerrainRuntime.runtimeSwitches().containsKey(key)) message.append("(override)");
        }
        source.sendSuccess(() -> Component.literal(message.toString()), false);
        return 1;
    }

    private static int change(CommandContext<CommandSourceStack> ctx, boolean value) {
        CommandSourceStack source = ctx.getSource();
        String name = StringArgumentType.getString(ctx, "name");
        if (!TerrainWorldSwitches.KEYS.contains(name)) {
            source.sendFailure(Component.literal("unknown terrain switch '" + name
                    + "' (use features, structures or mobs)"));
            return 0;
        }
        try {
            boolean effective = StandaloneTerrainRuntime.setRuntimeSwitch(name, value);
            source.sendSuccess(() -> Component.literal("terrain switch " + name + "=" + effective
                    + " (runtime override; pack manifest/hash unchanged; applies to new chunks)"), false);
            return 1;
        } catch (IOException | RuntimeException error) {
            source.sendFailure(Component.literal("terrain switch failed: " + error));
            return 0;
        }
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        String name = StringArgumentType.getString(ctx, "name");
        if (!TerrainWorldSwitches.KEYS.contains(name)) {
            source.sendFailure(Component.literal("unknown terrain switch '" + name
                    + "' (use features, structures or mobs)"));
            return 0;
        }
        try {
            boolean effective = StandaloneTerrainRuntime.setRuntimeSwitch(name, null);
            source.sendSuccess(() -> Component.literal("terrain switch " + name + "=" + effective
                    + " (manifest default restored; applies to new chunks)"), false);
            return 1;
        } catch (IOException | RuntimeException error) {
            source.sendFailure(Component.literal("terrain switch failed: " + error));
            return 0;
        }
    }
}
