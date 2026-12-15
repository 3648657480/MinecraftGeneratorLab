package com.farlands.g1.mixin;

import com.farlands.g1.util.Unlock;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * UNLOCK (-Dfarlands.unlock=true): ChunkMap.setServerViewDistance clamps to
 * [2, 32]; raise the upper bound to 96 so the raised render-distance option
 * actually reaches the server-side chunk tracking.
 */
@Mixin(ChunkMap.class)
public class ChunkMapUnlockMixin {
    private static final AtomicBoolean REPORTED = new AtomicBoolean();

    @ModifyConstant(method = "setServerViewDistance", constant = @Constant(intValue = 32))
    private int farlands$unlockServerViewDistance(int max) {
        if (!Unlock.enabled()) {
            return max;
        }
        if (REPORTED.compareAndSet(false, true)) {
            System.out.println("[FarLands] unlock-v1 server view distance clamp 32 -> "
                    + Unlock.MAX_DISTANCE);
        }
        return Unlock.MAX_DISTANCE;
    }
}
