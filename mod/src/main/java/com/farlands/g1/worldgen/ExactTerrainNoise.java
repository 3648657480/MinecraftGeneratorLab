package com.farlands.g1.worldgen;

import com.farlands.g1.mixin.GradientNoiseSamplingAccessor;
import com.farlands.g1.mixin.NoiseStackLayersAccessor;
import com.farlands.g1.mixin.SmearedPerlinScaleAccessor;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/** Preserves absolute coordinates through octave scaling, folding and lattice selection. */
public final class ExactTerrainNoise {
    private static final double THRESHOLD = 0x1p36;
    private static final BigDecimal EXACT_THRESHOLD = BigDecimal.valueOf(1L << 36);
    private static final BigDecimal PERIOD = BigDecimal.valueOf(1L << 25);
    private static final BigDecimal HALF_PERIOD = BigDecimal.valueOf(1L << 24);
    private static final BigDecimal LONG_MIN = BigDecimal.valueOf(Long.MIN_VALUE);
    private static final BigDecimal LONG_MAX = BigDecimal.valueOf(Long.MAX_VALUE);
    private static final BigDecimal INT_MIN = BigDecimal.valueOf(Integer.MIN_VALUE);
    private static final BigDecimal INT_MAX = BigDecimal.valueOf(Integer.MAX_VALUE);
    private static final BigDecimal EPSILON = new BigDecimal(1.0E-7F);
    private static final BigDecimal SIX = BigDecimal.valueOf(6);
    private static final BigDecimal FIFTEEN = BigDecimal.valueOf(15);
    private static final BigDecimal TEN = BigDecimal.TEN;
    // Saturated gradients extrapolate outside the unit cell. Keep their sign and leave
    // headroom for products, squares and spline evaluation in the float density graph.
    private static final BigDecimal LIMIT = BigDecimal.valueOf(1L << 16);

    private ExactTerrainNoise() {}

    public static boolean mayNeed(double x, double y, double z) {
        // Include the rounded boundary. The exact comparison decides those samples.
        return Math.abs(x) >= THRESHOLD || Math.abs(y) >= THRESHOLD || Math.abs(z) >= THRESHOLD;
    }

    public static boolean mayNeed(int x, int y, int z, double xzScale, double yScale) {
        return mayNeed(scaled(FarProjection.samplerX(x), xzScale), scaled(FarProjection.samplerY(y), yScale),
                scaled(FarProjection.samplerZ(z), xzScale));
    }

    public static boolean mayNeed(DensityVolume volume, double xzScale, double yScale) {
        return mayNeed(volume.minBlockX(), volume.minBlockY(), volume.minBlockZ(), xzScale, yScale)
                || mayNeed(volume.maxBlockX(), volume.maxBlockY(), volume.maxBlockZ(), xzScale, yScale);
    }

    private static double scaled(double coordinate, double scale) {
        return scale == 0.0 ? 0.0 : coordinate * scale;
    }

    public record Position(BigDecimal x, BigDecimal y, BigDecimal z) {
        public static Position scaled(int x, int y, int z, double xzScale, double yScale) {
            BigDecimal horizontal = new BigDecimal(xzScale);
            return new Position(new BigDecimal(FarProjection.exactSamplerX(x)).multiply(horizontal),
                    new BigDecimal(FarProjection.exactSamplerY(y)).multiply(new BigDecimal(yScale)),
                    new BigDecimal(FarProjection.exactSamplerZ(z)).multiply(horizontal));
        }

        public boolean exceedsThreshold() {
            return x.abs().compareTo(EXACT_THRESHOLD) > 0 || y.abs().compareTo(EXACT_THRESHOLD) > 0
                    || z.abs().compareTo(EXACT_THRESHOLD) > 0;
        }

        public Position multiply(double frequency) {
            BigDecimal factor = new BigDecimal(frequency);
            return new Position(x.multiply(factor), y.multiply(factor), z.multiply(factor));
        }

        public Position shift(float dx, float dy, float dz) {
            return new Position(x.add(new BigDecimal(dx)), y.add(new BigDecimal(dy)), z.add(new BigDecimal(dz)));
        }
    }

    public static boolean supports(Noise noise) {
        return noise instanceof NoiseStackLayersAccessor || noise instanceof PerlinNoise;
    }

    public static void addToVolume(Noise noise, DensityBuffer buffer, DensityVolume volume, double xzScale,
            double yScale, float amplitude) {
        for (int iz = 0; iz < volume.sizeZ(); iz++) {
            int z = volume.blockZ(iz);
            for (int ix = 0; ix < volume.sizeX(); ix++) {
                int x = volume.blockX(ix);
                for (int iy = 0; iy < volume.sizeY(); iy++) {
                    int y = volume.blockY(iy);
                    var pos = Position.scaled(x, y, z, xzScale, yScale);
                    float value = pos.exceedsThreshold() ? sample(noise, pos)
                            : noise.get(FarProjection.samplerX(x) * xzScale, FarProjection.samplerY(y) * yScale,
                                    FarProjection.samplerZ(z) * xzScale);
                    buffer.addTo(volume.indexUnchecked(ix, iy, iz), value * amplitude);
                }
            }
        }
    }

