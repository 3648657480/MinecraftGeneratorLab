package com.farlands.g1.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FeaturePlacer.class)
abstract class FeaturePlacerTraceMixin {
    @Unique private static final boolean FARLANDS_TRACE_MODIFIERS =
            Boolean.getBoolean("farlands.testgen.placementModifiers");

    @WrapOperation(method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;"
            + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/placement/PlacementModifier;modify("
                    + "Lnet/minecraft/world/level/levelgen/placement/PlacementContext;"
                    + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Ljava/util/function/Consumer;)V"))
    private void farlands$traceModifier(PlacementModifier modifier, PlacementContext context,
            RandomSource random, BlockPos pos, Consumer<BlockPos> output, Operation<Void> original) {
        if (!FARLANDS_TRACE_MODIFIERS || !(context.getLevel() instanceof WorldGenRegion region)
                || region.getCenter().x() != 6 || region.getCenter().z() != 1) {
            original.call(modifier, context, random, pos, output);
            return;
        }

        String feature = context.topFeature().flatMap(placed -> placed.feature().unwrapKey())
                .map(key -> key.identifier().toString()).orElse("unkeyed");
        String modifierName = modifier.getClass().getSimpleName();
        String input = pos.getX() + "," + pos.getY() + "," + pos.getZ();
        var emitted = new StringBuilder();
        original.call(modifier, context, random, pos, (Consumer<BlockPos>) next -> {
            if (!emitted.isEmpty()) emitted.append(';');
            emitted.append(next.getX()).append(',').append(next.getY()).append(',').append(next.getZ());
            output.accept(next);
        });
        System.out.printf("[PlacementModifier] feature=%s modifier=%s in=%s out=%s%n",
                feature, modifierName, input, emitted.isEmpty() ? "-" : emitted);
    }
}
