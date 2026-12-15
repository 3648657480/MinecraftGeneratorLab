package com.farlands.g1.window;

import static com.farlands.g1.window.FrameSwitchGate.field;

import com.farlands.g1.window.storage.FramePositionTags;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import net.minecraft.world.level.block.entity.CreakingHeartBlockEntity;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.entity.TestInstanceBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.vibrations.VibrationInfo;
import net.minecraft.world.level.gameevent.vibrations.VibrationSelector;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;

/** Prepares frame-local state changes without invoking registration or scheduling callbacks. */
@SuppressWarnings("unchecked")
final class FrameSwitchState {
    private final FrameSwitch transaction;
    private final long blockDx;
    private final long blockDz;
    private final FrameCoordinates delta;
    private boolean sampledBe;
    private boolean sampledPoi;
    private boolean sampledTick;

    FrameSwitchState(FrameSwitch transaction, int dx, int dz) {
        this.transaction = transaction;
        blockDx = 16L * dx;
        blockDz = 16L * dz;
        delta = new FrameCoordinates(new MovingOrigin.Address(BigInteger.valueOf(dx),
                BigInteger.ZERO, BigInteger.valueOf(dz)));
    }

    private BlockPos shift(BlockPos pos) {
        return new BlockPos(Math.toIntExact(pos.getX() - blockDx), pos.getY(),
                Math.toIntExact(pos.getZ() - blockDz));
    }

    private Vec3 shift(Vec3 pos) {
        return pos.add(-blockDx, 0, -blockDz);
    }

    private void verify(String kind, BlockPos old, BlockPos actual) {
        BlockPos expected = shift(old);
        if (!expected.equals(actual)) {
            throw new IllegalStateException(kind + " old=" + old + " expected=" + expected + " actual=" + actual);
        }
    }

    void blockEntities(Iterable<? extends ChunkAccess> chunks) {
        Set<BlockEntity> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (ChunkAccess chunk : chunks) {
            if (chunk instanceof ImposterProtoChunk) {
                continue;
            }
            Map<BlockPos, BlockEntity> live = (Map<BlockPos, BlockEntity>) field(chunk, "blockEntities");
            for (BlockEntity entity : live.values()) {
                if (seen.add(entity)) {
                    moveBlockEntity(entity);
                }
            }
            rekeyBlocks(live, Function.identity());
            Map<BlockPos, CompoundTag> pending = (Map<BlockPos, CompoundTag>) field(chunk, "pendingBlockEntities");
            rekeyBlocks(pending, tag -> FramePositionTags.blockEntity(tag, delta, false));
            if (chunk instanceof LevelChunk) {
                rekeyBlocks((Map<BlockPos, ?>) field(chunk, "tickersInLevel"), Function.identity());
            }
        }
    }

    void blockEvents(ServerLevel level) {
        moveEvents((Collection<BlockEventData>) field(level, "blockEvents"));
        moveEvents((Collection<BlockEventData>) field(level, "blockEventsToReschedule"));
    }

    private <T> void rekeyBlocks(Map<BlockPos, T> target, Function<T, T> translate) {
        if (target.isEmpty()) {
            return;
        }
        Map<BlockPos, T> old = new LinkedHashMap<>(target);
        Map<BlockPos, T> moved = new LinkedHashMap<>();
        old.forEach((pos, value) -> moved.put(shift(pos), translate.apply(value)));
        transaction.change(() -> replace(target, moved), () -> replace(target, old));
    }

    private void moveBlockEntity(BlockEntity entity) {
        BlockPos old = entity.getBlockPos();
        transaction.set(entity, "worldPosition", shift(old));
        if (!sampledBe) {
            sampledBe = true;
            transaction.check(() -> verify("block entity", old, entity.getBlockPos()));
        }
        switch (entity) {
            case TheEndGatewayBlockEntity gateway -> moveBlockField(gateway, "exitPortal");
            case BeehiveBlockEntity hive -> moveHive(hive);
            case ConduitBlockEntity conduit -> {
                List<BlockPos> positions = (List<BlockPos>) field(conduit, "effectBlocks");
                replaceContents(positions, positions.stream().map(this::shift).toList());
            }
            case CreakingHeartBlockEntity heart -> {
                if (field(heart, "emitterTarget") instanceof Vec3 target) {
                    transaction.set(heart, "emitterTarget", shift(target));
                }
            }
            case TestInstanceBlockEntity test -> {
                List<TestInstanceBlockEntity.ErrorMarker> markers = test.getErrorMarkers();
                replaceContents((List<TestInstanceBlockEntity.ErrorMarker>) field(test, "errorMarkers"),
                        markers.stream().map(marker -> new TestInstanceBlockEntity.ErrorMarker(
                                shift(marker.pos()), marker.text())).toList());
            }
            case SculkCatalystBlockEntity catalyst -> moveCatalyst(catalyst);
            case VibrationSystem system -> moveVibrations(entity, system);
            default -> {}
        }
    }

