package com.farlands.g1.mixin;

import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RegionFileStorage.class)
public interface RegionFileStorageFrameAccessor {
    @Accessor("folder")
    Path farlands$folder();

    @Invoker("getRegionFile")
    RegionFile farlands$getRegionFile(ChunkPos pos, boolean create) throws IOException;
}
