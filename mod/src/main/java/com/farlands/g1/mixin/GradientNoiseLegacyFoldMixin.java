package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.GenerationCoordinateProbe;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * aligned: reproduce the 26.2-era fold exactly. {@code PerlinNoise.wrap} used
 * {@code Mth.lfloor} - a SATURATING {@code (long)} cast. The 26.3 refactor
 * switched to {@code Math.floor} (double, never saturating), which removes the
 * long saturation that triggers the main mutation at
 * {@code k0 = 2^88 / 171.103 = 1808764368955220493860864} (the recorded onset:
 * until k0 both engines are identical; at k0 the 26.2 fold jumps and 26.3
 * stays flat). With this mixin, aligned matches the 26.2-G1 reference on the
 * main-mutation event (verified headlessly against the 26.2 rig).
 *
 * <p>vanilla mode keeps the 26.3 fold (state A = plain 26.3 behavior);
 * native mode skips the fold entirely (separate mixin), so this one only
 * fires in aligned.</p>
 */
@Mixin(GradientNoise.class)
public class GradientNoiseLegacyFoldMixin {

    @Inject(method = "wrap", at = @At("HEAD"), cancellable = true)
    private static void farlands$legacyFold(double x, CallbackInfoReturnable<Double> cir) {
        if (FarConfig.vanillaMode() || FarConfig.nativeMode()) {
            return;
        }
        // 26.2's PerlinNoise.wrap: x - Mth.lfloor(x / 2^25 + 0.5) * 2^25.
        // (long) Math.floor == Mth.lfloor for every value incl. saturation.
        double out = x - ((long) Math.floor(x / 3.3554432E7 + 0.5)) * 3.3554432E7;
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.fold("aligned", x, out);
        }
        if (Boolean.getBoolean("farlands.diag.fold") && Math.abs(x) >= 1.6777216E7
            && farlands$foldCalls.incrementAndGet() <= 3000) {
            System.out.println("[FarFold] " + x + " -> " + out);
            System.out.flush();
        }
        cir.setReturnValue(out);
    }

    @Inject(method = "wrap", at = @At("RETURN"))
    private static void farlands$probeFold(double x, CallbackInfoReturnable<Double> cir) {
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.fold("engine", x, cir.getReturnValueD());
        }
    }

    @Unique
    private static final java.util.concurrent.atomic.AtomicInteger farlands$foldCalls =
        new java.util.concurrent.atomic.AtomicInteger();
}
