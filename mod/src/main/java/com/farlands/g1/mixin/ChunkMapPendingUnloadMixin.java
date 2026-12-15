package com.farlands.g1.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkMap.class)
public abstract class ChunkMapPendingUnloadMixin {
    @Redirect(
            method = "lambda$scheduleUnload$0(Lnet/minecraft/server/level/ChunkHolder;"
                    + "Ljava/util/concurrent/CompletableFuture;J)V",
            at = @At(value = "INVOKE",
                    target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;remove(JLjava/lang/Object;)Z"),
            require = 1,
            allow = 1)
    private boolean farlands$removePendingUnloadByHolder(
            Long2ObjectLinkedOpenHashMap<?> pendingUnloads, long capturedKey, Object holder) {
        // The captured key is only a lookup hint. A different holder may now occupy it.
        if (pendingUnloads.get(capturedKey) == holder) {
            pendingUnloads.remove(capturedKey);
            return true;
        }

        var holders = pendingUnloads.values().iterator();
        while (holders.hasNext()) {
            if (holders.next() == holder) {
                holders.remove();
                return true;
            }
        }
        return false;
    }
}
