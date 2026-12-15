package com.farlands.g1.mixin;

import com.farlands.g1.util.FarBlockKeys;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockPos.class)
public class BlockPosMixin {

    @Shadow private static long PACKED_X_MASK;
    @Shadow private static long PACKED_Y_MASK;
    @Shadow private static long PACKED_Z_MASK;
    @Shadow public static int PACKED_HORIZONTAL_LENGTH;
    @Shadow private static int PACKED_Y_LENGTH;
    @Shadow private static int X_OFFSET;
    @Shadow private static int Z_OFFSET;

    @Unique private static final long HANDLE_FLAG = Long.MIN_VALUE;
    @Unique private static final ConcurrentHashMap<Long, int[]> REAL_COORDS = new ConcurrentHashMap<>();
    @Unique private static final AtomicLong NEXT_HANDLE = new AtomicLong(0);
    @Unique private static final int MAX_MAP_SIZE = 200000;

    // NOTE (F0-2): the PACKED_HORIZONTAL_LENGTH widening redirect that used to
    // live here changed the packing layout for ALL coordinates, which changed
    // BlockPos.hashCode and therefore HashSet/HashMap iteration order versus
    // vanilla (reproducible terrain differences, e.g. tree features at
    // chunk (625000,625000)). Vanilla packing already covers the whole
    // vanilla range (+/-33,554,431); coordinates beyond that use the handle
    // map below. Do not reintroduce a global layout change.

    @Overwrite
    public static long asLong(int x, int y, int z) {
        int max = (1 << (PACKED_HORIZONTAL_LENGTH - 1)) - 1;
        int min = -(1 << (PACKED_HORIZONTAL_LENGTH - 1));
        if (x >= min && x <= max && z >= min && z <= max) {
            long node = 0L;
            node |= ((long)x & PACKED_X_MASK) << X_OFFSET;
            node |= ((long)y & PACKED_Y_MASK) << 0;
            node |= ((long)z & PACKED_Z_MASK) << Z_OFFSET;
            return node;
        }
        if (REAL_COORDS.size() < MAX_MAP_SIZE) {
            long handle = HANDLE_FLAG | NEXT_HANDLE.incrementAndGet();
            REAL_COORDS.put(handle, new int[]{x, y, z});
            return handle;
        }
        x = Mth.clamp(x, min, max);
        z = Mth.clamp(z, min, max);
        long node = 0L;
        node |= ((long)x & PACKED_X_MASK) << X_OFFSET;
        node |= ((long)y & PACKED_Y_MASK) << 0;
        node |= ((long)z & PACKED_Z_MASK) << Z_OFFSET;
        return node;
    }

    /** @author FarLands @reason Decode packed X without stacked callback allocations. */
    @Overwrite
    public static int getX(long key) {
        BlockPos far = FarBlockKeys.posFor(key);
        if (far != null) return far.getX();
        int[] legacy = farlands$legacyCoords(key);
        if (legacy != null) return legacy[0];
        return (int) (key << (64 - X_OFFSET - PACKED_HORIZONTAL_LENGTH) >> (64 - PACKED_HORIZONTAL_LENGTH));
    }

    /** @author FarLands @reason Decode packed Y without stacked callback allocations. */
    @Overwrite
    public static int getY(long key) {
        BlockPos far = FarBlockKeys.posFor(key);
        if (far != null) return far.getY();
        int[] legacy = farlands$legacyCoords(key);
        if (legacy != null) return legacy[1];
        return (int) (key << (64 - PACKED_Y_LENGTH) >> (64 - PACKED_Y_LENGTH));
    }

    /** @author FarLands @reason Decode packed Z without stacked callback allocations. */
    @Overwrite
    public static int getZ(long key) {
        BlockPos far = FarBlockKeys.posFor(key);
        if (far != null) return far.getZ();
        int[] legacy = farlands$legacyCoords(key);
        if (legacy != null) return legacy[2];
        return (int) (key << (64 - Z_OFFSET - PACKED_HORIZONTAL_LENGTH) >> (64 - PACKED_HORIZONTAL_LENGTH));
    }

    @Unique
    private static int[] farlands$legacyCoords(long key) {
        return (key & HANDLE_FLAG) != 0 ? REAL_COORDS.get(key) : null;
    }

    @Inject(method = "containing(DDD)Lnet/minecraft/core/BlockPos;",
        at = @At("RETURN"), cancellable = true)
    private static void farlands$clampContaining(double x, double y, double z, CallbackInfoReturnable<BlockPos> cir) {
        long lx = (long)Mth.floor(x);
        long lz = (long)Mth.floor(z);
        int sx = farlands$safeInt(lx);
        int sy = Mth.floor(y);
        int sz = farlands$safeInt(lz);
        BlockPos result = cir.getReturnValue();
        if (sx != result.getX() || sz != result.getZ())
            cir.setReturnValue(new BlockPos(sx, sy, sz));
    }

    @Unique
    private static int farlands$safeInt(long v) {
        if (v > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (v < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int)v;
    }
}
