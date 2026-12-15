package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBufAllocator;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import org.slf4j.Logger;

/** Client-thread diagnostics for the lighting at the loaded frontier. */
public final class LightRingProbe {
    // Temporarily default-on for the 2026-12-08 dark-ring flight; set
    // -Dfarlands.perf.lightRing=false to silence it again.
    public static final boolean ENABLED =
            Boolean.parseBoolean(System.getProperty("farlands.perf.lightRing", "false"));
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long WINDOW = TimeUnit.SECONDS.toNanos(1);
    private static final int FRONT_LIMIT = 16;

    private static long windowStart;
    private static int received;
    private static int noSky;
    private static int noBlock;
    private static int noSkyUpdate;
    private static int noBlockUpdate;
    private static int bytesMin = Integer.MAX_VALUE;
    private static int bytesMax;
    private static int bytesUnknown;
    private static int lastX;
    private static int lastZ;
    private static long clientTicks;

    private LightRingProbe() {}

    public static void received(ClientboundLevelChunkWithLightPacket packet, RegistryAccess registries) {
        long now = System.nanoTime();
        flushReceiveWindow(now);
        if (received == 0) windowStart = now;
        received++;
        lastX = packet.x();
        lastZ = packet.z();
        var light = packet.lightData();
        if (light.skyYMask().isEmpty()) {
            noSky++;
            if (light.emptySkyYMask().isEmpty()) noSkyUpdate++;
        }
        if (light.blockYMask().isEmpty()) {
            noBlock++;
            if (light.emptyBlockYMask().isEmpty()) noBlockUpdate++;
        }

        // Local connections pass packet objects, so there is no input buffer to measure there.
        var buffer = ByteBufAllocator.DEFAULT.heapBuffer();
        try {
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(
                    new RegistryFriendlyByteBuf(buffer, registries), packet);
            int bytes = buffer.writerIndex();
            bytesMin = Math.min(bytesMin, bytes);
            bytesMax = Math.max(bytesMax, bytes);
        } catch (RuntimeException ignored) {
            // Diagnostic sizing must not interrupt normal packet processing.
            bytesUnknown++;
        } finally {
            buffer.release();
        }
    }

    public static void flushReceiveWindow(long now) {
        if (received == 0 || now - windowStart < WINDOW) return;
        LOGGER.info("[LightRing] recv={} noSky={} noBlock={} bytesMin={} bytesMax={} lastColumn=({},{}) noSkyUpdate={} noBlockUpdate={} bytesUnknown={} probe=light-ring-v1",
                received, noSky, noBlock, bytesUnknown == received ? -1 : bytesMin,
                bytesUnknown == received ? -1 : bytesMax, lastX, lastZ, noSkyUpdate, noBlockUpdate, bytesUnknown);
        received = noSky = noBlock = noSkyUpdate = noBlockUpdate = bytesUnknown = bytesMax = 0;
        bytesMin = Integer.MAX_VALUE;
    }

    public static void clientTick(Minecraft minecraft) {
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null || player.level() != level || ++clientTicks % 20 != 0) return;

        var center = player.chunkPosition();
        var slots = ClientFrameSwitch.chunkSlots(ClientFrameSwitch.read(level.getChunkSource(), "storage"));
        var columns = new ChunkPos[FRONT_LIMIT];
        var distances = new long[FRONT_LIMIT];
        int count = 0;
        for (int i = 0; i < slots.length(); i++) {
            var chunk = slots.get(i);
            if (chunk == null) continue;
            var pos = chunk.getPos();
            long dx = (long) pos.x() - center.x();
            long dz = (long) pos.z() - center.z();
            long distance = dx * dx + dz * dz;
            int index = count;
            while (index > 0 && distance > distances[index - 1]) index--;
            if (index == FRONT_LIMIT) continue;
            count = Math.min(count + 1, FRONT_LIMIT);
            System.arraycopy(columns, index, columns, index + 1, count - index - 1);
            System.arraycopy(distances, index, distances, index + 1, count - index - 1);
            columns[index] = pos;
            distances[index] = distance;
        }

        var sample = new BlockPos.MutableBlockPos();
        int y = player.getBlockY();
        int skyMin = 15;
        int skyMax = 0;
        for (int i = 0; i < count; i++) {
            var pos = columns[i];
            sample.set(pos.getMiddleBlockX(), y, pos.getMiddleBlockZ());
            int sky = level.getBrightness(LightLayer.SKY, sample);
            skyMin = Math.min(skyMin, sky);
            skyMax = Math.max(skyMax, sky);
        }
        LOGGER.info("[LightRing] front tick={} edge={} skyMin={} skyMax={} center=({},{}) y={} epoch={}",
                clientTicks, count, count == 0 ? -1 : skyMin, count == 0 ? -1 : skyMax,
                center.x(), center.z(), y, ((ClientFrameLevel) level).farlands$frame().epoch());
    }
}
