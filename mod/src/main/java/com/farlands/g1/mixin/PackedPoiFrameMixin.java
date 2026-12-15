package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.PackedPoiFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.world.level.chunk.storage.SectionStorage$PackedChunk")
public abstract class PackedPoiFrameMixin implements PackedPoiFrame {
    @Unique private FrameCoordinates farlands$sourceFrame;

    @Override
    public FrameCoordinates farlands$readFrame() {
        return farlands$sourceFrame;
    }

    @Override
    public void farlands$setReadFrame(FrameCoordinates frame) {
        farlands$sourceFrame = frame;
    }
}
