package com.farlands.g1.window;

import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.MovingOrigin.Request;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;

/** Owns the temporary column requests for one level, on the server thread. */
public final class MovingOriginColumnLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_REQUESTS_PER_TICK = Integer.getInteger("farlands.load.columns", 48);
    private static final long REQUEST_BUDGET_NS = Long.getLong("farlands.load.budgetMs", 6L) * 1_000_000L;
    private static final int TIMEOUT_TICKS = 600;
    private static final int TICKET_RADIUS = 0;
    // TicketStorage matches types by identity. This one loads FULL without
    // simulation or persistence, and can expire even when loading stalls.
    private static final TicketType WINDOW_TICKET = new TicketType(TIMEOUT_TICKS + 1L,
            TicketType.FLAG_LOADING | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);

    private record Column(int x, int z) {
        static Column from(Address address) {
            if (address.x().bitLength() > 31 || address.z().bitLength() > 31) {
                return null;
            }
            return new Column(address.x().intValue(), address.z().intValue());
        }

        ChunkPos position() {
            return new ChunkPos(x, z);
        }
    }

    private static final class PendingColumn {
        final List<Request> sections = new ArrayList<>();
        long requestedAt;
    }

    private final Map<Column, PendingColumn> pending = new LinkedHashMap<>();
    private long tick;
    private long maxTickNanos;

    public void tick(ServerLevel level, MovingOrigin<Section> window,
                     MovingOrigin.Change<Section> change, long startedAt) {
        tick++;
        ServerChunkCache chunks = level.getChunkSource();
        int previousPending = pending.size();
        boolean pendingChanged = false;

        for (Request request : change.cancelled()) {
            PendingColumn column = pending.get(Column.from(request.address()));
            if (column != null) {
                pendingChanged |= column.sections.remove(request);
            }
        }
        for (Request request : change.requests()) {
            Column column = Column.from(request.address());
            if (column != null) {
                pending.computeIfAbsent(column, key -> new PendingColumn()).sections.add(request);
                pendingChanged = true;
            }
        }

        List<Map.Entry<Column, PendingColumn>> toRequest = new ArrayList<>();
        int loaded = 0;
        List<Column> stalled = new ArrayList<>();
        var entries = pending.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            Column column = entry.getKey();
            PendingColumn work = entry.getValue();
            if (!work.sections.isEmpty()) {
                if (chunks.getChunkNow(column.x(), column.z()) != null) {
                    for (Request request : work.sections) {
                        window.complete(request, new Section(request.address()));
                    }
                    loaded++;
                } else if (work.requestedAt == 0) {
                    if (toRequest.size() < MAX_REQUESTS_PER_TICK) {
                        toRequest.add(entry);
                    }
                    continue;
                } else if (tick - work.requestedAt < TIMEOUT_TICKS) {
                    continue;
                } else {
                    stalled.add(column);
                }
            }
            release(chunks, column, work);
            entries.remove();
        }
        long requestStart = System.nanoTime();
        int requested = 0;
        for (var entry : toRequest) {
            if (System.nanoTime() - requestStart >= REQUEST_BUDGET_NS) {
                break;
            }
            chunks.addTicketWithRadius(WINDOW_TICKET, entry.getKey().position(), TICKET_RADIUS);
            entry.getValue().requestedAt = tick;
            requested++;
        }
        long requestNanos = System.nanoTime() - requestStart;
        maxTickNanos = Math.max(maxTickNanos, System.nanoTime() - startedAt);

        for (Column column : stalled) {
            LOGGER.warn("[MovingOrigin] stalled column=({},{})", column.x(), column.z());
        }
        if (pendingChanged || requested != 0 || loaded != 0 || pending.size() != previousPending) {
            LOGGER.info("[MovingOrigin] level={} requested=+{} loaded=+{} pending={} requestNs={} maxTickNs={}",
                    level.dimension().identifier(), requested, loaded, pending.size(), requestNanos, maxTickNanos);
        }
    }

    public void clear(ServerChunkCache chunks) {
        pending.forEach((column, work) -> release(chunks, column, work));
        pending.clear();
    }

    private static void release(ServerChunkCache chunks, Column column, PendingColumn work) {
        if (work.requestedAt != 0) {
            chunks.removeTicketWithRadius(WINDOW_TICKET, column.position(), TICKET_RADIUS);
        }
    }
}
