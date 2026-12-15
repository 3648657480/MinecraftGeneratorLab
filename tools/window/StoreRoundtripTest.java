import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.storage.FarSectionStore;
import com.farlands.g1.window.storage.PermanentChunkAddress;
import com.scalarwide.mc.WideChunkPos;
import com.scalarwide.mc.WideSectionKey2560;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

public final class StoreRoundtripTest {
    private static final BigInteger LIMIT = BigInteger.ONE.shiftLeft(1023);

    public static void main(String[] args) throws IOException {
        Path root = Files.createTempDirectory("g1-section-roundtrip-");
        try {
            FarSectionStore store = new FarSectionStore(root);
            BigInteger max = LIMIT.subtract(BigInteger.ONE);
            BigInteger min = LIMIT.negate();
            WideChunkPos positive = fromLocal(max.subtract(BigInteger.ONE), min.add(BigInteger.ONE), 1, -1);
            WideChunkPos negative = fromLocal(min, max, 0, 0);
            check(positive.equals(WideChunkPos.of(max, min)), "positive boundary translation");
            check(negative.equals(WideChunkPos.of(min, max)), "negative boundary translation");
            check(store.load(positive).isEmpty(), "missing sidecar");

            byte[] first = {0, 1, -1, 127, -128};
            byte[] second = {8, -6, 7, 5, 3, 0, 9};
            var firstKey = WideSectionKey2560.of(max, BigInteger.ONE.shiftLeft(500), min);
            var secondKey = WideSectionKey2560.of(min, BigInteger.ONE.shiftLeft(500).negate(), max);
            store.save(positive, -32, Map.of(firstKey, first));
            store.save(negative, 32, Map.of(secondKey, second));
            FarSectionStore reopened = new FarSectionStore(root);
            check(!reopened.file(positive).equals(reopened.file(negative)), "distinct hashes");
            check(reopened.file(positive).getFileName().toString().equals(
                "cd2bf11abfee551c149a699148d9e8ea74eb9fb6eea04742516dca3e0897c416.g2s"),
                "G2 positive filename");
            check(reopened.file(negative).getFileName().toString().equals(
                "6b0a13b44beb9569553d6a989273256dc59402edac71e8e6ec9c24231ee25a47.g2s"),
                "G2 negative filename");
            verify(reopened, positive, -32, firstKey, first);
            verify(reopened, negative, 32, secondKey, second);
            System.out.println("PASS G2S2 byte roundtrip at signed 1024-bit limits");
            System.out.println("  positive: " + reopened.file(positive).getFileName());
            System.out.println("  negative: " + reopened.file(negative).getFileName());

            Files.copy(reopened.file(negative), reopened.file(positive),
                StandardCopyOption.REPLACE_EXISTING);
            try {
                reopened.load(positive);
                throw new AssertionError("mismatched header accepted");
            } catch (IOException expected) {
                check(expected.getMessage().contains("does not match requested"), "identity diagnostic");
            }
            store.save(positive, -32, Map.of(firstKey, first));
            verify(reopened, positive, -32, firstKey, first);
            System.out.println("PASS mismatched identity rejected and sidecar replaced");

            BigInteger decimalExtreme = BigInteger.TEN.pow(309);
            verifyOverflow(max, 1, LIMIT);
            verifyOverflow(min, -1, min.subtract(BigInteger.ONE));
            verifyOverflow(decimalExtreme, 0, decimalExtreme);
            verifyOverflow(decimalExtreme.negate(), 0, decimalExtreme.negate());
            System.out.println("PASS signed overflow and +/-10^309 rejected with exact values");

            verifyLegacy(reopened, second);
            System.out.println("PASS G2S1 legacy byte roundtrip");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static WideChunkPos fromLocal(BigInteger x, BigInteger z, int dx, int dz) {
        return PermanentChunkAddress.fromLocal(new Address(x, BigInteger.ZERO, z), BigInteger.valueOf(dx), BigInteger.valueOf(dz));
    }

    private static void verifyOverflow(BigInteger x, int dx, BigInteger exact) {
        try {
            fromLocal(x, BigInteger.ZERO, dx, 0);
            throw new AssertionError("accepted out-of-range coordinate " + exact);
        } catch (IllegalArgumentException e) {
            check(e.getMessage().contains("x=" + exact + ","), "overflow diagnostic");
        }
    }

    private static void verifyLegacy(FarSectionStore store, byte[] bytes) throws IOException {
        long x = Long.MIN_VALUE;
        long z = 31;
        int y = -1_000_000;
        WideChunkPos pos = WideChunkPos.of(x, z);
        Path legacy = store.file(pos).resolveSibling(x + "_" + z + ".g2s");
        try (DataOutputStream data = new DataOutputStream(
            new GZIPOutputStream(Files.newOutputStream(legacy)))) {
            data.writeInt(0x47325331);
            data.writeInt(1);
            data.writeInt(y);
            data.writeInt(1);
            data.writeInt(y);
            data.writeInt(bytes.length);
            data.write(bytes);
        }
        verify(store, pos, y, WideSectionKey2560.of(x, y, z), bytes);
    }

    private static void verify(FarSectionStore store, WideChunkPos pos, int y,
                               WideSectionKey2560 key, byte[] bytes) throws IOException {
        var result = store.load(pos).orElseThrow();
        check(result.minSectionY() == y, "window minimum Y");
        check(result.sections().size() == 1, "section count");
        check(Arrays.equals(bytes, result.sections().get(key)), "section key and payload");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
