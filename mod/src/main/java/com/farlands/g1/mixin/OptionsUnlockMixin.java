package com.farlands.g1.mixin;

import com.farlands.g1.util.Unlock;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Options;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * UNLOCK (-Dfarlands.unlock=true): raise the render-distance and
 * simulation-distance option ranges from 32/16 to 96. They are the 4th and 5th
 * of the five 3-arg IntRange constructions in Options' constructor.
 */
@Mixin(Options.class)
public class OptionsUnlockMixin {
    private static final AtomicBoolean REPORTED = new AtomicBoolean();

    @Shadow @Final private OptionInstance<Integer> renderDistance;
    @Shadow @Final private OptionInstance<Integer> simulationDistance;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/OptionInstance$IntRange;<init>(IIZ)V", ordinal = 3), index = 1)
    private int farlands$renderDistanceMax(int max) {
        return farlands$raise(max);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/OptionInstance$IntRange;<init>(IIZ)V", ordinal = 4), index = 1)
    private int farlands$simulationDistanceMax(int max) {
        return farlands$raise(max);
    }

    private static int farlands$raise(int max) {
        if (!Unlock.enabled()) {
            return max;
        }
        if (REPORTED.compareAndSet(false, true)) {
            System.out.println("[FarLands] unlock-v1 distance option max " + max + " -> "
                    + Unlock.MAX_DISTANCE);
        }
        return Math.max(max, Unlock.MAX_DISTANCE);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$reportDistances(CallbackInfo ci) {
        if (Unlock.enabled()) {
            System.out.println("[FarLands] unlock-v1 loaded options renderDistance="
                    + this.renderDistance.get() + " simulationDistance=" + this.simulationDistance.get());
        }
    }
}
