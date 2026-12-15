package com.farlands.g1.mixin;

import com.farlands.g1.window.StructureMidpoint;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(JigsawPlacement.class)
abstract class JigsawMidpointMixin {
    @ModifyVariable(method = "addPieces", at = @At("STORE"), index = 25)
    private static int farlands$centerX(int centerX, @Local BoundingBox box) {
        return StructureMidpoint.x(box.minX(), box.maxX());
    }

    @ModifyVariable(method = "addPieces", at = @At("STORE"), index = 26)
    private static int farlands$centerZ(int centerZ, @Local BoundingBox box) {
        return StructureMidpoint.z(box.minZ(), box.maxZ());
    }
}
