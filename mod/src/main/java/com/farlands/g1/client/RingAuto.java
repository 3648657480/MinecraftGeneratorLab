package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.slf4j.Logger;

/** Client-thread survey state for one level. */
public final class RingAuto {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int INTERVAL_TICKS = 50;
    private static final long POST_SWITCH_NANOS = TimeUnit.SECONDS.toNanos(10);

    private LocalPlayer previousPlayer;
    private double x;
    private double y;
    private double z;
    private int ticks;
    private boolean switched;
    private long switchNanos;

    public void tick(Minecraft minecraft, long epoch) {
        var player = minecraft.player;
        if (player == null) {
            previousPlayer = null;
            return;
        }
        double nextX = player.getX();
        double nextY = player.getY();
        double nextZ = player.getZ();
        boolean moved = player == previousPlayer && (nextX != x || nextY != y || nextZ != z);
        previousPlayer = player;
        x = nextX;
        y = nextY;
        z = nextZ;
        if (++ticks < INTERVAL_TICKS) return;
        ticks = 0;

        if (!moved && !(switched && System.nanoTime() - switchNanos < POST_SWITCH_NANOS)) return;
        long now = System.currentTimeMillis();
        int compileQueue = compileQueueSize(minecraft);
        var survey = RingDump.scan(minecraft, false);
        if (survey == null) return;
        LOGGER.info("[RingAuto] t={} epoch={} surface={} noChunk={} noMesh={} darkMesh={} okMesh={} clientChunks={} compileQueue={}",
                now, epoch, survey.surface, survey.noChunk, survey.noMesh, survey.darkMesh, survey.okMesh,
                survey.clientChunks, compileQueue);
        LOGGER.info("[RingAuto] verdict noChunk>0? {} noMesh>0? {} darkMesh>0? {} main={}",
                survey.noChunk > 0, survey.noMesh > 0, survey.darkMesh > 0,
                verdict(survey.noChunk, survey.noMesh, survey.darkMesh));
        LOGGER.info("[RingAuto] meshless inView={} notInView={}",
                survey.meshlessInView, survey.noMesh - survey.meshlessInView);
    }

    private static String verdict(int noChunk, int noMesh, int darkMesh) {
        if (noChunk == 0 && noMesh == 0 && darkMesh == 0) return "none";
        if (noChunk >= noMesh && noChunk >= darkMesh) return "chunk-load";
        return noMesh >= darkMesh ? "mesh" : "light";
    }

    void frameSwitched(long epoch, int sections, int kept, int recreated, int dropped, int reDirtied,
                       int keptCompiled) {
        switched = true;
        switchNanos = System.nanoTime();
        previousPlayer = null;
        LOGGER.info("[RingAuto] switch epoch={} sections={} kept={} recreated={} dropped={} reDirtied={} keptCompiled={} keptUncompiled={}",
                epoch, sections, kept, recreated, dropped, reDirtied, keptCompiled, kept - keptCompiled);
    }

    static int compileQueueSize(Minecraft minecraft) {
        var dispatcher = minecraft.levelRenderer.sectionRenderDispatcher();
        if (dispatcher == null) return -1;
        try {
            return dispatcher.getCompileQueueSize();
        } catch (LinkageError unavailable) {
            return -1;
        }
    }
}
