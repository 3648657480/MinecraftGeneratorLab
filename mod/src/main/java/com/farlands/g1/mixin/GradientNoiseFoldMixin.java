package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.GenerationCoordinateProbe;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GradientNoise.class)
public class GradientNoiseFoldMixin {
    @Shadow(remap = false) @Final private static boolean farlands$mc262Fold;

    @Unique private static final AtomicInteger farlands$foldCalls = new AtomicInteger();

    @Inject(method = "wrap", at = @At("HEAD"), cancellable = true)
    private static void farlands$nativeWrap(double x, CallbackInfoReturnable<Double> cir) {
        // Native worlds keep the 26.3 unwrapped coordinates unless mc262 was explicitly selected.
        if (!farlands$mc262Fold && FarConfig.nativeMode()) {
            cir.setReturnValue(x);
        }
    }

    @Inject(method = "wrap", at = @At("RETURN"))
    private static void farlands$probeFold(double x, CallbackInfoReturnable<Double> cir) {
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.fold(farlands$mc262Fold ? "mc262" : "mc263", x, cir.getReturnValueD());
        }
        if (farlands$mc262Fold && Boolean.getBoolean("farlands.diag.fold") && Math.abs(x) >= 0x1.0p24
                && farlands$foldCalls.incrementAndGet() <= 3000) {
            System.out.println("[FarFold] " + x + " -> " + cir.getReturnValueD());
            System.out.flush();
        }
    }
}
