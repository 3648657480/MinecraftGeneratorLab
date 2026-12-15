package com.farlands.g1.mixin;

import com.farlands.g1.client.RetainedTerrainLod;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheRetainedTerrainMixin implements RetainedTerrainLod.Access {
    @Shadow @Final private ClientLevel level;
    @Unique private RetainedTerrainLod farlands$terrainLod;

    @Override
    public RetainedTerrainLod farlands$retainedTerrainLod() {
        return farlands$terrainLod;
    }

    @Inject(method = "drop", at = @At("HEAD"))
    private void farlands$keepSurface(ChunkPos pos, CallbackInfo ci) {
        if (!RetainedTerrainLod.ENABLED) return;
        var cache = (ClientChunkCache) (Object) this;
        var chunk = cache.getChunk(pos.x(), pos.z(), ChunkStatus.FULL, false);
        if (chunk == null) return;
        if (farlands$terrainLod == null) farlands$terrainLod = new RetainedTerrainLod();
        farlands$terrainLod.remember(level, chunk);
    }
}
