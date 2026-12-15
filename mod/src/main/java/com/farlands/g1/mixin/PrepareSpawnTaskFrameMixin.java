package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FrameEntityPositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PrepareSpawnTask.class)
public class PrepareSpawnTaskFrameMixin {
    @Shadow @Final private MinecraftServer server;

    @Redirect(method = "lambda$start$0", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/TagValueInput;create(Lnet/minecraft/util/ProblemReporter;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)"
                    + "Lnet/minecraft/world/level/storage/ValueInput;"), require = 1, allow = 1)
    private ValueInput farlands$localSpawnPosition(ProblemReporter reporter, HolderLookup.Provider registries,
            CompoundTag tag) {
        ServerLevel level = tag.read("Dimension", Level.RESOURCE_KEY_CODEC).map(server::getLevel)
                .orElseGet(() -> {
                    var spawn = server.getWorldData().overworldData().getRespawnData();
                    var fallback = server.getLevel(spawn.dimension());
                    return fallback == null ? server.overworld() : fallback;
                });
        var frame = FrameCoordinates.of(level);
        if (!frame.isIdentity()) {
            tag = tag.copy();
            // The preparation task needs local Pos before it requests spawn tickets.
            FrameEntityPositions.position(tag, frame, false);
        }
        return TagValueInput.create(reporter, registries, tag);
    }
}
