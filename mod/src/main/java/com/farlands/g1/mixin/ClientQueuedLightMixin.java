package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameLevel;
import com.farlands.g1.client.MeshProbe;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LayerLightSectionStorage.class)
abstract class ClientQueuedLightMixin implements MeshProbe.PublishedStorage {
    @Shadow @Final protected LightChunkGetter chunkSource;
    @Shadow protected abstract DataLayer getDataLayer(long key, boolean updating);

    @Override
    public DataLayer farlands$publishedLayer(long key) {
        // getDataLayerData also consults queuedSections, which meshes cannot see.
        return getDataLayer(key, false);
    }

    @Redirect(method = "markNewInconsistencies", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/lighting/DataLayerStorageMap;setLayer(JLnet/minecraft/world/level/chunk/DataLayer;)V"))
    private void farlands$trackPublishedLight(DataLayerStorageMap<?> storage, long key, DataLayer incoming) {
        // The vanilla queued replacement updates changedSections but schedules no post-publish notification.
        if (chunkSource instanceof net.minecraft.client.multiplayer.ClientChunkCache clientCache) {
            var level = Minecraft.getInstance().level;
            if (level != null && level.getChunkSource() == clientCache
                    && !farlands$sameLight(storage.getLayer(key), incoming)) {
                ((ClientFrameLevel) level).farlands$lightMeshDirty().lightChanged(key);
            }
        }
        storage.setLayer(key, incoming);
    }

    @Unique
    private static boolean farlands$sameLight(DataLayer previous, DataLayer incoming) {
        if (previous == incoming) return true;
        if (previous == null) return false;
        if (previous.isDefinitelyHomogenous()) return farlands$matchesUniform(incoming, previous.get(0, 0, 0));
        if (incoming.isDefinitelyHomogenous()) return farlands$matchesUniform(previous, incoming.get(0, 0, 0));
        return Arrays.equals(previous.getData(), incoming.getData());
    }

    @Unique
    private static boolean farlands$matchesUniform(DataLayer layer, int value) {
        if (layer.isDefinitelyHomogenous()) return layer.isDefinitelyFilledWith(value);
        byte packed = (byte) (value | (value << 4));
        for (byte sample : layer.getData()) {
            if (sample != packed) return false;
        }
        return true;
    }
}
