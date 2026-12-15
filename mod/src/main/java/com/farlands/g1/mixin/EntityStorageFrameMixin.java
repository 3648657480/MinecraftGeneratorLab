package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.storage.FrameEntityPositions;
import com.farlands.g1.window.storage.FrameRegionSidecar;
import com.farlands.g1.window.storage.VerticalSectionTags;
import com.farlands.g1.window.MovingOrigin.Address;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(EntityStorage.class)
public class EntityStorageFrameMixin {
    @Shadow @Final private ServerLevel level;
    @Unique private boolean farlands$reportedPosition;
    @Unique private final Set<Address> farlands$emptyWideColumns = ConcurrentHashMap.newKeySet();

    @Unique
    private static ChunkPos farlands$regionColumn(AbsoluteChunk absolute) {
        return new ChunkPos(absolute.x().intValueExact(), absolute.z().intValueExact());
    }

    @Unique
    private AbsoluteChunk farlands$absolute(ChunkPos local) {
        return FrameCoordinates.of(level).absoluteChunk(local.x(), local.z());
    }

    @Unique
    private Address farlands$emptyKey(long key) {
        var frame = FrameCoordinates.of(level);
        var local = ChunkPos.unpack(key);
        var column = frame.absoluteChunk(local.x(), local.z());
        return new Address(column.x(), frame.sectionOrigin().y(), column.z());
    }

