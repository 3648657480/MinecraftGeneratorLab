package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.OreBitSetVerification;
import com.mojang.logging.LogUtils;
import java.util.BitSet;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(OreFeature.class)
abstract class OreFeatureScratchMixin {
    @Unique private static final boolean FARLANDS_REUSE_ORE_BITS =
            com.farlands.g1.util.TenStackTrial.flag("farlands.worldgen.reuseOreBits");
    @Unique private static final boolean FARLANDS_VERIFY_ORE_BITS =
            Boolean.getBoolean("farlands.testgen.verifyOreBits");
    @Unique private static final int FARLANDS_MAX_CACHED_BITS = 65_536;
    @Unique private static final ThreadLocal<BitSet> FARLANDS_ORE_BITS =
            ThreadLocal.withInitial(BitSet::new);
    @Unique private static final AtomicBoolean FARLANDS_ORE_BITS_LOGGED = new AtomicBoolean();

    @Redirect(method = "doPlace", at = @At(value = "NEW", target = "(I)Ljava/util/BitSet;"))
    private BitSet farlands$oreBits(int bits) {
        if (!FARLANDS_REUSE_ORE_BITS || bits < 0 || bits > FARLANDS_MAX_CACHED_BITS) {
            return new BitSet(bits);
        }
        // Vanilla uses this set only within doPlace, for membership and marking.
        BitSet visited = FARLANDS_ORE_BITS.get();
        visited.clear();
        if (FARLANDS_ORE_BITS_LOGGED.compareAndSet(false, true)) {
            LogUtils.getLogger().info("[WorldGen] ore-bitset-reuse-v1");
        }
        return FARLANDS_VERIFY_ORE_BITS ? new OreBitSetVerification(visited, bits) : visited;
    }
}
