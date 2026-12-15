package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameSwitch;
import com.farlands.g1.client.ClientFrameLevel;
import com.farlands.g1.client.ChunkTiming;
import com.farlands.g1.client.LightRingProbe;
import com.farlands.g1.client.MeshProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftFrameMixin {
    @Inject(method = "runTick(Z)V", at = @At("HEAD"))
    private void farlands$beginChunkTiming(boolean tick, CallbackInfo ci) {
        ChunkTiming.beginFrame((Minecraft) (Object) this);
    }

    @Inject(method = "runTick(Z)V", at = @At("RETURN"))
    private void farlands$endChunkTiming(boolean tick, CallbackInfo ci) {
        ChunkTiming.endFrame();
        if (LightRingProbe.ENABLED) LightRingProbe.flushReceiveWindow(System.nanoTime());
        var level = ((Minecraft) (Object) this).level;
        if (MeshProbe.ENABLED && level != null) {
            var frame = (ClientFrameLevel) level;
            frame.farlands$meshProbe().flush(System.nanoTime(), frame.farlands$frame().epoch());
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void farlands$tickClientMeshes(CallbackInfo ci) {
        var minecraft = (Minecraft) (Object) this;
        if (LightRingProbe.ENABLED) LightRingProbe.clientTick(minecraft);
        if (minecraft.level instanceof ClientFrameLevel frame) {
            long epoch = frame.farlands$frame().epoch();
            frame.farlands$meshAudit().tick(minecraft, epoch);
            frame.farlands$ringAuto().tick(minecraft, epoch);
            frame.farlands$sectionPrecompile().tick();
        }
    }

    @Inject(method = "renderFrame(Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;extract(Lnet/minecraft/client/DeltaTracker;Z)V"))
    private void farlands$flushPublishedLight(boolean tick, CallbackInfo ci) {
        var minecraft = (Minecraft) (Object) this;
        var level = minecraft.level;
        if (level != null) {
            ((ClientFrameLevel) level).farlands$lightMeshDirty().beforeExtraction(minecraft, level);
        }
    }

    // The pre-render loop drains packets before ticking the player or extracting render state.
    @Redirect(method = "runTick(Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    private void farlands$processFrameBoundary(PacketProcessor processor) {
        ClientFrameSwitch.processBoundary((Minecraft) (Object) this, processor);
    }
}
