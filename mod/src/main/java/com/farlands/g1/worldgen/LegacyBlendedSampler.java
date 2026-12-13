package com.farlands.g1.worldgen;

import com.farlands.g1.mixin.GradientNoiseSamplingAccessor;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.mojang.logging.LogUtils;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;

/** Keeps the legacy overflow-region terrain blend in double until it enters the 26.3 graph. */
public final class LegacyBlendedSampler implements DensitySampler {
    private static final String PROPERTY = "farlands.noise.sampling";
    private static final boolean LEGACY = selectMode();
    private static final double FOLD_PERIOD = 0x1p25;
    // Keep finite headroom for the float graph's sums and differences.
    private static final float DENSITY_LIMIT = 0x1p120f;
    private final DensitySampler original;
    private final double xzMultiplier, yMultiplier, xzFactor, yFactor, smear;
    private final Octave[] min, max, main;

    private LegacyBlendedSampler(DensitySampler original, BlendedNoise noise, BlendedNoise.FbmSet octaves) {
        this.original = original;
        xzMultiplier = 684.412 * noise.xzScale();
        yMultiplier = 684.412 * noise.yScale();
        xzFactor = noise.xzFactor();
        yFactor = noise.yFactor();
        smear = yMultiplier * noise.smearScaleMultiplier();
        min = octaves(octaves.minLimitNoise(), 16);
        max = octaves(octaves.maxLimitNoise(), 16);
        main = octaves(octaves.mainNoise(), 8);
    }

    public static DensitySampler wrap(DensitySampler original, BlendedNoise noise, BlendedNoise.FbmSet octaves) {
        return LEGACY ? new LegacyBlendedSampler(original, noise, octaves) : original;
    }

    private static boolean selectMode() {
        String mode = System.getProperty(PROPERTY, "mc263");
        boolean legacy = switch (mode) {
            case "mc263" -> false;
            case "mc262" -> {
                if (!"mc262".equals(System.getProperty("farlands.noise.fold"))) {
                    throw new IllegalArgumentException(PROPERTY + "=mc262 requires farlands.noise.fold=mc262");
                }
                yield true;
            }
            default -> throw new IllegalArgumentException(PROPERTY + " must be mc263 or mc262");
        };
        LogUtils.getLogger().info("[FarLands] blended-noise-sampling-v1 mode={}", mode);
        return legacy;
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        double worldX = FarProjection.samplerX(x);
        double worldZ = FarProjection.samplerZ(z);
        if (needsLegacy(worldX, worldZ)) {
            double density = sampleDouble(worldX, y, worldZ);
            float result = narrow(density);
            GenerationCoordinateProbe.legacyBlend(worldX, y, worldZ, density, result);
            return result;
        }
        return original.sampleValue(context, x, y, z);
    }

