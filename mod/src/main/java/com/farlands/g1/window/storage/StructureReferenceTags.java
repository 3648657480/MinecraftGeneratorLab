package com.farlands.g1.window.storage;

import com.farlands.g1.window.StructureColumnReferences;
import com.farlands.g1.window.WideColumnKey;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.math.BigInteger;
import java.util.Comparator;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;

/** The vanilla References long arrays continue to store the signed-int subset. */
public final class StructureReferenceTags {
    private static final String WIDE_REFERENCES = "farlands:wide_references";
    private static final BigInteger MAX_DISTANCE = BigInteger.valueOf(8);

    private StructureReferenceTags() {}

    public static void write(CompoundTag structures, Registry<Structure> registry,
            Map<Structure, LongSet> references) {
        var wide = new CompoundTag();
        for (var entry : references.entrySet()) {
            if (entry.getValue() instanceof StructureColumnReferences columns) {
                var list = new ListTag();
                columns.wideColumns().stream()
                        .sorted(Comparator.comparing(WideColumnKey::x).thenComparing(WideColumnKey::z))
                        .forEach(key -> {
                            var tag = new CompoundTag();
                            FramePositionTags.writeInteger(tag, "x", key.x(), true);
                            FramePositionTags.writeInteger(tag, "z", key.z(), true);
                            list.add(tag);
                        });
                if (!list.isEmpty()) {
                    wide.put(registry.getKey(entry.getKey()).toString(), list);
                }
            }
        }
        if (!wide.isEmpty()) {
            structures.put(WIDE_REFERENCES, wide);
        }
    }

    public static void read(CompoundTag structures, Registry<Structure> registry,
            WideColumnKey owner, Map<Structure, LongSet> references) {
        if (!owner.fitsInt()) {
            // A wide owner can still reference a nearby start on the int side of the boundary.
            // Check its range in absolute coordinates before passing the packed key to vanilla.
            structures.getCompoundOrEmpty("References").forEach((name, tag) -> {
                var structure = lookup(registry, name);
                if (structure != null) {
                    tag.asLongArray().ifPresent(keys -> {
                        var packed = new LongOpenHashSet();
                        for (long key : keys) {
                            var pos = ChunkPos.unpack(key);
                            if (withinRange(owner, new WideColumnKey(
                                    BigInteger.valueOf(pos.x()), BigInteger.valueOf(pos.z())))) {
                                packed.add(key);
                            }
                        }
                        references.put(structure, packed);
                    });
                }
            });
        }
        if (!structures.contains(WIDE_REFERENCES)) {
            return;
        }
        var wide = structures.getCompound(WIDE_REFERENCES)
                .orElseThrow(() -> invalid(owner, structures.get(WIDE_REFERENCES)));
        for (String name : wide.keySet()) {
            var structure = lookup(registry, name);
            if (structure == null) {
                continue;
            }
            for (var element : wide.getList(name).orElseThrow(() -> invalid(owner, wide.get(name)))) {
                var tag = element.asCompound().orElseThrow(() -> invalid(owner, element));
                var key = new WideColumnKey(
                        FramePositionTags.readInteger(tag, "x").orElseThrow(() -> invalid(owner, tag)),
                        FramePositionTags.readInteger(tag, "z").orElseThrow(() -> invalid(owner, tag)));
                if (key.fitsInt() || !withinRange(owner, key)) {
                    throw invalid(owner, key);
                }
                references.compute(structure, (type, packed) -> StructureColumnReferences.withWide(packed, key));
            }
        }
    }

    public static boolean hasWide(CompoundTag structures) {
        return structures.contains(WIDE_REFERENCES);
    }

    private static Structure lookup(Registry<Structure> registry, String name) {
        var id = Identifier.tryParse(name);
        return id == null ? null : registry.getValue(id);
    }

    private static boolean withinRange(WideColumnKey owner, WideColumnKey key) {
        return owner.x().subtract(key.x()).abs().compareTo(MAX_DISTANCE) <= 0
                && owner.z().subtract(key.z()).abs().compareTo(MAX_DISTANCE) <= 0;
    }

    private static IllegalArgumentException invalid(WideColumnKey owner, Object value) {
        return new IllegalArgumentException("[Frame] invalid wide structure reference owner=" + owner
                + " reference=" + value);
    }
}
