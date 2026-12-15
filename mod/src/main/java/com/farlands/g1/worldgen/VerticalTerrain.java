package com.farlands.g1.worldgen;

import java.math.BigInteger;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Keeps the complete vanilla Y domain available to interpolation, aquifers and surface rules. */
public final class VerticalTerrain {
    public interface Access {
        Column farlands$absoluteTerrain();
        void farlands$absoluteTerrain(Column absolute);
    }

    private VerticalTerrain() {}

    public static boolean intersects(NoiseBasedChunkGenerator generator, ChunkAccess chunk, BigInteger originY) {
        var settings = generator.generatorSettings().value().noiseSettings().clampToHeightAccessor(chunk);
        return settings.height() > 0
                && originY.compareTo(BigInteger.valueOf((long) settings.minY() - chunk.getMaxY())) >= 0
                && originY.compareTo(BigInteger.valueOf((long) settings.minY() + settings.height() - 1 - chunk.getMinY())) <= 0;
    }

    public static final class AbsoluteRegion extends WorldGenRegion {
        private final int originSectionY;
        private final Map<ChunkAccess, Column> columns = new IdentityHashMap<>();

        public AbsoluteRegion(ServerLevel level, StaticCache2D<GenerationChunkHolder> cache, ChunkStep step,
                ChunkAccess local, int originSectionY) {
            super(level, cache, step, local);
            this.originSectionY = originSectionY;
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
            var local = super.getChunk(x, z, status, load);
            return columns.computeIfAbsent(local, source -> {
                var column = ((Access) source).farlands$absoluteTerrain();
                if (column != null && column.originSectionY == originSectionY) return column;
                var snapshot = new Column(getLevel(), source, originSectionY);
                snapshot.restoreVisibleSections();
                return snapshot;
            });
        }

        public BlockPos localPos(BlockPos absolute) {
            return absolute.offset(0, -originSectionY * 16, 0);
        }

        public void finishDecoration() {
            for (var column : columns.values()) {
                for (var entity : column.getBlockEntities().values()) {
                    column.copyBlockEntityTag(entity.saveWithFullMetadata(getLevel().registryAccess()));
                }
            }
        }
    }

    public static final class Column extends ProtoChunk {
        private final ChunkAccess local;
        private final int originSectionY;
        private boolean projected;

        public Column(ServerLevel level, ChunkAccess local, int originSectionY) {
            super(local.getPos(), UpgradeData.EMPTY, LevelHeightAccessor.create(local.getMinY(), local.getHeight()),
                    level.palettedContainerFactory(), null);
            this.local = local;
            this.originSectionY = originSectionY;
        }

        public ChunkAccess publishBiomes() {
            setPersistedStatus(ChunkStatus.BIOMES);
            local.fillBiomesFromNoise((x, y, z) -> getNoiseBiome(x, y + originSectionY * 4, z));
            ((Access) local).farlands$absoluteTerrain(this);
            return local;
        }

        public void beginTerrain() {
            projected = false;
        }

        public ChunkAccess project() {
            // Ore features also write directly through BulkSectionAccess.
            // Sharing sections keeps those writes visible to the live chunk.
            for (int index = 0; index < local.getSectionsCount(); index++) {
                int source = absoluteIndex(index);
                if (source >= 0 && source < getSectionsCount()) {
                    local.getSections()[index] = getSection(source);
                    var offsets = getPostProcessing()[source];
                    if (offsets != null) local.addPackedPostProcess(offsets, index);
                }
            }
            Heightmap.primeHeightmaps(local, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
            local.markUnsaved();
            projected = true;
            setPersistedStatus(ChunkStatus.TERRAIN);
            ((Access) local).farlands$absoluteTerrain(this);
            return local;
        }

        private void restoreVisibleSections() {
            for (int index = 0; index < local.getSectionsCount(); index++) {
                int absolute = absoluteIndex(index);
                if (absolute >= 0 && absolute < getSectionsCount()) {
                    getSections()[absolute] = local.getSection(index);
                }
            }
            setPersistedStatus(local.getPersistedStatus());
            // Keep light updates on the live chunk when decorating a loaded neighbor.
            if (getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT)) {
                setPersistedStatus(ChunkStatus.FEATURES);
            }
            projected = true;
        }

        private int absoluteIndex(int localIndex) {
            return getSectionIndexFromSectionY(local.getSectionYFromSectionIndex(localIndex) + originSectionY);
        }

        private BlockPos localPos(BlockPos absolute) {
            return absolute.offset(0, -(originSectionY * 16), 0);
        }

        @Override
        public BlockState setBlockState(BlockPos pos, BlockState state, int flags) {
            if (projected && isInsideBuildHeight(pos) && local.isInsideBuildHeight(localPos(pos))) {
                var previous = local.setBlockState(localPos(pos), state, flags);
                if (previous != null) {
                    for (var entry : getHeightmaps()) {
                        entry.getValue().update(pos.getX() & 15, pos.getY(), pos.getZ() & 15, state);
                    }
                    local.markUnsaved();
                }
                return previous;
            }
            return super.setBlockState(pos, state, flags);
        }

        @Override
        public void markPosForPostProcessing(BlockPos pos) {
            super.markPosForPostProcessing(pos);
            if (projected && local.isInsideBuildHeight(localPos(pos))) {
                local.markPosForPostProcessing(localPos(pos));
            }
        }

        @Override
        public void setBlockEntityNbt(CompoundTag tag) {
            super.setBlockEntityNbt(tag);
            copyBlockEntityTag(tag);
        }

        private void copyBlockEntityTag(CompoundTag tag) {
            int y = tag.getIntOr("y", 0) - originSectionY * 16;
            if (projected && local.isInsideBuildHeight(y)) {
                var translated = tag.copy();
                translated.putInt("y", y);
                local.setBlockEntityNbt(translated);
            }
        }

        @Override
        public void removeBlockEntity(BlockPos pos) {
            super.removeBlockEntity(pos);
            if (projected && local.isInsideBuildHeight(localPos(pos))) {
                local.removeBlockEntity(localPos(pos));
            }
        }

        @Override
        public void addEntity(Entity entity) {
            if (!projected) {
                super.addEntity(entity);
            } else if (local.isInsideBuildHeight(localPos(entity.blockPosition()))) {
                entity.snapTo(entity.getX(), entity.getY() - originSectionY * 16, entity.getZ(),
                        entity.getYRot(), entity.getXRot());
                local.addEntity(entity);
            }
        }

        private <T> TickContainerAccess<T> translatedTicks(TickContainerAccess<T> target) {
            return new TickContainerAccess<>() {
                @Override
                public void schedule(ScheduledTick<T> tick) {
                    var pos = localPos(tick.pos());
                    if (local.isInsideBuildHeight(pos)) {
                        target.schedule(new ScheduledTick<>(tick.type(), pos, tick.triggerTick(),
                                tick.priority(), tick.subTickOrder()));
                    }
                }

                @Override
                public boolean hasScheduledTick(BlockPos pos, T type) {
                    return target.hasScheduledTick(localPos(pos), type);
                }

                @Override
                public int count() {
                    return target.count();
                }
            };
        }

        @Override
        public TickContainerAccess<Block> getBlockTicks() {
            return projected ? translatedTicks(local.getBlockTicks()) : super.getBlockTicks();
        }

        @Override
        public TickContainerAccess<Fluid> getFluidTicks() {
            return projected ? translatedTicks(local.getFluidTicks()) : super.getFluidTicks();
        }
    }
}
