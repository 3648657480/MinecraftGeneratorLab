import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.MovingOrigin.Address;

import java.math.BigInteger;
import java.util.Random;

class LocalFrameTest {
    public static void main(String[] args) {
        int[] boundaries = {Integer.MIN_VALUE, -17, -16, -1, 0, 1, 15, 16, Integer.MAX_VALUE};
        for (int origin : new int[] {-100, 0, 100}) {
            for (int absolute : boundaries) {
                checkBlocks(origin, absolute);
            }
        }
        Random random = new Random(0x4C6F63616CL);
        for (int i = 0; i < 10_000; i++) {
            int absolute = random.nextInt();
            int origin = (absolute >> 4) + random.nextInt(-1024, 1025);
            checkBlocks(origin, absolute);
        }

        LocalFrame negative = new LocalFrame(address(-3, 11, 7));
        for (int local : boundaries) {
            BigInteger absolute = BigInteger.valueOf((long) local - 3);
            equal(absolute, negative.chunkFromLocal(local));
            equal(local, negative.localChunk(absolute));
            equal(absolute, negative.sectionFromLocal(local));
            equal(local, negative.localSection(absolute));
            equal((negative.blockXFromLocal(local).shiftRight(4)), negative.sectionFromLocal(local >> 4));
        }
        equal(BigInteger.valueOf(-4), negative.sectionFromLocal(-1 >> 4));

        LocalFrame far = new LocalFrame(address(1_000_000_000_000L, 0, -1_000_000_000_000L));
        equal(-1, far.localBlockX(far.blockXFromLocal(-1)));
        equal(1, far.localBlockZ(far.blockZFromLocal(1)));
        overflow(() -> far.localBlockX(BigInteger.ZERO), "absolute=0, origin=16000000000000, local=-16000000000000");
        overflow(() -> far.localBlockZ(BigInteger.ZERO), "absolute=0, origin=-16000000000000, local=16000000000000");
        overflow(() -> far.localChunk(BigInteger.ZERO), "absolute=0, origin=1000000000000, local=-1000000000000");
        overflow(() -> far.localSection(BigInteger.ZERO), "absolute=0, origin=1000000000000, local=-1000000000000");
        overflow(() -> far.localBlockY(BigInteger.valueOf(2147483648L)), "absolute=2147483648, origin=0, local=2147483648");

        LocalFrame huge = new LocalFrame(new Address(BigInteger.ONE.shiftLeft(80),
                BigInteger.ZERO, BigInteger.ONE.shiftLeft(80).negate()));
        BigInteger hugeX = new BigInteger("19342813113834066795298817");
        BigInteger hugeZ = hugeX.negate();
        equal(hugeX, huge.blockXFromLocal(1));
        equal(hugeZ, huge.blockZFromLocal(-1));
        equal(1, huge.localBlockX(hugeX));
        equal(-1, huge.localBlockZ(hugeZ));
        overflow(() -> LocalFrame.absoluteNarrow(hugeX, "block X"), "absolute=" + hugeX);
        overflow(() -> LocalFrame.absoluteNarrow(hugeZ, "block Z"), "absolute=" + hugeZ);

        LocalFrame edge = new LocalFrame(address(1L << 59, 0, -(1L << 59)));
        BigInteger max = BigInteger.valueOf(Long.MAX_VALUE);
        BigInteger min = BigInteger.valueOf(Long.MIN_VALUE);
        equal(max, edge.blockXFromLocal(-1));
        equal(-1, edge.localBlockX(max));
        equal(min, edge.blockZFromLocal(0));
        equal(0, edge.localBlockZ(min));

        LocalFrame shifted = negative.withOrigin(address(5, -8, -2));
        BigInteger absolute = BigInteger.valueOf(-17);
        equal((-3L - 5) * 16, shifted.localBlockX(absolute) - negative.localBlockX(absolute));
        equal((7L - (-2)) * 16, shifted.localBlockZ(absolute) - negative.localBlockZ(absolute));
        equal((11L - (-8)) * 16, shifted.localBlockY(absolute) - negative.localBlockY(absolute));
        equal(absolute, shifted.blockXFromLocal(shifted.localBlockX(absolute)));
        equal(absolute, shifted.blockZFromLocal(shifted.localBlockZ(absolute)));
        equal(31, negative.localBlockX(absolute));

        System.out.println("PASS LocalFrame: 10027 block cases, negative alignment, int/long overflow, origin switch");
    }

    private static void checkBlocks(int origin, int absolute) {
        LocalFrame frame = new LocalFrame(address(origin, 11, -origin));
        long x = (long) absolute - 16L * origin;
        long z = (long) absolute + 16L * origin;
        checkBlock(absolute, x, 16L * origin, frame::localBlockX, frame::blockXFromLocal);
        checkBlock(absolute, z, -16L * origin, frame::localBlockZ, frame::blockZFromLocal);
        checkBlock(absolute, (long) absolute - 176, 176, frame::localBlockY, frame::blockYFromLocal);
    }

    private static void checkBlock(long absolute, long expected, long offset,
                                   java.util.function.ToIntFunction<BigInteger> toLocal,
                                   java.util.function.IntFunction<BigInteger> toAbsolute) {
        if (expected < Integer.MIN_VALUE || expected > Integer.MAX_VALUE) {
            overflow(() -> toLocal.applyAsInt(BigInteger.valueOf(absolute)),
                    "absolute=" + absolute + ", origin=" + offset + ", local=" + expected);
        } else {
            int local = toLocal.applyAsInt(BigInteger.valueOf(absolute));
            equal(expected, local);
            equal(BigInteger.valueOf(absolute), toAbsolute.apply(local));
        }
    }

    private static Address address(long x, long y, long z) {
        return new Address(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z));
    }

    private static void equal(BigInteger expected, BigInteger actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void equal(long expected, long actual) {
        if (expected != actual) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void overflow(Runnable conversion, String values) {
        try {
            conversion.run();
        } catch (ArithmeticException exception) {
            if (!exception.getMessage().contains(values)) {
                throw new AssertionError("Expected overflow values: " + values, exception);
            }
            return;
        }
        throw new AssertionError("Expected overflow: " + values);
    }
}
