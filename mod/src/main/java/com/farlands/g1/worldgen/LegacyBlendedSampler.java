package com.farlands.g1.worldgen;

import com.farlands.g1.mixin.GradientNoiseSamplingAccessor;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import java.math.BigDecimal;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;

/** Keeps the legacy overflow-region terrain blend in double until it enters the 26.3 graph. */
public final class LegacyBlendedSampler implements DensitySampler {
    private static final double FOLD_PERIOD = 0x1p25;
    // Keep finite headroom for the float graph's sums and differences.
    private static final float DENSITY_LIMIT = 0x1p120f;
    private final DensitySampler original;
    private final double xzMultiplier, yMultiplier, xzFactor, yFactor, smear;
    private final Octave[] min, max, main;
    private final boolean exact, legacy;
    private final BlendedNoise.FbmSet stacks;

    private LegacyBlendedSampler(DensitySampler original, BlendedNoise noise, BlendedNoise.FbmSet octaves) {
        this.original = original;
        exact = FarConfig.exactTerrain();
        legacy = enabled();
        stacks = octaves;
        xzMultiplier = 684.412 * noise.xzScale();
        yMultiplier = 684.412 * noise.yScale();
        xzFactor = noise.xzFactor();
        yFactor = noise.yFactor();
        smear = yMultiplier * noise.smearScaleMultiplier();
        min = legacy ? octaves(octaves.minLimitNoise(), 16) : null;
        max = legacy ? octaves(octaves.maxLimitNoise(), 16) : null;
        main = legacy ? octaves(octaves.mainNoise(), 8) : null;
    }

    public static DensitySampler wrap(DensitySampler original, BlendedNoise noise, BlendedNoise.FbmSet octaves) {
        return enabled() || FarConfig.exactTerrain() ? new LegacyBlendedSampler(original, noise, octaves) : original;
    }

    @Override
    public float sampleValue(SamplerContext context, int x, int y, int z) {
        double worldX = FarProjection.samplerX(x);
        double worldZ = FarProjection.samplerZ(z);
        if (exact && ExactTerrainNoise.mayNeed(worldX * xzMultiplier, y * yMultiplier, worldZ * xzMultiplier)) {
            var scaled = ExactTerrainNoise.Position.scaled(x, y, z, xzMultiplier, yMultiplier);
            if (scaled.exceedsThreshold()) {
                var selector = ExactTerrainNoise.Position.scaled(x, y, z, xzMultiplier / xzFactor,
                        yMultiplier / yFactor);
                float result = needsLegacy(worldX, worldZ) ? exactBlend(scaled, selector) : exactCompiled(scaled, selector);
                if (GenerationCoordinateProbe.ENABLED) {
                    GenerationCoordinateProbe.exactBlend(x, y, z, scaled.x(), result);
                }
                return result;
            }
        }
        if (needsLegacy(worldX, worldZ)) {
            double density = sampleDouble(worldX, y, worldZ);
            float result = narrow(density);
            GenerationCoordinateProbe.legacyBlend(worldX, y, worldZ, density, result);
            return result;
        }
        return original.sampleValue(context, x, y, z);
    }

    private float exactCompiled(ExactTerrainNoise.Position scaled, ExactTerrainNoise.Position selector) {
        float choice = Mth.clamp(ExactTerrainNoise.sample(stacks.mainNoise(), selector) + 0.5f, 0.0f, 1.0f);
        if (choice == 0.0f) {
            return ExactTerrainNoise.sample(stacks.minLimitNoise(), scaled);
        }
        if (choice == 1.0f) {
            return ExactTerrainNoise.sample(stacks.maxLimitNoise(), scaled);
        }
        return Mth.lerp(choice, ExactTerrainNoise.sample(stacks.minLimitNoise(), scaled),
                ExactTerrainNoise.sample(stacks.maxLimitNoise(), scaled));
    }

