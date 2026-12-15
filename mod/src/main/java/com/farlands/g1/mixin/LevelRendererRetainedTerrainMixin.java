package com.farlands.g1.mixin;

import com.farlands.g1.client.RetainedTerrainLod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererRetainedTerrainMixin {
    @Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
    private void farlands$renderRetainedTerrain(CallbackInfo ci) {
        if (!RetainedTerrainLod.ENABLED) return;
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;
        var cache = level.getChunkSource();
        var lod = ((RetainedTerrainLod.Access) cache).farlands$retainedTerrainLod();
        if (lod == null) return;
        var renderer = (LevelRenderer) (Object) this;
        try (var ignored = renderer.collectPerFrameRenderThreadGizmos()) {
            lod.emit(level, cache, minecraft.gameRenderer.mainCamera().position(),
                    minecraft.options.getEffectiveRenderDistance());
        }
    }
}
