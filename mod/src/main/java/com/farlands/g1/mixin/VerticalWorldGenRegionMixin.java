package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.VerticalTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WorldGenRegion.class)
abstract class VerticalWorldGenRegionMixin {
    @Redirect(method = "setBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;updatePOIOnBlockStateChange("
                    + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void farlands$localPoi(ServerLevel level, BlockPos pos, BlockState previous, BlockState state) {
        if ((Object) this instanceof VerticalTerrain.AbsoluteRegion region) {
            pos = region.localPos(pos);
            if (level.isOutsideBuildHeight(pos)) return;
        }
        level.updatePOIOnBlockStateChange(pos, previous, state);
    }
}
