package com.farlands.g1.window.storage;

import com.farlands.g1.net.FrameChangePayloadCheck;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameStructureKeys;
import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.StructureColumnReferences;
import com.farlands.g1.window.WideColumnKey;
import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasureStructure;

public final class FrameCoordinateCheck {
    public static void main(String[] args) throws Exception {
        FrameChangePayloadCheck.run();
        BigInteger origin = BigInteger.ONE.shiftLeft(80);
        var frame = new FrameCoordinates(new Address(origin, BigInteger.ZERO, origin.negate()));
        var local = new ChunkPos(3, -4);
        var column = frame.absoluteChunk(local.x(), local.z());
        equal(new AbsoluteChunk(origin.add(BigInteger.valueOf(3)), origin.negate().subtract(BigInteger.valueOf(4))), column);
        equal(local.x(), frame.localChunkX(column.x()));
        equal(local.z(), frame.localChunkZ(column.z()));
        equal(new AbsoluteChunk(3, -4), FrameCoordinates.IDENTITY.absoluteChunk(3, -4));

        BigInteger blockX = origin.shiftLeft(4).add(BigInteger.valueOf(53));
        BigInteger blockZ = origin.shiftLeft(4).negate().subtract(BigInteger.valueOf(61));
        equal(blockX, frame.blocks().blockXFromLocal(53));
        equal(blockZ, frame.blocks().blockZFromLocal(-61));
        equal(53, frame.blocks().localBlockX(blockX));
        equal(-61, frame.blocks().localBlockZ(blockZ));
        overflow(blockX, () -> LocalFrame.absoluteNarrow(blockX, "block X"));
        overflow(column.x(), () -> FrameStructureKeys.absolutePosition(frame, local));
        equal(Long.MIN_VALUE, LocalFrame.absoluteNarrow(BigInteger.valueOf(Long.MIN_VALUE), "block Z"));

        // The sampler accepts wrapped locals and projects the exact origin into double.
        FarProjection.withGenerationOrigin(53, -61, blockX, blockZ, () -> {
            equal(blockX.add(BigInteger.ONE).doubleValue(), FarProjection.samplerX(54));
            equal(blockZ.subtract(BigInteger.ONE).doubleValue(), FarProjection.samplerZ(-62));
            return null;
        });
        equal(54.0, FarProjection.samplerX(54));

        BigInteger limit = BigInteger.ONE.shiftLeft(27);
        equal(true, FrameChunkStorage.usesRegion(limit, limit.negate()));
        equal(false, FrameChunkStorage.usesRegion(limit.add(BigInteger.ONE), BigInteger.ZERO));
        equal(false, FrameChunkStorage.usesRegion(BigInteger.ZERO, limit.negate().subtract(BigInteger.ONE)));

        var source = new CompoundTag();
        source.putInt("xPos", local.x());
        source.putInt("zPos", local.z());
        var entity = new CompoundTag();
        entity.putInt("x", 53);
        entity.putInt("y", 10);
        entity.putInt("z", -61);
        entity.putIntArray("flower_pos", new int[]{53, 10, -61});
        var entities = new ListTag();
        entities.add(entity);
        source.put("block_entities", entities);

        Path root = Files.createTempDirectory("farlands-frame-coordinate-check-");
        try {
            var store = new FarSectionStore(root);
            var snapshot = FramePositionTags.chunk(source, frame, true);
            var alias = new AbsoluteChunk(column.x().add(BigInteger.ONE.shiftLeft(64)), column.z());
            FrameChunkStorage.writeSidecar(store, column, snapshot);
            FrameChunkStorage.writeSidecar(store, alias, new CompoundTag());
            var reopened = new FarSectionStore(root);
            var loaded = FrameChunkStorage.readSidecar(reopened, column).orElseThrow();
            FrameChunkStorage.verifyLocation(loaded, column, local);
            equal(source, FramePositionTags.chunk(loaded, frame, false));
            var other = FrameChunkStorage.readSidecar(reopened, alias).orElseThrow();
            FrameChunkStorage.verifyLocation(other, alias, local);
            equal(false, other.contains("block_entities"));

            var legacyFrame = new FrameCoordinates(new Address(limit.shiftLeft(2), BigInteger.ZERO, limit.negate()));
            var legacyColumn = legacyFrame.absoluteChunk(local.x(), local.z());
            var legacy = FramePositionTags.chunk(source, legacyFrame, true);
            FrameChunkStorage.writeSidecar(store, legacyColumn, legacy);
            var legacyLoaded = FrameChunkStorage.readSidecar(reopened, legacyColumn).orElseThrow();
            equal(legacyColumn.x().longValueExact(), legacyLoaded.getLong("xPos").orElseThrow());
            equal(source, FramePositionTags.chunk(legacyLoaded, legacyFrame, false));
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        verifyStructureColumns();
        System.out.println("PASS frame-bigint-v1: block X=" + blockX + ", Z=" + blockZ
                + "; chunk=" + column + "; region boundary, distinct sidecars and legacy NBT");
    }

    private static void verifyStructureColumns() {
        var local = new ChunkPos(7, -4);
        var delta = BigInteger.ONE.shiftLeft(32);
        var frame = new FrameCoordinates(new Address(delta, BigInteger.ZERO, BigInteger.ZERO));
        var key = FrameStructureKeys.wideColumn(frame, local);
        equal(new WideColumnKey(new BigInteger("4294967303"), BigInteger.valueOf(-4)), key);
        equal(local.pack(), new ChunkPos(key.x().intValue(), key.z().intValue()).pack());
        var alias = new WideColumnKey(key.x().add(delta), key.z());
        equal(2, Set.of(key, alias).size());
        equal(local, FrameStructureKeys.localReference(frame, key));
        overflow(alias.x(), () -> FrameStructureKeys.localReference(frame, alias));

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var structure = new BuriedTreasureStructure(new Structure.StructureSettings(HolderSet.direct(), Map.of(),
                GenerationStep.Decoration.SURFACE_STRUCTURES, TerrainAdjustment.NONE));
        var registry = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
        var id = Identifier.withDefaultNamespace("g1_structure_check");
        Registry.register(registry, id, structure);
        registry.freeze();

        var boundary = new WideColumnKey(BigInteger.valueOf(Integer.MAX_VALUE).add(BigInteger.ONE),
                BigInteger.valueOf(Integer.MIN_VALUE));
        long packed = new ChunkPos(Integer.MAX_VALUE, Integer.MIN_VALUE).pack();
        var mixed = StructureColumnReferences.withWide(LongSet.of(packed), boundary);
        var structures = new CompoundTag();
        var legacy = new CompoundTag();
        legacy.putLongArray(id.toString(), new long[]{packed, local.pack()});
        structures.put("References", legacy);
        StructureReferenceTags.write(structures, registry, Map.of(structure, mixed));
        var loaded = new HashMap<Structure, LongSet>();
        StructureReferenceTags.read(structures, registry, boundary, loaded);
        equal(Set.of(boundary), ((StructureColumnReferences) loaded.get(structure)).wideColumns());
        equal(LongSet.of(packed), loaded.get(structure));

        var huge = new WideColumnKey(BigInteger.ONE.shiftLeft(80), BigInteger.ONE.shiftLeft(80).negate());
        StructureReferenceTags.write(structures, registry,
                Map.of(structure, StructureColumnReferences.withWide(null, huge)));
        loaded.clear();
        StructureReferenceTags.read(structures, registry, huge, loaded);
        equal(Set.of(huge), ((StructureColumnReferences) loaded.get(structure)).wideColumns());
        equal(LongSet.of(), loaded.get(structure));
        System.out.printf("PASS structure-wide-columns-v1 columns=%s/%s collidedPacked=%016x mixedBoundary=%s huge=%s%n",
                key, alias, local.pack(), boundary, huge);
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void overflow(BigInteger value, Runnable action) {
        try {
            action.run();
        } catch (ArithmeticException e) {
            if (e.getMessage().contains(value.toString())) {
                return;
            }
            throw new AssertionError("Missing out-of-range coordinate " + value, e);
        }
        throw new AssertionError("Expected out-of-range coordinate " + value);
    }
}
