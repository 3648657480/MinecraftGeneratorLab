package com.farlands.g1.mixin;

import com.farlands.g1.util.WideChunkKeys;
import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.y.FarChunkStore;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * Gate B: serves wide chunks from the sidecar (and keeps wide neighbours
 * consistent) before the vanilla region load.
 *
 * <p>Opt-in with {@code -Dfarlands.wide_chunk_save=true}. For any wide chunk
 * while the alias is active: sidecar if present, otherwise a fresh empty proto
 * chunk at the requested wide pos. Never falls through to the int region path,
 * which would construct an int ChunkPos and trip the "invalid location" check.</p>
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapFarChunkLoadMixin implements com.farlands.g1.y.WideLoadSupport {

    @Shadow @Final private ServerLevel level;

    @Override
    public boolean farlands$hasSidecar(ChunkPos pos) {
        return com.farlands.g1.util.FarConfig.wideChunkSave() && FarChunkStore.exists(this.level, pos);
    }

    @Inject(method = "applyStep", at = @At("RETURN"), cancellable = true)
    private void farlands$fingerprintGenerationStage(GenerationChunkHolder holder, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (!Boolean.getBoolean("farlands.testgen.stageFingerprints")) return;
        ChunkPos pos = holder.getPos();
        int x = pos.x();
        int z = pos.z();
        if (!((x == 5 && z == 1) || (x == 6 && z == 0) || (x == 7 && z == -2))) return;
        cir.setReturnValue(cir.getReturnValue().thenApply(chunk -> {
            long hash = 0xcbf29ce484222325L;
            var block = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int id = net.minecraft.world.level.block.Block.getId(
                                chunk.getBlockState(block.set(lx, y, lz)));
                        hash = (hash ^ id) * 0x100000001b3L;
                    }
                }
            }
            System.out.printf(java.util.Locale.ROOT, "[StageFingerprint] x=%d z=%d stage=%s blocks=%016x%n",
                    x, z, step.targetStatus(), hash);
            return chunk;
        }));
    }

    @Inject(method = "applyStep", at = @At("RETURN"), cancellable = true)
    private void farlands$applySidecarAtFull(GenerationChunkHolder holder, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (!com.farlands.g1.util.FarConfig.wideChunkSave()) {
            return;
        }
        if (step.targetStatus() != ChunkStatus.FULL) {
            return;
        }
        ChunkPos pos = holder.getPos();
        if (!WideIdentity.available()) {
            return;
        }
        WideChunkPos wide = WideIdentity.widePos(pos);
        boolean widePos = WideChunkPos.x(wide) != (int) WideChunkPos.x(wide)
            || WideChunkPos.z(wide) != (int) WideChunkPos.z(wide);
        if (!widePos) {
            return;
        }
        CompletableFuture<ChunkAccess> original = cir.getReturnValue();
        if (original != null) {
            cir.setReturnValue(original.thenApply(chunk -> {
                if (FarChunkStore.exists(this.level, pos)) {
                    FarChunkStore.applyTo(this.level, chunk);
                } else {
                    // S-line: a freshly generated wide chunk is persisted as soon as
                    // it reaches FULL, so /farlands wide load doubles as pregen.
                    FarChunkStore.save(this.level, chunk);
                }
                return chunk;
            }));
        }
    }

    @Inject(method = "scheduleChunkLoad", at = @At("HEAD"), cancellable = true)
    private void farlands$loadWideSidecar(ChunkPos pos,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (!com.farlands.g1.util.FarConfig.wideChunkSave()) {
            return;
        }
        if (!WideChunkKeys.aliasActive() || !WideIdentity.available()) {
            return;
        }
        WideChunkPos wide = WideIdentity.widePos(pos);
        boolean widePos = WideChunkPos.x(wide) != (int) WideChunkPos.x(wide)
            || WideChunkPos.z(wide) != (int) WideChunkPos.z(wide);
        if (!widePos) {
            return;
        }
        if (FarChunkStore.exists(this.level, pos)) {
            cir.setReturnValue(CompletableFuture.completedFuture(
                FarChunkStore.load(this.level, pos)));
        } else {
            cir.setReturnValue(CompletableFuture.completedFuture(
                new ProtoChunk(pos, UpgradeData.EMPTY, this.level,
                    this.level.palettedContainerFactory(), null)));
        }
    }
}
