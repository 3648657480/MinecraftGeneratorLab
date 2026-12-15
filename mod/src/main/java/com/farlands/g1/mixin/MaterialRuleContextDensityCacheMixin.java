package com.farlands.g1.mixin;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MaterialRuleContext.class)
abstract class MaterialRuleContextDensityCacheMixin {
    @Unique private static final boolean FARLANDS_CACHE = Boolean.parseBoolean(System.getProperty("farlands.gen.surfaceDensityCache", "true"));
    @Unique private static final boolean FARLANDS_PROBE = System.getProperty("farlands.testgen") != null;
    @Unique private static final AtomicBoolean FARLANDS_HIT = new AtomicBoolean();
    @Unique private static final AtomicBoolean FARLANDS_MISS = new AtomicBoolean();
    @Unique private Map<DensityFunction, MaterialRules.DensityGetter> farlands$eagerDensities;

    @Inject(method = "getDensitiesInChunk", at = @At("HEAD"), cancellable = true)
    private void farlands$reuseDensities(DensityFunction function, boolean eager,
            CallbackInfoReturnable<MaterialRules.DensityGetter> callback) {
        if (FARLANDS_CACHE && eager && farlands$eagerDensities != null) {
            var result = farlands$eagerDensities.get(function);
            if (result != null) {
                if (FARLANDS_PROBE && FARLANDS_HIT.compareAndSet(false, true)) {
                    System.out.println("[SurfaceDensity] surface-density-v1 eager hit");
                }
                callback.setReturnValue(result);
            }
        }
    }

    @Inject(method = "getDensitiesInChunk", at = @At("RETURN"))
    private void farlands$rememberDensities(DensityFunction function, boolean eager,
            CallbackInfoReturnable<MaterialRules.DensityGetter> callback) {
        if (FARLANDS_CACHE && eager) {
            if (FARLANDS_PROBE && FARLANDS_MISS.compareAndSet(false, true)) {
                System.out.println("[SurfaceDensity] surface-density-v1 eager computed");
            }
            if (farlands$eagerDensities == null) {
                farlands$eagerDensities = new HashMap<>();
            }
            farlands$eagerDensities.put(function, callback.getReturnValue());
        }
    }
}
