package com.farlands.g1.client;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.window.SenderSample;
import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.FrameSwitch;
import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintCache;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.entity.TransientEntitySectionManager;
import org.slf4j.Logger;

public final class ClientFrameSwitch {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BigInteger FAR_TELEPORT_CHUNK_DELTA = BigInteger.valueOf(1_000_000);
    public static final boolean APPLY = Boolean.parseBoolean(System.getProperty("farlands.frame.clientApply", "true"));
    private static final boolean CLEAN = Boolean.parseBoolean(System.getProperty("farlands.frame.cleanSwitch", "true"));
    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    private record Pending(PacketProcessor processor, ClientPacketListener listener, ClientLevel level,
                           FrameChangePayload payload) {}
    private record Slot(int index, LevelChunk chunk) {}
    private record Column(LevelChunk chunk, ChunkPos shifted, boolean canonical) {}

    private ClientFrameSwitch() {}

    public static boolean enabled(Minecraft minecraft, ClientLevel level) {
        // The diagnostic origin path also sends FrameChange when runtime switching is disabled.
        var server = minecraft.getSingleplayerServer();
        return APPLY && CLEAN && level != null && server != null && !server.isPublished();
    }

    public static String describeOrigin(byte[] bytes) {
        return bytes.length == 0 ? "<empty>" : new BigInteger(bytes).toString();
    }

    public static void enqueue(PacketProcessor processor, ClientPacketListener listener, ClientLevel level,
                               FrameChangePayload payload) {
        PENDING.set(new Pending(processor, listener, level, payload));
    }

    public static boolean hasPending(PacketProcessor processor) {
        var pending = PENDING.get();
        return pending != null && pending.processor() == processor;
    }

    public static void processBoundary(Minecraft minecraft, PacketProcessor processor) {
        // Pause at each standalone marker and resume the same FIFO before client tick/extraction.
        processor.processQueuedPackets();
        while (hasPending(processor)) {
            var pending = PENDING.get();
            PENDING.remove();
            apply(minecraft, pending);
            processor.processQueuedPackets();
        }
        var level = minecraft.level;
        FrameSwitch.sampleClientColumns(level == null ? null : minecraft.getSingleplayerServer(),
                level == null ? null : level.dimension(), level == null ? -1 : level.getChunkSource().getLoadedChunksCount());
    }

