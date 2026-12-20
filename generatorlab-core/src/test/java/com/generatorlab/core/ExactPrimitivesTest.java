package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.api.SamplePoint;
import com.generatorlab.api.exact.ExactGradientNoise;
import com.generatorlab.api.exact.ExactMath;
import com.generatorlab.api.noise.PerlinNoise;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class ExactPrimitivesTest {
    private static final BigDecimal FREQ = new BigDecimal("0.0078125");

    private static BigDecimal scaled(BigInteger coordinate) {
        return new BigDecimal(coordinate).multiply(FREQ);
    }

    private static BigDecimal sample(ExactGradientNoise noise, BigInteger x, BigInteger y, BigInteger z) {
        return noise.sample(scaled(x), scaled(y), scaled(z));
    }

    @Test
    void exactNoiseIsDeterministicAndSeedSensitive() {
        ExactGradientNoise a = new ExactGradientNoise(1729);
        ExactGradientNoise b = new ExactGradientNoise(1729);
        ExactGradientNoise c = new ExactGradientNoise(1730);
        BigInteger x = new BigInteger("123456789012345678901234567890");
        BigInteger y = BigInteger.valueOf(-321);
        BigInteger z = BigInteger.valueOf(987);
        assertEquals(sample(a, x, y, z), sample(b, x, y, z));
        assertNotEquals(sample(a, BigInteger.ZERO, y, z), sample(c, BigInteger.ZERO, y, z));
        assertNotEquals(sample(a, x, y, z), sample(c, x, y, z));
    }

    @Test
    void exactNoiseKeepsResolutionAt1e307WhileDoubleCollapses() {
        BigInteger far = BigInteger.TEN.pow(307);
        BigInteger near = far.add(BigInteger.ONE);
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal a = sample(noise, far, BigInteger.ZERO, BigInteger.ZERO);
        BigDecimal b = sample(noise, near, BigInteger.ZERO, BigInteger.ZERO);
        assertNotEquals(0, a.compareTo(b), "adjacent absolute blocks at 1e307 must differ");

        PerlinNoise portable = new PerlinNoise(1729);
        double da = portable.sample(new BigDecimal(far).doubleValue(), 0, 0);
        double db = portable.sample(new BigDecimal(near).doubleValue(), 0, 0);
        assertEquals(da, db, "the double portable primitive intentionally collapses here");
        System.out.println("EXACT_RESOLUTION x=1e307 delta=" + a.subtract(b).toPlainString().substring(0, 20)
                + "... portableCollapsed=" + (da == db));
    }

    @Test
    void exactNoiseHandlesNegativeAndMovingYCoordinates() {
        BigInteger far = BigInteger.TEN.pow(307).negate();
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal a = sample(noise, far, BigInteger.ZERO, far);
        BigDecimal b = sample(noise, far.add(BigInteger.ONE), BigInteger.ZERO, far);
        BigDecimal c = sample(noise, far, BigInteger.ONE, far);
        assertNotEquals(0, a.compareTo(b));
        assertNotEquals(0, a.compareTo(c));
        assertNotEquals(0, a.compareTo(sample(noise, far, BigInteger.ZERO, far.add(BigInteger.ONE))));
    }

    @Test
    void fbmAndRidgedAreNormalizedAndDeterministic() {
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal x = new BigDecimal("12.345678901234567890123456789");
        BigDecimal y = new BigDecimal("-7.25");
        BigDecimal z = new BigDecimal("0.125");
        BigDecimal persistence = new BigDecimal("0.5");
        BigDecimal lacunarity = new BigDecimal("2");
        BigDecimal f = noise.fbm(x, y, z, 4, persistence, lacunarity);
        BigDecimal r = noise.ridged(x, y, z, 4, persistence, lacunarity);
        assertEquals(f, noise.fbm(x, y, z, 4, persistence, lacunarity));
        assertEquals(r, noise.ridged(x, y, z, 4, persistence, lacunarity));
        assertTrue(f.compareTo(BigDecimal.ONE) <= 0 && f.compareTo(BigDecimal.ONE.negate()) >= 0, "fbm in [-1,1]: " + f);
        assertTrue(r.compareTo(BigDecimal.ZERO) >= 0 && r.compareTo(BigDecimal.ONE) <= 0, "ridged in [0,1]: " + r);
        assertNotEquals(f, r);
    }

    @Test
    void planarSamplesRetainBaselineBitsAcrossSeedsAndAbsoluteCoordinates() {
        BigInteger far = BigInteger.TEN.pow(307);
        BigDecimal[] xs = {
            new BigDecimal("-1.0078125"), new BigDecimal("-1.0000000"), new BigDecimal("-0.9921875"),
            new BigDecimal(far + ".0078125"), new BigDecimal(far.negate() + ".0078125")
        };
        BigDecimal z = new BigDecimal("-0.1171875");
        BigDecimal persistence = new BigDecimal("0.5");
        BigDecimal lacunarity = new BigDecimal("2");
        long[] seeds = {1729L, -1730L};
        // Raw float bits captured from the pre-optimization sampler.
        int[][] baseline = {
            {0xbc9f3466, 0x3dd7ce34, 0x3f47f4fb},
            {0xbc41c612, 0x3dcb801a, 0x3f4a38fd},
            {0xbb8a6d0a, 0x3dbead20, 0x3f4c8c76},
            {0xbdec941f, 0xbe16d933, 0x3f37867a},
            {0xbdecfd1f, 0xbe241af5, 0x3f359a2d},
            {0x3e0280d7, 0x3e53e10e, 0x3f22730a},
            {0x3e0280d3, 0x3e51fb11, 0x3f22f907},
            {0x3e027fa2, 0x3e501422, 0x3f238668},
            {0x3e0a486b, 0x3e5e53ab, 0x3f21bcd4},
            {0x3df56f6b, 0x3e56908c, 0x3f2424f5}
        };

        Runnable verify = () -> {
            int index = 0;
            for (long seed : seeds) {
                for (BigDecimal x : xs) {
                    ExactGradientNoise noise = new ExactGradientNoise(seed);
                    int[] expected = baseline[index++];
                    assertDensityBits(expected[0], noise.sample(x, BigDecimal.ZERO, z));
                    assertDensityBits(expected[1], noise.fbm(x, BigDecimal.ZERO, z, 4, persistence, lacunarity));
                    assertDensityBits(expected[2], noise.ridged(x, BigDecimal.ZERO, z, 4, persistence, lacunarity));
                }
            }
        };
        verify.run();
        ExactGradientNoise.sampleVolume(() -> {
            verify.run();
            verify.run();
        });
    }

    @Test
    void volumeCachePreservesRoundingScaleAndFractalParameters() {
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal x = new BigDecimal("9223372036854775807.875");
        BigDecimal z = new BigDecimal("3.62500000000000000000000000000000003");
        BigDecimal y = new BigDecimal("-2.125");
        BigDecimal persistence = new BigDecimal("0.613");
        BigDecimal lacunarity = new BigDecimal("1.73");
        ExactGradientNoise.sampleVolume(() -> {
            assertDensityBits(0x3cf10724, noise.sample(x, y, z));
            assertDensityBits(0xbd0eb724, noise.fbm(x, y, z, 4, persistence, lacunarity));
            assertDensityBits(0x3f42def7, noise.ridged(x, y, z, 4, persistence, lacunarity));
        });

        BigDecimal scaledZero = new BigDecimal("0.0000000");
        BigDecimal ordinaryZero = BigDecimal.ZERO;
        BigDecimal otherLacunarity = new BigDecimal("2");
        BigDecimal first = noise.fbm(x, ordinaryZero, z, 4, persistence, lacunarity);
        BigDecimal second = noise.fbm(x, scaledZero, z, 4, persistence, lacunarity);
        BigDecimal fewer = noise.fbm(x, ordinaryZero, z, 2, persistence, lacunarity);
        BigDecimal wider = noise.fbm(x, ordinaryZero, z, 4, persistence, otherLacunarity);
        BigDecimal stronger = noise.fbm(x, ordinaryZero, z, 4, BigDecimal.ONE, lacunarity);
        ExactGradientNoise.sampleVolume(() -> {
            assertEquals(first, noise.fbm(x, ordinaryZero, z, 4, persistence, lacunarity));
            assertEquals(second, noise.fbm(x, scaledZero, z, 4, persistence, lacunarity));
            assertEquals(fewer, noise.fbm(x, ordinaryZero, z, 2, persistence, lacunarity));
            assertEquals(wider, noise.fbm(x, ordinaryZero, z, 4, persistence, otherLacunarity));
            assertEquals(stronger, noise.fbm(x, ordinaryZero, z, 4, BigDecimal.ONE, lacunarity));
        });
    }

    private static void assertDensityBits(int expected, BigDecimal actual) {
        assertEquals(expected, Float.floatToRawIntBits(ExactMath.toDensity(actual)));
    }

    @Test
    void ridgedBinary64V1StaysCloseAndKeepsFarResolution() {
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal far = new BigDecimal(BigInteger.TEN.pow(307)).multiply(FREQ);
        BigDecimal y = new BigDecimal("0.3333");
        BigDecimal persistence = new BigDecimal("0.613");
        BigDecimal lacunarity = new BigDecimal("1.73");
        double binary = noise.ridgedBinary64V1(far, y, far, 4, persistence, lacunarity);
        double decimal = noise.ridged(far, y, far, 4, persistence, lacunarity).doubleValue();
        assertEquals(decimal, binary, 2e-14);
        assertNotEquals(binary, noise.ridgedBinary64V1(far.add(FREQ), y, far, 4, persistence, lacunarity));
        assertNotEquals(binary, noise.ridgedBinary64V1(far, y.add(FREQ), far, 4, persistence, lacunarity));
        assertNotEquals(binary, noise.ridgedBinary64V1(far, y, far.add(FREQ), 4, persistence, lacunarity));
    }

    @Test
    void binary64FbmKeepsExactLatticeCoordinatesAndItsOwnRounding() {
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal persistence = new BigDecimal("0.613");
        BigDecimal lacunarity = new BigDecimal("1.73");
        BigInteger far = BigInteger.TEN.pow(307);
        BigDecimal y = scaled(far.negate().add(BigInteger.valueOf(23)));
        BigDecimal z = scaled(far.add(BigInteger.valueOf(17)));
        boolean differsFromDecimal = false;
        for (BigDecimal x : new BigDecimal[]{
                scaled(far), scaled(far.add(BigInteger.ONE)), scaled(far.negate()),
                new BigDecimal("-1.00000000000000000000000000000000001"),
                new BigDecimal("9223372036854775807.875"),
                new BigDecimal("9223372036854775808.125")}) {
            double binary = noise.fbmBinary64V1(x, y, z, 4, persistence, lacunarity);
            double decimal = noise.fbm(x, y, z, 4, persistence, lacunarity).doubleValue();
            assertEquals(decimal, binary, 2e-14);
            differsFromDecimal |= Double.doubleToRawLongBits(decimal) != Double.doubleToRawLongBits(binary);
            assertNotEquals(binary, noise.fbmBinary64V1(x.add(FREQ), y, z, 4, persistence, lacunarity));
            assertNotEquals(binary, noise.fbmBinary64V1(x, y.add(FREQ), z, 4, persistence, lacunarity));
            assertNotEquals(binary, noise.fbmBinary64V1(x, y, z.add(FREQ), 4, persistence, lacunarity));
            ExactGradientNoise.sampleVolume(() -> {
                for (int repeat = 0; repeat < 2; repeat++) {
                    assertEquals(Double.doubleToRawLongBits(binary), Double.doubleToRawLongBits(
                            noise.fbmBinary64V1(x, y, z, 4, persistence, lacunarity)));
                }
            });
        }
        assertTrue(differsFromDecimal);
    }

    @Test
    void binary64V1CanRoundAwayNoiseNearALatticeBoundary() {
        ExactGradientNoise noise = new ExactGradientNoise(1729);
        BigDecimal x = new BigDecimal("-1.00000000000000001");
        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal one = BigDecimal.ONE;
        assertDensityBits(0xa33877aa, noise.fbm(x, zero, zero, 1, one, one));
        assertEquals(0L, Double.doubleToRawLongBits(noise.fbmBinary64V1(x, zero, zero, 1, one, one)));
    }

    @Test
    void exactMathAndDensityNarrowingAreFixed() {
        BigDecimal a = ExactMath.number("1.5");
        assertEquals(0, ExactMath.add(a, ExactMath.number("3.5")).compareTo(new BigDecimal("5")));
        assertEquals(0, ExactMath.mul(a, ExactMath.number("2.25")).compareTo(new BigDecimal("3.375")));
        assertEquals(0, ExactMath.neg(ExactMath.number("2")).compareTo(new BigDecimal("-2")));
        assertEquals(0, ExactMath.clamp(ExactMath.number("9"), ExactMath.number("1"), ExactMath.number("4")).compareTo(new BigDecimal("4")));
        assertEquals(0, ExactMath.lerp(new BigDecimal("0.5"), new BigDecimal("1"), new BigDecimal("3")).compareTo(new BigDecimal("2")));
        assertEquals(1.0E30f, ExactMath.toDensity(new BigDecimal("1e100")));
        assertEquals(-1.0E30f, ExactMath.toDensity(new BigDecimal("-1e100")));
        assertEquals(3.5f, ExactMath.toDensity(new BigDecimal("3.5")));
        assertTrue(Float.isFinite(ExactMath.toDensity(new BigDecimal("1e100"))));
    }

    @Test
    void samplePointKeepsBigIntegerAndDoubleIsOnlyConvenience() {
        BigInteger far = BigInteger.TEN.pow(307);
        SamplePoint point = new SamplePoint(far, BigInteger.ONE, BigInteger.ZERO, 1729);
        assertEquals(far, point.x());
        assertEquals(new BigDecimal(far).doubleValue(), point.xd());
        assertFalse(point.x().equals(far.add(BigInteger.ONE)));
        assertEquals(point.xd(), new BigDecimal(far.add(BigInteger.ONE)).doubleValue());
    }
}
