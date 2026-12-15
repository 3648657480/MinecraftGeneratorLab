package com.farlands.g1.mixin;

import com.google.common.collect.Sets;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityViewerSetMixin {
    @Unique private static final boolean FARLANDS_PAPER_TRACKER_SET =
            com.farlands.g1.util.TenStackTrial.flag("farlands.perf.paperTrackerSet");
    @Unique private static final AtomicBoolean FARLANDS_TRACKER_SET_LOGGED = new AtomicBoolean();

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Sets;newIdentityHashSet()Ljava/util/Set;"))
    private Set<ServerPlayerConnection> farlands$viewerSet() {
        if (!FARLANDS_PAPER_TRACKER_SET) return Sets.newIdentityHashSet();
        if (!FARLANDS_TRACKER_SET_LOGGED.get() && FARLANDS_TRACKER_SET_LOGGED.compareAndSet(false, true)) {
            LogUtils.getLogger().info("[WorldGen] paper-tracker-set-v1");
        }
        return new ReferenceOpenHashSet<>(2);
    }
}
