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
