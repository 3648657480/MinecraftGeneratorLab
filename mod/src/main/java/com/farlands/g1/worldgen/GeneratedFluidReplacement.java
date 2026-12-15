package com.farlands.g1.worldgen;

import com.farlands.g1.util.FarConfig.GenerationOptions;
import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Applies to completed overworld terrain before lighting and chunk population spawning. */
public final class GeneratedFluidReplacement {
    private GeneratedFluidReplacement() {}

    public static void apply(ChunkAccess chunk, GenerationOptions options, int seaLevel, BigInteger originY) {
        BigInteger localSea = BigInteger.valueOf(seaLevel).subtract(originY);
        if (localSea.compareTo(BigInteger.valueOf(chunk.getMinY())) <= 0) {
            return;
        }
        int maxY = chunk.getMaxY();
        boolean hasSeaSurface = localSea.compareTo(BigInteger.valueOf((long) maxY + 1)) <= 0;
        int top = hasSeaSurface ? localSea.intValueExact() - 1 : maxY;
        var corner = chunk.getPos();
        var pos = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = corner.getMinBlockX() + dx;
                int z = corner.getMinBlockZ() + dz;
                boolean seaWater = hasSeaSurface && options.waterReplacement() != null;
                for (int y = top; y >= chunk.getMinY() && (seaWater || options.lavaReplacement() != null); y--) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    seaWater = seaWater && state.is(Blocks.WATER);
                    if (seaWater) {
                        replace(chunk, pos, state, options.waterReplacement());
                    } else if (options.lavaReplacement() != null && state.is(Blocks.LAVA)) {
                        replace(chunk, pos, state, options.lavaReplacement());
                    }
                }
            }
        }
    }

    private static void replace(ChunkAccess chunk, BlockPos pos, BlockState previous, BlockState replacement) {
        if (previous == replacement) {
            return;
        }
        var immutablePos = pos.immutable();
        chunk.setBlockState(immutablePos, replacement, 0);
        if (replacement.getBlock() instanceof EntityBlock factory) {
            var blockEntity = factory.newBlockEntity(immutablePos, replacement);
            if (blockEntity != null) {
                chunk.setBlockEntity(blockEntity);
            }
        }
    }
}
