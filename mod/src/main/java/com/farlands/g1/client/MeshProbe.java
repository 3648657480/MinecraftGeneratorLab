package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.slf4j.Logger;

/** Per-client-level counters shared by the section compiler and the client thread. */
public final class MeshProbe {
    public static final boolean ENABLED =
            Boolean.parseBoolean(System.getProperty("farlands.perf.meshProbe", "true"));
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long WINDOW = TimeUnit.SECONDS.toNanos(1);

    public interface PublishedLayer extends LayerLightEventListener {
        DataLayer farlands$publishedLayer(long key);
    }

    public interface PublishedStorage {
        DataLayer farlands$publishedLayer(long key);
    }

    public record Counts(int compiled, int redirty) {}

    private record Window(int compiled, int beforeSky, int beforeBlock, int compiledBeforeLight,
                          int emptySky, int emptyBlock) {}

    private long windowStart = System.nanoTime();
    private long firstEpoch;
    private int compiled;
    private int beforeSky;
    private int beforeBlock;
    private int compiledBeforeLight;
    private int emptySky;
    private int emptyBlock;
    private int compiledSinceSwitch;

    public void onCompile(LevelLightEngine engine, SectionPos section) {
        long key = section.asLong();
        int sky = layerState(engine.getLayerListener(LightLayer.SKY), key);
        int block = layerState(engine.getLayerListener(LightLayer.BLOCK), key);
        recordCompile(sky, block);
    }

    // A published empty DataLayer also represents legitimate zero light.
    private static int layerState(LayerLightEventListener listener, long key) {
        if (!(listener instanceof PublishedLayer published)) return 0;
        var data = published.farlands$publishedLayer(key);
        if (data == null) return -1;
        return data.isEmpty() ? 1 : 0;
    }

    private synchronized void recordCompile(int sky, int block) {
        compiled++;
        compiledSinceSwitch++;
        if (sky < 0) beforeSky++;
        if (block < 0) beforeBlock++;
        if (sky < 0 || block < 0) compiledBeforeLight++;
        if (sky > 0) emptySky++;
        if (block > 0) emptyBlock++;
    }

    public synchronized Counts frameSwitched() {
        var counts = new Counts(compiledSinceSwitch, 0);
        compiledSinceSwitch = 0;
        return counts;
    }

    public void flush(long now, long epoch) {
        if (now - windowStart < WINDOW) return;
        var counts = takeWindow();
        LOGGER.info("[MeshProbe] compiled={} beforeSky={} beforeBlock={} epoch={} compiledBeforeLight={} emptySky={} emptyBlock={} redirty=0 epochFrom={} probe=mesh-light-ready-v1",
                counts.compiled(), counts.beforeSky(), counts.beforeBlock(), epoch, counts.compiledBeforeLight(),
                counts.emptySky(), counts.emptyBlock(), firstEpoch);
        windowStart = now;
        firstEpoch = epoch;
    }

    private synchronized Window takeWindow() {
        var window = new Window(compiled, beforeSky, beforeBlock, compiledBeforeLight, emptySky, emptyBlock);
        compiled = beforeSky = beforeBlock = compiledBeforeLight = emptySky = emptyBlock = 0;
        return window;
    }
}