    @Override
    public void sampleVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume) {
        if ((exact && ExactTerrainNoise.mayNeed(volume, xzMultiplier, yMultiplier))
                || needsLegacy(FarProjection.samplerX(volume.minBlockX()), FarProjection.samplerZ(volume.minBlockZ()))
                || needsLegacy(FarProjection.samplerX(volume.maxBlockX()), FarProjection.samplerZ(volume.maxBlockZ()))) {
            DensitySampler.sampleVolumeNaive(context, buffer, volume, this);
        } else {
            original.sampleVolume(context, buffer, volume);
        }
    }

    private boolean needsLegacy(double x, double z) {
        // The fold is bounded before its long quotient saturates. At the onset,
        // only the highest-frequency limit octave can cross the int lattice.
        return legacy && usesLegacyLattice(x * xzMultiplier, 0.0, z * xzMultiplier);
    }

    private float exactBlend(ExactTerrainNoise.Position scaled, ExactTerrainNoise.Position selector) {
        double choice = Mth.clamp((sumExact(main, selector, smear / yFactor).doubleValue() / 10.0 + 1.0) / 2.0,
                0.0, 1.0);
        BigDecimal low = choice >= 1.0 ? BigDecimal.ZERO : sumExact(min, scaled, smear);
        BigDecimal high = choice <= 0.0 ? BigDecimal.ZERO : sumExact(max, scaled, smear);
        return ExactTerrainNoise.narrow(ExactTerrainNoise.lerp(new BigDecimal(choice), low, high)
                .divide(BigDecimal.valueOf(65536)));
    }

    private static BigDecimal sumExact(Octave[] octaves, ExactTerrainNoise.Position position, double smear) {
        BigDecimal result = BigDecimal.ZERO;
        for (int i = 0; i < octaves.length; i++) {
            double frequency = Math.scalb(1.0, -i);
            BigDecimal value = ExactTerrainNoise.octave(octaves[i], position.multiply(frequency),
                    new BigDecimal(smear * frequency), true, true);
            result = result.add(value.multiply(BigDecimal.valueOf(1L << i)));
        }
        return result;
    }

    public static boolean usesLegacyLattice(double x, double y, double z) {
        return enabled() && (overflowingLattice(x) || overflowingLattice(y) || overflowingLattice(z));
    }

    public static boolean enabled() {
        return FarConfig.legacyNoiseSampling();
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
            return interpolate(ix, iy, iz, dx, dy, dz, gradientY);
        }

        double interpolate(int ix, int iy, int iz, double dx, double dy, double dz, double gradientY) {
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

        BigDecimal interpolateExact(int ix, int iy, int iz, BigDecimal dx, BigDecimal dy, BigDecimal dz,
                BigDecimal gradientY) {
            BigDecimal weightX = ExactTerrainNoise.fade(dx);
            BigDecimal weightY = ExactTerrainNoise.fade(dy);
            BigDecimal weightZ = ExactTerrainNoise.fade(dz);
            BigDecimal first = plane(ix, iy, iz, dx, gradientY, dz, weightX, weightY);
            BigDecimal second = plane(ix, iy, iz + 1, dx, gradientY, dz.subtract(BigDecimal.ONE), weightX, weightY);
            return ExactTerrainNoise.lerp(weightZ, first, second);
        }

        private BigDecimal plane(int ix, int iy, int iz, BigDecimal x, BigDecimal y, BigDecimal z,
                BigDecimal weightX, BigDecimal weightY) {
            int px = permute(ix);
            int qx = permute(ix + 1);
            BigDecimal x1 = x.subtract(BigDecimal.ONE);
            BigDecimal y1 = y.subtract(BigDecimal.ONE);
            BigDecimal first = ExactTerrainNoise.lerp(weightX, dotExact(permute(px + iy) + iz, x, y, z),
                    dotExact(permute(qx + iy) + iz, x1, y, z));
            BigDecimal second = ExactTerrainNoise.lerp(weightX, dotExact(permute(px + iy + 1) + iz, x, y1, z),
                    dotExact(permute(qx + iy + 1) + iz, x1, y1, z));
            return ExactTerrainNoise.lerp(weightY, first, second);
        }

        private BigDecimal dotExact(int coordinate, BigDecimal x, BigDecimal y, BigDecimal z) {
            int[] gradient = GRADIENTS[permute(coordinate) & 15];
            return signed(x, gradient[0]).add(signed(y, gradient[1])).add(signed(z, gradient[2]));
        }

        private static BigDecimal signed(BigDecimal value, int sign) {
            return switch (sign) {
                case -1 -> value.negate();
                case 1 -> value;
                default -> BigDecimal.ZERO;
            };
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
