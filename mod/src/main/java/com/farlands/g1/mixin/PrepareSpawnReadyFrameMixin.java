package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FrameEntityPositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.server.network.config.PrepareSpawnTask$Ready")
public class PrepareSpawnReadyFrameMixin {
    @Shadow @Final private ServerLevel spawnLevel;
    @Unique private Vec3 farlands$savedAbsolute;

    @Redirect(method = "lambda$spawn$0", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/TagValueInput;create(Lnet/minecraft/util/ProblemReporter;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)"
                    + "Lnet/minecraft/world/level/storage/ValueInput;"), require = 1, allow = 1)
    private ValueInput farlands$decodePlayer(ProblemReporter reporter, HolderLookup.Provider registries,
            CompoundTag tag) {
        var frame = FrameCoordinates.of(spawnLevel);
        farlands$savedAbsolute = frame.isIdentity() ? null : tag.read("Pos", Vec3.CODEC).orElse(null);
        CompoundTag decoded = tag.copy();
        FrameEntityPositions.player(decoded, spawnLevel, false);
        return TagValueInput.create(reporter, registries, decoded);
    }

    @Redirect(method = "spawn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;snapTo(Lnet/minecraft/world/phys/Vec3;FF)V"),
            require = 1, allow = 1)
    private void farlands$verifyPlayer(ServerPlayer player, Vec3 local, float yaw, float pitch) {
        player.snapTo(local, yaw, pitch);
        if (farlands$savedAbsolute != null) {
            double error = FrameEntityPositions.verify(player, farlands$savedAbsolute, FrameCoordinates.of(spawnLevel));
            FrameEntityPositions.report(player, error);
        }
    }
}
