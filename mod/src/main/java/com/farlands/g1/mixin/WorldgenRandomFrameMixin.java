package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldgenRandom.class)
abstract class WorldgenRandomFrameMixin {
    @Inject(method = "setDecorationSeed", at = @At("HEAD"), cancellable = true)
    private void farlands$decorationSeed(long seed, int x, int z, CallbackInfoReturnable<Long> callback) {
        var frame = FarRandom.frame();
        if (FarRandom.rebased(frame)) {
            callback.setReturnValue(FarRandom.decorationSeed((WorldgenRandom) (Object) this, seed,
                    frame.blocks().blockXFromLocal(x), frame.blocks().blockZFromLocal(z)));
        }
    }

    @Inject(method = "setLargeFeatureSeed", at = @At("HEAD"), cancellable = true)
    private void farlands$largeFeatureSeed(long seed, int x, int z, CallbackInfo callback) {
        var frame = FarRandom.frame();
        if (FarRandom.rebased(frame)) {
            FarRandom.largeFeatureSeed((WorldgenRandom) (Object) this, seed,
                    frame.absoluteChunkX(x), frame.absoluteChunkZ(z));
            callback.cancel();
        }
    }
}
