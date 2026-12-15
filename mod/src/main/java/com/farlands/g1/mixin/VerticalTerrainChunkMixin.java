package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.VerticalTerrain;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkAccess.class)
abstract class VerticalTerrainChunkMixin implements VerticalTerrain.Access {
    @Unique private VerticalTerrain.Column farlands$absoluteTerrain;

    @Override
    public VerticalTerrain.Column farlands$absoluteTerrain() {
        return farlands$absoluteTerrain;
    }

    @Override
    public void farlands$absoluteTerrain(VerticalTerrain.Column absolute) {
        farlands$absoluteTerrain = absolute;
    }
}
