package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.api.noise.PerlinNoise;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JavaGeneratorCompilerTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static GeneratorDocument document(String id, String className, String source) {
        String path = className.replace('.', '/') + ".java";
        JsonObject files = new JsonObject();
        files.addProperty(path, source);
        return DocumentCodec.parse(GSON.toJson(DocumentCodecTest.baseJson(id, "Compiler Test", className, files)));
    }

    @Test
    void compilesSamplesAndReceivesAbsoluteBigIntegerCoordinates(@TempDir Path tmp) throws Exception {
        String source = """
                package generatorlab.user;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import java.math.BigInteger;

                public final class CoordinateTerrain implements DensityGenerator {
                    private static final BigInteger HUGE = new BigInteger("100000000000000000000000000000");

                    @Override
                    public float density(SamplePoint p) {
                        if (p.x().equals(HUGE) && p.seed() == 1729L) {
                            return 0.75f;
                        }
                        return (float) (64.0 - p.yd());
                    }
                }
                """;
        GeneratorDocument doc = document("coordinate_terrain", "generatorlab.user.CoordinateTerrain", source);
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(doc);
        assertEquals(doc.documentHash(), compiled.documentHash());
        assertTrue(compiled.classFiles().containsKey("generatorlab.user.CoordinateTerrain"));
        assertEquals(0.75f, compiled.sample(new BigInteger("100000000000000000000000000000"),
                BigInteger.ZERO, BigInteger.ZERO, 1729L));
        assertEquals(54.0f, compiled.sample(4, 10, 7, 1L));
        assertEquals(-136.0f, compiled.sample(4, 200, 7, 1L));
        assertEquals(0.75f, compiled.sample(new BigInteger("100000000000000000000000000000"),
                BigInteger.ZERO, BigInteger.ZERO, 1729L), "repeated sampling must be bit-identical");

        Path out = tmp.resolve("classes");
        compiled.writeClasses(out);
        assertTrue(Files.isRegularFile(out.resolve("generatorlab/user/CoordinateTerrain.class")));
        assertTrue(Files.size(out.resolve("generatorlab/user/CoordinateTerrain.class")) > 100);
    }

    @Test
    void compileClasspathExposesOnlyTheCompatibilityApi() {
        String source = """
                package generatorlab.user;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import com.generatorlab.core.GeneratorLabException;

                public final class LeakyTerrain implements DensityGenerator {
                    @Override
                    public float density(SamplePoint p) {
                        return 1.0f;
                    }
                }
                """;
        GeneratorDocument doc = document("leaky_terrain", "generatorlab.user.LeakyTerrain", source);
        GeneratorLabException error = assertThrows(GeneratorLabException.class,
                () -> JavaGeneratorCompiler.compile(doc));
        assertTrue(error.getMessage().contains("java compilation failed"));
        assertTrue(error.getMessage().contains("LeakyTerrain.java"));
        assertTrue(error.getMessage().contains("package com.generatorlab.core does not exist"));
    }

    @Test
    void javaErrorsCarryFileLineAndColumn() {
        String source = """
                package generatorlab.user;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;

                public final class BrokenTerrain implements DensityGenerator {
                    @Override
                    public float density(SamplePoint p) {
                        return missingSymbol;
                    }
                }
                """;
        GeneratorDocument doc = document("broken_terrain", "generatorlab.user.BrokenTerrain", source);
        GeneratorLabException error = assertThrows(GeneratorLabException.class,
                () -> JavaGeneratorCompiler.compile(doc));
        assertTrue(error.getMessage().contains("BrokenTerrain.java:9:"));
        assertTrue(error.getMessage().contains("cannot find symbol"));
    }

    @Test
    void entryClassMustImplementInterfaceAndHavePublicNoArgConstructor() {
        String notGenerator = """
                package generatorlab.user;
                public final class NotAGenerator {
                    public float density() { return 0.0f; }
                }
                """;
        GeneratorLabException e1 = assertThrows(GeneratorLabException.class, () -> JavaGeneratorCompiler.compile(
                document("not_generator", "generatorlab.user.NotAGenerator", notGenerator)));
        assertTrue(e1.getMessage().contains("must implement com.generatorlab.api.DensityGenerator"));

        String noCtor = """
                package generatorlab.user;
                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                public final class NoCtor implements DensityGenerator {
                    public NoCtor(int x) {}
                    public float density(SamplePoint p) { return 1.0f; }
                }
                """;
        GeneratorLabException e2 = assertThrows(GeneratorLabException.class, () -> JavaGeneratorCompiler.compile(
                document("no_ctor", "generatorlab.user.NoCtor", noCtor)));
        assertTrue(e2.getMessage().contains("public no-argument constructor"));
    }

    @Test
    void perlinPrimitiveIsDeterministicAndBounded() {
        PerlinNoise a = new PerlinNoise(1729L);
        PerlinNoise b = new PerlinNoise(1729L);
        for (int i = 0; i < 50; i++) {
            double x = i * 0.37 - 3.5;
            double y = i * 0.11;
            double z = i * -0.23;
            double n = a.sample(x, y, z);
            assertEquals(Double.doubleToRawLongBits(n), Double.doubleToRawLongBits(b.sample(x, y, z)));
            assertTrue(Double.isFinite(n));
            assertTrue(Math.abs(n) <= 1.0000001, "single-octave Perlin out of range: " + n);
            double f = a.fbm(x, y, z, 4, 0.5, 2.0);
            assertTrue(Double.isFinite(f) && Math.abs(f) <= 1.0000001);
        }
        assertNotNull(a);
    }
}