    private void moveBlockField(Object owner, String name) {
        if (field(owner, name) instanceof BlockPos pos) {
            transaction.set(owner, name, shift(pos));
        }
    }

    private void moveHive(BeehiveBlockEntity hive) {
        moveBlockField(hive, "savedFlowerPos");
        for (Object stored : (List<?>) field(hive, "stored")) {
            var occupant = (BeehiveBlockEntity.Occupant) field(stored, "occupant");
            var entity = occupant.entityData();
            var tag = entity.copyTagWithoutId();
            FramePositionTags.hiveOccupant(tag, delta, false);
            transaction.set(stored, "occupant", new BeehiveBlockEntity.Occupant(
                    TypedEntityData.of(entity.type(), tag), occupant.ticksInHive(), occupant.minTicksInHive()));
        }
    }

    private void moveVibrations(BlockEntity entity, VibrationSystem system) {
        var user = system.getVibrationUser();
        movePositionSource(user);
        if (entity instanceof SculkSensorBlockEntity) {
            moveBlockField(user, "blockPos");
        }
        var data = system.getVibrationData();
        if (field(data, "currentVibration") instanceof VibrationInfo event) {
            transaction.set(data, "currentVibration", shift(event));
        }
        var selector = field(data, "selectionStrategy");
        var candidate = (Optional<?>) field(selector, "currentVibrationData");
        candidate.ifPresent(entry -> {
            var moved = new VibrationSelector(Optional.of(shift((VibrationInfo) field(entry, "event"))),
                    (long) field(entry, "tick"));
            transaction.set(selector, "currentVibrationData", field(moved, "currentVibrationData"));
        });
    }

    private void moveCatalyst(SculkCatalystBlockEntity catalyst) {
        var listener = field(catalyst, "catalystListener");
        movePositionSource(listener);
        var spreader = field(listener, "sculkSpreader");
        for (Object cursor : (List<?>) field(spreader, "cursors")) {
            moveBlockField(cursor, "pos");
        }
    }

    private void movePositionSource(Object listener) {
        if (field(listener, "positionSource") instanceof BlockPositionSource source) {
            // Record components cannot be written through Field or sun.misc.Unsafe.
            transaction.set(listener, "positionSource", new BlockPositionSource(shift(source.pos())));
        }
    }

    private VibrationInfo shift(VibrationInfo event) {
        return new VibrationInfo(event.gameEvent(), event.distance(), shift(event.pos()),
                event.uuid(), event.projectileOwnerUuid(), event.entity());
    }

    private <T> void replaceContents(Collection<T> target, List<T> moved) {
        if (target.isEmpty()) {
            return;
        }
        var old = new ArrayList<>(target);
        transaction.change(() -> replace(target, moved), () -> replace(target, old));
    }

    private void moveEvents(Collection<BlockEventData> events) {
        replaceContents(events, events.stream().map(event -> new BlockEventData(
                shift(event.pos()), event.block(), event.paramA(), event.paramB())).toList());
    }

    void pointsOfInterest(Object poi) {
        var sections = (Long2ObjectMap<Optional<PoiSection>>) field(poi, "storage");
        for (var section : sections.values()) {
            section.ifPresent(this::movePoiSection);
        }
        transaction.rekey(sections, transaction::shiftSection);
        try {
            // PoiManager shadows SectionStorage's index with its own column set.
            var loaded = SectionStorage.class.getDeclaredField("loadedChunks");
            loaded.setAccessible(true);
            transaction.rekeySet((LongSet) loaded.get(poi), transaction::shiftColumn);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read SectionStorage.loadedChunks", failure);
        }
        transaction.rekeySet((LongSet) field(poi, "loadedChunks"), transaction::shiftColumn);
        transaction.rekeySet((LongSet) field(poi, "dirtyChunks"), transaction::shiftColumn);
        transaction.rekey((Long2ObjectMap<?>) field(poi, "pendingLoads"), transaction::shiftColumn);
        Object tracker = field(poi, "distanceTracker");
        transaction.rekeyDistanceGraph(tracker, transaction::shiftSection);
        transaction.rekeyBytes(tracker, "levels", transaction::shiftSection);
    }

