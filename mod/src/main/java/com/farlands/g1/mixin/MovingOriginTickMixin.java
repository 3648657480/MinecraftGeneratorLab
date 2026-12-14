package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.window.BootTiming;
import com.farlands.g1.window.BootTiming.Phase;
import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameSwitch;
import com.farlands.g1.window.FrameSwitchGate;
import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.LoadingWindow;
import com.farlands.g1.window.MovingOrigin;
import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.MovingOrigin.Origin;
import com.farlands.g1.window.MovingOriginColumnLoader;
import com.farlands.g1.window.Section;
import com.farlands.g1.window.SenderSample;
import com.farlands.g1.window.storage.MovingOriginStorage;
import com.mojang.datafixers.DataFixer;
import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import net.minecraft.world.level.storage.ServerLevelData;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public class MovingOriginTickMixin implements FrameCoordinates.Access, FrameSwitch.ResendAccess,
        SenderSample.EpochAccess, com.farlands.g1.window.FarTeleport.Access {
    @Unique private static final boolean FARLANDS_TP_TICK_TAIL =
            Boolean.parseBoolean(System.getProperty("farlands.tp.tickTail", "false"));
    @Unique private com.farlands.g1.window.FarTeleport farlands$pendingTeleport;

    @Override
    public void farlands$requestTeleport(com.farlands.g1.window.FarTeleport request)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (farlands$pendingTeleport != null) {
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(
                    net.minecraft.network.chat.Component.literal("A destination-frame teleport is already pending")).create();
        }
        farlands$clearColumnLoader((ServerLevel) (Object) this);
        request.retainSource();
        farlands$pendingTeleport = request;
    }

    @Override
    public boolean farlands$deferEagerSaves() {
        return farlands$pendingTeleport != null && farlands$pendingTeleport.deferEagerSaves();
    }

    @Override
    public com.farlands.g1.window.FarTeleport farlands$unloadingTeleport() {
        return farlands$pendingTeleport != null && farlands$pendingTeleport.isUnloading()
                ? farlands$pendingTeleport : null;
    }

    @Override
    public void farlands$publishTeleportFrame(FrameCoordinates frame) {
        farlands$publishFrame(frame, Math.incrementExact(farlands$frameEpoch));
        farlands$lastFrameOrigin = frame.sectionOrigin();
        farlands$sendFrameChange((ServerLevel) (Object) this, frame.sectionOrigin(), farlands$frameEpoch);
        farlands$pendingTeleport.sendMarker(farlands$frameEpoch);
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void farlands$tickFarTeleportAtHead(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (!FARLANDS_TP_TICK_TAIL) farlands$tickFarTeleport();
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    private void farlands$tickFarTeleportAtReturn(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (FARLANDS_TP_TICK_TAIL) farlands$tickFarTeleport();
    }

    @Unique
    private void farlands$tickFarTeleport() {
        if (farlands$pendingTeleport != null && farlands$pendingTeleport.tick()) {
            farlands$pendingTeleport = null;
        }
    }

    @Inject(method = "save", at = @At("HEAD"))
    private void farlands$cancelTeleportBeforeSave(net.minecraft.util.ProgressListener progress,
            boolean flush, boolean skipSave, CallbackInfo ci) {
        if (farlands$pendingTeleport != null) {
            farlands$pendingTeleport.cancel("level save interrupted the pending teleport");
            farlands$pendingTeleport = null;
        }
    }
    @Unique private static final Logger FARLANDS_MOVING_ORIGIN_LOGGER = LogUtils.getLogger();
    @Unique private static final int FARLANDS_MIN_WINDOW_RADIUS = 8;
    @Unique private static final int FARLANDS_ORIGIN_HYSTERESIS = 4;
    @Unique private static final int FARLANDS_GATE_INTERVAL_TICKS = 10;
    @Unique private static final boolean FARLANDS_GATE_PROBE =
            Boolean.getBoolean("farlands.frame.gate.probe");
    @Unique private static final boolean FARLANDS_CLEAN_SWITCH =
            Boolean.parseBoolean(System.getProperty("farlands.frame.cleanSwitch", "true"));
    @Unique private static final boolean FARLANDS_CLIENT_APPLY =
            Boolean.parseBoolean(System.getProperty("farlands.frame.clientApply", "true"));
    @Unique private static final boolean FARLANDS_LOAD_COLUMNS =
            false;

    @Unique private volatile FrameCoordinates farlands$runtimeFrame = FrameCoordinates.IDENTITY;
    @Unique private long farlands$switchDeferred;
    @Unique private int farlands$lastGateTick = -FARLANDS_GATE_INTERVAL_TICKS;
    @Unique private final Map<String, Long> farlands$deferReasons = new LinkedHashMap<>();
    @Unique private MovingOriginColumnLoader farlands$columnLoader;
    @Unique private LoadingWindow farlands$loadingWindow;
    @Unique private MovingOrigin<Section> farlands$movingOrigin;
    @Unique private int farlands$windowRadius;
    @Unique private FrameSwitch.ChunkResends farlands$chunkResends;
    @Unique private boolean farlands$reportedMissingCenter;
    @Unique private MovingOriginStorage farlands$storage;
    @Unique private Address farlands$lastFrameOrigin;
    @Unique private long farlands$frameEpoch;
    @Unique private BootTiming farlands$constructionTiming;
    @Unique private long farlands$lastTickNanos;

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getFixerUpper()Lcom/mojang/datafixers/DataFixer;"),
            require = 1, allow = 1)
    private DataFixer farlands$loadOrigin(MinecraftServer target, MinecraftServer server,
            Executor executor, LevelStorageAccess storage, ServerLevelData levelData, ResourceKey<Level> dimension,
            LevelStem stem, boolean debug, long seed, List<CustomSpawner> spawners, boolean tickTime) {
        // Publish the disk frame before EntityStorage and ServerChunkCache (including its ticket codec) exist.
        farlands$constructionTiming = BootTiming.of(server);
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.start(Phase.ORIGIN_READ);
        }
        farlands$storage = new MovingOriginStorage(storage.getDimensionPath(dimension));
        var origin = farlands$storage.runtimeOrigin();
        String benchmarkOrigin = System.getProperty("farlands.testgen.origin");
        if (benchmarkOrigin != null && FarConfig.testgen() != null
                && (Integer.getInteger("farlands.testgen.grid", 0) > 0
                    || Integer.getInteger("farlands.testgen.scan", 0) == 1
                    || System.getProperty("farlands.testgen.seam") != null)
                && dimension.equals(FarConfig.testgenDimension())) {
            String[] section = benchmarkOrigin.split(",", -1);
            if (section.length != 3) {
                throw new IllegalArgumentException("Expected farlands.testgen.origin=sectionX,sectionY,sectionZ");
            }
            origin = new Address(new BigInteger(section[0].trim()), new BigInteger(section[1].trim()),
                    new BigInteger(section[2].trim()));
        }
        farlands$publishFrame(new FrameCoordinates(origin), origin.y().signum() == 0 ? 0 : 1);
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.end(Phase.ORIGIN_READ);
        }
        FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] entity-save-v1 startup dimension={} section={} vertical=vertical-window-v1 terrain=absolute-y-v1 perf=frame-diagnostics-v1 save=zero-frame-v1 load=lookahead-v1 tp=tp68-v1 loadDriver=tick-v2 prefetchLoginGate=v1 loadColumns={}",
                dimension.identifier(), farlands$runtimeFrame.sectionOrigin(), FARLANDS_LOAD_COLUMNS);
        if (SenderSample.ENABLED) {
            FARLANDS_MOVING_ORIGIN_LOGGER.info("[SwitchCorr] version=sender-sample-v1 dimension={} sampleEvery=64",
                    dimension.identifier());
        }
        return target.getFixerUpper();
    }

    @Inject(method = "<init>", at = @At(value = "NEW",
            target = "net/minecraft/world/level/chunk/storage/EntityStorage"))
    private void farlands$entityStorageStart(CallbackInfo ci) {
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.start(Phase.ENTITY_STORAGE);
        }
    }

    @Inject(method = "<init>", at = @At(value = "FIELD", shift = At.Shift.AFTER,
            opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/server/level/ServerLevel;entityManager:Lnet/minecraft/world/level/entity/PersistentEntitySectionManager;"))
    private void farlands$entityStorageEnd(CallbackInfo ci) {
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.end(Phase.ENTITY_STORAGE);
        }
    }

    @Inject(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/server/level/ServerChunkCache"))
    private void farlands$chunkSourceStart(CallbackInfo ci) {
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.start(Phase.CHUNK_SOURCE);
        }
    }

    @Inject(method = "<init>", at = @At(value = "FIELD", shift = At.Shift.AFTER,
            opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/server/level/ServerLevel;chunkSource:Lnet/minecraft/server/level/ServerChunkCache;"))
    private void farlands$chunkSourceEnd(CallbackInfo ci) {
        if (farlands$constructionTiming != null) {
            farlands$constructionTiming.end(Phase.CHUNK_SOURCE);
            farlands$constructionTiming = null;
        }
    }

    @Inject(method = "saveLevelData(Z)V", at = @At("HEAD"))
    private void farlands$saveOrigin(boolean flush, CallbackInfo ci) {
        farlands$storage.saveOrigin(FARLANDS_CLEAN_SWITCH || !farlands$runtimeFrame.isIdentity()
                ? farlands$runtimeFrame.sectionOrigin() : null);
    }

    @Override
    public FrameCoordinates farlands$runtimeFrame() {
        return farlands$runtimeFrame;
    }

    @Override
    public long farlands$senderSampleEpoch() {
        return farlands$frameEpoch;
    }

    @Unique
    private void farlands$publishFrame(FrameCoordinates frame, long epoch) {
        farlands$frameEpoch = epoch;
        farlands$runtimeFrame = frame;
    }

    @Override
    public void farlands$requestFrameResends(List<FrameCoordinates.AbsoluteChunk> columns) {
        if (farlands$chunkResends != null) {
            farlands$chunkResends.request((ServerLevel) (Object) this, columns);
        }
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void farlands$sampleTickHealth(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        long now = System.nanoTime();
        long last = farlands$lastTickNanos;
        farlands$lastTickNanos = now;
        if (last != 0L) {
            double ms = (now - last) / 1_000_000.0;
            double health = com.farlands.g1.window.LoadingWindow.health;
            if (ms > 60.0) {
                health = Math.max(0.25, health * 0.75);
            } else if (ms < 40.0) {
                health = Math.min(1.0, health * 1.10);
            }
            LoadingWindow.health = health;
        }
        farlands$commitMovingOrigin();
    }

    @Unique
    private void farlands$commitMovingOrigin() {
        ServerLevel level = (ServerLevel) (Object) this;
        MinecraftServer server = level.getServer();
        if (!server.isSingleplayer() || server.isPublished()) {
            farlands$clearColumnLoader(level);
            farlands$chunkResends = null;
            return;
        }

        for (ServerPlayer player : level.players()) {
            if (server.isSingleplayerOwner(player.nameAndId())) {
                if (SenderSample.ENABLED) {
                    farlands$sampleSender(level, player, server.getTickCount());
                }
                int radius = Math.max(FARLANDS_MIN_WINDOW_RADIUS, server.getPlayerList().getViewDistance() + Integer.getInteger("farlands.window.margin", 8));
                if (FARLANDS_CLEAN_SWITCH) {
                    if (FARLANDS_CLIENT_APPLY && (farlands$chunkResends == null
                            || !farlands$chunkResends.isFor(player))) {
                        farlands$chunkResends = new FrameSwitch.ChunkResends(player);
                    }
                    farlands$switchCleanFrame(level, player, radius);
                    if (server.getTickCount() % 100 == 0) {
                        farlands$deferReasons.forEach((reason, count) -> FARLANDS_MOVING_ORIGIN_LOGGER.info(
                                "[Frame] defer reason={} count={} deferredTotal={}",
                                reason, count, farlands$switchDeferred));
                        farlands$deferReasons.clear();
                    }
                    if (farlands$chunkResends != null) {
                        farlands$chunkResends.drain(level, farlands$frameEpoch);
                    }
                    if (FARLANDS_LOAD_COLUMNS) {
                        if (farlands$loadingWindow == null) {
                            farlands$loadingWindow = new LoadingWindow();
                            FARLANDS_MOVING_ORIGIN_LOGGER.info("[Load] driver=tick-v2 dimension={} radius={}",
                                    level.dimension().identifier(), radius);
                        }
                        farlands$loadingWindow.tick(level, player, radius);
                    }
                    return;
                }
                farlands$commitPlayerOrigin(level, player.blockPosition(), radius);
                return;
            }
        }
        farlands$clearColumnLoader(level);
        farlands$chunkResends = null;
    }

    @Unique
    private void farlands$sampleSender(ServerLevel level, ServerPlayer player, int tick) {
        var sender = player.connection.chunkSender;
        var sample = (SenderSample.Access) sender;
        int sent = ((LoadingWindow.SendStats) sender).farlands$chunksSentAt(tick - 1);
        sample.farlands$senderSample().tick(level, tick, farlands$frameEpoch, sample.farlands$pendingChunkCount(), sent);
    }

    @Unique
    private void farlands$switchCleanFrame(ServerLevel level, ServerPlayer owner, int radius) {
        var column = owner.chunkPosition();
        int dx = column.x();
        int dz = column.z();
        if (Math.abs((long) dx) <= FARLANDS_ORIGIN_HYSTERESIS
                && Math.abs((long) dz) <= FARLANDS_ORIGIN_HYSTERESIS) {
            return;
        }
        int tick = level.getServer().getTickCount();
        if (tick - farlands$lastGateTick < FARLANDS_GATE_INTERVAL_TICKS) {
            return;
        }
        farlands$lastGateTick = tick;
        var movement = (FrameSwitch.MovementAccess) owner.connection;
        if (FARLANDS_CLIENT_APPLY && movement.farlands$awaitingFrameAck()) {
            farlands$deferSwitch("frameAck");
            return;
        }
        var reason = new StringBuilder();
        if (!FrameSwitchGate.isQuiet(level, reason)) {
            farlands$deferSwitch(reason.toString());
            return;
        }
        if (!FrameSwitch.hasSamples(level)) {
            farlands$deferSwitch("samples");
            return;
        }
        if (FARLANDS_CLIENT_APPLY && !FrameSwitchGate.isLightQuiet(level)) {
            farlands$deferSwitch("light");
            return;
        }

        var absolute = farlands$runtimeFrame.absoluteChunk(dx, dz);
        var origin = new Address(absolute.x(), farlands$runtimeFrame.sectionOrigin().y(), absolute.z());
        var nextFrame = new FrameCoordinates(origin);
        long nextEpoch = Math.incrementExact(farlands$frameEpoch);
        var migration = FrameSwitch.migrate(level, owner, dx, dz, nextEpoch, farlands$switchDeferred,
                radius, FARLANDS_CLIENT_APPLY, nextFrame, () -> farlands$publishFrame(nextFrame, nextEpoch));
        if (migration == null) {
            farlands$deferSwitch("migration");
            return;
        }
        if (farlands$loadingWindow != null) {
            farlands$loadingWindow.rebase(dx, dz);
        }
        if (FARLANDS_CLIENT_APPLY) {
            movement.farlands$expectFrameAck(level, nextEpoch);
        }
        farlands$sendFrameChange(level, origin, nextEpoch);
        if (FARLANDS_CLIENT_APPLY) {
            FrameSwitch.updateTrackingCenter(level, owner);
        }
        int queued = 0;
        long resend = 0;
        if (farlands$chunkResends != null) {
            long start = System.nanoTime();
            queued = farlands$chunkResends.refresh(level, dx, dz);
            resend = System.nanoTime() - start;
        }
        FrameSwitch.logSwitch(nextEpoch, dx, dz, migration, farlands$switchDeferred,
                true, radius, queued, resend);
    }

    @Unique
    private void farlands$deferSwitch(String reason) {
        farlands$switchDeferred++;
        farlands$deferReasons.merge(reason, 1L, Long::sum);
    }

    @Unique
    private void farlands$clearColumnLoader(ServerLevel level) {
        if (farlands$loadingWindow != null) {
            farlands$loadingWindow.clear(level);
            farlands$loadingWindow = null;
        }
        if (farlands$columnLoader != null) {
            farlands$columnLoader.clear(level.getChunkSource());
            farlands$columnLoader = null;
        }
        farlands$movingOrigin = null;
        farlands$reportedMissingCenter = false;
    }

    @Unique
    private void farlands$commitPlayerOrigin(ServerLevel level, BlockPos position, int radius) {
        long startedAt = FARLANDS_LOAD_COLUMNS ? System.nanoTime() : 0L;
        Origin previous = farlands$movingOrigin == null ? null : farlands$movingOrigin.origin();
        if (previous == null || radius != farlands$windowRadius) {
            farlands$clearColumnLoader(level);
            farlands$movingOrigin = new MovingOrigin<>(radius);
            farlands$windowRadius = radius;
        }

        int x = position.getX();
        int y = position.getY();
        int z = position.getZ();
        Address address = Address.fromBlocks(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z));
        Origin next = previous != null && !address.equals(previous.section())
                && !farlands$outsideHysteresis(address, previous.section())
                ? previous : new Origin(address, x & 15, y & 15, z & 15);
        var change = farlands$movingOrigin.commit(next);
        farlands$storage.setOrigin(farlands$movingOrigin.origin().section());
        if (FARLANDS_LOAD_COLUMNS) {
            if (farlands$columnLoader == null) {
                farlands$columnLoader = new MovingOriginColumnLoader();
            }
            farlands$columnLoader.tick(level, farlands$movingOrigin, change, startedAt);
        } else {
            for (var request : change.requests()) {
                farlands$movingOrigin.complete(request, new Section(request.address()));
            }
        }

        farlands$broadcastFrameChange(level, farlands$movingOrigin.origin().section());

        if (FARLANDS_GATE_PROBE && level.getGameTime() % 100L == 0L) {
            StringBuilder gateReason = new StringBuilder();
            boolean quiet = com.farlands.g1.window.FrameSwitchGate.isQuiet(level, gateReason);
            FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] gate quiet={} reason={}", quiet, gateReason);
        }

        if (change.entered() != 0 || change.left() != 0) {
            FARLANDS_MOVING_ORIGIN_LOGGER.info(
                    "[MovingOrigin] level={} originSection={} entered={} left={} landingReady={}",
                    level.dimension().identifier(), next.section(), change.entered(), change.left(), false);
            LocalFrame frame = new LocalFrame(farlands$movingOrigin.origin().section());
            int localX = frame.localBlockX(BigInteger.valueOf(x));
            int localZ = frame.localBlockZ(BigInteger.valueOf(z));
            var backX = frame.blockXFromLocal(localX);
            var backZ = frame.blockZFromLocal(localZ);
            FARLANDS_MOVING_ORIGIN_LOGGER.info(
                    "[LocalFrame] abs=({},{},{}) local=({},{},{}) back=({},{},{}) {}",
                    x, y, z, localX, y, localZ, backX, y, backZ,
                    (backX.equals(BigInteger.valueOf(x)) && backZ.equals(BigInteger.valueOf(z))) ? "roundtrip=ok" : "roundtrip=MISMATCH");
        }
        if (FARLANDS_LOAD_COLUMNS) {
            return;
        }

        Section center = farlands$movingOrigin.get(0, 0, 0);
        boolean missingCenter = center == null || !next.section().equals(center.address());
        if (missingCenter && !farlands$reportedMissingCenter) {
            FARLANDS_MOVING_ORIGIN_LOGGER.error("[MovingOrigin] level={} missing origin section={}",
                    level.dimension().identifier(), next.section());
        }
        farlands$reportedMissingCenter = missingCenter;
    }

    @Unique
    private static boolean farlands$outsideHysteresis(Address player, Address origin) {
        var limit = BigInteger.valueOf(FARLANDS_ORIGIN_HYSTERESIS);
        return player.x().subtract(origin.x()).abs().compareTo(limit) > 0
                || player.y().subtract(origin.y()).abs().compareTo(limit) > 0
                || player.z().subtract(origin.z()).abs().compareTo(limit) > 0;
    }

    @Unique
    private void farlands$broadcastFrameChange(ServerLevel level, Address origin) {
        if (origin.equals(farlands$lastFrameOrigin)) {
            return;
        }

        farlands$lastFrameOrigin = origin;
        farlands$sendFrameChange(level, origin, ++farlands$frameEpoch);
    }

    @Unique
    private void farlands$sendFrameChange(ServerLevel level, Address origin, long epoch) {
        var packet = new ClientboundCustomPayloadPacket(new FrameChangePayload(epoch,
                origin.x().toByteArray(), origin.y().toByteArray(), origin.z().toByteArray()));
        FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] send epoch={} origin=({},{},{}) players={}",
                epoch, origin.x(), origin.y(), origin.z(), level.players().size());
        for (ServerPlayer player : level.players()) {
            try {
                long sendStarted = System.nanoTime();
                player.connection.send(packet, future -> {
                    if (!future.isSuccess()) {
                        FARLANDS_MOVING_ORIGIN_LOGGER.error("[Frame] send failed epoch={}", epoch, future.cause());
                    } else {
                        FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] frame-write-v1 epoch={} origin={} waitMs={}",
                                epoch, origin, (System.nanoTime() - sendStarted) / 1_000_000.0);
                    }
                });
            } catch (RuntimeException e) {
                FARLANDS_MOVING_ORIGIN_LOGGER.error("[Frame] send failed epoch={}", epoch, e);
            }
        }
    }
}