    public static float sample(Noise noise, Position position) {
        boolean legacy = FarConfig.legacyNoiseFold();
        boolean fold = legacy || (!FarConfig.nativeMode() && !SharedConstants.DEBUG_ENABLE_FARLANDS);
        if (!legacy && fold && noise instanceof NoiseStackLayersAccessor stack) {
            // Keep the native float accumulation for bounded, folded coordinates.
            float sum = 0.0f;
            for (var layer : stack.farlands$layers()) {
                sum += layer.amplitude() * sampleLayer(layer.noise(), position.multiply(layer.frequency()), fold, false);
            }
            return sum;
        }
        if (noise instanceof NoiseStackLayersAccessor stack) {
            BigDecimal sum = BigDecimal.ZERO;
            for (var layer : stack.farlands$layers()) {
                sum = sum.add(layerValue(layer.noise(), position.multiply(layer.frequency()), fold, legacy)
                        .multiply(new BigDecimal(layer.amplitude())));
            }
            return narrow(sum);
        }
        return sampleLayer(noise, position, fold, legacy);
    }

    private static float sampleLayer(Noise noise, Position position, boolean fold, boolean legacy) {
        return narrow(layerValue(noise, position, fold, legacy));
    }

    private static BigDecimal layerValue(Noise noise, Position pos, boolean fold, boolean legacy) {
        if (!(noise instanceof PerlinNoise)) {
            return new BigDecimal(noise.get(pos.x.doubleValue(), pos.y.doubleValue(), pos.z.doubleValue()));
        }
        var accessor = (GradientNoiseSamplingAccessor) noise;
        double smear = noise instanceof SmearedPerlinScaleAccessor smeared ? smeared.farlands$fudgeYScale() : 0.0;
        return octave(new LegacyBlendedSampler.Octave(accessor), pos, new BigDecimal(smear), fold, legacy);
    }

    static BigDecimal octave(LegacyBlendedSampler.Octave octave, Position position, BigDecimal smear,
            boolean fold, boolean legacy) {
        Axis x = axis(position.x, octave.offsetX(), fold, legacy);
        Axis y = axis(position.y, octave.offsetY(), fold, legacy);
        Axis z = axis(position.z, octave.offsetZ(), fold, legacy);
        BigDecimal gradientY = y.residual;
        if (smear.signum() != 0) {
            BigDecimal limit = position.y.signum() >= 0 ? position.y.min(gradientY) : gradientY;
            BigDecimal quotient = limit.add(smear.multiply(EPSILON)).divide(smear, 0, RoundingMode.FLOOR);
            gradientY = gradientY.subtract(smear.multiply(BigDecimal.valueOf(floorToInt(quotient))));
        }
        if (x.unit() && y.unit() && z.unit()) {
            return BigDecimal.valueOf(octave.interpolate(x.index, y.index, z.index,
                    x.residual.doubleValue(), y.residual.doubleValue(), z.residual.doubleValue(),
                    gradientY.doubleValue()));
        }
        return octave.interpolateExact(x.index, y.index, z.index, x.residual, y.residual, z.residual, gradientY);
    }

    private record Axis(int index, BigDecimal residual) {
        boolean unit() {
            return residual.signum() >= 0 && residual.compareTo(BigDecimal.ONE) < 0;
        }
    }

    private static Axis axis(BigDecimal coordinate, double offset, boolean fold, boolean legacy) {
        BigDecimal shifted = (fold ? fold(coordinate, legacy) : coordinate).add(new BigDecimal(offset));
        int index = floorToInt(shifted);
        return new Axis(index, shifted.subtract(BigDecimal.valueOf(index)));
    }

    private static BigDecimal fold(BigDecimal coordinate, boolean legacy) {
        if (legacy) {
            BigDecimal quotient = coordinate.add(HALF_PERIOD).divide(PERIOD, 0, RoundingMode.FLOOR);
            return coordinate.subtract(quotient.max(LONG_MIN).min(LONG_MAX).multiply(PERIOD));
        }
        BigDecimal remainder = coordinate.remainder(PERIOD);
        if (remainder.compareTo(HALF_PERIOD) >= 0) {
            return remainder.subtract(PERIOD);
        }
        return remainder.compareTo(HALF_PERIOD.negate()) < 0 ? remainder.add(PERIOD) : remainder;
    }

    static int floorToInt(BigDecimal coordinate) {
        return coordinate.max(INT_MIN).min(INT_MAX).setScale(0, RoundingMode.FLOOR).intValueExact();
    }

    static BigDecimal fade(BigDecimal value) {
        BigDecimal square = value.multiply(value);
        return square.multiply(value).multiply(value.multiply(SIX).subtract(FIFTEEN).multiply(value).add(TEN));
    }

    static BigDecimal lerp(BigDecimal delta, BigDecimal a, BigDecimal b) {
        return a.add(delta.multiply(b.subtract(a)));
    }

    static float narrow(BigDecimal value) {
        return value.max(LIMIT.negate()).min(LIMIT).floatValue();
    }
}
