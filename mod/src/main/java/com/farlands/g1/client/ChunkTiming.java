package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.slf4j.Logger;

/** Render-thread samples. Upload times measure the CPU submission path. */
public final class ChunkTiming {
    public static final boolean ENABLED =
            Boolean.parseBoolean(System.getProperty("farlands.client.chunkTiming", "true"));
    private static final Logger LOGGER = LogUtils.getLogger();
    private static ClientLevel level;
    private static long windowStart;
    private static long frameStart;
    private static long packetNs;
    private static long uploadNs;
    private static long totalPacketNs;
    private static long totalUploadNs;
    private static long worstFrameNs;
    private static long worstFramePacketNs;
    private static long worstFrameUploadNs;
    private static int frameCount;
    private static int packets;
    private static int maxCompileQueue;

    private ChunkTiming() {}

    public static void beginFrame(Minecraft minecraft) {
        if (!ENABLED) return;
        if (level != minecraft.level) {
            level = minecraft.level;
            resetWindow(System.nanoTime());
        }
        frameStart = level == null ? 0 : System.nanoTime();
        packetNs = 0;
        uploadNs = 0;
    }

    public static void packetApplied(long duration) {
        if (frameStart == 0) return;
        packets++;
        packetNs += duration;
    }

    public static void upload(long duration, int queued) {
        if (frameStart == 0) return;
        uploadNs += duration;
        maxCompileQueue = Math.max(maxCompileQueue, queued);
    }

    public static void endFrame() {
        if (frameStart == 0) return;
        long now = System.nanoTime();
        long elapsed = now - frameStart;
        frameStart = 0;
        frameCount++;
        totalPacketNs += packetNs;
        totalUploadNs += uploadNs;
        if (elapsed > worstFrameNs) {
            worstFrameNs = elapsed;
            worstFramePacketNs = packetNs;
            worstFrameUploadNs = uploadNs;
        }
        if (now - windowStart >= 2_000_000_000L) {
            LOGGER.info("[ClientChunks] version=chunk-timing-v1 loaded={} frames={} packets={} packetMs={} uploadMs={} "
                            + "compileQueueMax={} worstFrameMs={} worstFramePacketMs={} worstFrameUploadMs={}",
                    level.getChunkSource().getLoadedChunksCount(), frameCount, packets, ms(totalPacketNs),
                    ms(totalUploadNs), maxCompileQueue, ms(worstFrameNs), ms(worstFramePacketNs), ms(worstFrameUploadNs));
            resetWindow(now);
        }
    }

    private static void resetWindow(long now) {
        windowStart = now;
        frameCount = packets = maxCompileQueue = 0;
        totalPacketNs = totalUploadNs = worstFrameNs = worstFramePacketNs = worstFrameUploadNs = 0;
    }

    private static double ms(long ns) {
        return ns / 1_000_000.0;
    }
}
