package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameStructureKeys;
import com.farlands.g1.window.WideColumnKey;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.longs.Long2BooleanFunction;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureCheck.class)
public abstract class StructureCheckFrameMixin {
    @Shadow @Final private LevelHeightAccessor heightAccessor;
    @Shadow @Final private long seed;
    @Shadow @Final private static int MAX_CHUNKS_WITHOUT_STORED_STARTS;

    @Shadow private StructureCheckResult tryLoadFromStorage(ChunkPos local, Structure structure,
            boolean skipReferenced) { throw new AssertionError(); }

    @Shadow private StructureCheckResult checkStructureInfo(Object2IntMap<Structure> starts, Structure structure,
            boolean skipReferenced) { throw new AssertionError(); }

    @Shadow private void storeFullResults(long packed, Object2IntMap<Structure> starts) { throw new AssertionError(); }

    @Shadow private boolean canCreateStructure(ChunkPos local, Structure structure) { throw new AssertionError(); }

    @Unique private final ConcurrentHashMap<WideColumnKey, Object2IntMap<Structure>> farlands$wideStarts =
            new ConcurrentHashMap<>();
    @Unique private final Set<WideColumnKey> farlands$wideStorageMisses = ConcurrentHashMap.newKeySet();

    @Redirect(method = {"checkStart", "incrementReference"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ChunkPos;pack()J"),
            require = 2, allow = 2)
    private long farlands$absoluteCacheKey(ChunkPos local) {
        return FrameStructureKeys.absolutePosition(farlands$structureFrame(), local).pack();
    }

    @WrapMethod(method = "checkStart")
    private StructureCheckResult farlands$withCheckFrame(ChunkPos local, Structure structure,
            StructurePlacement placement, boolean skipReferenced, Operation<StructureCheckResult> original) {
        return FarRandom.inFrame(farlands$structureFrame(), () -> original.call(local, structure, placement, skipReferenced));
    }

    @Inject(method = "checkStart", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void farlands$checkWideStart(ChunkPos local, Structure structure, StructurePlacement placement,
            boolean skipReferenced, CallbackInfoReturnable<StructureCheckResult> cir) {
        var key = FrameStructureKeys.wideColumn(farlands$structureFrame(), local);
        if (key == null) {
            return;
        }
        var starts = farlands$wideStarts.get(key);
        if (starts != null) {
            cir.setReturnValue(checkStructureInfo(starts, structure, skipReferenced));
            return;
        }
        if (!farlands$wideStorageMisses.contains(key)) {
            var scanned = tryLoadFromStorage(local, structure, skipReferenced);
            if (scanned != null) {
                starts = farlands$wideStarts.get(key);
                cir.setReturnValue(starts == null ? scanned : checkStructureInfo(starts, structure, skipReferenced));
                return;
            }
            if (farlands$wideStorageMisses.size() >= MAX_CHUNKS_WITHOUT_STORED_STARTS) {
                farlands$wideStorageMisses.clear();
            }
            farlands$wideStorageMisses.add(key);
        }
        cir.setReturnValue(placement.applyAdditionalChunkRestrictions(local.x(), local.z(), seed)
                && canCreateStructure(local, structure)
                ? StructureCheckResult.CHUNK_LOAD_NEEDED : StructureCheckResult.START_NOT_PRESENT);
    }

    @Redirect(method = "onStructureLoad", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/StructureCheck;"
                    + "storeFullResults(JLit/unimi/dsi/fastutil/objects/Object2IntMap;)V"), require = 1, allow = 1)
    private void farlands$storeStarts(StructureCheck check, long localPacked, Object2IntMap<Structure> starts) {
        farlands$storeStarts(localPacked, starts, false);
    }

    @Redirect(method = "tryLoadFromStorage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/StructureCheck;"
                    + "storeFullResults(JLit/unimi/dsi/fastutil/objects/Object2IntMap;)V"), require = 1, allow = 1)
    private void farlands$storeScannedStarts(StructureCheck check, long localPacked, Object2IntMap<Structure> starts) {
        farlands$storeStarts(localPacked, starts, true);
    }

    @Unique
    private void farlands$storeStarts(long localPacked, Object2IntMap<Structure> starts, boolean scanned) {
        var frame = farlands$structureFrame();
        var key = frame.isIdentity() ? null : FrameStructureKeys.wideColumn(frame, ChunkPos.unpack(localPacked));
        if (key == null) {
            storeFullResults(FrameStructureKeys.absoluteReference(frame, localPacked), starts);
        } else {
            var result = starts.isEmpty() ? Object2IntMaps.<Structure>emptyMap() : starts;
            if (scanned) {
                // A disk result may complete after an authoritative chunk load or reference update.
                farlands$wideStarts.putIfAbsent(key, result);
            } else {
                farlands$wideStarts.put(key, result);
            }
            farlands$wideStorageMisses.remove(key);
        }
    }

    @Inject(method = "incrementReference", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void farlands$incrementWideReference(ChunkPos local, Structure structure, CallbackInfo ci) {
        var key = FrameStructureKeys.wideColumn(farlands$structureFrame(), local);
        if (key == null) {
            return;
        }
        farlands$wideStarts.compute(key, (column, starts) -> {
            // Copy on write so a reader never races an in-place update of an int map.
            var updated = starts == null ? new Object2IntOpenHashMap<Structure>()
                    : new Object2IntOpenHashMap<>(starts);
            updated.addTo(structure, 1);
            return updated;
        });
        farlands$wideStorageMisses.remove(key);
        ci.cancel();
    }

    @Redirect(method = "tryLoadFromStorage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/ChunkScanAccess;"
                    + "scanChunk(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/StreamTagVisitor;)"
                    + "Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$scanAbsolute(ChunkScanAccess scanner, ChunkPos local,
            StreamTagVisitor visitor) {
        var frame = farlands$structureFrame();
        if (frame.isIdentity()) {
            return scanner.scanChunk(local, visitor);
        }
        var level = (ServerLevel) heightAccessor;
        return ((FrameStructureKeys.StorageAccess) level.getChunkSource().chunkMap)
                .farlands$scanStructureChunk(scanner, frame.absoluteChunk(local.x(), local.z()), visitor);
    }

    @Redirect(method = "checkStart", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2BooleanMap;"
                    + "computeIfAbsent(JLit/unimi/dsi/fastutil/longs/Long2BooleanFunction;)Z"),
            require = 1, allow = 1)
    private boolean farlands$predictInCurrentFrame(Long2BooleanMap cache, long absoluteKey,
            Long2BooleanFunction predictor) {
        // Biome/placement prediction takes local coordinates. Keep the original prediction
        // cache for the zero frame and recompute predictions in shifted frames.
        return farlands$structureFrame().isIdentity()
                ? cache.computeIfAbsent(absoluteKey, predictor) : predictor.get(absoluteKey);
    }

    @Unique
    private FrameCoordinates farlands$structureFrame() {
        return heightAccessor instanceof ServerLevel server ? FrameCoordinates.of(server) : FrameCoordinates.IDENTITY;
    }
}
