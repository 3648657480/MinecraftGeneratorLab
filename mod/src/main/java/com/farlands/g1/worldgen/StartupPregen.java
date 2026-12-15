package com.farlands.g1.worldgen;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Bounded dedicated-server pre-generation. All submissions and collection run on the server thread. */
public final class StartupPregen {
    public interface ChunkRequests {
        CompletableFuture<ChunkResult<ChunkAccess>> farlands$pregenRequest(
                int x, int z, ChunkStatus status, boolean load);
    }

    private static final TicketType PREGEN = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);

    private record Request(ChunkPos pos, CompletableFuture<ChunkResult<ChunkAccess>> future) {}

    private final ServerLevel level;
    private final Address origin;
    private final int minX;
    private final int minZ;
    private final int width;
    private final int total;
    private final int limit;
    private final ArrayList<Request> pending = new ArrayList<>();
    private int submitted;
    private int completed;

    public StartupPregen(ServerLevel level, String specification) {
        var args = specification.split(",", -1);
        if (args.length != 3) throw new IllegalArgumentException("Expected farlands.pregen=x,z,radius");
        int x = Integer.parseInt(args[0].trim());
        int z = Integer.parseInt(args[1].trim());
        int radius = Integer.parseInt(args[2].trim());
        if (radius < 0 || radius > 128) throw new IllegalArgumentException("Pregen radius must be 0–128");
        limit = Integer.getInteger("farlands.pregen.inflight", 4);
        if (limit < 1 || limit > 16) throw new IllegalArgumentException("Pregen in-flight limit must be 1–16");
        this.level = level;
        origin = FrameCoordinates.of(level).sectionOrigin();
        minX = Math.subtractExact(x, radius);
        minZ = Math.subtractExact(z, radius);
        int maxX = Math.addExact(x, radius);
        int maxZ = Math.addExact(z, radius);
        LocalGenerationBounds.require(Math.multiplyExact(minX, 16), Math.multiplyExact(minZ, 16), "pregen minimum");
        LocalGenerationBounds.require(Math.addExact(Math.multiplyExact(maxX, 16), 15),
                Math.addExact(Math.multiplyExact(maxZ, 16), 15), "pregen maximum");
        width = radius * 2 + 1;
        total = width * width;
        LogUtils.getLogger().info("[Pregen] startup-pregen-v1 seed={} origin={} localCenter={},{} total={} limit={}",
                level.getSeed(), origin, x, z, total, limit);
    }

    public boolean tick() {
        if (!origin.equals(FrameCoordinates.of(level).sectionOrigin()) || level.getServer().getPlayerList().getPlayerCount() != 0) {
            releasePending();
            LogUtils.getLogger().warn("[Pregen] stopped after {}/{} FULL: frame or player set changed", completed, total);
            return true;
        }

        for (var iterator = pending.iterator(); iterator.hasNext();) {
            var request = iterator.next();
            if (!request.future().isDone()) continue;
            var result = request.future().join();
            result.orElseThrow(() -> new IllegalStateException("Pregen FULL request failed at "
                    + request.pos() + ": " + result.getError()));
            level.getChunkSource().removeTicketWithRadius(PREGEN, request.pos(), 0);
            iterator.remove();
            completed++;
        }
        if (completed == total) {
            LogUtils.getLogger().info("[Pregen] completed FULL={} limit={} ticks={}",
                    completed, limit, level.getServer().getTickCount());
            return true;
        }

        var source = (ChunkRequests) level.getChunkSource();
        int budget = Math.min(limit - pending.size(), 2);
        while (budget-- > 0 && submitted < total) {
            int x = minX + submitted / width;
            int z = minZ + submitted % width;
            var pos = new ChunkPos(x, z);
            level.getChunkSource().addTicketWithRadius(PREGEN, pos, 0);
            try {
                pending.add(new Request(pos, source.farlands$pregenRequest(x, z, ChunkStatus.FULL, true)));
            } catch (RuntimeException failure) {
                level.getChunkSource().removeTicketWithRadius(PREGEN, pos, 0);
                throw failure;
            }
            submitted++;
        }
        return false;
    }

    public void releasePending() {
        for (Request request : pending) {
            level.getChunkSource().removeTicketWithRadius(PREGEN, request.pos(), 0);
        }
        pending.clear();
    }
}
