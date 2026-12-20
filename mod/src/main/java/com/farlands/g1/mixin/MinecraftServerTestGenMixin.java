package com.farlands.g1.mixin;

import net.minecraft.core.SectionPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.farlands.g1.window.FrameCoordinates;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Headless test hook: when the {@code farlands.testgen} system property is
 * set (format {@code chunkX,chunkZ}), forces a FULL generation of that
 * chunk once the server ticks and prints the result. A positive
 * {@code farlands.testgen.grid} instead times a centered square of FULL requests.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerTestGenMixin {

    @Unique
    private static boolean farlands$testgenDone = false;

    @Unique
    private static net.minecraft.core.BlockPos farlands$pendingNeighborPos;
    @Unique
    private static int farlands$pendingNeighborTicks;

    @Inject(method = "setInitialSpawn", at = @At("HEAD"), cancellable = true)
    private static void farlands$isolateFrameBenchmark(ServerLevel level, ServerLevelData data,
            boolean bonusChest, boolean debugWorld, LevelLoadListener listener, CallbackInfo callback) {
        if (!Boolean.getBoolean("farlands.testgen.isolated")
                || !level.getServer().isDedicatedServer()
                || FarConfig.testgen() == null
                || System.getProperty("farlands.testgen.origin") == null
                || Integer.getInteger("farlands.testgen.grid", 0) != 1) {
            return;
        }
        data.setSpawn(LevelData.RespawnData.of(level.dimension(), BlockPos.ZERO.above(80), 0.0F, 0.0F));
        System.out.println("[Bench] isolated frame test: initial spawn search skipped");
        callback.cancel();
    }

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void farlands$testgen(BooleanSupplier hasTime, CallbackInfo ci) {
        MinecraftServer self = (MinecraftServer) (Object) this;
        if (!farlands$testgenDone && self.getTickCount() >= Integer.getInteger("farlands.testgen.delay", 0)) {
            farlands$testgenDone = true;
            runTestGen(self);
        }
        if (!farlands$spawnSearchDone) {
            farlands$spawnSearchDone = true;
            runSpawnSearch(self);
        }
        if (farlands$pendingNeighborPos != null) {
            farlands$pendingNeighborTicks++;
            if (farlands$pendingNeighborTicks >= 5) {
                var lvl = self.overworld();
                System.out.println("[NEIGHBOR] afterTicks=5 pos=" + farlands$pendingNeighborPos
                    + " state=" + lvl.getBlockState(farlands$pendingNeighborPos).getBlock());
                System.out.flush();
                farlands$pendingNeighborPos = null;
            }
        }
        if (farlands$saveCountdown > 0) {
            farlands$saveCountdown--;
            if (farlands$saveCountdown == 0) {
                self.saveAllChunks(true, true, true);
                System.out.println("[FarLands-Test] DONE saved");
                System.out.flush();
                self.halt(false);
            }
        }
    }

    /**
     * Settle window before save: chunk status "full" does not mean the
     * post-processing / lighting pipeline has finished, so saving right after
     * generation makes byte comparisons nondeterministic. Wait this many ticks
     * first (default 200 = 10 s).
     */
    @Unique
    private static int farlands$saveCountdown = -1;

    @Unique
    private static boolean farlands$spawnSearchDone = false;

    @Unique
    private static boolean farlands$wideCmdRan;

    @Unique
    private static boolean farlands$payloadProbeRan;

    /**
     * Headless replication of the client's prepare_spawn path: calls
     * PlayerSpawnFinder.findSpawn with the world respawn, which schedules
     * per-chunk SPAWN_SEARCH tickets and forces generation. Crashes here
     * reproduce the integrated-server world-entry failure without a client.
     */
    @Unique
    private static void runSpawnSearch(MinecraftServer self) {
        if (!FarConfig.testgenSpawn()) return;
        try {
            net.minecraft.server.level.ServerLevel level = self.overworld();
            net.minecraft.core.BlockPos pos = self.getWorldData().overworldData().getRespawnData().pos();
            System.out.println("[FarLands-Test] spawn search start respawn=(" + pos.getX()
                + "," + pos.getY() + "," + pos.getZ() + ")");
            System.out.flush();
            java.util.concurrent.CompletableFuture<net.minecraft.world.phys.Vec3> f =
                net.minecraft.server.level.PlayerSpawnFinder.findSpawn(level, pos);
            f.whenComplete((v, t) -> {
                if (t != null) {
                    System.out.println("[FarLands-Test] spawn search FAILED: " + t);
                    t.printStackTrace(System.out);
                } else {
                    System.out.println("[FarLands-Test] spawn search OK -> " + v);
                    net.minecraft.world.level.ChunkPos spawnChunk =
                        net.minecraft.world.level.ChunkPos.containing(net.minecraft.core.BlockPos.containing(v));
                    System.out.println("[FarLands-Test] spawn ticket radius 3 (PrepareSpawnTask path) chunk="
                        + spawnChunk.x() + "," + spawnChunk.z());
                    level.getChunkSource().addTicketAndLoadWithRadius(
                        net.minecraft.server.level.TicketType.PLAYER_SPAWN, spawnChunk, 3)
                        .whenComplete((ignored2, t2) -> {
                            if (t2 != null) {
                                System.out.println("[FarLands-Test] spawn ticket FAILED: " + t2);
                                t2.printStackTrace(System.out);
                            } else {
                                System.out.println("[FarLands-Test] spawn ticket OK (radius 3 path)");
                            }
                            System.out.flush();
                        });
                }
                System.out.flush();
            });
        } catch (Throwable t) {
            System.out.println("[FarLands-Test] spawn search setup FAILED: " + t);
            t.printStackTrace(System.out);
            System.out.flush();
        }
    }

    @Unique
    private static net.minecraft.server.level.GenerationChunkHolder farlands$wideHolder(
            net.minecraft.world.level.ChunkPos pos) {
        return new net.minecraft.server.level.GenerationChunkHolder(pos) {
            @Override
            protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {
                // test holder: no save path
            }

            @Override
            public int getTicketLevel() {
                return 33;
            }

            @Override
            public int getQueueLevel() {
                return 33;
            }
        };
    }

    @Unique
    private static ServerLevel farlands$testLevel(MinecraftServer self) {
        return self.getLevel(FarConfig.testgenDimension());
    }

    @Unique
    private static void runTestGen(MinecraftServer self) {
        String spec = FarConfig.testgen();
        if (spec == null || spec.isEmpty()) return;
        String labProbe = System.getProperty("farlands.testgen.labprobe");
        if (labProbe != null && !labProbe.isEmpty() && FarConfig.generatorLabNoise()) {
            // Diagnostic probe for GL2.07: same absolute blocks under the current
            // frame must produce the same H1 sampler and core generator values.
            String[] lp = labProbe.split(",");
            int lcx = Integer.parseInt(lp[0].trim());
            int lcz = Integer.parseInt(lp[1].trim());
            int ly = Integer.parseInt(lp[2].trim());
            var probeLevel = farlands$testLevel(self);
            var probeState = probeLevel.getChunkSource().randomState();
            var probeRouter = com.farlands.g1.worldgen.generatorlab.GeneratorLabNoiseSystem.router(probeState);
            var probeSampler = probeState.getSampler(probeRouter.finalDensity());
            var probeCtx = net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED;
            var probeFrame = com.farlands.g1.window.FrameCoordinates.of(probeLevel);
            var probeLoaded = com.farlands.g1.worldgen.generatorlab.GeneratorLabRuntime.active();
            com.farlands.g1.util.FarProjection.withCwgSectionY(probeFrame.sectionOrigin().y(), () ->
                    com.farlands.g1.util.FarProjection.withGenerationFrame(probeFrame,
                            new net.minecraft.world.level.ChunkPos(lcx, lcz), () -> {
                                for (int offset = 0; offset < 4; offset++) {
                                    int bx = lcx * 16 + offset;
                                    int bz = lcz * 16;
                                    var ax = com.farlands.g1.util.FarProjection.exactSamplerX(bx);
                                    var ay = com.farlands.g1.util.FarProjection.exactCwgY(ly);
                                    var az = com.farlands.g1.util.FarProjection.exactSamplerZ(bz);
                                    float h1 = probeSampler.sampleValue(probeCtx, bx, ly, bz);
                                    float core = probeLoaded.compiled().sample(ax, ay, az, probeState.seed());
                                    System.out.println("[LABPROBE] localChunk=(" + lcx + "," + lcz + ") abs=("
                                            + ax + "," + ay + "," + az + ") h1=" + Float.floatToRawIntBits(h1)
                                            + " core=" + Float.floatToRawIntBits(core)
                                            + " match=" + (Float.floatToRawIntBits(h1) == Float.floatToRawIntBits(core)));
                                }
                                System.out.flush();
                                return null;
                            }));
        }
        if (Integer.getInteger("farlands.testgen.scan", 0) == 1) {
            farlands$runScan(self, farlands$testLevel(self), spec);
            return;
        }
        String seam = System.getProperty("farlands.testgen.seam");
        if (seam != null) {
            farlands$runSeam(self, farlands$testLevel(self), spec, Integer.parseInt(seam));
            return;
        }
        int grid = Integer.getInteger("farlands.testgen.grid", 0);
        if (grid > 0) {
            try {
                farlands$runBenchmark(self, farlands$testLevel(self), spec, grid);
            } catch (RuntimeException e) {
                System.out.println("[Bench] FAILED: " + e);
                e.printStackTrace(System.out);
                System.out.flush();
            }
            return;
        }
        // P3/S4: 2560-bit section-key round-trip at 2^53 / 2^88 / 2^1016.
        // Opt-in via -Dfarlands.testgen.sectionkey=1; needs the farlands.wide2560 patch set.
        String sectionKeyProbe = System.getProperty("farlands.testgen.sectionkey");
        if (sectionKeyProbe != null && !sectionKeyProbe.isEmpty()) {
            for (int exp : new int[]{53, 88, 1016}) {
                java.math.BigInteger v = java.math.BigInteger.ONE.shiftLeft(exp);
                com.scalarwide.mc.integer.WideSectionKey2560 key =
                    com.scalarwide.mc.integer.WideSectionKey2560.of(
                        v, java.math.BigInteger.valueOf(4), v.negate());
                com.scalarwide.mc.integer.WideSectionKey2560 back =
                    com.scalarwide.mc.integer.WideSectionKey2560.fromByteArray(key.toByteArray());
                boolean same = key.equals(back) && key.hashCode() == back.hashCode();
                com.scalarwide.mc.integer.WideSectionKey2560 moved = key.neighbor(1, 0, -1);
                com.scalarwide.mc.integer.WideSectionKey2560 expect =
                    com.scalarwide.mc.integer.WideSectionKey2560.of(
                        v.add(java.math.BigInteger.ONE), java.math.BigInteger.valueOf(4),
                        v.negate().subtract(java.math.BigInteger.ONE));
                boolean offset = moved.equals(expect);
                System.out.println("[SECTIONKEY] exp=" + exp + " same=" + same
                    + " offset=" + offset + " x=" + key.x());
            }
            // Patched-identity smoke test: the wide field/factory are added by the
            // bytecode patches, so they are reached through reflection here.
            try {
                net.minecraft.core.SectionPos sp = net.minecraft.core.SectionPos.of(0, 0, 0);
                Object wideSection = sp.getClass().getMethod("wideSection").invoke(sp);
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(0, 0);
                Object widePos = cp.getClass().getMethod("widePos").invoke(cp);
                boolean spEq = sp.equals(net.minecraft.core.SectionPos.of(0, 0, 0))
                    && sp.hashCode() == net.minecraft.core.SectionPos.of(0, 0, 0).hashCode();
                boolean cpEq = cp.equals(new net.minecraft.world.level.ChunkPos(0, 0))
                    && cp.hashCode() == new net.minecraft.world.level.ChunkPos(0, 0).hashCode();
                java.math.BigInteger far = java.math.BigInteger.ONE.shiftLeft(53);
                com.scalarwide.mc.integer.WideSectionKey2560 farKey =
                    com.scalarwide.mc.integer.WideSectionKey2560.of(far, java.math.BigInteger.valueOf(4), far.negate());
                net.minecraft.core.SectionPos farSp = (net.minecraft.core.SectionPos)
                    net.minecraft.core.SectionPos.class
                        .getMethod("of", com.scalarwide.mc.integer.WideSectionKey2560.class)
                        .invoke(null, farKey);
                Object backKey = farSp.getClass().getMethod("wideSection").invoke(farSp);
                System.out.println("[SECTIONKEY] patched-identity sp=" + wideSection + " cp=" + widePos
                    + " spEq=" + spEq + " cpEq=" + cpEq + " factorySame=" + farKey.equals(backKey));
            } catch (Throwable t) {
                System.out.println("[SECTIONKEY] patched-identity MISSING: " + t);
            }
            System.out.flush();
        }
        ServerLevel level = farlands$testLevel(self);
        String wideCmd = System.getProperty("farlands.testgen.widecmd");
        if (wideCmd != null && !wideCmd.isEmpty() && !farlands$wideCmdRan) {
            farlands$wideCmdRan = true;
            try {
                int result = self.getCommands().getDispatcher().execute(wideCmd,
                    self.createCommandSourceStack());
                System.out.println("[WIDECMD] result=" + result + " cmd=" + wideCmd);
            } catch (Throwable t) {
                System.out.println("[WIDECMD] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.facegizmo") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                var dir = level.getServer()
                    .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("farlands_chunks");
                com.farlands.g1.client.WideClientChunks.clear();
                com.farlands.g1.client.WideClientChunks.loadFromDirectory(
                    dir, level.palettedContainerFactory());
                int expected = 0;
                for (var view : com.farlands.g1.client.WideClientChunks.views()) {
                    for (var e : view.sections().entrySet()) {
                        var section = e.getValue();
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        for (int x = 0; x < 16; x++) {
                            for (int z = 0; z < 16; z++) {
                                for (int y = 15; y >= 0; y--) {
                                    if (!section.getBlockState(x, y, z).isAir()) {
                                        expected++;
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
                java.util.List<net.minecraft.gizmos.Gizmo> captured = new java.util.ArrayList<>();
                net.minecraft.gizmos.GizmoCollector collector = g -> {
                    captured.add(g);
                    return net.minecraft.gizmos.GizmoCollector.IGNORED;
                };
                try (var tmp = net.minecraft.gizmos.Gizmos.withCollector(collector)) {
                    com.farlands.g1.client.WideChunkDebugRenderer.emitFaces();
                }
                int rects = 0;
                String sample = "-";
                for (var g : captured) {
                    if (g instanceof net.minecraft.gizmos.RectGizmo rect) {
                        rects++;
                        if (rects == 1) {
                            sample = rect.a().x + "," + rect.a().y + "," + rect.a().z;
                        }
                    }
                }
                System.out.println("[FACEGIZMO] rects=" + rects + " expected=" + expected
                    + " match=" + (rects == expected) + " sampleA=" + sample);
            } catch (Throwable t) {
                System.out.println("[FACEGIZMO] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.blockgizmo") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                var dir = level.getServer()
                    .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("farlands_chunks");
                com.farlands.g1.client.WideClientChunks.clear();
                int accepted = com.farlands.g1.client.WideClientChunks.loadFromDirectory(
                    dir, level.palettedContainerFactory());
                int expected = 0;
                for (var view : com.farlands.g1.client.WideClientChunks.views()) {
                    for (var e : view.sections().entrySet()) {
                        var section = e.getValue();
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        for (int x = 0; x < 16; x++) {
                            for (int z = 0; z < 16; z++) {
                                for (int y = 15; y >= 0; y--) {
                                    if (!section.getBlockState(x, y, z).isAir()) {
                                        expected++;
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
                java.util.List<net.minecraft.gizmos.Gizmo> captured = new java.util.ArrayList<>();
                net.minecraft.gizmos.GizmoCollector collector = g -> {
                    captured.add(g);
                    return net.minecraft.gizmos.GizmoCollector.IGNORED;
                };
                try (var tmp = net.minecraft.gizmos.Gizmos.withCollector(collector)) {
                    com.farlands.g1.client.WideChunkDebugRenderer.emitBlocks();
                }
                int points = 0;
                net.minecraft.world.phys.Vec3 sample = null;
                for (var g : captured) {
                    if (g instanceof net.minecraft.gizmos.PointGizmo) {
                        points++;
                    }
                }
                System.out.println("[BLOCKGIZMO] accepted=" + accepted + " points=" + points
                    + " expected=" + expected + " match=" + (points == expected));
            } catch (Throwable t) {
                System.out.println("[BLOCKGIZMO] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.loaddir") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                var dir = level.getServer()
                    .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("farlands_chunks");
                com.farlands.g1.client.WideClientChunks.clear();
                int accepted = com.farlands.g1.client.WideClientChunks.loadFromDirectory(
                    dir, level.palettedContainerFactory());
                var payload = com.farlands.g1.client.WideClientChunks.firstPayload();
                String target = payload == null ? "-" : payload.chunkX() + "," + payload.chunkZ();
                var block = payload == null ? null
                    : com.farlands.g1.client.WideClientChunks.getBlockState(
                        payload.chunkX(), payload.chunkZ(), 8, 100, 8);
                System.out.println("[LOADDIR] accepted=" + accepted + " target=" + target
                    + " block=" + block);
            } catch (Throwable t) {
                System.out.println("[LOADDIR] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        String pregen = System.getProperty("farlands.testgen.pregen");
        if (pregen != null && !pregen.isEmpty() && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                String[] p = pregen.split(",");
                int cx = Integer.parseInt(p[0].trim());
                int cz = Integer.parseInt(p[1].trim());
                int r = Integer.parseInt(p[2].trim());
                long start = System.nanoTime();
                int n = 0;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        level.getChunk(cx + dx, cz + dz,
                            net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
                        n++;
                    }
                }
                long ms = (System.nanoTime() - start) / 1_000_000L;
                System.out.println("[PREGEN] chunks=" + n + " ms=" + ms
                    + " perChunk=" + (ms / Math.max(1, n)) + " center=" + cx + "," + cz);
            } catch (Throwable t) {
                System.out.println("[PREGEN] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        String edit = System.getProperty("farlands.testgen.editpersist");
        if (edit != null && !edit.isEmpty() && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                String[] p = edit.split(",");
                int cx = Integer.parseInt(p[0].trim());
                int cz = Integer.parseInt(p[1].trim());
                boolean write = p.length > 2 && "write".equals(p[2].trim());
                var chunk = level.getChunk(cx, cz,
                    net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
                var pos = new net.minecraft.core.BlockPos(cx * 16 + 8, 100, cz * 16 + 8);
                if (write) {
                    chunk.setBlockState(pos,
                        net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                    System.out.println("[EDIT] write pos=" + pos + " now="
                        + level.getBlockState(pos).getBlock() + " unsaved=" + chunk.isUnsaved());
                } else {
                    System.out.println("[EDIT] read pos=" + pos + " now="
                        + level.getBlockState(pos).getBlock());
                }
            } catch (Throwable t) {
                System.out.println("[EDIT] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        String scan = System.getProperty("farlands.testgen.scanarea");
        if (scan != null && !scan.isEmpty() && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                String[] p = scan.split(",");
                int ccx = Integer.parseInt(p[0].trim());
                int ccz = Integer.parseInt(p[1].trim());
                int r = Integer.parseInt(p[2].trim());
                int doors = 0;
                int unpaired = 0;
                int plants = 0;
                int plantUnpaired = 0;
                StringBuilder samples = new StringBuilder();
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        var chunk = level.getChunk(ccx + dx, ccz + dz,
                            net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
                        int baseX = (ccx + dx) * 16;
                        int baseZ = (ccz + dz) * 16;
                        for (int lx = 0; lx < 16; lx++) {
                            for (int lz = 0; lz < 16; lz++) {
                                for (int y = level.getMinY(); y < level.getMaxY(); y++) {
                                    var state = chunk.getBlockState(
                                        new net.minecraft.core.BlockPos(baseX + lx, y, baseZ + lz));
                                    var block = state.getBlock();
                                    if (block instanceof net.minecraft.world.level.block.DoorBlock) {
                                        doors++;
                                        boolean lower = state.getValue(
                                            net.minecraft.world.level.block.DoorBlock.HALF)
                                            == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
                                        var partner = chunk.getBlockState(new net.minecraft.core.BlockPos(
                                            baseX + lx, lower ? y + 1 : y - 1, baseZ + lz));
                                        if (!(partner.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) {
                                            unpaired++;
                                            if (samples.length() < 400) {
                                                samples.append('[').append(baseX + lx).append(',').append(y)
                                                    .append(',').append(baseZ + lz).append(lower ? 'L' : 'U')
                                                    .append(" partner=").append(partner.getBlock()).append(']');
                                            }
                                        }
                                    } else if (block instanceof net.minecraft.world.level.block.DoublePlantBlock) {
                                        plants++;
                                        boolean lower = state.getValue(
                                            net.minecraft.world.level.block.DoublePlantBlock.HALF)
                                            == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
                                        var partner = chunk.getBlockState(new net.minecraft.core.BlockPos(
                                            baseX + lx, lower ? y + 1 : y - 1, baseZ + lz));
                                        if (!(partner.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock)) {
                                            plantUnpaired++;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                System.out.println("[SCAN] center=" + ccx + "," + ccz + " r=" + r
                    + " doors=" + doors + " unpairedDoors=" + unpaired
                    + " plants=" + plants + " unpairedPlants=" + plantUnpaired
                    + " samples=" + samples);
            } catch (Throwable t) {
                System.out.println("[SCAN] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.playerdoor") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "TestPlayer");
                var sp = new net.minecraft.server.level.ServerPlayer(self, level, profile,
                    net.minecraft.server.level.ClientInformation.createDefault());
                sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                int bx = 6250000 * 16 + 8;
                int bz = 8;
                sp.setPos(bx + 0.5, 70, bz + 0.5);
                var base = new net.minecraft.core.BlockPos(bx, 70, bz);
                var lower = net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                        net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
                    .setValue(net.minecraft.world.level.block.DoorBlock.FACING,
                        net.minecraft.core.Direction.NORTH);
                var upper = lower.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                level.setBlock(base, lower, 3);
                level.setBlock(base.above(), upper, 3);
                boolean removed = sp.gameMode.destroyBlock(base.above());
                boolean lowerGone = !level.getBlockState(base).is(net.minecraft.world.level.block.Blocks.OAK_DOOR);
                System.out.println("[PLAYERDOOR] destroyResult=" + removed + " lowerGone=" + lowerGone
                    + " topState=" + level.getBlockState(base.above()).getBlock());
            } catch (Throwable t) {
                System.out.println("[PLAYERDOOR] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.door") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                for (int[] c : new int[][]{{6250000, 0}, {0, 0}}) {
                    level.getChunk(c[0], c[1],
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
                    int bx = c[0] * 16 + 8;
                    int bz = c[1] * 16 + 8;
                    var base = new net.minecraft.core.BlockPos(bx, 70, bz);
                    var lower = net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
                        .setValue(net.minecraft.world.level.block.DoorBlock.FACING,
                            net.minecraft.core.Direction.NORTH);
                    var upper = lower.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                        net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                    level.setBlock(base, lower, 3);
                    level.setBlock(base.above(), upper, 3);
                    boolean bothPlaced = level.getBlockState(base).is(net.minecraft.world.level.block.Blocks.OAK_DOOR)
                        && level.getBlockState(base.above()).is(net.minecraft.world.level.block.Blocks.OAK_DOOR);
                    level.destroyBlock(base.above(), false);
                    boolean lowerGone = !level.getBlockState(base).is(net.minecraft.world.level.block.Blocks.OAK_DOOR);
                    System.out.println("[DOOR] chunk=" + c[0] + " bothPlaced=" + bothPlaced
                        + " lowerGoneAfterUpperBreak=" + lowerGone);
                }
            } catch (Throwable t) {
                System.out.println("[DOOR] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.neighbor") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                for (int[] c : new int[][]{{6250000, 0}, {0, 0}}) {
                    level.getChunk(c[0], c[1],
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
                    int bx = c[0] * 16 + 8;
                    int bz = c[1] * 16 + 8;
                    var base = new net.minecraft.core.BlockPos(bx, 70, bz);
                    level.setBlock(base, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                    level.setBlock(base.above(),
                        net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState(), 3);
                    boolean before = level.getBlockState(base.above())
                        .is(net.minecraft.world.level.block.Blocks.TORCH);
                    level.removeBlock(base, false);
                    boolean after = level.getBlockState(base.above())
                        .is(net.minecraft.world.level.block.Blocks.TORCH);
                    if (c[0] != 0) {
                        farlands$pendingNeighborPos = base.above();
                        farlands$pendingNeighborTicks = 0;
                    }
                    var stateAfter = level.getBlockState(base);
                    System.out.println("[NEIGHBOR] chunk=" + c[0] + "," + c[1]
                        + " torchBefore=" + before + " torchAfterRemoveSupport=" + after
                        + " stateAfter=" + stateAfter.getBlock()
                        + " refEqAir=" + (stateAfter == net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())
                        + " status=" + level.getChunkAt(base).getFullStatus()
                        + " (expect after=false)");
                }
            } catch (Throwable t) {
                System.out.println("[NEIGHBOR] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.chunkposvalid") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                int max = net.minecraft.world.level.chunk.status.ChunkPyramid.MAX_CHUNK_COORDINATE_VALUE;
                int[] cs = {1875000, 6250000, 33554431, 67108863};
                StringBuilder sb = new StringBuilder("max=" + max);
                for (int c : cs) {
                    sb.append(" [").append(c).append(" valid=")
                      .append(net.minecraft.world.level.ChunkPos.isValid(c, 0)).append(']');
                }
                System.out.println("[CHUNKPOSVALID] " + sb);
            } catch (Throwable t) {
                System.out.println("[CHUNKPOSVALID] FAILED " + t);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.blockpospack") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long[] values = {
                    33554431L, 33554432L, 67108863L, 67108864L, 100000000L
                };
                StringBuilder sb = new StringBuilder();
                boolean ok = true;
                for (long v : values) {
                    int x = (int) v;
                    var pos = new net.minecraft.core.BlockPos(x, 200, -x);
                    long key = pos.asLong();
                    int rx = net.minecraft.core.BlockPos.getX(key);
                    int rz = net.minecraft.core.BlockPos.getZ(key);
                    boolean same = rx == x && rz == -x;
                    ok &= same;
                    sb.append('[').append(x).append("->").append(rx).append(',').append(rz)
                      .append(" ok=").append(same).append(']');
                }
                try {
                    var fh = net.minecraft.core.BlockPos.class.getDeclaredField("PACKED_HORIZONTAL_LENGTH");
                    var fy = net.minecraft.core.BlockPos.class.getDeclaredField("PACKED_Y_LENGTH");
                    fh.setAccessible(true); fy.setAccessible(true);
                    System.out.println("[BLOCKPOSPACK] packedH=" + fh.getInt(null) + " packedY=" + fy.getInt(null));
                } catch (Throwable rt) {
                    System.out.println("[BLOCKPOSPACK] refl failed " + rt);
                }
                System.out.println("[BLOCKPOSPACK] all=" + ok + " " + sb);
            } catch (Throwable t) {
                System.out.println("[BLOCKPOSPACK] FAILED " + t);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.sectionpack") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long[] values = {
                    67108863L, 67108864L, 67108865L,
                    -67108864L, -67108865L, 1073741823L
                };
                StringBuilder sb = new StringBuilder();
                boolean ok = true;
                for (long v : values) {
                    int x = (int) v;
                    long key = net.minecraft.core.SectionPos.asLong(x, 4, -x);
                    int rx = net.minecraft.core.SectionPos.x(key);
                    int rz = net.minecraft.core.SectionPos.z(key);
                    boolean same = rx == x && rz == -x;
                    ok &= same;
                    sb.append('[').append(x).append("->").append(rx).append(',').append(rz)
                      .append(" ok=").append(same).append(']');
                }
                System.out.println("[SECTIONPACK] all=" + ok + " " + sb);
            } catch (Throwable t) {
                System.out.println("[SECTIONPACK] FAILED " + t);
            }
            System.out.flush();
        }        if (System.getProperty("farlands.testgen.posmath") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long near = 12345L;
                long far = (1L << 40) + 2345;
                long negFar = -((1L << 40) + 6789);
                double[] blocks = {
                    0.0, -0.5, -16.0, near * 16.0 + 8, far * 16.0 + 8, negFar * 16.0 + 8
                };
                boolean ok = true;
                StringBuilder sb = new StringBuilder();
                for (double b : blocks) {
                    long chunk = com.farlands.g1.util.WidePosMath.chunkCoord(b);
                    long expected = (long) Math.floor(b / 16.0);
                    boolean match = chunk == expected;
                    ok &= match;
                    sb.append('[').append(b).append("->chunk=").append(chunk)
                      .append(" intView=").append(com.farlands.g1.util.WidePosMath.intView(chunk))
                      .append(" wrap=").append(com.farlands.g1.util.WidePosMath.exceedsInt(chunk))
                      .append(" ok=").append(match).append(']');
                }
                System.out.println("[POSMATH] all=" + ok + " " + sb);
            } catch (Throwable t) {
                System.out.println("[POSMATH] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.gizmo") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long x = 1099511630121L;
                long z = -1099511634565L;
                var pos = com.farlands.g1.util.WideIdentity.chunkPos(x, z);
                byte[] raw = com.farlands.g1.y.FarChunkStore.rawBytes(level, pos);
                com.farlands.g1.client.WideClientChunks.clear();
                com.farlands.g1.client.WideClientChunks.accept(
                    new com.farlands.g1.net.WideChunkPayload(x, z, raw),
                    level.palettedContainerFactory());
                java.util.List<net.minecraft.gizmos.Gizmo> captured = new java.util.ArrayList<>();
                net.minecraft.gizmos.GizmoCollector collector = g -> {
                    captured.add(g);
                    return net.minecraft.gizmos.GizmoCollector.IGNORED;
                };
                try (var tmp = net.minecraft.gizmos.Gizmos.withCollector(collector)) {
                    com.farlands.g1.client.WideChunkDebugRenderer.emit();
                }
                boolean match = false;
                double ax = 0;
                double bx = 0;
                for (var g : captured) {
                    if (g instanceof net.minecraft.gizmos.CuboidGizmo cuboid) {
                        var aabb = cuboid.aabb();
                        ax = aabb.minX;
                        bx = aabb.maxX;
                        match = aabb.minX == x * 16.0 && aabb.minZ == z * 16.0
                            && aabb.maxX == x * 16.0 + 16.0 && aabb.maxZ == z * 16.0 + 16.0;
                    }
                }
                System.out.println("[GIZMO] captured=" + captured.size() + " match=" + match
                    + " minX=" + ax + " maxX=" + bx);
            } catch (Throwable t) {
                System.out.println("[GIZMO] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.clientquery") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long x = 1099511630121L;
                long z = -1099511634565L;
                var pos = com.farlands.g1.util.WideIdentity.chunkPos(x, z);
                byte[] raw = com.farlands.g1.y.FarChunkStore.rawBytes(level, pos);
                var payload = new com.farlands.g1.net.WideChunkPayload(x, z, raw);
                com.farlands.g1.client.WideClientChunks.clear();
                com.farlands.g1.client.WideClientChunks.accept(payload, level.palettedContainerFactory());
                var chunk = com.farlands.g1.y.FarChunkStore.load(level, pos);
                int checked = 0;
                int mismatches = 0;
                for (int i = 0; i < chunk.getSections().length; i++) {
                    var section = chunk.getSection(i);
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    int sectionY = level.getMinSectionY() + i;
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                var expected = section.getBlockState(lx, ly, lz);
                                var actual = com.farlands.g1.client.WideClientChunks.getBlockState(
                                    x, z, lx, (sectionY << 4) + ly, lz);
                                checked++;
                                if (!expected.equals(actual)) {
                                    mismatches++;
                                }
                            }
                        }
                    }
                }
                System.out.println("[CLIENTQUERY] match=" + (mismatches == 0)
                    + " checked=" + checked + " mismatches=" + mismatches);
            } catch (Throwable t) {
                System.out.println("[CLIENTQUERY] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.widedecode") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                long x = 1099511630121L;
                long z = -1099511634565L;
                var pos = com.farlands.g1.util.WideIdentity.chunkPos(x, z);
                byte[] raw = com.farlands.g1.y.FarChunkStore.rawBytes(level, pos);
                var data = com.farlands.g1.net.WideChunkData.fromBytes(raw);
                var sections = data.decodeSections(level.palettedContainerFactory());
                long decodedHash = 0xcbf29ce484222325L;
                int decodedNonAir = 0;
                for (var e : sections.entrySet()) {
                    var section = e.getValue();
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                var state = section.getBlockState(lx, ly, lz);
                                if (state.isAir()) {
                                    continue;
                                }
                                decodedNonAir++;
                                decodedHash = (decodedHash ^ state.toString().hashCode()) * 0x100000001b3L;
                            }
                        }
                    }
                }
                var chunk = com.farlands.g1.y.FarChunkStore.load(level, pos);
                long loadHash = 0xcbf29ce484222325L;
                int loadNonAir = 0;
                for (int i = 0; i < chunk.getSections().length; i++) {
                    var section = chunk.getSection(i);
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    for (int ly = 0; ly < 16; ly++) {
                        for (int lz = 0; lz < 16; lz++) {
                            for (int lx = 0; lx < 16; lx++) {
                                var state = section.getBlockState(lx, ly, lz);
                                if (state.isAir()) {
                                    continue;
                                }
                                loadNonAir++;
                                loadHash = (loadHash ^ state.toString().hashCode()) * 0x100000001b3L;
                            }
                        }
                    }
                }
                System.out.println("[WIDEDECODE] match=" + (decodedHash == loadHash)
                    + " decodedNonAir=" + decodedNonAir + " loadNonAir=" + loadNonAir
                    + " decodedHash=" + Long.toHexString(decodedHash)
                    + " loadHash=" + Long.toHexString(loadHash));
            } catch (Throwable t) {
                System.out.println("[WIDEDECODE] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        if (System.getProperty("farlands.testgen.payloadprobe") != null && !farlands$payloadProbeRan) {
            farlands$payloadProbeRan = true;
            try {
                byte[] data = new byte[4096];
                new java.util.Random(42).nextBytes(data);
                Class.forName("net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket");
                var payload = new com.farlands.g1.net.WideChunkPayload(
                    1099511630121L, -1099511634565L, data);
                var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
                com.farlands.g1.net.WideChunkPayload.STREAM_CODEC.encode(buf, payload);
                var decoded = com.farlands.g1.net.WideChunkPayload.STREAM_CODEC.decode(buf);
                boolean ok = decoded.chunkX() == payload.chunkX()
                    && decoded.chunkZ() == payload.chunkZ()
                    && java.util.Arrays.equals(decoded.data(), data);
                System.out.println("[PAYLOAD] ok=" + ok + " bytes=" + buf.readableBytes()
                    + " type=" + com.farlands.g1.net.WideChunkPayload.TYPE.id());
                var rb = new net.minecraft.network.RegistryFriendlyByteBuf(
                    io.netty.buffer.Unpooled.buffer(), self.registryAccess());
                var pkt = new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload);
                net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC
                    .encode(rb, pkt);
                var decodedPkt = net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket
                    .GAMEPLAY_STREAM_CODEC.decode(rb);
                boolean pktOk = decodedPkt.payload() instanceof com.farlands.g1.net.WideChunkPayload w
                    && w.chunkX() == payload.chunkX() && w.chunkZ() == payload.chunkZ()
                    && java.util.Arrays.equals(w.data(), data);
                System.out.println("[PAYLOAD] packetOk=" + pktOk);
            } catch (Throwable t) {
                System.out.println("[PAYLOAD] FAILED " + t);
                t.printStackTrace(System.out);
            }
            System.out.flush();
        }
        // P2b-1a: wide-keyed holder table proof. Two chunks with the same packed
        // int view must remain distinct under the wide identity.
        if (System.getProperty("farlands.testgen.wideholder") != null) {
            var wideMap = (com.farlands.g1.y.WideHolderMap) level.getChunkSource().chunkMap;
            long cx = 1L << 40;
            long cz = -(1L << 40);
            net.minecraft.world.level.ChunkPos p1 = com.farlands.g1.util.WideIdentity.chunkPos(cx, cz);
            net.minecraft.world.level.ChunkPos p2 = com.farlands.g1.util.WideIdentity.chunkPos(cx + (1L << 32), cz);
            var k1 = com.farlands.g1.util.WideIdentity.widePos(p1);
            var k2 = com.farlands.g1.util.WideIdentity.widePos(p2);
            var h1 = farlands$wideHolder(p1);
            var h2 = farlands$wideHolder(p2);
            wideMap.farlands$putWide(k1, h1);
            wideMap.farlands$putWide(k2, h2);
            boolean alias = p1.x() == p2.x() && p1.z() == p2.z();
            System.out.println("[WIDEHOLDER] aliasIntView=" + alias
                + " distinctKeys=" + !k1.equals(k2)
                + " got1=" + (wideMap.farlands$getWide(k1) == h1)
                + " got2=" + (wideMap.farlands$getWide(k2) == h2)
                + " count=" + wideMap.farlands$wideCount()
                + " k1=" + k1 + " k2=" + k2);
            System.out.flush();
        }
        // P2b-0: density-chain probe. Samples the compiled final density at one
        // point with no origin, with a synthetic wide origin, and again with no
        // origin; this proves the P2a origin injection without needing a chunk.
        String densityProbe = System.getProperty("farlands.testgen.densityprobe");
        if (densityProbe != null && !densityProbe.isEmpty()) {
            String[] dp = densityProbe.split(",");
            int px = Integer.parseInt(dp[0].trim());
            int py = Integer.parseInt(dp[1].trim());
            int pz = Integer.parseInt(dp[2].trim());
            if (level.getChunkSource().getGenerator()
                    instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator gen) {
                var router = gen.generatorSettings().value().noiseRouter();
                var sampler = level.getChunkSource().randomState().getSampler(router.finalDensity());
                var ctx = net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED;
                float base = sampler.sampleValue(ctx, px, py, pz);
                long ox = 1L << 40;
                com.farlands.g1.util.FarProjection.setGenerationOrigin(ox, -ox);
                float wide = sampler.sampleValue(ctx, px, py, pz);
                com.farlands.g1.util.FarProjection.clearGenerationOrigin();
                float again = sampler.sampleValue(ctx, px, py, pz);
                System.out.println("[DENSITYPROBE] at=" + px + "," + py + "," + pz
                    + " base=" + Float.floatToRawIntBits(base)
                    + " wide=" + Float.floatToRawIntBits(wide)
                    + " again=" + Float.floatToRawIntBits(again)
                    + " identityAgain=" + (Float.floatToRawIntBits(base) == Float.floatToRawIntBits(again))
                    + " changed=" + (Float.floatToRawIntBits(base) != Float.floatToRawIntBits(wide)));
                System.out.flush();
            } else {
                System.out.println("[DENSITYPROBE] generator is not NoiseBasedChunkGenerator");
            }
        }
        // P2 math probe: sampler helpers without/with a synthetic origin.
        if (System.getProperty("farlands.testgen.sampleprobe") != null) {
            System.out.println("[SAMPLEPROBE] identity x(123)="
                + com.farlands.g1.util.FarProjection.samplerX(123)
                + " z(-7)=" + com.farlands.g1.util.FarProjection.samplerZ(-7));
            long ox = 1L << 40;
            com.farlands.g1.util.FarProjection.setGenerationOrigin(ox, -ox);
            System.out.println("[SAMPLEPROBE] origin=(2^40,-2^40) x(123)="
                + com.farlands.g1.util.FarProjection.samplerX(123)
                + " z(-7)=" + com.farlands.g1.util.FarProjection.samplerZ(-7));
            com.farlands.g1.util.FarProjection.clearGenerationOrigin();
            System.out.flush();
        }
        // M2 storage probe: write/read a synthetic far-Y section through the
        // 2560-keyed container + sidecar. Needs -Dfarlands.y.window=true and the
        // wide2560 patch set; write mode must run with a saved world.
        String farTest = System.getProperty("farlands.testgen.farsection");
        if (farTest != null && !farTest.isEmpty()) {
            int farSy = Integer.getInteger("farlands.testgen.farsection.y", 1_000_000);
            ChunkAccess probeChunk = level.getChunk(0, 0);
            if (!(probeChunk instanceof com.farlands.g1.y.WindowedChunk windowed)) {
                System.out.println("[FARSEC-TEST] chunk is not WindowedChunk");
            } else if (!Boolean.getBoolean("farlands.y.window")) {
                System.out.println("[FARSEC-TEST] farlands.y.window is off");
            } else if (farTest.startsWith("write")) {
                var section = windowed.farlands$sectionAt(farSy);
                section.setBlockState(0, 0, 0,
                    net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState());
                windowed.farlands$moveWindowToStart(farSy);
                probeChunk.markUnsaved();
                System.out.println("[FARSEC-TEST] wrote sy=" + farSy
                    + " min=" + windowed.farlands$windowMinSectionY()
                    + " max=" + windowed.farlands$windowMaxSectionY()
                    + " getMinY=" + probeChunk.getMinY()
                    + " getMinSectionY=" + probeChunk.getMinSectionY()
                    + " getHeight=" + probeChunk.getHeight()
                    + " key=" + windowed.farlands$key(farSy));
            } else {
                var section = windowed.farlands$sectionAt(farSy);
                var state = section.getBlockState(0, 0, 0);
                System.out.println("[FARSEC-TEST] read sy=" + farSy + " state=" + state
                    + " ok=" + state.is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK)
                    + " min=" + windowed.farlands$windowMinSectionY()
                    + " max=" + windowed.farlands$windowMaxSectionY());
            }
            System.out.flush();
        }
        System.out.println("[FarLands-Test] dimension=" + level.dimension().identifier());
        System.out.flush();
        try {
            // Determinism: random ticks use the level RNG (run-order dependent)
            // and grow kelp/vines, making chunk content vary between runs.
            level.getGameRules().set(
                net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED, 0, self);
            System.out.println("[FarLands-Test] random_tick_speed=0 (determinism)");
            System.out.flush();
            for (String entry : spec.split(";")) {
                if (entry.trim().isEmpty()) continue;
                String[] parts = entry.trim().split(",");
                int cx = Integer.parseInt(parts[0].trim());
                int cz = Integer.parseInt(parts[1].trim());
                int n = parts.length > 2 ? Integer.parseInt(parts[2].trim()) : 1;
                long t0 = System.currentTimeMillis();
                ChunkAccess chunk = null;
                // P4 quantisation statistics over the whole region: adjacent-equal
                // fraction and mean |delta| of the WG surface along X.
                long eqPairs = 0;
                long totalPairs = 0;
                double absSum = 0;
                for (int dx = 0; dx < n; dx++) {
                    for (int dz = 0; dz < n; dz++) {
                        chunk = level.getChunk(cx + dx, cz + dz);
                        for (int lz = 0; lz < 16; lz++) {
                            int prev = Integer.MIN_VALUE;
                            for (int lx = 0; lx < 16; lx++) {
                                int h = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz);
                                if (lx > 0) {
                                    totalPairs++;
                                    if (h == prev) {
                                        eqPairs++;
                                    }
                                    absSum += Math.abs(h - prev);
                                }
                                prev = h;
                            }
                        }
                    }
                }
                long genMs = System.currentTimeMillis() - t0;
                String rowX = chunk != null ? farlands$row(chunk, Heightmap.Types.WORLD_SURFACE_WG, 8, true) : "none";
                String rowZ = chunk != null ? farlands$row(chunk, Heightmap.Types.WORLD_SURFACE_WG, 8, false) : "none";
                int top = chunk != null ? chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8) : -999;
                String wgHash = chunk != null ? wgHash(chunk) : "none";
                int nonEmpty = 0;
                if (chunk != null) {
                    for (int i = 0; i < chunk.getSections().length; i++) {
                        if (chunk.getSections()[i] != null && !chunk.getSections()[i].hasOnlyAir()) {
                            nonEmpty++;
                        }
                    }
                }
                StringBuilder sb = new StringBuilder();
                sb.append("[FarLands-Test] gen OK region (").append(cx).append(",").append(cz)
                    .append(")+").append(n).append("x").append(n).append(" last=(").append(cx + n - 1)
                    .append(",").append(cz + n - 1).append(") topY=").append(top).append(" timeMs=").append(genMs)
                    .append(" wgHash=").append(wgHash)
                    .append(" biome=").append(chunk.getNoiseBiome(8, 60, 8).unwrapKey().map(Object::toString).orElse("?"))
                    .append(" b(8,60,8)=").append(chunk.getBlockState(new net.minecraft.core.BlockPos(cx * 16 + 8, 60, cz * 16 + 8)))
                    .append(" topX8=").append(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8))
                    .append(" topX9=").append(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 9, 8))
                    .append(" topX12=").append(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 12, 8))
                    .append(" topZ8=").append(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 9))
                    .append(" sections=").append(nonEmpty)
                    .append(" surfWG=").append(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 8, 8))
                    .append(" floorWG=").append(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, 8, 8))
                    .append(" rowX(z8)=").append(rowX)
                    .append(" rowZ(x8)=").append(rowZ)
                    .append(" mat=").append(chunk != null ? farlands$relief(chunk) : "none")
                    .append(" b(8,64,8)=").append(chunk.getBlockState(
                        new net.minecraft.core.BlockPos(cx * 16 + 8, 64, cz * 16 + 8)))
                    .append(" b(8,100,8)=").append(chunk.getBlockState(
                        new net.minecraft.core.BlockPos(cx * 16 + 8, 100, cz * 16 + 8)))
                    .append(" statsX(pair=")
                    .append(totalPairs == 0 ? "-" : String.format(java.util.Locale.ROOT, "%.3f",
                        (double) eqPairs / totalPairs))
                    .append(",meanAbsD=")
                    .append(totalPairs == 0 ? "-" : String.format(java.util.Locale.ROOT, "%.2f",
                        absSum / totalPairs))
                    .append(")");
                System.out.println(sb);
                System.out.flush();
            }
            if (FarConfig.testgenStop()) {
                farlands$saveCountdown = FarConfig.testgenSettle();
                System.out.println("[FarLands-Test] settling " + farlands$saveCountdown + " ticks before save");
                System.out.flush();
            }
        } catch (Throwable t) {
            System.out.println("[FarLands-Test] gen FAILED: " + t);
            t.printStackTrace(System.out);
            System.out.flush();
        }
    }

    private record ScanSample(BigInteger x, BigInteger z, int minY, int maxY, double stddev, double varied) {
        void print(String prefix) {
            System.out.printf(Locale.ROOT, "[Scan] %schunk=(%d,%d) minY=%d maxY=%d stddev=%.6f varied=%.6f%n",
                    prefix, x, z, minY, maxY, stddev, varied);
            System.out.flush();
        }
    }

    @Unique
    private static void farlands$runScan(MinecraftServer server, ServerLevel level, String spec) {
        String[] center = spec.split(",", -1);
        if (center.length != 2) {
            throw new IllegalArgumentException("Scan mode requires farlands.testgen=chunkX,chunkZ");
        }
        var frame = FrameCoordinates.of(level);
        var origin = frame.sectionOrigin();
        boolean absolute = System.getProperty("farlands.testgen.origin") != null;
        int centerX = absolute ? frame.localChunkX(new BigInteger(center[0].trim()))
                : Integer.parseInt(center[0].trim());
        int centerZ = absolute ? frame.localChunkZ(new BigInteger(center[1].trim()))
                : Integer.parseInt(center[1].trim());
        int minX = Math.subtractExact(centerX, 8);
        int minZ = absolute ? frame.localChunkZ(BigInteger.valueOf(-16)) : -16;
        int maxZ = absolute ? frame.localChunkZ(BigInteger.valueOf(16)) : 16;
        System.out.printf(Locale.ROOT,
                "[Scan] start version=testgen-scan-v2 dimension=%s seed=%d origin=(%s,%s,%s) center=(%d,%d)%n",
                level.dimension().identifier(), level.getSeed(),
                origin.x(), origin.y(), origin.z(), frame.absoluteChunkX(centerX), frame.absoluteChunkZ(centerZ));
        System.out.flush();

        var source = level.getChunkSource();
        var samples = new ArrayList<ScanSample>(9 * 33);
        for (int dx = 0; dx <= 8; dx++) {
            int x = minX + dx;
            for (int dz = 0; dz <= maxZ - minZ; dz++) {
                int z = minZ + dz;
                var chunk = source.getChunk(x, z, ChunkStatus.FULL, true);
                var counts = new HashMap<Integer, Integer>();
                int minY = Integer.MAX_VALUE;
                int maxY = Integer.MIN_VALUE;
                double sum = 0;
                double squares = 0;
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                        minY = Math.min(minY, height);
                        maxY = Math.max(maxY, height);
                        sum += height;
                        squares += (double) height * height;
                        counts.merge(height, 1, Integer::sum);
                    }
                }
                double mean = sum / 256;
                double stddev = Math.sqrt(Math.max(0, squares / 256 - mean * mean));
                double varied = 1 - Collections.max(counts.values()) / 256.0;
                var sample = new ScanSample(frame.absoluteChunkX(x), frame.absoluteChunkZ(z),
                        minY, maxY, stddev, varied);
                sample.print("");
                samples.add(sample);
            }
        }
        samples.sort(Comparator.comparingDouble(ScanSample::stddev).reversed());
        for (int rank = 0; rank < 3; rank++) {
            samples.get(rank).print("rank=" + (rank + 1) + " ");
        }
        System.out.printf(Locale.ROOT, "[Scan] done chunks=%d%n", samples.size());
        System.out.flush();
        server.halt(false);
    }

    @Unique
    private static String farlands$terrainFingerprint(ChunkAccess chunk) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            var sink = new java.security.DigestOutputStream(java.io.OutputStream.nullOutputStream(), digest);
            try (var data = new java.io.DataOutputStream(new java.io.BufferedOutputStream(sink))) {
                var pos = new BlockPos.MutableBlockPos();
                for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            data.writeInt(net.minecraft.world.level.block.Block.getId(chunk.getBlockState(pos.set(x, y, z))));
                        }
                    }
                }
                for (int y = Math.floorDiv(chunk.getMinY(), 4); y <= Math.floorDiv(chunk.getMaxY(), 4); y++) {
                    for (int z = 0; z < 4; z++) {
                        for (int x = 0; x < 4; x++) {
                            data.writeUTF(chunk.getNoiseBiome(x, y, z).unwrapKey().orElseThrow().identifier().toString());
                        }
                    }
                }
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        data.writeInt(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
                        data.writeInt(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z));
                    }
                }
            }
            return hex(digest.digest());
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint terrain", e);
        }
    }

    @Unique
    private static void farlands$runSeam(MinecraftServer server, ServerLevel level, String spec, int radius) {
        String[] center = spec.split(",", -1);
        if (radius < 0 || center.length != 2) {
            throw new IllegalArgumentException("Seam mode requires a nonnegative radius and testgen=chunkX,chunkZ");
        }
        var frame = FrameCoordinates.of(level);
        var origin = frame.sectionOrigin();
        boolean absolute = System.getProperty("farlands.testgen.origin") != null;
        int centerX = absolute ? frame.localChunkX(new BigInteger(center[0].trim()))
                : Integer.parseInt(center[0].trim());
        int z = absolute ? frame.localChunkZ(new BigInteger(center[1].trim()))
                : Integer.parseInt(center[1].trim());
        int minX = Math.subtractExact(centerX, radius);
        int maxX = Math.addExact(centerX, radius);
        int width = Math.addExact(Math.multiplyExact(radius, 2), 1);
        BigInteger absoluteZ = frame.absoluteChunkZ(z);
        System.out.printf(Locale.ROOT,
                "[Seam] start version=testgen-seam-v3 dimension=%s seed=%d origin=(%s,%s,%s) center=(%d,%d) radius=%d%n",
                level.dimension().identifier(), level.getSeed(), origin.x(), origin.y(), origin.z(),
                frame.absoluteChunkX(centerX), absoluteZ, radius);
        System.out.flush();

        long interpBefore = FarProjection.testgenInterpolationCount();
        var source = level.getChunkSource();
        boolean featuresOnly = Boolean.getBoolean("farlands.testgen.seam.featuresOnly");
        if (featuresOnly || Boolean.getBoolean("farlands.testgen.seam.terrainOnly")) {
            ChunkStatus targetStatus = featuresOnly ? ChunkStatus.FEATURES : ChunkStatus.TERRAIN;
            if (GenerationCoordinateProbe.ENABLED && radius == 0) {
                GenerationCoordinateProbe.request(frame.absoluteChunkX(centerX), absoluteZ);
            }
            System.out.println("[Terrain] start version=testgen-staged-fingerprint-v2 stage=" + targetStatus);
            for (int index = 0; index < width; index++) {
                int x = minX + index;
                var chunk = source.getChunk(x, z, targetStatus, true);
                if (chunk.getPersistedStatus() != targetStatus) {
                    throw new IllegalStateException("Expected " + targetStatus + " at " + chunk.getPos()
                            + ", got " + chunk.getPersistedStatus());
                }
                System.out.printf(Locale.ROOT, "[Terrain] chunk=(%d,%d) %s%n",
                        frame.absoluteChunkX(x), absoluteZ, farlands$terrainFingerprint(chunk));
            }
            System.out.printf(Locale.ROOT, "[Terrain] done chunks=%d pathInterp=%d%n",
                    width, FarProjection.testgenInterpolationCount() - interpBefore);
            System.out.flush();
            if (!Boolean.getBoolean("farlands.testgen.keep")) {
                server.halt(false);
            }
            return;
        }
        int[][] heights = new int[width][];
        for (int index = 0; index < width; index++) {
            int x = minX + index;
            var chunk = source.getChunk(x, z, ChunkStatus.FULL, true);
            int[] surface = new int[256];
            heights[index] = surface;
            int minY = Integer.MAX_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                    surface[lx * 16 + lz] = height;
                    minY = Math.min(minY, height);
                    maxY = Math.max(maxY, height);
                }
            }
            var pos = new BlockPos.MutableBlockPos();
            int blocks = 1;
            for (int lx = 0; lx < 16; lx += 4) {
                for (int lz = 0; lz < 16; lz += 4) {
                    for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y += 8) {
                        var block = chunk.getBlockState(pos.set(lx, y, lz)).getBlock();
                        blocks = 31 * blocks + BuiltInRegistries.BLOCK.getKey(block).toString().hashCode();
                    }
                }
            }
            var biome = chunk.getNoiseBiome(2, Math.floorDiv(surface[8 * 16 + 8], 4), 2)
                    .unwrapKey().orElseThrow().identifier();
            System.out.printf(Locale.ROOT,
                    "[Seam] chunk=(%d,%d) heights=%08x blocks=%08x biome=%s minY=%d maxY=%d%n",
                    frame.absoluteChunkX(x), absoluteZ, Arrays.hashCode(surface), blocks, biome, minY, maxY);
            System.out.flush();
        }
        for (int index = 1; index < width; index++) {
            int[] left = heights[index - 1];
            int[] right = heights[index];
            int sum = 0;
            int max = 0;
            boolean mirror = true;
            for (int lz = 0; lz < 16; lz++) {
                int delta = Math.abs(left[15 * 16 + lz] - right[lz]);
                sum += delta;
                max = Math.max(max, delta);
            }
            for (int column = 0; column < 256; column++) {
                int reversedX = (15 - column / 16) * 16 + column % 16;
                mirror &= left[column] == right[reversedX];
            }
            BigInteger rightX = frame.absoluteChunkX(minX + index);
            System.out.printf(Locale.ROOT,
                    "[Seam] boundary=(%d,%d)->(%d,%d) meanAbs=%.4f maxAbs=%d sameHeightsHash=%b sameHeights=%b mirrorX=%b%n",
                    rightX.subtract(BigInteger.ONE), absoluteZ, rightX, absoluteZ, sum / 16.0, max,
                    Arrays.hashCode(left) == Arrays.hashCode(right), Arrays.equals(left, right), mirror);
        }
        System.out.printf(Locale.ROOT, "[Seam] done chunks=%d pathInterp=%d%n", width,
                FarProjection.testgenInterpolationCount() - interpBefore);
        System.out.flush();
        if (!Boolean.getBoolean("farlands.testgen.keep")) {
            server.halt(false);
        }
    }

    @Unique
    private static void farlands$runBenchmark(MinecraftServer server, ServerLevel level, String spec, int grid) {
        String[] center = spec.split(",", -1);
        if (center.length != 2) {
            throw new IllegalArgumentException("Grid mode requires farlands.testgen=chunkX,chunkZ");
        }
        var frame = FrameCoordinates.of(level);
        boolean hasBenchmarkOrigin = System.getProperty("farlands.testgen.origin") != null;
        BigInteger requestedX = hasBenchmarkOrigin ? new BigInteger(center[0].trim()) : null;
        BigInteger requestedZ = hasBenchmarkOrigin ? new BigInteger(center[1].trim()) : null;
        int centerX = hasBenchmarkOrigin ? frame.localChunkX(requestedX)
                : Integer.parseInt(center[0].trim());
        int centerZ = hasBenchmarkOrigin ? frame.localChunkZ(requestedZ)
                : Integer.parseInt(center[1].trim());
        // For even widths, the extra row and column are on the negative sides.
        int minX = Math.subtractExact(centerX, grid / 2);
        int minZ = Math.subtractExact(centerZ, grid / 2);
        Math.addExact(minX, grid - 1);
        Math.addExact(minZ, grid - 1);
        int count = Math.multiplyExact(grid, grid);
        String inflight = System.getProperty("farlands.testgen.inflight");
        if (inflight != null) {
            farlands$runInflightBenchmark(server, level, grid, minX, minZ, frame.sectionOrigin().toString(),
                    Integer.parseInt(inflight));
            return;
        }
        long[] elapsed = new long[count];
        var source = level.getChunkSource();
        var origin = frame.sectionOrigin();
        long seed = level.getSeed();
        System.out.printf(Locale.ROOT,
            "[Bench] start version=testgen-grid-v4 dimension=%s center=(%d,%d) min=(%d,%d) grid=%d%n",
            level.dimension().identifier(), centerX, centerZ, minX, minZ, grid);
        if (hasBenchmarkOrigin) {
            BigInteger absoluteMinX = frame.absoluteChunkX(minX).shiftLeft(SectionPos.SECTION_BITS);
            BigInteger absoluteMinZ = frame.absoluteChunkZ(minZ).shiftLeft(SectionPos.SECTION_BITS);
            System.out.printf(Locale.ROOT, "[Bench] frame origin=(%s,%s,%s) absoluteMin=(%d,%d)%n",
                    origin.x(), origin.y(), origin.z(), absoluteMinX, absoluteMinZ);
        }
        System.out.flush();

        long interpBefore = FarProjection.testgenInterpolationCount();
        if (GenerationCoordinateProbe.ENABLED && hasBenchmarkOrigin && grid == 1
                && (origin.x().signum() != 0 || origin.z().signum() != 0)) {
            GenerationCoordinateProbe.request(requestedX, requestedZ);
        }
        int index = 0;
        long start = System.nanoTime();
        if (grid == 1 && Boolean.getBoolean("farlands.testgen.isolated")) {
            // Each feature pass can write into adjacent chunks. Complete those passes in
            // absolute X/Z order before requesting FULL so both frames see the same writes.
            var pyramid = ChunkPyramid.GENERATION_PYRAMID;
            int radius = Math.max(pyramid.getStepTo(ChunkStatus.FEATURES).blockStateWriteRadius(),
                    pyramid.getStepTo(ChunkStatus.FULL).getAccumulatedRadiusOf(ChunkStatus.FEATURES));
            System.out.printf(Locale.ROOT, "[Bench] ordered FEATURES radius=%d%n", radius);
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                    source.getChunk(x, z, ChunkStatus.FEATURES, true);
                }
            }
        }
        for (int dx = 0; dx < grid; dx++) {
            for (int dz = 0; dz < grid; dz++) {
                long scheduled = System.nanoTime();
                // This blocking call pumps the chunk executor until the FULL request is ready.
                source.getChunk(minX + dx, minZ + dz, ChunkStatus.FULL, true);
                elapsed[index++] = System.nanoTime() - scheduled;
            }
        }
        long total = System.nanoTime() - start;
        long pathInterp = FarProjection.testgenInterpolationCount() - interpBefore;
        Arrays.sort(elapsed);
        // Nearest rank: ceil(percentile * count / 100), converted to a zero-based index.
        long p50 = elapsed[(int) ((50L * count - 1) / 100)];
        long p95 = elapsed[(int) ((95L * count - 1) / 100)];
        System.out.printf(Locale.ROOT,
            "[Bench] grid=%d n=%d totalMs=%.3f p50=%.3f p95=%.3f max=%.3f chunksPerSec=%.3f origin=(%s,%s,%s) seed=%d pathInterp=%d%n",
            grid, count, total / 1e6, p50 / 1e6, p95 / 1e6, elapsed[count - 1] / 1e6,
            count * 1e9 / total, origin.x(), origin.y(), origin.z(), seed, pathInterp);
        if (hasBenchmarkOrigin) {
            var chunk = source.getChunk(centerX, centerZ, ChunkStatus.FULL, false);
            System.out.printf(Locale.ROOT, "[Bench] center topY=%d%n",
                    chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0));
        }
        System.out.flush();
        if (!Boolean.getBoolean("farlands.testgen.keep")) {
            server.halt(false);
        }
    }

    @Unique
    private static void farlands$verifyPackedBlockPos() {
        int edge = (1 << (BlockPos.PACKED_HORIZONTAL_LENGTH - 1)) - 1;
        for (int[] xyz : new int[][]{{0, 0, 0}, {-1, -64, 1}, {edge, 319, -edge - 1},
                {-edge - 1, -64, edge}, {Integer.MAX_VALUE, -900, Integer.MIN_VALUE}}) {
            long key = BlockPos.asLong(xyz[0], xyz[1], xyz[2]);
            farlands$checkPackedBlockPos(key, xyz);
        }

        long legacyKey = Long.MIN_VALUE + 0x4040;
        int[] legacy = {123_456_789, -678, -987_654_321};
        try {
            for (var field : BlockPos.class.getDeclaredFields()) {
                if (!field.getName().endsWith("REAL_COORDS")) continue;
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                var coordinates = (java.util.Map<Long, int[]>) field.get(null);
                if (coordinates.putIfAbsent(legacyKey, legacy) != null) {
                    throw new IllegalStateException("Packed block position probe key already exists");
                }
                try {
                    farlands$checkPackedBlockPos(legacyKey, legacy);
                } finally {
                    coordinates.remove(legacyKey, legacy);
                }
                System.out.println("[PackedBlockPos] packed-block-pos-v1 cases=6");
                return;
            }
            throw new IllegalStateException("Legacy coordinate map not found");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot verify legacy packed coordinates", e);
        }
    }

    @Unique
    private static void farlands$checkPackedBlockPos(long key, int[] xyz) {
        if (BlockPos.getX(key) != xyz[0] || BlockPos.getY(key) != xyz[1] || BlockPos.getZ(key) != xyz[2]) {
            throw new IllegalStateException("Packed block position mismatch: " + Arrays.toString(xyz));
        }
    }

    @Unique
    private static void farlands$verifyTrackerSet(ServerLevel level) {
        try {
            var trackerType = Class.forName("net.minecraft.server.level.ChunkMap$TrackedEntity");
            var constructor = trackerType.getDeclaredConstructor(net.minecraft.server.level.ChunkMap.class,
                    net.minecraft.world.entity.Entity.class, int.class,
                    net.minecraft.world.entity.UpdateInterval.class, boolean.class);
            constructor.setAccessible(true);
            var pigType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
                    net.minecraft.resources.Identifier.withDefaultNamespace("pig"));
            var pig = pigType.create(level,
                    net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            Object tracker = constructor.newInstance(level.getChunkSource().chunkMap, pig, 5,
                    net.minecraft.world.entity.UpdateInterval.periodic(3), false);
            var field = trackerType.getDeclaredField("seenBy");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var viewers = (java.util.Set<Object>) field.get(tracker);
            boolean expected = Boolean.getBoolean("farlands.perf.paperTrackerSet");
            if ((viewers instanceof it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<?>) != expected) {
                throw new IllegalStateException("Unexpected tracker viewer set: " + viewers.getClass());
            }
            var first = new Object();
            viewers.add(first);
            for (int index = 0; index < 16; index++) {
                viewers.add(new String("same"));
            }
            if (viewers.size() != 17 || !viewers.remove(first) || viewers.contains(first)) {
                throw new IllegalStateException("Tracker viewer set lost reference identity");
            }
            System.out.printf(Locale.ROOT, "[TrackerSetProbe] identity-and-growth-ok paper=%s%n", expected);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot verify tracked entity viewer set", e);
        }
    }

    @Unique
    private static void farlands$fingerprintLightPackets(ServerLevel level, ChunkAccess[] chunks) {
        var engine = level.getChunkSource().getLightEngine();
        for (ChunkAccess chunk : chunks) {
            var pos = chunk.getPos();
            var packet = new net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData(
                    pos, engine, null, null);
            var buffer = io.netty.buffer.Unpooled.buffer();
            try {
                net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData.STREAM_CODEC.encode(buffer, packet);
                byte[] bytes = new byte[buffer.readableBytes()];
                buffer.readBytes(bytes);
                var digest = java.security.MessageDigest.getInstance("SHA-256");
                System.out.printf(Locale.ROOT, "[LightPacket] x=%d z=%d bytes=%d sha256=%s%n",
                        pos.x(), pos.z(), bytes.length, hex(digest.digest(bytes)));
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException("Cannot fingerprint light packet", e);
            } finally {
                buffer.release();
            }
        }
    }

    @Unique
    private static void farlands$runInflightBenchmark(MinecraftServer server, ServerLevel level,
            int grid, int minX, int minZ, String origin, int inflight) {
        if (Boolean.getBoolean("farlands.testgen.verifyTrackerSet")) {
            farlands$verifyTrackerSet(level);
        }
        if (Boolean.getBoolean("farlands.testgen.verifyPackedBlockPos")) {
            farlands$verifyPackedBlockPos();
        }
        int count = Math.multiplyExact(grid, grid);
        if (inflight < 1 || inflight > Math.min(64, count)) {
            throw new IllegalArgumentException("Invalid testgen in-flight limit: " + inflight);
        }
        var source = level.getChunkSource();
        try {
            // The public getChunkFuture blocks when called on the server thread.
            // Use the same submission and event loop as vanilla without waiting per request.
            var submit = ServerChunkCache.class.getDeclaredMethod(
                    "getChunkFutureMainThread", int.class, int.class, ChunkStatus.class, boolean.class);
            var executorField = ServerChunkCache.class.getDeclaredField("mainThreadProcessor");
            submit.setAccessible(true);
            executorField.setAccessible(true);
            var executor = (BlockableEventLoop<?>) executorField.get(source);
            var chunks = new ChunkAccess[count];
            var elapsed = new long[count];
            var completedAt = new long[count];
            System.out.printf(Locale.ROOT,
                    "[Inflight] start version=testgen-inflight-v1 grid=%d limit=%d origin=%s seed=%d min=(%d,%d)%n",
                    grid, inflight, origin, level.getSeed(), minX, minZ);
            System.out.flush();
            long interpBefore = FarProjection.testgenInterpolationCount();
            long start = System.nanoTime();
            long deadline = start + TimeUnit.SECONDS.toNanos(60);
            for (int first = 0; first < count; first += inflight) {
                var batch = new ArrayList<CompletableFuture<ChunkResult<ChunkAccess>>>(inflight);
                for (int index = first; index < Math.min(first + inflight, count); index++) {
                    int sample = index;
                    long requested = System.nanoTime();
                    @SuppressWarnings("unchecked")
                    var future = (CompletableFuture<ChunkResult<ChunkAccess>>) submit.invoke(source,
                            minX + index / grid, minZ + index % grid, ChunkStatus.FULL, true);
                    batch.add(future.whenComplete((result, failure) -> {
                        long finished = System.nanoTime();
                        elapsed[sample] = finished - requested;
                        completedAt[sample] = finished - start;
                    }));
                }
                var all = CompletableFuture.allOf(batch.toArray(CompletableFuture<?>[]::new));
                executor.managedBlock(() -> all.isDone() || System.nanoTime() - deadline >= 0);
                if (!all.isDone()) {
                    throw new IllegalStateException("Timed out at grid index " + first);
                }
                for (int offset = 0; offset < batch.size(); offset++) {
                    chunks[first + offset] = batch.get(offset).join()
                            .orElseThrow(() -> new IllegalStateException("FULL request failed"));
                }
            }
            long total = System.nanoTime() - start;
            long interpolated = FarProjection.testgenInterpolationCount() - interpBefore;
            Arrays.sort(elapsed);
            int center = grid / 2 * grid + grid / 2;
            if (Boolean.getBoolean("farlands.testgen.verifyCompletedChunkWait")) {
                var pos = chunks[center].getPos();
                var cached = level.getChunkSource().getChunk(pos.x(), pos.z(), ChunkStatus.FULL, true);
                if (cached != chunks[center]) {
                    throw new IllegalStateException("Completed chunk lookup returned a different object");
                }
                System.out.println("[ChunkWaitProbe] synchronous lookup matched FULL chunk");
            }

            if (Boolean.getBoolean("farlands.testgen.lightPacketFingerprints")) {
                farlands$fingerprintLightPackets(level, chunks);
            }
            int fingerprint = 1;
            boolean logFingerprints = Boolean.getBoolean("farlands.testgen.chunkFingerprints");
            for (ChunkAccess chunk : chunks) {
                String hash = wgHash(chunk);
                fingerprint = 31 * fingerprint + hash.hashCode();
                if (logFingerprints) {
                    var pos = chunk.getPos();
                    System.out.printf(Locale.ROOT, "[InflightChunk] x=%d z=%d %s %s%n", pos.x(), pos.z(), hash,
                            farlands$scanBlockFingerprint(chunk));
                }
            }
            System.out.printf(Locale.ROOT,
                    "[Inflight] n=%d limit=%d totalMs=%.3f chunksPerSec=%.3f firstMs=%.3f centerMs=%.3f p95Ms=%.3f maxMs=%.3f pathInterp=%d topY=%d gridHash=%08x centerHash={%s}%n",
                    count, inflight, total / 1e6, count * 1e9 / total,
                    Arrays.stream(completedAt).min().orElseThrow() / 1e6, completedAt[center] / 1e6,
                    elapsed[(int) ((95L * count - 1) / 100)] / 1e6, elapsed[count - 1] / 1e6,
                    interpolated, chunks[center].getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0),
                    fingerprint, wgHash(chunks[center]));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot run the in-flight testgen probe", e);
        } finally {
            System.out.flush();
            if (!Boolean.getBoolean("farlands.testgen.keep")) {
                server.halt(false);
            }
        }
    }

    /**
     * Deterministic generation-time fingerprint: WORLD_SURFACE_WG and
     * OCEAN_FLOOR_WG heightmaps (computed before features/post-processing)
     * plus the quart-resolution biome grid. Unlike saved chunk NBT this does
     * not depend on ticking, lighting or save timing, so it is a valid
     * cross-run comparison instrument.
     */
    @Unique
    private static String farlands$scanBlockFingerprint(ChunkAccess chunk) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            var sink = new java.security.DigestOutputStream(java.io.OutputStream.nullOutputStream(), digest);
            var surface = Heightmap.Types.WORLD_SURFACE_WG.isOpaque();
            var floor = Heightmap.Types.OCEAN_FLOOR_WG.isOpaque();
            int[] surfaceHeights = new int[256];
            int[] floorHeights = new int[256];
            Arrays.fill(surfaceHeights, chunk.getMinY() - 1);
            Arrays.fill(floorHeights, chunk.getMinY() - 1);
            var pos = new BlockPos.MutableBlockPos();
            var oreBlocks = new java.util.IdentityHashMap<net.minecraft.world.level.block.Block, Boolean>();
            int oreCount = 0;
            long oreHash = 0xcbf29ce484222325L;
            try (var data = new java.io.DataOutputStream(new java.io.BufferedOutputStream(sink))) {
                for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y++) {
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            var state = chunk.getBlockState(pos.set(x, y, z));
                            int stateId = net.minecraft.world.level.block.Block.getId(state);
                            data.writeInt(stateId);
                            if (oreBlocks.computeIfAbsent(state.getBlock(), block -> {
                                String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
                                return path.endsWith("_ore") || path.equals("ancient_debris");
                            })) {
                                oreCount++;
                                oreHash = (oreHash ^ ((long) y << 8 | x << 4 | z)) * 0x100000001b3L;
                                oreHash = (oreHash ^ stateId) * 0x100000001b3L;
                            }
                            int index = x * 16 + z;
                            if (surface.test(state)) surfaceHeights[index] = y;
                            if (floor.test(state)) floorHeights[index] = y;
                        }
                    }
                }
            }
            return String.format(Locale.ROOT, "blocks=%s rebuiltSurf=%08x rebuiltFloor=%08x oreCount=%d oreHash=%016x",
                    hex(digest.digest()), Arrays.hashCode(surfaceHeights), Arrays.hashCode(floorHeights), oreCount, oreHash);
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint block states", e);
        }
    }

    @Unique
    private static String wgHash(ChunkAccess chunk) {
        try {
            java.security.MessageDigest surfMd = java.security.MessageDigest.getInstance("SHA-256");
            java.security.MessageDigest floorMd = java.security.MessageDigest.getInstance("SHA-256");
            java.io.ByteArrayOutputStream surfBos = new java.io.ByteArrayOutputStream();
            java.io.ByteArrayOutputStream floorBos = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream surfDos = new java.io.DataOutputStream(surfBos);
            java.io.DataOutputStream floorDos = new java.io.DataOutputStream(floorBos);
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    surfDos.writeInt(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz));
                    floorDos.writeInt(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, lx, lz));
                }
            }
            surfDos.flush();
            floorDos.flush();

            java.security.MessageDigest biomeMd = java.security.MessageDigest.getInstance("SHA-256");
            java.io.ByteArrayOutputStream biomeBos = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream biomeDos = new java.io.DataOutputStream(biomeBos);
            for (int qx = 0; qx < 4; qx++) {
                for (int qz = 0; qz < 4; qz++) {
                    biomeDos.writeUTF(chunk.getNoiseBiome(qx, 16, qz).unwrapKey().map(Object::toString).orElse("?"));
                }
            }
            biomeDos.flush();

            return "surf=" + hex(surfMd.digest(surfBos.toByteArray())).substring(0, 12)
                + " floor=" + hex(floorMd.digest(floorBos.toByteArray())).substring(0, 12)
                + " biome=" + hex(biomeMd.digest(biomeBos.toByteArray())).substring(0, 12);
        } catch (Exception e) {
            return "err:" + e.getClass().getSimpleName();
        }
    }

    @Unique
    private static String hex(byte[] hash) {
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return hex.toString();
    }

    /**
     * 16x16 base-36 relief of the WG surface (min..max normalized, row-major):
     * a matrix view so striped terrain can be judged from the log without
     * trusting a single point. Absolute values stay in wgHash.
     */
    @Unique
    private static String farlands$relief(ChunkAccess chunk) {
        int[] h = new int[256];
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int v = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz);
                h[lx * 16 + lz] = v;
                if (v < min) {
                    min = v;
                }
                if (v > max) {
                    max = v;
                }
            }
        }
        int span = Math.max(1, max - min);
        StringBuilder sb = new StringBuilder(256);
        for (int i = 0; i < 256; i++) {
            sb.append(Character.forDigit((h[i] - min) * 35 / span, 36));
        }
        return sb.toString();
    }

    /** Sixteen WG surface heights along one axis (quantization dump: pairs/steps). */
    @Unique
    private static String farlands$row(ChunkAccess chunk, Heightmap.Types type, int fixed, boolean xAxis) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(chunk.getHeight(type, xAxis ? i : fixed, xAxis ? fixed : i));
        }
        return sb.toString();
    }
}
