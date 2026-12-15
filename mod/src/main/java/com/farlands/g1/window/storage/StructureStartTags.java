package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;

/** On-disk structure identity and the local column used by the saved pieces. */
public final class StructureStartTags {
    private static final String STARTS = "starts";
    private static final String CHUNK_X = "ChunkX";
    private static final String CHUNK_Z = "ChunkZ";
    private static final String WIDE_X = "FarlandsChunkX";
    private static final String WIDE_Z = "FarlandsChunkZ";
    private static final String SAVED_LOCAL = "FarlandsLocalChunk";

    private StructureStartTags() {}

    public static void write(CompoundTag structures, ChunkPos savedLocal, AbsoluteChunk absolute) {
        for (var entry : structures.getCompoundOrEmpty(STARTS).entrySet()) {
            if (entry.getValue() instanceof CompoundTag start && start.contains(CHUNK_X)) {
                // Signed big-endian two's complement, using BigInteger's byte-array format.
                start.putByteArray(WIDE_X, absolute.x().toByteArray());
                start.putByteArray(WIDE_Z, absolute.z().toByteArray());
                start.putIntArray(SAVED_LOCAL, new int[]{savedLocal.x(), savedLocal.z()});
                start.putInt(CHUNK_X, clampToInt(absolute.x()));
                start.putInt(CHUNK_Z, clampToInt(absolute.z()));
            }
        }
    }

    public static CompoundTag forLoad(CompoundTag structures, AbsoluteChunk owner) {
        CompoundTag starts = structures.getCompoundOrEmpty(STARTS);
        CompoundTag localStarts = null;
        for (var entry : starts.entrySet()) {
            if (!(entry.getValue() instanceof CompoundTag start)
                    || !(start.contains(WIDE_X) || start.contains(WIDE_Z) || start.contains(SAVED_LOCAL))) {
                continue;
            }
            String id = entry.getKey();
            var saved = new AbsoluteChunk(readCoordinate(start, WIDE_X, id), readCoordinate(start, WIDE_Z, id));
            if (!saved.equals(owner)) {
                throw new IllegalStateException("[Frame] structure start column mismatch: structure=" + id
                        + " saved=" + saved + " owner=" + owner);
            }
            int[] local = start.getIntArray(SAVED_LOCAL).filter(pair -> pair.length == 2)
                    .orElseThrow(() -> new IllegalStateException("[Frame] invalid " + SAVED_LOCAL
                            + " for structure=" + id));
            // Vanilla needs the saved local column before it loads the pieces (including monument regeneration).
            CompoundTag localStart = shallowCopy(start);
            localStart.putInt(CHUNK_X, local[0]);
            localStart.putInt(CHUNK_Z, local[1]);
            if (localStarts == null) {
                localStarts = shallowCopy(starts);
            }
            localStarts.put(id, localStart);
        }
        if (localStarts == null) {
            return structures;
        }
        CompoundTag localStructures = shallowCopy(structures);
        localStructures.put(STARTS, localStarts);
        return localStructures;
    }

    private static BigInteger readCoordinate(CompoundTag start, String key, String id) {
        return start.getByteArray(key).filter(bytes -> bytes.length != 0).map(BigInteger::new)
                .orElseThrow(() -> new IllegalStateException("[Frame] invalid " + key + " for structure=" + id));
    }

    private static int clampToInt(BigInteger value) {
        if (value.bitLength() <= 31) {
            return value.intValueExact();
        }
        return value.signum() < 0 ? Integer.MIN_VALUE : Integer.MAX_VALUE;
    }

    private static CompoundTag shallowCopy(CompoundTag source) {
        var copy = new CompoundTag();
        source.entrySet().forEach(entry -> copy.put(entry.getKey(), entry.getValue()));
        return copy;
    }
}
