package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.math.BigInteger;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BiomeManager.class)
abstract class BiomeZoomRandomFrameMixin {
    @Shadow private static double getFiddle(long seed) { throw new AssertionError(); }

    @WrapOperation(method = "getBiome(III)Lnet/minecraft/core/Holder;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/BiomeManager;getFiddledDistance(JIIIDDD)D"))
    private double farlands$absoluteQuartSeed(long seed, int x, int y, int z, double dx, double dy, double dz,
            Operation<Double> original) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return original.call(seed, x, y, z, dx, dy, dz);
        }
        BigInteger absoluteX = frame.sectionOrigin().x().shiftLeft(2).add(BigInteger.valueOf(x));
        BigInteger absoluteZ = frame.sectionOrigin().z().shiftLeft(2).add(BigInteger.valueOf(z));
        if (FarRandom.fitsInt(absoluteX) && FarRandom.fitsInt(absoluteZ)) {
            return original.call(seed, absoluteX.intValue(), y, absoluteZ.intValue(), dx, dy, dz);
        }
        long sx = FarRandom.seedCoordinate(absoluteX);
        long sz = FarRandom.seedCoordinate(absoluteZ);
        long value = seed;
        for (int round = 0; round < 2; round++) {
            value = LinearCongruentialGenerator.next(value, sx);
            value = LinearCongruentialGenerator.next(value, y);
            value = LinearCongruentialGenerator.next(value, sz);
        }
        double jitterX = getFiddle(value);
        value = LinearCongruentialGenerator.next(value, seed);
        double jitterY = getFiddle(value);
        value = LinearCongruentialGenerator.next(value, seed);
        return Mth.square(dz + getFiddle(value)) + Mth.square(dy + jitterY) + Mth.square(dx + jitterX);
    }
}
