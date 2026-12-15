package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.window.FrameCoordinates;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkGenerator.class)
abstract class StructureLocateRandomFrameMixin {
    @WrapMethod(method = "findNearestMapStructure")
    private Pair<BlockPos, Holder<Structure>> farlands$locateInFrame(ServerLevel level, HolderSet<Structure> structures,
            BlockPos pos, int radius, boolean skipReferenced, Operation<Pair<BlockPos, Holder<Structure>>> original) {
        return FarRandom.inFrame(FrameCoordinates.of(level),
                () -> original.call(level, structures, pos, radius, skipReferenced));
    }
}
