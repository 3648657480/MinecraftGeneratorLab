package com.generatorlab.api.noise;

import java.util.Random;

/**
 * A deterministic, seedable 3D gradient-noise primitive owned by GeneratorLab.
 *
 * <p>This is not Minecraft's noise implementation and does not promise to match
 * any built-in backend. It exists so Java generators and templates have a small
 * portable noise source. Instances are immutable and safe for concurrent use.</p>
 */
public final class PerlinNoise {
    private final int[] permutation = new int[512];

    public PerlinNoise(long seed) {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        Random random = new Random(seed);
        for (int i = 255; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = p[i];
            p[i] = p[j];
            p[j] = swap;
        }
        for (int i = 0; i < 512; i++) {
            permutation[i] = p[i & 255];
        }
    }

    /** Single-octave noise, approximately in [-1, 1]. */
    public double sample(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return Double.NaN;
        }
        int X = (int) Math.floor(x) & 255;
        int Y = (int) Math.floor(y) & 255;
        int Z = (int) Math.floor(z) & 255;
        x -= Math.floor(x);
        y -= Math.floor(y);
        z -= Math.floor(z);
        double u = fade(x);
        double v = fade(y);
        double w = fade(z);
        int A = permutation[X] + Y;
        int AA = permutation[A] + Z;
        int AB = permutation[A + 1] + Z;
        int B = permutation[X + 1] + Y;
        int BA = permutation[B] + Z;
        int BB = permutation[B + 1] + Z;
        return lerp(w,
                lerp(v,
                        lerp(u, grad(permutation[AA], x, y, z),
                                grad(permutation[BA], x - 1, y, z)),
                        lerp(u, grad(permutation[AB], x, y - 1, z),
                                grad(permutation[BB], x - 1, y - 1, z))),
                lerp(v,
                        lerp(u, grad(permutation[AA + 1], x, y, z - 1),
                                grad(permutation[BA + 1], x - 1, y, z - 1)),
                        lerp(u, grad(permutation[AB + 1], x, y - 1, z - 1),
                                grad(permutation[BB + 1], x - 1, y - 1, z - 1))));
    }

    /**
     * Normalized fractal sum (amplitudes are divided by their total).
     *
     * @param octaves number of octaves, 1..16
     * @param persistence amplitude multiplier per octave, 0..1 (exclusive of 0)
     * @param lacunarity frequency multiplier per octave, finite and > 0
     */
    public double fbm(double x, double y, double z, int octaves, double persistence, double lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        double sum = 0.0;
        double amplitude = 1.0;
        double totalAmplitude = 0.0;
        double frequency = 1.0;
        for (int octave = 0; octave < octaves; octave++) {
            sum += sample(x * frequency, y * frequency, z * frequency) * amplitude;
            totalAmplitude += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }
        return sum / totalAmplitude;
    }

    /**
     * Normalized ridged fractal sum: each octave contributes (1 - |sample|)^2.
     * The result is in [0, 1]; 1 is a ridge crest.
     */
    public double ridged(double x, double y, double z, int octaves, double persistence, double lacunarity) {
        checkShape(octaves, persistence, lacunarity);
        double sum = 0.0;
        double amplitude = 1.0;
        double totalAmplitude = 0.0;
        double frequency = 1.0;
        for (int octave = 0; octave < octaves; octave++) {
            double n = 1.0 - Math.abs(sample(x * frequency, y * frequency, z * frequency));
            sum += n * n * amplitude;
            totalAmplitude += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }
        return sum / totalAmplitude;
    }

    private static void checkShape(int octaves, double persistence, double lacunarity) {
        if (octaves < 1 || octaves > 16) {
            throw new IllegalArgumentException("octaves must be 1..16, got " + octaves);
        }
        if (!(persistence > 0.0 && persistence <= 1.0) || Double.isNaN(persistence)) {
            throw new IllegalArgumentException("persistence must be in (0, 1], got " + persistence);
        }
        if (!(lacunarity > 0.0) || !Double.isFinite(lacunarity)) {
            throw new IllegalArgumentException("lacunarity must be finite and > 0, got " + lacunarity);
        }
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }
}