    @Override
    public void sampleVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume) {
        if (needsLegacy(FarProjection.samplerX(volume.minBlockX()), FarProjection.samplerZ(volume.minBlockZ()))
                || needsLegacy(FarProjection.samplerX(volume.maxBlockX()), FarProjection.samplerZ(volume.maxBlockZ()))) {
            DensitySampler.sampleVolumeNaive(context, buffer, volume, this);
        } else {
            original.sampleVolume(context, buffer, volume);
        }
    }

    private boolean needsLegacy(double x, double z) {
        // The fold is bounded before its long quotient saturates. At the onset,
        // only the highest-frequency limit octave can cross the int lattice.
        return usesLegacyLattice(x * xzMultiplier, 0.0, z * xzMultiplier);
    }

    public static boolean usesLegacyLattice(double x, double y, double z) {
        return LEGACY && (overflowingLattice(x) || overflowingLattice(y) || overflowingLattice(z));
    }

    public static boolean enabled() {
        return LEGACY;
    }

    private static boolean overflowingLattice(double value) {
        // Leave room for the seeded offset added before lattice conversion.
        return Math.abs(value) >= 0x1p88 && Math.abs(fold(value)) > Integer.MAX_VALUE - 256.0;
    }

    public static float narrow(double value) {
        return (float) Mth.clamp(value, -DENSITY_LIMIT, DENSITY_LIMIT);
    }

    double sampleDouble(double blockX, double blockY, double blockZ) {
        double x = blockX * xzMultiplier;
        double y = blockY * yMultiplier;
        double z = blockZ * xzMultiplier;
        double choice = (sum(main, x / xzFactor, y / yFactor, z / xzFactor, smear / yFactor) / 10.0 + 1.0) / 2.0;
        double low = choice >= 1.0 ? 0.0 : sum(min, x, y, z, smear);
        double high = choice <= 0.0 ? 0.0 : sum(max, x, y, z, smear);
        return Mth.clampedLerp(choice, low / 512.0, high / 512.0) / 128.0;
    }

    private static double sum(Octave[] octaves, double x, double y, double z, double smear) {
        double result = 0.0;
        double frequency = 1.0;
        for (Octave octave : octaves) {
            double scaledY = y * frequency;
            result += octave.sample(fold(x * frequency), fold(scaledY), fold(z * frequency),
                    smear * frequency, scaledY) / frequency;
            frequency /= 2.0;
        }
        return result;
    }

    private static double fold(double value) {
        return value - Mth.lfloor(value / FOLD_PERIOD + 0.5) * FOLD_PERIOD;
    }

    private static Octave[] octaves(NoiseStack stack, int count) {
        Octave[] result = new Octave[count];
        for (int i = 0; i < count; i++) {
            var noise = (GradientNoiseSamplingAccessor) stack.getLayer(i);
            result[i] = new Octave(noise);
        }
        return result;
    }

    public record Octave(byte[] permutations, double offsetX, double offsetY, double offsetZ) {
        private static final int[][] GRADIENTS = {
            {1, 1, 0}, {-1, 1, 0}, {1, -1, 0}, {-1, -1, 0},
            {1, 0, 1}, {-1, 0, 1}, {1, 0, -1}, {-1, 0, -1},
            {0, 1, 1}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1},
            {1, 1, 0}, {0, -1, 1}, {-1, 1, 0}, {0, -1, -1}
        };

        public Octave(GradientNoiseSamplingAccessor noise) {
            this(noise.farlands$permutations(), noise.farlands$offsetX(), noise.farlands$offsetY(),
                    noise.farlands$offsetZ());
        }

        public double sampleFolded(double x, double y, double z) {
            return sample(fold(x), fold(y), fold(z), 0.0, 0.0);
        }

        double sample(double x, double y, double z, double yScale, double yFudge) {
            x += offsetX;
            y += offsetY;
            z += offsetZ;
            int ix = (int) Math.floor(x);
            int iy = (int) Math.floor(y);
            int iz = (int) Math.floor(z);
            double dx = x - ix;
            double dy = y - iy;
            double dz = z - iz;
            double gradientY = dy;
            if (yScale != 0.0) {
                double limit = yFudge >= 0.0 && yFudge < dy ? yFudge : dy;
                gradientY -= (int) Math.floor(limit / yScale + 1.0E-7F) * yScale;
            }
            int px = permute(ix);
            int qx = permute(ix + 1);
            int pxy = permute(px + iy);
            int qxy = permute(qx + iy);
            int pyy = permute(px + iy + 1);
            int qyy = permute(qx + iy + 1);
            return Mth.lerp3(fade(dx), fade(dy), fade(dz),
                    dot(pxy + iz, dx, gradientY, dz),
                    dot(qxy + iz, dx - 1.0, gradientY, dz),
                    dot(pyy + iz, dx, gradientY - 1.0, dz),
                    dot(qyy + iz, dx - 1.0, gradientY - 1.0, dz),
                    dot(pxy + iz + 1, dx, gradientY, dz - 1.0),
                    dot(qxy + iz + 1, dx - 1.0, gradientY, dz - 1.0),
                    dot(pyy + iz + 1, dx, gradientY - 1.0, dz - 1.0),
                    dot(qyy + iz + 1, dx - 1.0, gradientY - 1.0, dz - 1.0));
        }

        private int permute(int coordinate) {
            return permutations[coordinate & 255] & 255;
        }

        private double dot(int coordinate, double x, double y, double z) {
            int[] gradient = GRADIENTS[permute(coordinate) & 15];
            return gradient[0] * x + gradient[1] * y + gradient[2] * z;
        }

        private static double fade(double value) {
            return value * value * value * (value * (value * 6.0 - 15.0) + 10.0);
        }
    }
}
