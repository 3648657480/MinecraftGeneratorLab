package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainRuntime;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
public class StandaloneTerrainFeatureMixin {
    @Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
    private void glab$skipStarts(CallbackInfo ci, @Local(argsOnly = true) ResourceKey<Level> dimension) {
        if (!StandaloneTerrainRuntime.allowsStructures(dimension)) ci.cancel();
    }

    @Inject(method = "createReferences", at = @At("HEAD"), cancellable = true)
    private void glab$skipReferences(CallbackInfo ci, @Local(argsOnly = true) WorldGenLevel level) {
        if (!StandaloneTerrainRuntime.allowsStructures(level.getLevel().dimension())) ci.cancel();
    }

    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
    private void glab$skipDecoration(CallbackInfo ci, @Local(argsOnly = true) WorldGenLevel level) {
        ResourceKey<Level> dimension = level.getLevel().dimension();
        if (!StandaloneTerrainRuntime.allowsFeatures(dimension) && !StandaloneTerrainRuntime.allowsStructures(dimension)) {
            ci.cancel();
        }
    }

    // Keep vanilla's step order, seeds and world-level structure veto.
    @ModifyExpressionValue(method = "applyBiomeDecoration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/StructureManager;shouldGenerateStructures()Z"))
    private boolean glab$allowPlacement(boolean vanilla, @Local(argsOnly = true) WorldGenLevel level) {
        return vanilla && StandaloneTerrainRuntime.allowsStructures(level.getLevel().dimension());
    }

    @ModifyExpressionValue(method = "applyBiomeDecoration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/BiomeGenerationSettings;features()Ljava/util/List;"))
    private List<?> glab$biomeFeatures(List<?> features, @Local(argsOnly = true) WorldGenLevel level) {
        return StandaloneTerrainRuntime.allowsFeatures(level.getLevel().dimension()) ? features : List.of();
    }
}
