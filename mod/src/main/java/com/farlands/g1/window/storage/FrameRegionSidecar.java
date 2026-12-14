package com.farlands.g1.window.storage;

import com.farlands.g1.mixin.IOWorkerTaskInvoker;
import com.farlands.g1.mixin.RegionFileStorageFrameAccessor;
import com.farlands.g1.mixin.SimpleRegionStorageWorkerAccessor;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;

/** Absolute columns outside the vanilla region key range. Each storage owns its own sidecars. */
public final class FrameRegionSidecar {
    private FrameRegionSidecar() {}

    public static boolean needsSidecar(AbsoluteChunk column) {
        return column.x().bitLength() > 31 || column.z().bitLength() > 31;
    }

    public static CompletableFuture<Optional<CompoundTag>> read(SimpleRegionStorage storage, AbsoluteChunk column) {
        return submit(storage, () -> {
            Path path = path(storage, column);
            return read(path, column);
        });
    }

    private static Optional<CompoundTag> read(Path path, AbsoluteChunk column) throws IOException {
        try {
            var envelope = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            if (!FramePositionTags.readInteger(envelope, "x").equals(Optional.of(column.x()))
                    || !FramePositionTags.readInteger(envelope, "z").equals(Optional.of(column.z()))) {
                throw new IOException("Sidecar column mismatch at " + path + " for " + column);
            }
            return Optional.of(envelope.getCompound("data")
                    .orElseThrow(() -> new IOException("Missing sidecar data at " + path)));
        } catch (NoSuchFileException missing) {
            return Optional.empty();
        }
    }

    public static CompletableFuture<Void> write(SimpleRegionStorage storage, AbsoluteChunk column,
            Supplier<CompoundTag> tag) {
        return submit(storage, () -> {
            if (!SharedConstants.DEBUG_DONT_SAVE_WORLD) {
                var path = path(storage, column);
                var next = tag.get();
                if (VerticalSectionTags.needsMerge(next)) {
                    var previous = read(path, column).orElse(null);
                    next = VerticalSectionTags.merge(previous, next, next.contains("Sections"));
                }
                write(path, column, next);
            }
            return null;
        });
    }

    private static void write(Path path, AbsoluteChunk column, CompoundTag tag) throws IOException {
        if (tag == null) {
            Files.deleteIfExists(path);
            return;
        }
        var envelope = new CompoundTag();
        FramePositionTags.writeInteger(envelope, "x", column.x(), false);
        FramePositionTags.writeInteger(envelope, "z", column.z(), false);
        envelope.put("data", tag);
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "column-", ".tmp");
        try {
            NbtIo.writeCompressed(envelope, temp);
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static Path path(SimpleRegionStorage storage, AbsoluteChunk column) throws NoSuchAlgorithmException {
        byte[] key = (column.x() + ":" + column.z()).getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key));
        var regions = (RegionFileStorageFrameAccessor) (Object) worker(storage).farlands$storage();
        return regions.farlands$folder().resolve("farlands_columns").resolve(hash + ".nbt");
    }

    private static <T> CompletableFuture<T> submit(SimpleRegionStorage storage, Callable<T> operation) {
        // Share the region worker's queue so ordinary synchronization and close cover these operations.
        return worker(storage).farlands$submitTask(() -> {
            try {
                return CompletableFuture.completedFuture(operation.call());
            } catch (Exception failure) {
                return CompletableFuture.<T>failedFuture(failure);
            }
        }).thenCompose(result -> result);
    }

    private static IOWorkerTaskInvoker worker(SimpleRegionStorage storage) {
        return (IOWorkerTaskInvoker) ((SimpleRegionStorageWorkerAccessor) storage).farlands$worker();
    }
}
