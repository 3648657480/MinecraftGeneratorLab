package com.farlands.g1.mixin;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionFeatureTraceMixin {
    @Unique private static final boolean FARLANDS_TRACE_FEATURES =
            Boolean.getBoolean("farlands.testgen.featureWrites");
    @Shadow @Final private ChunkStep generatingStep;
    @Shadow @Final private int centerChunkX;
    @Shadow @Final private int centerChunkZ;
    @Shadow private Supplier<String> currentlyGenerating;

    @Inject(method = "setBlock", at = @At("RETURN"))
    private void farlands$traceFeatureWrite(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> cir) {
        if (!FARLANDS_TRACE_FEATURES || generatingStep.targetStatus() != ChunkStatus.FEATURES
                || !cir.getReturnValueZ()) return;
        boolean targetChunk = (pos.getX() >> 4) == 5 && (pos.getZ() >> 4) == 1;
        boolean neighborWatch = Boolean.getBoolean("farlands.testgen.watchGroundWrites")
                && ((pos.getX() == 109 && pos.getY() == 72 && pos.getZ() == 32)
                    || (pos.getX() == 111 && pos.getY() == 74 && pos.getZ() == 34));
        if (!targetChunk && !neighborWatch) return;

        System.out.printf(Locale.ROOT,
                "[FeatureWrite] x=%d y=%d z=%d source=%d,%d state=%d block=%s feature=%s%n",
                pos.getX(), pos.getY(), pos.getZ(), centerChunkX, centerChunkZ, Block.getId(state),
                BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                currentlyGenerating == null ? "unknown" : currentlyGenerating.get());
    }
}
