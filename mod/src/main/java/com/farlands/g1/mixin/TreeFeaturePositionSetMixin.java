package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.runtime.WorldgenTreePositions;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TreeFeature.class)
abstract class TreeFeaturePositionSetMixin {
    @Redirect(method = "place", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;"))
    private HashSet<BlockPos> farlands$treePositions() {
        return farlands$newPositionSet();
    }

    @Redirect(method = "updateLeaves", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;"))
    private static HashSet<BlockPos> farlands$leafFrontier() {
        return farlands$newPositionSet();
    }

    @Unique
    private static HashSet<BlockPos> farlands$newPositionSet() {
        return FarRandom.rebased(FarRandom.frame()) ? new WorldgenTreePositions() : new HashSet<>();
    }
}
