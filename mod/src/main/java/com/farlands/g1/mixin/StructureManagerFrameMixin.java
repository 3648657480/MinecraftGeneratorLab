package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameStructureKeys;
import com.farlands.g1.window.StructureColumnReferences;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.Consumer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureManager.class)
public abstract class StructureManagerFrameMixin {
    @Shadow @Final private LevelAccessor level;

    @Inject(method = "setStartForStructure", at = @At("HEAD"))
    private void farlands$bindStart(Structure structure, StructureStart start, StructureAccess owner, CallbackInfo ci) {
        if (owner instanceof ChunkAccess chunk) {
            FrameStructureKeys.bindStart(start, FrameStructureKeys.frame(level), chunk.getPos());
        }
    }

    @Inject(method = "getStartForStructure", at = @At("RETURN"))
    private void farlands$checkStart(Structure structure, StructureAccess owner,
            CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        var frame = FrameStructureKeys.frame(level);
        if (!frame.isIdentity() && start != null && start.isValid() && owner instanceof ChunkAccess chunk) {
            FrameStructureKeys.checkStart(start, frame, chunk.getPos());
        }
    }

    @Redirect(method = "addReferenceForStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/StructureAccess;addReferenceForStructure("
                    + "Lnet/minecraft/world/level/levelgen/structure/Structure;J)V"), require = 1, allow = 1)
    private void farlands$storeAbsoluteReference(StructureAccess owner, Structure structure, long key) {
        var frame = FrameStructureKeys.frame(level);
        var wide = frame.isIdentity() ? null : FrameStructureKeys.wideColumn(frame, ChunkPos.unpack(key));
        if (wide == null) {
            owner.addReferenceForStructure(structure, FrameStructureKeys.absoluteReference(frame, key));
        } else if (owner instanceof ImposterProtoChunk) {
            // This view also ignores writes to the vanilla reference set.
            return;
        } else if (owner instanceof ChunkAccess chunk) {
            ((ChunkStructureReferencesAccessor) chunk).farlands$structureReferences()
                    .compute(structure, (type, packed) -> StructureColumnReferences.withWide(packed, wide));
        } else {
            throw new IllegalArgumentException("[Frame] unsupported structure reference owner for " + wide
                    + ": " + owner.getClass().getName());
        }
    }

    @Redirect(method = "fillStartsForStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ChunkPos;unpack(J)Lnet/minecraft/world/level/ChunkPos;"),
            require = 1, allow = 1)
    private ChunkPos farlands$lookupLocalStart(long key) {
        return FrameStructureKeys.localReference(FrameStructureKeys.frame(level), key);
    }

    @Inject(method = "fillStartsForStructure", at = @At("RETURN"), require = 1, allow = 1)
    private void farlands$fillWideStarts(Structure structure, LongSet references,
            Consumer<StructureStart> output, CallbackInfo ci) {
        if (references instanceof StructureColumnReferences columns) {
            var frame = FrameStructureKeys.frame(level);
            for (var key : columns.wideColumns()) {
                ChunkPos local = FrameStructureKeys.localReference(frame, key);
                StructureStart start = ((StructureManager) (Object) this).getStartForStructure(structure,
                        level.getChunk(local.x(), local.z(), ChunkStatus.STRUCTURE_STARTS));
                if (start != null && start.isValid()) {
                    output.accept(start);
                }
            }
        }
    }
}
