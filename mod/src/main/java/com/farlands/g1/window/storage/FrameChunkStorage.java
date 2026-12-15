package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameDiagnostics;
import com.mojang.logging.LogUtils;
import com.scalarwide.mc.WideChunkPos;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;

/** The boundary between frame-local chunk identities and persistent columns. */
public final class FrameChunkStorage {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BigInteger REGION_LIMIT = BigInteger.ONE.shiftLeft(27);
    private static final AtomicLong WRITES = new AtomicLong();
    private static long regionWrites;
    private static long sidecarWrites;

    private FrameChunkStorage() {}

    public static boolean usesRegion(AbsoluteChunk absolute) {
        return usesRegion(absolute.x(), absolute.z());
    }

    public static boolean usesRegion(BigInteger x, BigInteger z) {
        return x.abs().compareTo(REGION_LIMIT) <= 0 && z.abs().compareTo(REGION_LIMIT) <= 0;
    }

    public static boolean usesRegion(int x, int z) {
        int limit = REGION_LIMIT.intValueExact();
        return x >= -limit && x <= limit && z >= -limit && z <= limit;
    }

    public static CompoundTag toRegionTag(CompoundTag tag, AbsoluteChunk absolute) {
        tag.putInt("xPos", absolute.x().intValueExact());
        tag.putInt("zPos", absolute.z().intValueExact());
        return tag;
    }

    public static CompoundTag toLocalTag(CompoundTag tag, AbsoluteChunk absolute, ChunkPos local) {
        verifyLocation(tag, absolute, local);
        tag.putInt("xPos", local.x());
        tag.putInt("zPos", local.z());
        return tag;
    }

    public static void verifyLocation(CompoundTag tag, AbsoluteChunk absolute, ChunkPos local) {
        if (!FramePositionTags.readInteger(tag, "xPos").equals(Optional.of(absolute.x()))
                || !FramePositionTags.readInteger(tag, "zPos").equals(Optional.of(absolute.z()))) {
            throw new IllegalStateException("[Frame] storage location mismatch absolute=" + absolute
                    + " local=" + local + " storedX=" + tag.get("xPos") + " storedZ=" + tag.get("zPos"));
        }
    }

    public static Optional<CompoundTag> readSidecar(FarSectionStore store, AbsoluteChunk absolute) throws IOException {
        var bytes = store.loadChunk(WideChunkPos.of(absolute.x(), absolute.z()));
        if (bytes.isEmpty()) {
            return Optional.empty();
        }
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes.get()))) {
            return Optional.of(NbtIo.read(input));
        }
    }

    /** Called by the chunk map's serial IOWorker task. */
    public static void writeSidecar(FarSectionStore store, AbsoluteChunk absolute, CompoundTag tag) throws IOException {
        var key = WideChunkPos.of(absolute.x(), absolute.z());
        FramePositionTags.writeInteger(tag, "xPos", absolute.x(), false);
        FramePositionTags.writeInteger(tag, "zPos", absolute.z(), false);
        byte[] bytes = nbtBytes(tag);
        store.saveChunk(key, bytes);
        long sample = sampleWrite();
        if (sample != 0) {
            verifyWrite(sample, absolute, false, bytes, store.loadChunk(key).orElse(null));
        }
    }

    public static long sampleWrite() {
        if (!FrameDiagnostics.STORAGE) {
            return 0;
        }
        long written = WRITES.incrementAndGet();
        return written % 256 == 0 ? written : 0;
    }

    public static byte[] nbtBytes(CompoundTag tag) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(buffer)) {
            NbtIo.write(tag, output);
        }
        return buffer.toByteArray();
    }

    public static void verifyWrite(long written, AbsoluteChunk absolute, boolean region,
            byte[] expected, byte[] actual) throws IOException {
        int difference = actual == null ? 0 : Arrays.mismatch(expected, actual);
        if (difference != -1) {
            throw new IOException("[Frame] storage mismatch backend=" + (region ? "region" : "sidecar")
                    + " absolute=" + absolute + " expectedBytes=" + expected.length
                    + " actualBytes=" + (actual == null ? "missing" : actual.length)
                    + " firstDifference=" + difference);
        }
        synchronized (FrameChunkStorage.class) {
            if (region) {
                regionWrites++;
            } else {
                sidecarWrites++;
            }
            LOGGER.info("[Frame] storage ok n={} written={} region={} sidecar={}",
                    regionWrites + sidecarWrites, written, regionWrites, sidecarWrites);
        }
    }
}
