package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameSwitch;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketProcessor.class)
public abstract class PacketProcessorFrameMixin {
    @Inject(method = "processQueuedPackets", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/PacketProcessor$ListenerAndPacket;handle()V",
            shift = At.Shift.AFTER))
    private void farlands$stopAtFrameChange(CallbackInfo ci) {
        if (ClientFrameSwitch.hasPending((PacketProcessor) (Object) this)) {
            ci.cancel();
        }
    }
}
