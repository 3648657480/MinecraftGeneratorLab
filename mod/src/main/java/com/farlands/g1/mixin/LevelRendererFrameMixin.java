package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameSwitch;
import java.util.function.Consumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererFrameMixin {
    @Unique private final Object farlands$meshCallbackLock = new Object();
    @Unique private long farlands$meshGeneration;

    @Inject(method = "resetLevelRenderData", at = @At("HEAD"))
    private void farlands$retireMeshCallbacks(CallbackInfo ci) {
        synchronized (farlands$meshCallbackLock) {
            farlands$meshGeneration++;
        }
    }

    @ModifyArg(method = "invalidateCompiledGeometry", index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;<init>("
                    + "Lnet/minecraft/TracingExecutor;Lnet/minecraft/client/renderer/RenderBuffers;"
                    + "Lnet/minecraft/client/renderer/chunk/SectionCompiler;Ljava/util/function/Consumer;)V"))
    private Consumer<RenderSection> farlands$guardMeshCallback(Consumer<RenderSection> callback) {
        if (!ClientFrameSwitch.APPLY) {
            return callback;
        }
        long generation = farlands$meshGeneration;
        return section -> {
            // A compile already in flight may finish after its dispatcher is retired.
            synchronized (farlands$meshCallbackLock) {
                if (generation == farlands$meshGeneration) {
                    callback.accept(section);
                }
            }
        };
    }
}