    private static void apply(Minecraft minecraft, Pending pending) {
        long start = System.nanoTime();
        var packet = pending.payload();
        String x = describeOrigin(packet.originX());
        String y = describeOrigin(packet.originY());
        String z = describeOrigin(packet.originZ());
        var level = pending.level();
        int chunks = 0;
        int entities = 0;
        int dropped = 0;
        boolean ok = false;
        try {
            var origin = new Address(new BigInteger(packet.originX()), new BigInteger(packet.originY()),
                    new BigInteger(packet.originZ()));
            var frameLevel = (ClientFrameLevel) level;
            var previousView = minecraft.levelRenderer.viewArea();
            int sectionsBefore = previousView == null ? 0 : previousView.size();
            var player = minecraft.player;
            if (minecraft.level != level || minecraft.getConnection() != pending.listener()
                    || player == null || player.level() != level) {
                throw new IllegalStateException("frame no longer belongs to the active level");
            }
            var previous = frameLevel.farlands$frame();
            if (packet.epoch() <= previous.epoch()
                    || (previous.epoch() != 0 && packet.epoch() != Math.incrementExact(previous.epoch()))) {
                throw new IllegalStateException("unexpected epoch after " + previous);
            }
            BigInteger deltaX = origin.x().subtract(previous.origin().x());
            BigInteger deltaZ = origin.z().subtract(previous.origin().z());
            boolean farTeleport = !origin.y().equals(previous.origin().y())
                    || deltaX.abs().compareTo(FAR_TELEPORT_CHUNK_DELTA) > 0
                    || deltaZ.abs().compareTo(FAR_TELEPORT_CHUNK_DELTA) > 0;
            int dx = farTeleport ? 0 : LocalFrame.absoluteIntNarrow(deltaX, "client frame packet chunk delta X");
            int dz = farTeleport ? 0 : LocalFrame.absoluteIntNarrow(deltaZ, "client frame packet chunk delta Z");
            long bx = -16L * dx;
            long bz = -16L * dz;

            var cache = level.getChunkSource();
            List<Entity> loaded = new ArrayList<>();
            for (Entity entity : level.entitiesForRendering()) {
                if (entity != player) {
                    loaded.add(entity);
                }
            }
            loaded.addAll(level.dragonParts());
            entities = loaded.size() + 1;
            if (farTeleport) {
                // The server has unloaded the old frame. Its packed section keys cannot be
                // translated across this distance; discard caches before the absolute TP packet.
                frameLevel.farlands$drainFrameLightUpdates();
                Object storage = read(cache, "storage");
                var slots = chunkSlots(storage);
                List<ChunkPos> oldColumns = new ArrayList<>();
                for (int index = 0; index < slots.length(); index++) {
                    if (slots.get(index) != null) oldColumns.add(slots.get(index).getPos());
                }
                oldColumns.forEach(cache::drop);
                loaded.stream().filter(entity -> level.getEntity(entity.getId()) == entity)
                        .forEach(entity -> level.removeEntity(entity.getId(), Entity.RemovalReason.UNLOADED_TO_CHUNK));
                loaded.clear();
                cache.updateViewCenter(0, 0);
            }
            ClientRenderShift.ChunkRekey rekey = () -> {
                // Pre-marker light tasks capture old coordinates. Finish them before publishing.
                frameLevel.farlands$drainFrameLightUpdates();
                return rekeyChunkCache(level, cache, dx, dz, packet.epoch());
            };
            boolean shiftRender = !farTeleport && ClientRenderShift.ENABLED && ClientRenderShift.inGame(minecraft);
            var missing = shiftRender
                    ? ClientRenderShift.rekey(minecraft, packet.epoch(), dx, dz, rekey)
                    : rekey.run();
            dropped = missing.size();
            if (!missing.isEmpty()) {
                var server = minecraft.getSingleplayerServer();
                var dimension = level.dimension();
                var oldFrame = new FrameCoordinates(previous.origin());
                var absolute = missing.stream()
                        .map(pos -> oldFrame.absoluteChunk(pos.x(), pos.z())).toList();
                server.execute(() -> {
                    var serverLevel = server.getLevel(dimension);
                    if (serverLevel instanceof FrameSwitch.ResendAccess access) {
                        access.farlands$requestFrameResends(absolute);
                    }
                });
            }
            chunks = cache.getLoadedChunksCount();

            frameLevel.farlands$setFrame(new ClientFrameLevel.State(packet.epoch(), origin));
            if (!farTeleport) move(player, bx, bz);
            if (!farTeleport) {
                shiftLastSentPosition(player, "xLast", bx);
                shiftLastSentPosition(player, "zLast", bz);
            }
            for (Entity entity : loaded) {
                move(entity, bx, bz);
            }
            clearRenderEffects(minecraft, level);
            if (!shiftRender) {
                // Rebuild world meshes in the new frame without translating render or camera state.
                ClientRenderShift.reset(minecraft, packet.epoch());
            }
            var probe = frameLevel.farlands$meshProbe();
            frameLevel.farlands$lightMeshDirty().frameSwitched(packet.epoch(), dx, dz, sectionsBefore,
                    probe == null ? null : probe.frameSwitched());
            minecraft.particleEngine.clearParticles();
            minecraft.getSoundManager().stop();
            pending.listener().getConnection().send(
                    new ServerboundCustomPayloadPacket(new FrameAckPayload(packet.epoch())), future -> {
                        if (!future.isSuccess()) {
                            LOGGER.error("[Frame] ack send failed epoch={} origin={}", packet.epoch(), origin,
                                    future.cause());
                        }
                    });
            LOGGER.info("[Frame] resend-plan bulk={} keep={} dropped={} epoch={}",
                    FrameSwitch.ChunkResends.BULK, chunks, dropped, packet.epoch());
            ok = true;
            if (SenderSample.ENABLED && !farTeleport) {
                var kept = new HashSet<FrameCoordinates.AbsoluteChunk>();
                var slots = chunkSlots(read(cache, "storage"));
                var current = new FrameCoordinates(origin);
                for (int index = 0; index < slots.length(); index++) {
                    var chunk = slots.get(index);
                    if (chunk != null) {
                        var pos = chunk.getPos();
                        kept.add(current.absoluteChunk(pos.x(), pos.z()));
                    }
                }
                SenderSample.clientApplied(minecraft.getSingleplayerServer(), level.dimension(), packet.epoch(),
                        kept, dropped);
            }
        } catch (ReflectiveOperationException | RuntimeException | Error failure) {
            throw new IllegalStateException("[Frame] client apply failed epoch=" + packet.epoch()
                    + " origin=(" + x + "," + y + "," + z + ")", failure);
        } finally {
            LOGGER.info("[Frame] client apply epoch={} origin=({},{},{}) ms={} chunks={} dropped={} entities={} ok={}",
                    packet.epoch(), x, y, z, (System.nanoTime() - start) / 1_000_000,
                    chunks, dropped, entities, ok);
        }
    }

