package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameLevel;
import com.farlands.g1.client.MeshProbe;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionCompiler.class)
abstract class SectionCompilerMeshProbeMixin {
    @Inject(method = "compile", at = @At("HEAD"))
    private void farlands$recordMeshLight(SectionPos section, RenderSectionRegion region, VertexSorting sorting,
                                          SectionBufferBuilderPack buffers,
                                          CallbackInfoReturnable<SectionCompiler.Results> cir) {
        if (MeshProbe.ENABLED) {
            var level = (ClientFrameLevel) ((RenderSectionRegionMeshAccessor) region).farlands$meshLevel();
            level.farlands$meshProbe().onCompile(region.getLightEngine(), section);
        }
    }
}
