package com.farlands.g1.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Locale;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeFeature.class)
abstract class TreeFeaturePlacementTraceMixin {
    @Unique private static final boolean FARLANDS_TRACE_TREES =
            Boolean.getBoolean("farlands.testgen.treePlacements");

    @Unique
    private static boolean farlands$trace(WorldGenLevel level) {
        return FARLANDS_TRACE_TREES && level instanceof WorldGenRegion region
                && region.getCenter().x() == 6 && region.getCenter().z() == 1;
    }

    @Inject(method = "place", at = @At("HEAD"))
    private void farlands$treeCandidate(WorldGenLevel level, ChunkGenerator generator, RandomSource random,
            BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!farlands$trace(level)) return;
        System.out.printf(Locale.ROOT, "[TreeCandidate] x=%d y=%d z=%d state=%d below=%d rngCalls=%d%n",
                pos.getX(), pos.getY(), pos.getZ(), Block.getId(level.getBlockState(pos)),
                Block.getId(level.getBlockState(pos.below())), farlands$calls(random));
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void farlands$treeResult(WorldGenLevel level, ChunkGenerator generator, RandomSource random,
            BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!farlands$trace(level)) return;
        System.out.printf(Locale.ROOT, "[TreeResult] x=%d y=%d z=%d placed=%s rngCalls=%d%n",
                pos.getX(), pos.getY(), pos.getZ(), cir.getReturnValueZ(), farlands$calls(random));
    }

    @Unique
    private static int farlands$calls(RandomSource random) {
        return random instanceof WorldgenRandom worldgen ? worldgen.getCount() : -1;
    }

    @WrapOperation(method = "lambda$place$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/treedecorators/TreeDecorator;place("
                    + "Lnet/minecraft/world/level/levelgen/feature/treedecorators/TreeDecorator$Context;)V"))
    private static void farlands$traceDecorator(TreeDecorator decorator, TreeDecorator.Context context,
            Operation<Void> original) {
        if (!farlands$trace(context.level())) {
            original.call(decorator, context);
            return;
        }
        int before = farlands$calls(context.random());
        int leaves = context.leaves().size();
        int leavesHash = context.leaves().hashCode();
        int logsHash = context.logs().hashCode();
        original.call(decorator, context);
        System.out.printf(Locale.ROOT,
                "[TreeDecorator] name=%s leaves=%d leavesHash=%08x logsHash=%08x rngBefore=%d rngAfter=%d%n",
                decorator.getClass().getSimpleName(), leaves, leavesHash, logsHash,
                before, farlands$calls(context.random()));
    }
}