    private static void move(Entity entity, long bx, long bz) {
        var interpolation = entity.getInterpolation();
        interpolation.cancel();
        interpolation.interpolationTracker().clear();
        var base = entity.getPositionCodec().getBase();
        entity.setPos(entity.getX() + bx, entity.getY(), entity.getZ() + bz);
        entity.xo += bx;
        entity.zo += bz;
        entity.xOld += bx;
        entity.zOld += bz;
        entity.mainSupportingBlockPos = entity.mainSupportingBlockPos.map(pos -> new BlockPos(
                Math.toIntExact(pos.getX() + bx), pos.getY(), Math.toIntExact(pos.getZ() + bz)));
        entity.getPositionCodec().setBase(base.add(bx, 0, bz));
    }

    private static List<ChunkPos> rekeyChunkCache(ClientLevel level, ClientChunkCache cache, int dx, int dz, long epoch)
            throws ReflectiveOperationException {
        Object storage = read(cache, "storage");
        int centerX = Math.subtractExact((int) read(storage, "viewCenterX"), dx);
        int centerZ = Math.subtractExact((int) read(storage, "viewCenterZ"), dz);
        int range = (int) read(storage, "viewRange");
        var slots = chunkSlots(storage);
        // A: Hold every occupied slot before changing the ring or any chunk position.
        var snapshot = new ArrayList<Slot>();
        for (int i = 0; i < slots.length(); i++) {
            var chunk = slots.get(i);
            if (chunk != null) {
                snapshot.add(new Slot(i, chunk));
            }
        }

        var destinations = new Column[slots.length()];
        var dropped = new LinkedHashMap<ChunkPos, LevelChunk>();
        for (var entry : snapshot) {
            var chunk = entry.chunk();
            var pos = chunk.getPos();
            long x = (long) pos.x() - dx;
            long z = (long) pos.z() - dz;
            if (x != (int) x || z != (int) z) {
                dropped.putIfAbsent(pos, chunk);
                continue;
            }
            var shifted = new ChunkPos((int) x, (int) z);
            int target = slotIndex(shifted, range);
            var collision = destinations[target];
            boolean canonical = slotIndex(pos, range) == entry.index();
            // Prefer the old canonical slot when two entries map to the same ring index.
            if (collision == null || (canonical && !collision.canonical())) {
                destinations[target] = new Column(chunk, shifted, canonical);
                if (collision != null && collision.chunk() != chunk) {
                    dropped.putIfAbsent(collision.chunk().getPos(), collision.chunk());
                }
            } else if (collision.chunk() != chunk) {
                dropped.putIfAbsent(pos, chunk);
            }
        }
        var retained = new ArrayList<LevelChunk>();
        for (var column : destinations) {
            if (column != null) {
                dropped.remove(column.chunk().getPos());
                retained.add(column.chunk());
            }
        }
        if (!FrameSwitch.rekeyClientBlockEntities(retained, dx, dz)) {
            for (var chunk : retained) {
                dropped.put(chunk.getPos(), chunk);
            }
            java.util.Arrays.fill(destinations, null);
        }

        var entities = (TransientEntitySectionManager<?>) read(level, "entityStorage");
        var ticking = (LongSet) read(entities, "tickingChunks");
        var oldTicking = ticking.toLongArray();
        for (long key : oldTicking) {
            entities.stopTicking(ChunkPos.unpack(key));
        }
        var light = cache.getLightEngine();
        for (LevelChunk chunk : dropped.values()) {
            level.unload(chunk);
            removeColumnLight(level, light, chunk.getPos());
        }
        if (!dropped.isEmpty()) {
            light.runLightUpdates();
        }
        var lightMigration = FrameSwitch.rekeyClientLighting(light, dx, dz, LightRingProbe.ENABLED);

        for (String name : List.of("addedEmptySections", "removedEmptySections",
                "addedLoadedChunks", "removedLoadedChunks")) {
            for (var set : (LongOpenHashSet[]) read(storage, name)) {
                set.clear();
            }
        }
        ((Map<?, ?>) read(level, "tintCaches")).values()
                .forEach(value -> ((BlockTintCache) value).invalidateAll());
        Method added = storageMethod(storage, "onChunkAdded", LevelChunk.class);
        Field chunkCount = field(storage.getClass(), "chunkCount");

        // B: Empty the entire ring while the snapshot and plan retain the chunks.
        for (int i = 0; i < slots.length(); i++) {
            slots.set(i, null);
        }

        // C: Install the winners at their new keys.
        int count = 0;
        for (int i = 0; i < destinations.length; i++) {
            var column = destinations[i];
            if (column == null) {
                continue;
            }
            slots.set(i, column.chunk());
            added.invoke(storage, column.chunk());
            entities.startTicking(column.shifted());
            count++;
        }
        chunkCount.setInt(storage, count);
        cache.updateViewCenter(centerX, centerZ);
        if (lightMigration != null) {
            LOGGER.info("[LightRing] switch kept={} lightSections={} missing={} epoch={}",
                    count, lightMigration.migrated(), lightMigration.missing(), epoch);
        }
        return List.copyOf(dropped.keySet());
    }

