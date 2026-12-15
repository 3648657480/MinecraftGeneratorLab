package com.farlands.g1.mixin;

import com.farlands.g1.window.StructureMidpoint;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos.MutableBlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces$MineShaftPiece")
abstract class MineshaftMidpointMixin {
    @WrapOperation(method = "isInInvalidLocation", at = @At(value = "NEW",
            target = "(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;"))
    private MutableBlockPos farlands$biomeSample(int x, int y, int z, Operation<MutableBlockPos> original,
            @Local(index = 3) int minX, @Local(index = 4) int minY, @Local(index = 5) int minZ,
            @Local(index = 6) int maxX, @Local(index = 7) int maxY, @Local(index = 8) int maxZ) {
        int midpointX = StructureMidpoint.x(minX, maxX);
        int midpointY = (int) (((long) minY + maxY) / 2);
        int midpointZ = StructureMidpoint.z(minZ, maxZ);
        return original.call(midpointX, midpointY, midpointZ);
    }

}
