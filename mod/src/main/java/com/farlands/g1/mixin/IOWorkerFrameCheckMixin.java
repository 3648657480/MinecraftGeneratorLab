package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameDiagnostics;
import com.farlands.g1.window.storage.FrameChunkStorage;
import com.farlands.g1.window.storage.VerticalChunkTags;
import com.farlands.g1.window.storage.VerticalSectionTags;
import java.io.IOException;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(IOWorker.class)
public abstract class IOWorkerFrameCheckMixin {
    @Redirect(method = "runStore", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/RegionFileStorage;"
                    + "write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)V"),
            require = 1, allow = 1)
    private void farlands$writeAndSample(RegionFileStorage storage, ChunkPos absolute, CompoundTag tag)
            throws IOException {
        if (tag != null && !SharedConstants.DEBUG_DONT_SAVE_WORLD) {
            String type = storage.info().type();
            if ("chunk".equals(type)) {
                tag = VerticalChunkTags.merge(storage.read(absolute), tag);
            } else if (VerticalSectionTags.needsMerge(tag)) {
                tag = VerticalSectionTags.merge(storage.read(absolute), tag, "poi".equals(type));
            }
        }
        storage.write(absolute, tag);
        if (!FrameDiagnostics.STORAGE || SharedConstants.DEBUG_DONT_SAVE_WORLD
                || tag == null || !"chunk".equals(storage.info().type())) {
            return;
        }
        long sample = FrameChunkStorage.sampleWrite();
        if (sample == 0) {
            return;
        }
        // Read the slot on the serial I/O worker before another write can replace it.
        byte[] expected = FrameChunkStorage.nbtBytes(tag);
        var region = ((RegionFileStorageFrameAccessor) (Object) storage).farlands$getRegionFile(absolute, false);
        try (var input = region == null ? null : region.getChunkDataInputStream(absolute)) {
            byte[] actual = input == null ? null : input.readNBytes(expected.length + 1);
            FrameChunkStorage.verifyWrite(sample, new AbsoluteChunk(absolute.x(), absolute.z()), true,
                    expected, actual);
        }
    }
}
