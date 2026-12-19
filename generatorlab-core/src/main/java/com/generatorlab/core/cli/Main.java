package com.generatorlab.core.cli;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Headless entry point of generatorlab-core. The desktop editor and tests call
 * the same core classes; this CLI is also the repository's evidence harness.
 */
public final class Main {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private Main() {
    }

    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || args[0].equals("help") || args[0].equals("--help")) {
            usage(out);
            return args.length == 0 ? 1 : 0;
        }
        try {
            return switch (args[0]) {
                case "version" -> version(out);
                case "validate" -> validate(args, out);
                case "sample" -> sample(args, out);
                case "compile" -> compile(args, out);
                case "selftest" -> selftest(out);
                default -> {
                    err.println("unknown command: " + args[0]);
                    usage(err);
                    yield 1;
                }
            };
        } catch (GeneratorLabException e) {
            err.println("ERROR: " + e.getMessage());
            return 2;
        } catch (IOException e) {
            err.println("ERROR: " + e.getMessage());
            return 1;
        }
    }

    private static void usage(PrintStream out) {
        out.println("generatorlab-core api=" + GeneratorLabApi.VERSION);
        out.println("  version");
        out.println("  validate <document.json>");
        out.println("  sample <document.json> --x <bigint> --y <bigint> --z <bigint> [--seed <long>]");
        out.println("  compile <document.json> --out <dir>");
        out.println("  selftest");
    }

    private static int version(PrintStream out) {
        out.println("generatorlab-core api=" + GeneratorLabApi.VERSION + " "
                + GeneratorLabApi.VERSION_LABEL + " java_release=" + JavaGeneratorCompiler.RELEASE);
        return 0;
    }

    private static int validate(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = readDocument(requireDocument(args));
        out.println("OK id=" + document.id() + " hash=" + document.documentHash()
                + " api=" + document.apiVersion() + " capability=" + document.capability()
                + " kind=" + document.kind());
        return 0;
    }

    private static int sample(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = readDocument(requireDocument(args));
        Map<String, String> options = options(args, 2);
        BigInteger x = new BigInteger(required(options, "--x"));
        BigInteger y = new BigInteger(required(options, "--y"));
        BigInteger z = new BigInteger(required(options, "--z"));
        long seed = Long.parseLong(options.getOrDefault("--seed", "0"));
        CompiledGenerator generator = JavaGeneratorCompiler.compile(document);
        float density = generator.sample(x, y, z, seed);
        out.println("id=" + document.id() + " hash=" + generator.documentHash()
                + " x=" + x + " y=" + y + " z=" + z + " seed=" + seed + " density=" + density);
        return 0;
    }

    private static int compile(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = readDocument(requireDocument(args));
        Map<String, String> options = options(args, 2);
        Path output = Path.of(required(options, "--out"));
        CompiledGenerator generator = JavaGeneratorCompiler.compile(document);
        generator.writeClasses(output.resolve("classes"));
        Files.createDirectories(output);
        Files.writeString(output.resolve("generator.json"), DocumentCodec.canonicalJson(document) + "\n",
                StandardCharsets.UTF_8);
        JsonObject manifest = new JsonObject();
        manifest.addProperty("schema", "generatorlab.bundle/1");
        manifest.addProperty("id", document.id());
        manifest.addProperty("apiVersion", document.apiVersion());
        manifest.addProperty("capability", document.capability());
        manifest.addProperty("kind", document.kind());
        manifest.addProperty("entryClass", document.entryClass());
        manifest.addProperty("documentHash", generator.documentHash());
        JsonArray classNames = new JsonArray();
        List<String> names = new ArrayList<>(generator.classFiles().keySet());
        Collections.sort(names);
        names.forEach(classNames::add);
        manifest.add("classes", classNames);
        Files.writeString(output.resolve("manifest.json"), GSON.toJson(manifest) + "\n", StandardCharsets.UTF_8);
        out.println("OK compiled id=" + document.id() + " hash=" + generator.documentHash()
                + " classes=" + names.size() + " out=" + output.toAbsolutePath());
        return 0;
    }

    /**
     * Quick self-check used by the Gradle task and evidence runs. It creates a
     * small document entirely in memory, compiles it, samples it twice and
     * verifies that an invalid document is rejected.
     */
    private static int selftest(PrintStream out) throws IOException {
        String source = """
                package generatorlab.user;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import com.generatorlab.api.noise.PerlinNoise;

                public final class SmokeTerrain implements DensityGenerator {
                    private final PerlinNoise noise = new PerlinNoise(7L);

                    @Override
                    public float density(SamplePoint p) {
                        double hills = noise.fbm(p.xd() / 64.0, 0.0, p.zd() / 64.0, 3, 0.5, 2.0);
                        return (float) ((64.0 + 8.0 * hills) - p.yd());
                    }
                }
                """;
        JsonObject files = new JsonObject();
        files.addProperty("generatorlab/user/SmokeTerrain.java", source);
        JsonObject doc = document("smoke_terrain", "Smoke Terrain", "generatorlab.user.SmokeTerrain", files);
        GeneratorDocument document = DocumentCodec.parse(GSON.toJson(doc));
        CompiledGenerator generator = JavaGeneratorCompiler.compile(document);
        if (!generator.documentHash().equals(document.documentHash())) {
            throw new GeneratorLabException("selftest: document hash changed during compilation");
        }
        float a = generator.sample(4, 10, 7, 1729L);
        float b = generator.sample(4, 10, 7, 1729L);
        float deep = generator.sample(4, 200, 7, 1729L);
        if (Float.floatToRawIntBits(a) != Float.floatToRawIntBits(b)) {
            throw new GeneratorLabException("selftest: sampling is not deterministic");
        }
        if (!(a > 0.0f) || !(deep < 0.0f)) {
            throw new GeneratorLabException("selftest: unexpected densities " + a + " / " + deep);
        }
        String bad = GSON.toJson(doc).replace("generatorlab.document/1", "wrong.schema");
        boolean rejected = false;
        try {
            DocumentCodec.parse(bad);
        } catch (GeneratorLabException expected) {
            rejected = true;
        }
        if (!rejected) {
            throw new GeneratorLabException("selftest: wrong schema was not rejected");
        }
        out.println("PASS generatorlab-core-v1 id=" + document.id() + " hash=" + generator.documentHash()
                + " sample=" + a + " deep=" + deep + " classes=" + generator.classFiles().size());
        return 0;
    }

    private static JsonObject document(String id, String name, String entryClass, JsonObject files) {
        JsonObject doc = new JsonObject();
        doc.addProperty("schema", DocumentCodec.SCHEMA);
        doc.addProperty("id", id);
        doc.addProperty("name", name);
        doc.addProperty("apiVersion", GeneratorLabApi.VERSION);
        doc.addProperty("capability", DocumentCodec.CAPABILITY_PORTABLE);
        doc.addProperty("kind", DocumentCodec.KIND_JAVA);
        JsonObject source = new JsonObject();
        source.addProperty("entryClass", entryClass);
        source.add("files", files);
        doc.add("source", source);
        return doc;
    }

    private static String requireDocument(String[] args) {
        if (args.length < 2) {
            throw new GeneratorLabException("missing document path");
        }
        return args[1];
    }

    private static GeneratorDocument readDocument(String path) throws IOException {
        return DocumentCodec.parse(Files.readString(Path.of(path), StandardCharsets.UTF_8));
    }

    private static Map<String, String> options(String[] args, int start) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = start; i < args.length; i++) {
            String key = args[i];
            if (!key.startsWith("--")) {
                throw new GeneratorLabException("expected option name, got '" + key + "'");
            }
            if (i + 1 >= args.length) {
                throw new GeneratorLabException("option " + key + " needs a value");
            }
            if (result.put(key, args[++i]) != null) {
                throw new GeneratorLabException("duplicate option " + key);
            }
        }
        return result;
    }

    private static String required(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null) {
            throw new GeneratorLabException("missing required option " + key);
        }
        return value;
    }
}