    @SuppressWarnings("unchecked")
    static AtomicReferenceArray<LevelChunk> chunkSlots(Object storage) {
        return (AtomicReferenceArray<LevelChunk>) read(storage, "chunks");
    }

    private static int slotIndex(ChunkPos pos, int range) {
        return Math.floorMod(pos.z(), range) * range + Math.floorMod(pos.x(), range);
    }

    private static void removeColumnLight(ClientLevel level, LevelLightEngine light, ChunkPos pos) {
        for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
            var section = SectionPos.of(pos, y);
            light.queueSectionData(LightLayer.BLOCK, section, null);
            light.queueSectionData(LightLayer.SKY, section, null);
        }
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            light.updateSectionStatus(SectionPos.of(pos, y), true);
        }
    }

    private static void clearRenderEffects(Minecraft minecraft, ClientLevel level) throws IllegalAccessException {
        minecraft.hitResult = null;
        minecraft.crosshairPickEntity = null;
        if (minecraft.gameMode != null) {
            var mode = minecraft.gameMode;
            field(mode.getClass(), "isDestroying").setBoolean(mode, false);
            field(mode.getClass(), "destroyProgress").setFloat(mode, 0.0F);
            field(mode.getClass(), "destroyTicks").setFloat(mode, 0.0F);
        }
        ((Map<?, ?>) read(level, "destroyingBlocks")).clear();
        ((Map<?, ?>) read(level, "destructionProgress")).clear();
        ((Queue<?>) read(minecraft.levelExtractor, "transientBlockQueue")).clear();
        ((Map<?, ?>) read(minecraft.levelRenderer, "transientBlocks")).clear();
        ((Queue<?>) read(minecraft.levelRenderer, "transientBlockRemovalQueue")).clear();
    }

    private static void shiftLastSentPosition(LocalPlayer player, String name, double delta) throws IllegalAccessException {
        var coordinate = field(LocalPlayer.class, name);
        coordinate.setDouble(player, coordinate.getDouble(player) + delta);
    }

    private static Method storageMethod(Object storage, String name, Class<?>... types)
            throws NoSuchMethodException {
        var method = storage.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    static Field field(Class<?> type, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException failure) {
            throw new IllegalStateException("Missing 26.3 frame field: " + type.getName() + "." + name, failure);
        }
    }

    static Object read(Object owner, String name) {
        return read(field(owner.getClass(), name), owner);
    }

    private static Object read(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read frame field " + field, failure);
        }
    }
}