    @Redirect(method = "loadEntities", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/LongSet;contains(J)Z"))
    private boolean farlands$isEmpty(LongSet cache, long key) {
        return farlands$emptyWideColumns.contains(farlands$emptyKey(key));
    }

    @Redirect(method = {"storeEntities", "lambda$loadEntities$0"}, at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/LongSet;add(J)Z"))
    private boolean farlands$markEmpty(LongSet cache, long key) {
        return farlands$emptyWideColumns.add(farlands$emptyKey(key));
    }

    @Redirect(method = "storeEntities", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/LongSet;remove(J)Z"))
    private boolean farlands$clearEmpty(LongSet cache, long key) {
        var column = farlands$absolute(ChunkPos.unpack(key));
        return farlands$emptyWideColumns.removeIf(empty -> empty.x().equals(column.x()) && empty.z().equals(column.z()));
    }

    @Redirect(method = "loadEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;read(Lnet/minecraft/world/level/ChunkPos;)"
                    + "Ljava/util/concurrent/CompletableFuture;"), require = 1, allow = 1)
    private CompletableFuture<Optional<CompoundTag>> farlands$readAbsolute(SimpleRegionStorage storage,
            ChunkPos local) {
        if (FrameCoordinates.of(level).isIdentity()) return storage.read(local);
        var column = farlands$absolute(local);
        if (!FrameRegionSidecar.needsSidecar(column)) return storage.read(farlands$regionColumn(column));
        return FrameRegionSidecar.read(storage, column).thenApply(result -> result.map(tag -> {
            // The sidecar header verifies the absolute column before handing the local key to vanilla.
            tag.store("Position", ChunkPos.CODEC, local);
            return tag;
        }));
    }

    @Redirect(method = "lambda$loadEntities$0", at = @At(value = "INVOKE", target =
            "Ljava/util/Objects;equals(Ljava/lang/Object;Ljava/lang/Object;)Z"), require = 1, allow = 1)
    private boolean farlands$checkAbsoluteColumn(Object local, Object saved) {
        if (FrameCoordinates.of(level).isIdentity()) return Objects.equals(local, saved);
        var column = farlands$absolute((ChunkPos) local);
        return Objects.equals(FrameRegionSidecar.needsSidecar(column) ? local : farlands$regionColumn(column), saved);
    }

    @Redirect(method = "storeEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;"
                    + "Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$deleteAbsolute(SimpleRegionStorage storage, ChunkPos local,
            Supplier<CompoundTag> empty) {
        var frame = FrameCoordinates.of(level);
        var column = farlands$absolute(local);
        var key = farlands$emptyKey(local.pack());
        Supplier<CompoundTag> snapshot = empty;
        if (level.getHeight() == 384) {
            var tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
            tag.put("Entities", new ListTag());
            if (!FrameRegionSidecar.needsSidecar(column)) tag.store("Position", ChunkPos.CODEC, farlands$regionColumn(column));
            VerticalSectionTags.mark(tag, frame, level);
            snapshot = () -> tag;
        }
        var write = FrameRegionSidecar.needsSidecar(column) ? FrameRegionSidecar.write(storage, column, snapshot)
                : storage.write(farlands$regionColumn(column), snapshot);
        return write.whenComplete((result, failure) -> {
            if (failure != null) farlands$emptyWideColumns.remove(key);
        });
    }

    @Redirect(method = "storeEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;"
                    + "Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$writeAbsolute(SimpleRegionStorage storage, ChunkPos local,
            CompoundTag tag) {
        var frame = FrameCoordinates.of(level);
        VerticalSectionTags.mark(tag, frame, level);
        var column = frame.absoluteChunk(local.x(), local.z());
        if (FrameRegionSidecar.needsSidecar(column)) {
            tag.remove("Position");
            FrameEntityPositions.exactEntities(tag, "Entities", frame, true);
            return FrameRegionSidecar.write(storage, column, () -> tag);
        }
        ChunkPos absolute = farlands$regionColumn(column);
        tag.store("Position", ChunkPos.CODEC, absolute);
        FrameEntityPositions.entities(tag, "Entities", frame, true);
        return storage.write(absolute, tag);
    }

    @Redirect(method = "lambda$loadEntities$0", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/TagValueInput;create(Lnet/minecraft/util/ProblemReporter;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)"
                    + "Lnet/minecraft/world/level/storage/ValueInput;"), require = 1, allow = 1)
    private ValueInput farlands$decodeLocal(ProblemReporter reporter, HolderLookup.Provider registries,
            CompoundTag tag) {
        // FrameSwitchGate drains entity loads before changing the published frame.
        var frame = FrameCoordinates.of(level);
        tag = VerticalSectionTags.loadEntities(tag, frame, level);
        if (!frame.isIdentity()) {
            tag = tag.copy();
            FrameEntityPositions.exactEntities(tag, "Entities", frame, false);
        }
        return TagValueInput.create(reporter, registries, tag);
    }

    @Inject(method = "lambda$loadEntities$0", at = @At(value = "NEW",
            target = "net/minecraft/world/level/entity/ChunkEntities"),
            locals = LocalCapture.CAPTURE_FAILHARD, require = 1, allow = 1)
    private void farlands$verifyLoaded(ChunkPos local, Optional<CompoundTag> source,
            CallbackInfoReturnable<ChunkEntities<Entity>> cir, CompoundTag upgraded,
            ProblemReporter.ScopedCollector reporter, ValueInput input, ValueInput.ValueInputList entries,
            List<Entity> loaded) {
        var frame = FrameCoordinates.of(level);
        if (frame.isIdentity() || loaded.isEmpty()) {
            return;
        }
        Map<UUID, Vec3> expected = new HashMap<>();
        boolean wide = FrameRegionSidecar.needsSidecar(frame.absoluteChunk(local.x(), local.z()));
        for (var element : upgraded.getListOrEmpty("Entities")) {
            if (element instanceof CompoundTag entity) {
                entity.read("UUID", UUIDUtil.CODEC).ifPresent(uuid ->
                        (wide ? FrameEntityPositions.readExact(entity, frame) : entity.read("Pos", Vec3.CODEC))
                                .ifPresent(pos -> expected.put(uuid, pos)));
            }
        }
        for (Entity entity : loaded) {
            Vec3 saved = expected.get(entity.getUUID());
            if (saved != null) {
                double error = wide ? FrameEntityPositions.verifyLocal(entity, saved)
                        : FrameEntityPositions.verify(entity, saved, frame);
                if (!farlands$reportedPosition && entity instanceof net.minecraft.world.entity.Mob) {
                    farlands$reportedPosition = true;
                    FrameEntityPositions.report(entity, error);
                }
            }
        }
    }
}
