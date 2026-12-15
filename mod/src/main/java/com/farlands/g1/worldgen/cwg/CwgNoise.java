package com.farlands.g1.worldgen.cwg;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Random;

/** CWG 特定的梯度表、种子折叠与输出归一化。 */
public final class CwgNoise {
    /** 256 行梯度表，每行 4 个分量，只用前三个。构造后只读。精确版复用同一张表。 */
    static final double[] GRADIENTS = new double[256 * 4];

    static {
        int[] gradX = { 1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0 };
        int[] gradY = { 1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1 };
        int[] gradZ = { 0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1 };
        Random random = new Random(123456789);
        for (int i = 0; i < 256; i++) {
            int j = random.nextInt(gradX.length);
            GRADIENTS[i * 4] = gradX[j] / 2.0;
            GRADIENTS[i * 4 + 1] = gradY[j] / 2.0;
            GRADIENTS[i * 4 + 2] = gradZ[j] / 2.0;
        }
    }

    private final FlowNoise noise;
    private final double normalization;
    private final double frequencyX;
    private final double frequencyY;
    private final double frequencyZ;
    private final int octaves;
    private final int seed;
    private final boolean foldCoordinates;
    private final BigInteger thresholdX;
    private final BigInteger thresholdY;
    private final BigInteger thresholdZ;

    public CwgNoise(double frequencyX, double frequencyY, double frequencyZ, int octaves, int seed,
            boolean foldCoordinates) {
        this.noise = new FlowNoise(GRADIENTS,
                new FlowNoise.Parameters(frequencyX, frequencyY, frequencyZ,
                        octaves, seed, foldCoordinates, 0.5, 2.0, 1.0, 0.5));
        this.normalization = 2.0 / FlowNoise.maxValue(octaves, 0.5);
        this.frequencyX = frequencyX;
        this.frequencyY = frequencyY;
        this.frequencyZ = frequencyZ;
        this.octaves = octaves;
        this.seed = seed;
        this.foldCoordinates = foldCoordinates;
        this.thresholdX = threshold(frequencyX, octaves);
        this.thresholdY = threshold(frequencyY, octaves);
        this.thresholdZ = threshold(frequencyZ, octaves);
    }

    public static int foldSeed(long seed) {
        return (int) ((seed & 0xFFFFFFFFL) ^ (seed >>> 32));
    }

    public double normalized(double x, double y, double z) {
        return this.noise.sample(x, y, z) * this.normalization - 1.0;
    }

    double frequencyX() {
        return this.frequencyX;
    }

    double frequencyY() {
        return this.frequencyY;
    }

    double frequencyZ() {
        return this.frequencyZ;
    }

    int octaves() {
        return this.octaves;
    }

    int seed() {
        return this.seed;
    }

    boolean foldCoordinates() {
        return this.foldCoordinates;
    }

    double normalization() {
        return this.normalization;
    }

    /**
     * Largest absolute block coordinate whose top octave stays at or below 2^36.
     * Above it {@code |F| = |coord * frequency * 2^(octaves-1)| > 2^36} and the
     * exact terrain path is used. Zero frequency never reaches the threshold.
     */
    private static BigInteger threshold(double frequency, int octaves) {
        if (!(frequency > 0.0)) {
            return null;
        }
        BigDecimal scale = new BigDecimal(frequency)
                .multiply(new BigDecimal(BigInteger.ONE.shiftLeft(octaves - 1)));
        return new BigDecimal(BigInteger.ONE.shiftLeft(36))
                .divide(scale, 0, RoundingMode.FLOOR).toBigIntegerExact();
    }

    BigInteger thresholdX() {
        return this.thresholdX;
    }

    BigInteger thresholdY() {
        return this.thresholdY;
    }

    BigInteger thresholdZ() {
        return this.thresholdZ;
    }
}
