package com.farlands.g1.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.treedecorators.PlaceOnGroundDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlaceOnGroundDecorator.class)
abstract class GroundDecoratorTraceMixin {
    @Unique
    private static int farlands$calls(TreeDecorator.Context context) {
        if (!Boolean.getBoolean("farlands.testgen.groundReads")
                || !(context.level() instanceof WorldGenRegion region)
                || region.getCenter().x() != 6 || region.getCenter().z() != 1
                || !(context.random() instanceof WorldgenRandom random)) return -1;
        return random.getCount();
    }

    @Unique
    private static Predicate<BlockState> farlands$logPredicate(
            String check, BlockPos pos, int calls, Predicate<BlockState> predicate) {
        if (calls < 0) return predicate;
        return state -> {
            boolean accepted = predicate.test(state);
            System.out.printf("[GroundRead] rng=%d check=%s pos=%d,%d,%d state=%s accepted=%s%n",
                    calls, check, pos.getX(), pos.getY(), pos.getZ(), state, accepted);
            return accepted;
        };
    }

    @WrapOperation(method = "attemptToPlaceBlockAbove", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/WorldGenLevel;isStateAtPosition("
                    + "Lnet/minecraft/core/BlockPos;Ljava/util/function/Predicate;)Z"))
    private boolean farlands$traceAbove(WorldGenLevel level, BlockPos pos, Predicate<BlockState> predicate,
            Operation<Boolean> original, TreeDecorator.Context context) {
        return original.call(level, pos, farlands$logPredicate("above", pos, farlands$calls(context), predicate));
    }

    @WrapOperation(method = "attemptToPlaceBlockAbove", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/treedecorators/TreeDecorator$Context;checkBlock("
                    + "Lnet/minecraft/core/BlockPos;Ljava/util/function/Predicate;)Z"))
    private boolean farlands$traceGround(TreeDecorator.Context context, BlockPos pos,
            Predicate<BlockState> predicate, Operation<Boolean> original) {
        return original.call(context, pos, farlands$logPredicate("ground", pos, farlands$calls(context), predicate));
    }

    @WrapOperation(method = "attemptToPlaceBlockAbove", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/WorldGenLevel;getHeightmapPos("
                    + "Lnet/minecraft/world/level/levelgen/Heightmap$Types;"
                    + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos farlands$traceHeight(WorldGenLevel level, Heightmap.Types type, BlockPos pos,
            Operation<BlockPos> original, TreeDecorator.Context context) {
        BlockPos height = original.call(level, type, pos);
        int calls = farlands$calls(context);
        if (calls >= 0) {
            System.out.printf("[GroundRead] rng=%d check=height pos=%d,%d,%d height=%d%n",
                    calls, pos.getX(), pos.getY(), pos.getZ(), height.getY());
        }
        return height;
    }
}
