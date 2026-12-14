package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.PackedPoiFrame;
import com.farlands.g1.window.storage.FramePositionTags;
import com.farlands.g1.window.storage.FrameRegionSidecar;
import com.farlands.g1.window.storage.VerticalSectionTags;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionStorage.class)
public abstract class SectionStorageFrameMixin {
    @Shadow @Final protected LevelHeightAccessor levelHeightAccessor;
    @Shadow protected abstract void setDirty(long key);

    @Unique
    private FrameCoordinates farlands$poiFrame() {
        return (Object) this instanceof PoiManager && levelHeightAccessor instanceof ServerLevel level
                ? FrameCoordinates.of(level) : null;
    }

    @Redirect(method = "tryRead", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;read(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> farlands$readPoi(SimpleRegionStorage storage, ChunkPos local) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null) return storage.read(local);
        var absolute = frame.absoluteChunk(local.x(), local.z());
        var read = FrameRegionSidecar.needsSidecar(absolute) ? FrameRegionSidecar.read(storage, absolute)
                : storage.read(farlands$regionColumn(absolute));
        return read
                .thenApply(result -> result.map(tag -> farlands$projectPoi(tag, frame)));
    }

    @Unique
    private CompoundTag farlands$projectPoi(CompoundTag source, FrameCoordinates frame) {
        if (levelHeightAccessor.getHeight() != 384) return FramePositionTags.poi(source, frame, false);
        var tag = source.copy();
        var sections = tag.getCompoundOrEmpty("Sections");
        var min = frame.absoluteSectionY(levelHeightAccessor.getMinSectionY());
        var max = frame.absoluteSectionY(levelHeightAccessor.getMaxSectionY());
        for (String key : java.util.List.copyOf(sections.keySet())) {
            var y = new java.math.BigInteger(key);
            if (y.compareTo(min) < 0 || y.compareTo(max) > 0) sections.remove(key);
        }
        return FramePositionTags.poi(tag, frame, false);
    }

    @Inject(method = "tryRead", at = @At("RETURN"), cancellable = true)
    private void farlands$rememberReadFrame(CallbackInfoReturnable<CompletableFuture<Optional<?>>> cir) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame != null) {
            cir.setReturnValue(cir.getReturnValue().thenApply(result -> {
                result.ifPresent(packed -> ((PackedPoiFrame) packed).farlands$setReadFrame(frame));
                return result;
            }));
        }
    }

    @Redirect(method = "unpackChunk(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/storage/SectionStorage$PackedChunk;)V",
            at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;get(I)Ljava/lang/Object;"))
    private Object farlands$translatePendingPoi(Int2ObjectMap<?> sections, int y, ChunkPos column,
            @Coerce Object packedChunk) {
        Object packed = sections.get(y);
        if (!(packed instanceof PoiSection.Packed section)) {
            return packed;
        }
        FrameCoordinates source = ((PackedPoiFrame) packedChunk).farlands$readFrame();
        FrameCoordinates current = farlands$poiFrame();
        if (source == null || current == null || source.equals(current)) {
            return packed;
        }
        return new PoiSection.Packed(section.isValid(), section.records().stream().map(record -> {
            BlockPos pos = record.pos();
            var moved = new BlockPos(current.blocks().localBlockX(source.blocks().blockXFromLocal(pos.getX())),
                    pos.getY(), current.blocks().localBlockZ(source.blocks().blockZFromLocal(pos.getZ())));
            return new PoiRecord.Packed(moved, record.poiType(), record.freeTickets());
        }).toList());
    }

    @Redirect(method = "writeChunk(Lnet/minecraft/world/level/ChunkPos;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> farlands$writePoi(SimpleRegionStorage storage, ChunkPos local, CompoundTag tag) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null) return storage.write(local, tag);
        var absolute = frame.absoluteChunk(local.x(), local.z());
        var saved = VerticalSectionTags.mark(FramePositionTags.poi(tag, frame, true), frame, levelHeightAccessor);
        return FrameRegionSidecar.needsSidecar(absolute) ? FrameRegionSidecar.write(storage, absolute, () -> saved)
                : storage.write(farlands$regionColumn(absolute), saved);
    }

    @Unique
    private static ChunkPos farlands$regionColumn(AbsoluteChunk absolute) {
        return new ChunkPos(absolute.x().intValueExact(), absolute.z().intValueExact());
    }

    @Redirect(method = "getOrCreate", at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object farlands$createPoi(Function<Object, Object> factory, Object callback, long key) {
        return factory.apply(farlands$poiDirty((Runnable) callback, key));
    }

    @Redirect(method = "lambda$unpackChunk$1", at = @At(value = "INVOKE", target = "Ljava/util/function/BiFunction;apply(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object farlands$unpackPoi(BiFunction<Object, Object, Object> unpacker,
            Object packed, Object callback, long key, Object original) {
        return unpacker.apply(packed, farlands$poiDirty((Runnable) callback, key));
    }

    @Unique
    private Runnable farlands$poiDirty(Runnable original, long key) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null) {
            return original;
        }
        SectionPos section = SectionPos.of(key);
        var x = frame.absoluteChunkX(section.x());
        var z = frame.absoluteChunkZ(section.z());
        int y = section.y();
        return () -> {
            FrameCoordinates current = farlands$poiFrame();
            setDirty(SectionPos.asLong(current.localChunkX(x), y, current.localChunkZ(z)));
        };
    }
}
