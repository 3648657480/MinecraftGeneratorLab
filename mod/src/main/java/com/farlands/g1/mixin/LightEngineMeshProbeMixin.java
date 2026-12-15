package com.farlands.g1.mixin;

import com.farlands.g1.client.MeshProbe;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LightEngine.class)
abstract class LightEngineMeshProbeMixin implements MeshProbe.PublishedLayer {
    @Shadow @Final protected LayerLightSectionStorage<?> storage;

    @Override
    public DataLayer farlands$publishedLayer(long key) {
        return ((MeshProbe.PublishedStorage) storage).farlands$publishedLayer(key);
    }
}
