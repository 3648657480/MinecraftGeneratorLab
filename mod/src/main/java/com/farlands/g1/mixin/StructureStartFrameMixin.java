package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameStructureKeys.StartAccess;
import com.farlands.g1.window.MovingOrigin.Address;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureStart.class)
public abstract class StructureStartFrameMixin implements StartAccess {
    @Unique private AbsoluteChunk farlands$absoluteStart;
    @Unique private AbsoluteChunk farlands$monumentSeedColumn;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$rememberMonumentSeed(Structure structure, ChunkPos local, int references,
            PiecesContainer pieces, CallbackInfo callback) {
        if (structure instanceof OceanMonumentStructure && FarRandom.generationActive()) {
            farlands$monumentSeedColumn = FarRandom.frame().absoluteChunk(local.x(), local.z());
        }
    }

    @Inject(method = "createTag", at = @At("RETURN"))
    private void farlands$saveMonumentSeed(StructurePieceSerializationContext context, ChunkPos local,
            CallbackInfoReturnable<CompoundTag> callback) {
        if (farlands$monumentSeedColumn != null) {
            var tag = new CompoundTag();
            tag.putByteArray("x", farlands$monumentSeedColumn.x().toByteArray());
            tag.putByteArray("z", farlands$monumentSeedColumn.z().toByteArray());
            callback.getReturnValue().put("FarlandsMonumentSeedColumn", tag);
        }
    }

    @WrapOperation(method = "loadStaticStart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/structures/OceanMonumentStructure;"
                    + "regeneratePiecesAfterLoad(Lnet/minecraft/world/level/ChunkPos;J"
                    + "Lnet/minecraft/world/level/levelgen/structure/pieces/PiecesContainer;)"
                    + "Lnet/minecraft/world/level/levelgen/structure/pieces/PiecesContainer;"))
    private static PiecesContainer farlands$regenerateMonument(ChunkPos savedLocal, long seed, PiecesContainer pieces,
            Operation<PiecesContainer> original, StructurePieceSerializationContext context, CompoundTag data) {
        AbsoluteChunk absolute = farlands$readMonumentSeed(data);
        FrameCoordinates frame = FrameCoordinates.IDENTITY;
        if (absolute != null) {
            frame = new FrameCoordinates(new Address(absolute.x().subtract(BigInteger.valueOf(savedLocal.x())),
                    BigInteger.ZERO, absolute.z().subtract(BigInteger.valueOf(savedLocal.z()))));
        }
        return FarRandom.inFrame(frame, () -> original.call(savedLocal, seed, pieces));
    }

    @Inject(method = "loadStaticStart", at = @At("RETURN"))
    private static void farlands$restoreMonumentSeed(StructurePieceSerializationContext context, CompoundTag data,
            long seed, CallbackInfoReturnable<StructureStart> callback) {
        StructureStart start = callback.getReturnValue();
        if (start != null && start.isValid() && start.getStructure() instanceof OceanMonumentStructure) {
            ((StartAccess) (Object) start).farlands$setMonumentSeedColumn(farlands$readMonumentSeed(data));
        }
    }

    @Unique
    private static AbsoluteChunk farlands$readMonumentSeed(CompoundTag data) {
        if (!data.contains("FarlandsMonumentSeedColumn")) {
            return null;
        }
        var tag = data.getCompoundOrEmpty("FarlandsMonumentSeedColumn");
        byte[] x = tag.getByteArray("x").orElseThrow();
        byte[] z = tag.getByteArray("z").orElseThrow();
        return new AbsoluteChunk(new BigInteger(x), new BigInteger(z));
    }

    @Override
    public AbsoluteChunk farlands$absoluteStart() {
        return farlands$absoluteStart;
    }

    @Override
    public void farlands$setAbsoluteStart(AbsoluteChunk column) {
        farlands$absoluteStart = column;
    }

    @Override
    public AbsoluteChunk farlands$monumentSeedColumn() {
        return farlands$monumentSeedColumn;
    }

    @Override
    public void farlands$setMonumentSeedColumn(AbsoluteChunk column) {
        farlands$monumentSeedColumn = column;
    }
}
