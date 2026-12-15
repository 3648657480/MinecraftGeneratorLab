package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSpreadingStructurePlacement.class)
abstract class SpreadingStructureRandomFrameMixin {
    @Redirect(method = {"probabilityReducer", "legacyArbitrarySaltProbabilityReducer"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/WorldgenRandom;setLargeFeatureWithSalt(JIII)V"),
            require = 2)
    private static void farlands$saltedSeed(WorldgenRandom random, long seed, int x, int z, int salt) {
        var frame = FarRandom.frame();
        if (FarRandom.rebased(frame)) {
            random.setSeed(FarRandom.saltedSeed(seed, frame.absoluteChunkX(x), frame.absoluteChunkZ(z), salt));
        } else {
            random.setLargeFeatureWithSalt(seed, x, z, salt);
        }
    }

    @Inject(method = "legacyPillagerOutpostReducer", at = @At("HEAD"), cancellable = true)
    private static void farlands$outpostSeed(long seed, int salt, int x, int z, float probability,
            CallbackInfoReturnable<Boolean> callback) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return;
        }
        var gridX = frame.absoluteChunkX(x).shiftRight(4);
        var gridZ = frame.absoluteChunkZ(z).shiftRight(4);
        long gridSeed;
        if (FarRandom.fitsInt(gridX) && FarRandom.fitsInt(gridZ)) {
            gridSeed = gridX.intValue() ^ (gridZ.intValue() << 4);
        } else {
            gridSeed = FarRandom.seedCoordinate(gridX) ^ Long.rotateLeft(FarRandom.seedCoordinate(gridZ), 4);
        }
        var random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setSeed(gridSeed ^ seed);
        random.nextInt();
        callback.setReturnValue(random.nextInt((int) (1.0F / probability)) == 0);
    }
}
