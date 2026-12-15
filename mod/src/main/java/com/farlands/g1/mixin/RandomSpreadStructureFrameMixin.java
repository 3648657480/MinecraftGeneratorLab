package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import java.math.BigInteger;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RandomSpreadStructurePlacement.class)
abstract class RandomSpreadStructureFrameMixin extends AbstractSpreadingStructurePlacement {
    protected RandomSpreadStructureFrameMixin(Vec3i locateOffset, FrequencyReductionMethod frequencyReductionMethod,
            float frequency, int salt, Optional<ExclusionZone> exclusionZone) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone);
    }

    @Inject(method = "getPotentialStructureChunk", at = @At("HEAD"), cancellable = true)
    private void farlands$absoluteSpreadCell(long seed, int x, int z, CallbackInfoReturnable<ChunkPos> callback) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return;
        }
        var placement = (RandomSpreadStructurePlacement) (Object) this;
        BigInteger spacing = BigInteger.valueOf(placement.spacing());
        BigInteger absoluteX = frame.absoluteChunkX(x);
        BigInteger absoluteZ = frame.absoluteChunkZ(z);
        int remainderX = absoluteX.mod(spacing).intValue();
        int remainderZ = absoluteZ.mod(spacing).intValue();
        BigInteger cellX = absoluteX.subtract(BigInteger.valueOf(remainderX)).divide(spacing);
        BigInteger cellZ = absoluteZ.subtract(BigInteger.valueOf(remainderZ)).divide(spacing);

        var random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setSeed(FarRandom.saltedSeed(seed, cellX, cellZ, salt()));
        int limit = placement.spacing() - placement.separation();
        int offsetX = placement.spreadType().evaluate(random, limit);
        int offsetZ = placement.spreadType().evaluate(random, limit);
        callback.setReturnValue(new ChunkPos(x - remainderX + offsetX, z - remainderZ + offsetZ));
    }
}