    private void movePoiSection(PoiSection section) {
        var records = ((Map<?, PoiRecord>) field(section, "records")).values();
        var byType = (Map<?, Set<PoiRecord>>) field(section, "byType");
        if (records.isEmpty() && byType.isEmpty()) {
            return;
        }
        // Vanilla can retain a record in byType after a conflicting add at the same position.
        Set<PoiRecord> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        seen.addAll(records);
        byType.values().forEach(seen::addAll);
        for (PoiRecord record : seen) {
            var old = record.getPos();
            transaction.set(record, "pos", shift(old));
            if (!sampledPoi) {
                sampledPoi = true;
                transaction.check(() -> verify("POI", old, record.pack().pos()));
            }
        }
        var index = (PoiSectionFrame) section;
        boolean old = index.farlands$needsRehash();
        transaction.change(() -> index.farlands$setNeedsRehash(true), () -> index.farlands$setNeedsRehash(old));
    }

    void scheduledTicks(Set<ChunkAccess> chunks, ServerLevel level) {
        Set<Object> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (ChunkAccess chunk : chunks) {
            if (!(chunk instanceof ImposterProtoChunk)) {
                moveTicks(chunk.getBlockTicks(), seen);
                moveTicks(chunk.getFluidTicks(), seen);
            }
        }
        moveLevelTicks(level.getBlockTicks(), seen);
        moveLevelTicks(level.getFluidTicks(), seen);
    }

    private void moveLevelTicks(Object ticks, Set<Object> seen) {
        var containers = (Long2ObjectMap<LevelChunkTicks<?>>) field(ticks, "allContainers");
        containers.values().forEach(container -> moveTicks(container, seen));
        transaction.rekey(containers, transaction::shiftColumn);
        var next = (Long2LongMap) field(ticks, "nextTickForContainer");
        var moved = new Long2LongOpenHashMap(next.size());
        moved.defaultReturnValue(next.defaultReturnValue());
        next.long2LongEntrySet().forEach(entry ->
                moved.put(transaction.shiftColumn(entry.getLongKey()), entry.getLongValue()));
        transaction.set(ticks, "nextTickForContainer", moved);
    }

    private void moveTicks(Object container, Set<Object> seen) {
        if (!seen.add(container)) {
            return;
        }
        if (container instanceof LevelChunkTicks<?> ticks && ticks.count() != 0) {
            var pending = (List<SavedTick<?>>) field(ticks, "pendingTicks");
            var queue = (PriorityQueue<ScheduledTick<?>>) field(ticks, "tickQueue");
            var moved = new PriorityQueue<>(Math.max(1, queue.size()), queue.comparator());
            queue.forEach(tick -> moved.add(shift(tick)));
            var movedPending = pending == null ? null : pending.stream().map(this::shift).toList();
            var index = new ObjectOpenCustomHashSet<>(ScheduledTick.UNIQUE_TICK_HASH);
            Set<ScheduledTick<?>> oldIndex = (Set<ScheduledTick<?>>) field(ticks, "ticksPerPosition");
            oldIndex.forEach(tick -> index.add(shift(tick)));
            transaction.set(ticks, "tickQueue", moved);
            transaction.set(ticks, "pendingTicks", movedPending);
            transaction.set(ticks, "ticksPerPosition", index);
            if (!sampledTick) {
                if (!queue.isEmpty()) {
                    sampleTick(queue.element().pos(), () -> ticks.peek().pos());
                } else {
                    sampleTick(pending.getFirst().pos(),
                            () -> ((List<SavedTick<?>>) field(ticks, "pendingTicks")).getFirst().pos());
                }
            }
        } else if (container instanceof ProtoChunkTicks<?> ticks && ticks.count() != 0) {
            var moved = new ArrayList<SavedTick<?>>();
            ticks.scheduledTicks().forEach(tick -> moved.add(shift(tick)));
            var index = new ObjectOpenCustomHashSet<>(SavedTick.UNIQUE_TICK_HASH);
            index.addAll(moved);
            transaction.set(ticks, "ticks", moved);
            transaction.set(ticks, "ticksPerPosition", index);
            if (!sampledTick) {
                sampleTick(ticks.scheduledTicks().getFirst().pos(),
                        () -> ticks.scheduledTicks().getFirst().pos());
            }
        }
    }

    private void sampleTick(BlockPos old, java.util.function.Supplier<BlockPos> actual) {
        sampledTick = true;
        transaction.check(() -> verify("scheduled tick", old, actual.get()));
    }

    private SavedTick<?> shift(SavedTick<?> tick) {
        return new SavedTick<>(tick.type(), shift(tick.pos()), tick.delay(), tick.priority());
    }

    private ScheduledTick<?> shift(ScheduledTick<?> tick) {
        return new ScheduledTick<>(tick.type(), shift(tick.pos()), tick.triggerTick(),
                tick.priority(), tick.subTickOrder());
    }

    private static <K, V> void replace(Map<K, V> target, Map<K, V> source) {
        target.clear();
        target.putAll(source);
    }

    private static <T> void replace(Collection<T> target, Collection<T> source) {
        target.clear();
        target.addAll(source);
    }
}
