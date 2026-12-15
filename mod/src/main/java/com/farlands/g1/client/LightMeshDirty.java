package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.core.SectionPos;
import org.slf4j.Logger;

/** Supplemental client-thread invalidations for light changes published without a vanilla callback. */
public final class LightMeshDirty {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int IMMEDIATE_LIMIT = 256;
    private static final int SPREAD_BUDGET = 64;

    private final LongLinkedOpenHashSet changedLight = new LongLinkedOpenHashSet();
    private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
    private final List<Switch> switches = new ArrayList<>();
    private boolean spreading;

    private record Switch(long epoch, int sectionsBefore, MeshProbe.Counts counts) {}

    public void lightChanged(long key) {
        changedLight.add(key);
    }

    void frameSwitched(long epoch, int dx, int dz, int sectionsBefore, MeshProbe.Counts counts) {
        shift(changedLight, dx, dz);
        shift(pending, dx, dz);
        switches.add(new Switch(epoch, sectionsBefore, counts));
    }

    void clear() {
        changedLight.clear();
        pending.clear();
        spreading = false;
    }

    public void beforeExtraction(Minecraft minecraft, ClientLevel level) {
        if (changedLight.isEmpty() && pending.isEmpty() && switches.isEmpty()) return;
        var view = minecraft.levelRenderer.viewArea();
        if (view != null) collectNeighbors(level, view);

        int candidates = pending.size();
        spreading |= candidates > IMMEDIATE_LIMIT;
        int budget = spreading ? SPREAD_BUDGET : IMMEDIATE_LIMIT;
        int marked = 0;
        // Bound queue consumption as well as marks, including when the player has left the old area.
        for (int i = 0; view != null && i < budget && !pending.isEmpty(); i++) {
            long key = pending.removeFirstLong();
            if (hasTerrain(level, view, SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))) {
                minecraft.levelExtractor.setSectionDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
                marked++;
            }
        }
        if (pending.isEmpty()) spreading = false;

        for (var change : switches) {
            var counts = change.counts();
            LOGGER.info("[LightRing] dirty epoch={} marked={} sections={} budget={} sectionsBefore={} candidates={} pending={} switches={} revision=light-mesh-dirty-v1 meshCompiled={} redirty={}",
                    change.epoch(), marked, view == null ? 0 : view.size(), budget, change.sectionsBefore(),
                    candidates, pending.size(), switches.size(),
                    counts == null ? 0 : counts.compiled(), counts == null ? 0 : counts.redirty());
        }
        switches.clear();
    }

    private void collectNeighbors(ClientLevel level, ViewArea view) {
        while (!changedLight.isEmpty()) {
            long key = changedLight.removeFirstLong();
            // Match the vanilla light packet's one-section neighborhood, including diagonals.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = SectionPos.x(key) + dx;
                    int z = SectionPos.z(key) + dz;
                    for (int dy = -1; dy <= 1; dy++) {
                        int y = SectionPos.y(key) + dy;
                        if (hasTerrain(level, view, x, y, z)) pending.add(SectionPos.asLong(x, y, z));
                    }
                }
            }
        }
    }

    private static boolean hasTerrain(ClientLevel level, ViewArea view, int x, int y, int z) {
        var center = view.getCameraSectionPos();
        int radius = view.getViewDistance();
        if (Math.abs((long) x - center.x()) > radius || Math.abs((long) z - center.z()) > radius
                || y < view.minSectionY() || y > view.maxSectionY()) return false;
        var chunk = level.getChunkSource().getChunk(x, z, false);
        return chunk != null && !chunk.getSection(level.getSectionIndexFromSectionY(y)).hasOnlyAir();
    }

    private static void shift(LongLinkedOpenHashSet keys, int dx, int dz) {
        if (keys.isEmpty() || (dx == 0 && dz == 0)) return;
        long[] previous = keys.toLongArray();
        keys.clear();
        for (long key : previous) {
            keys.add(SectionPos.offset(key, -dx, 0, -dz));
        }
    }
}
