package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameStructureGeometry;
import com.farlands.g1.window.FrameStructureKeys;
import com.farlands.g1.window.StructureColumnReferences;
import com.farlands.g1.window.WideColumnKey;
import com.farlands.g1.window.storage.FramePositionTags;
import com.farlands.g1.window.storage.VerticalChunkTags;
import com.farlands.g1.window.storage.StructureReferenceTags;
import com.farlands.g1.window.storage.StructureStartTags;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
public class SerializableChunkDataFrameMixin {
    @Shadow @Final private CompoundTag structureData;
    @Unique private int farlands$sectionCount;
    @Unique private FrameCoordinates farlands$snapshotFrame;

    @Shadow
    private static Map<Structure, StructureStart> unpackStructureStart(StructurePieceSerializationContext context,
            CompoundTag data, long seed) {
        throw new AssertionError();
    }

    @Shadow
    private static Map<Structure, LongSet> unpackStructureReferences(RegistryAccess registries, ChunkPos owner,
            CompoundTag data) {
        throw new AssertionError();
    }

    @Redirect(method = "read", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/SerializableChunkData;unpackStructureStart("
                    + "Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;"
                    + "Lnet/minecraft/nbt/CompoundTag;J)Ljava/util/Map;"), require = 1, allow = 1)
    private Map<Structure, StructureStart> farlands$readStartColumns(StructurePieceSerializationContext context,
            CompoundTag data, long seed, ServerLevel level, PoiManager poi, RegionStorageInfo storage, ChunkPos owner) {
        var absolute = FrameCoordinates.of(level).absoluteChunk(owner.x(), owner.z());
        return unpackStructureStart(context, StructureStartTags.forLoad(data, absolute), seed);
    }

    @Redirect(method = "read", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setAllStarts(Ljava/util/Map;)V"),
            require = 1, allow = 1)
    private void farlands$bindLoadedStarts(ChunkAccess chunk, Map<Structure, StructureStart> starts,
            ServerLevel level) {
        var frame = FrameCoordinates.of(level);
        ChunkPos owner = chunk.getPos();
        starts.replaceAll((structure, saved) -> {
            StructureStart start = FrameStructureGeometry.restore(saved, owner);
            FrameStructureKeys.bindStart(start, frame, owner);
            return start;
        });
        chunk.setAllStarts(starts);
    }

    @Redirect(method = "read", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/SerializableChunkData;unpackStructureReferences("
                    + "Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/ChunkPos;"
                    + "Lnet/minecraft/nbt/CompoundTag;)Ljava/util/Map;"),
            require = 1, allow = 1)
    private Map<Structure, LongSet> farlands$readAbsoluteReferences(RegistryAccess registries, ChunkPos localOwner,
            CompoundTag data, ServerLevel level) {
        var frame = FrameCoordinates.of(level);
        var wideOwner = FrameStructureKeys.wideColumn(frame, localOwner);
        Map<Structure, LongSet> references = wideOwner == null
                ? unpackStructureReferences(registries, FrameStructureKeys.absolutePosition(frame, localOwner), data)
                : new HashMap<>();
        if (wideOwner != null || StructureReferenceTags.hasWide(data)) {
            var absolute = frame.absoluteChunk(localOwner.x(), localOwner.z());
            StructureReferenceTags.read(data, registries.lookupOrThrow(Registries.STRUCTURE),
                    new WideColumnKey(absolute.x(), absolute.z()), references);
        }
        return references;
    }

    @Inject(method = "packStructureData", at = @At("RETURN"), require = 1, allow = 1)
    private static void farlands$writeWideReferences(StructurePieceSerializationContext context, ChunkPos owner,
            Map<Structure, StructureStart> starts, Map<Structure, LongSet> references,
            CallbackInfoReturnable<CompoundTag> cir) {
        if (references.values().stream().anyMatch(StructureColumnReferences.class::isInstance)) {
            StructureReferenceTags.write(cir.getReturnValue(), context.registryAccess().lookupOrThrow(Registries.STRUCTURE),
                    references);
        }
    }

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void farlands$capture(ServerLevel level, ChunkAccess chunk,
            CallbackInfoReturnable<SerializableChunkData> cir) {
        var frame = FrameCoordinates.of(level);
        if (cir.getReturnValue() != null) {
            var snapshot = (SerializableChunkDataFrameMixin) (Object) cir.getReturnValue();
            ChunkPos owner = chunk.getPos();
            StructureStartTags.write(snapshot.structureData, owner, frame.absoluteChunk(owner.x(), owner.z()));
            if (!frame.isIdentity()) {
                snapshot.farlands$snapshotFrame = frame;
                snapshot.farlands$sectionCount = chunk.getSectionsCount();
            }
        }
    }

    @Inject(method = "write", at = @At("RETURN"), cancellable = true)
    private void farlands$writeAbsolute(CallbackInfoReturnable<CompoundTag> cir) {
        if (farlands$snapshotFrame != null) {
            var tag = FramePositionTags.chunk(cir.getReturnValue(), farlands$snapshotFrame, true);
            cir.setReturnValue(VerticalChunkTags.save(tag, farlands$snapshotFrame, farlands$sectionCount));
        }
    }

    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag farlands$readLocal(CompoundTag tag, LevelHeightAccessor height,
            PalettedContainerFactory factory, CompoundTag original) {
        if (!(height instanceof ServerLevel level)) {
            return tag;
        }
        var frame = FrameCoordinates.of(level);
        return FramePositionTags.chunk(VerticalChunkTags.load(tag, frame, height), frame, false);
    }
}
