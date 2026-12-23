package com.generatorlab.core.cli;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.api.terrain.TerrainApi;
import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.api.terrain.SpawnPoint;
import com.generatorlab.api.terrain.TerrainWorld;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.CompiledTerrainGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.compile.JavaTerrainCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.export.Exporter;
import com.generatorlab.core.graph.GraphCodec;
import com.generatorlab.core.graph.GraphMaterializer;
import com.generatorlab.core.guard.PortableGuard;
import com.generatorlab.core.preview.PreviewSampler;
import com.generatorlab.core.template.TemplateDefinition;
import com.generatorlab.core.template.TemplateInstance;
import com.generatorlab.core.template.TemplateInstanceCodec;
import com.generatorlab.core.template.Templates;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainBundle;
import com.generatorlab.core.terrain.TerrainDocument;
import com.generatorlab.core.terrain.TerrainDocumentCodec;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainPackBuilder;
import com.generatorlab.core.terrain.TerrainPackZip;
import com.generatorlab.core.terrain.TerrainLibrary;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Headless entry point of generatorlab-core. The desktop editor and tests call
 * the same core classes; this CLI is also the repository's evidence harness.
 */
public final class Main {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private Main() {
    }

    public static void main(String[] args) {
        // Windows consoles default to a legacy code page; the editor and the
        // JSON CLI output expect UTF-8 on every platform.
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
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
                case "templates" -> templates(out);
                case "instantiate" -> instantiate(args, out);
                case "materialize" -> materialize(args, out);
                case "preview" -> preview(args, out);
                case "portable-check" -> portableCheck(args, out);
                case "export" -> export(args, out);
                case "selftest" -> selftest(out);
                case "terrain-validate" -> terrainValidate(args, out);
                case "terrain-compile" -> terrainCompile(args, out);
                case "terrain-fill" -> terrainFill(args, out);
                case "terrain-spawn" -> terrainSpawn(args, out);
                case "terrain-pack-validate" -> terrainPackValidate(args, out);
                case "terrain-install-world" -> terrainInstallWorld(args, out);
                case "terrain-library-list" -> terrainLibraryList(args, out);
                case "terrain-pack-build" -> terrainPackBuild(args, out);
                case "terrain-pack-export-zip" -> terrainPackExportZip(args, out);
                case "terrain-pack-import-zip" -> terrainPackImportZip(args, out);
                case "terrain-repair-world" -> terrainRepairWorld(args, out);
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
        out.println("  validate <document.json|instance.json>");
        out.println("  sample <document.json|instance.json> --x <bigint> --y <bigint> --z <bigint> [--seed <long>]");
        out.println("  compile <document.json|instance.json> --out <bundleDir>");
        out.println("  templates");
        out.println("  instantiate --template <id> --id <id> --name <name> [--params <json>] [--description <text>] --out <instance.json>");
        out.println("  materialize <instance.json> --out <document.json>");
        out.println("  preview <document.json|instance.json> --orientation xy|xz --x <bigint> --y <bigint> --z <bigint>");
        out.println("          --width <n> --height <n> [--step <n>] [--seed <long>] --out <preview.json>");
        out.println("  portable-check <document.json|instance.json|graph.json>");
        out.println("  export <document.json|instance.json|graph.json> --runtime <standaloneRuntime.jar> --out <export.jar>");
        out.println("  selftest");
        out.println("  terrain-validate <terrain-document.json>");
        out.println("  terrain-compile <terrain-document.json> --out <terrainBundleDir>");
        out.println("  terrain-fill <terrain-document.json|terrainBundleDir> --chunk-x <int> --chunk-z <int>");
        out.println("          [--seed <long>] [--min-y <int>] [--max-y <int>] --out <chunk.tsv>");
        out.println("  terrain-spawn <terrain-document.json|terrainBundleDir> [--seed <long>] [--min-y <int>] [--max-y <int>]");
        out.println("  terrain-pack-validate <terrainPackDir>");
        out.println("  terrain-install-world <terrainPackDir> --world <worldDir>");
        out.println("  terrain-library-list <versionDir>");
        out.println("  terrain-pack-build <terrain-document.json> --datapack <dir> --version <versionDir>");
        out.println("          [--switch <names> --confirm <same names>] (comma-separated)");
        out.println("          features, structures, mobs, vanillaDecoration (features + structures)");
        out.println("  terrain-pack-export-zip <terrainPackDir> --out <file.zip>");
        out.println("  terrain-pack-import-zip <file.zip> --version <versionDir>");
        out.println("  terrain-repair-world <worldDir>");
    }

    private static int version(PrintStream out) {
        out.println("generatorlab-core api=" + GeneratorLabApi.VERSION + " "
                + GeneratorLabApi.VERSION_LABEL + " terrain_api=" + TerrainApi.VERSION
                + " terrain_label=" + TerrainApi.VERSION_LABEL
                + " java_release=" + JavaGeneratorCompiler.RELEASE);
        return 0;
    }

    private static TerrainDocument terrainDocument(String path) throws IOException {
        return TerrainDocumentCodec.parse(Files.readString(Path.of(path), StandardCharsets.UTF_8));
    }

    private static int terrainValidate(String[] args, PrintStream out) throws IOException {
        TerrainDocument document = terrainDocument(args[1]);
        out.println("OK id=" + document.id() + " hash=" + document.documentHash()
                + " terrainApi=" + document.terrainApi() + " entry=" + document.entryClass());
        return 0;
    }

    private static int terrainCompile(String[] args, PrintStream out) throws IOException {
        TerrainDocument document = terrainDocument(args[1]);
        Map<String, String> options = options(args, 2);
        Path target = Path.of(required(options, "--out"));
        CompiledTerrainGenerator compiled = JavaTerrainCompiler.compile(document);
        TerrainBundle.write(target, compiled);
        out.println("OK terrain-compiled id=" + document.id() + " hash=" + compiled.documentHash()
                + " classes=" + compiled.classFiles().size() + " out=" + target.toAbsolutePath());
        return 0;
    }

    private static int terrainFill(String[] args, PrintStream out) throws IOException {
        Path input = Path.of(args[1]);
        CompiledTerrainGenerator compiled;
        if (Files.isDirectory(input)) {
            LoadedTerrainGenerator bundle = TerrainBundle.read(input);
            compiled = bundle.compiled();
        } else {
            compiled = JavaTerrainCompiler.compile(terrainDocument(args[1]));
        }
        Map<String, String> options = options(args, 2);
        int chunkX = Integer.parseInt(options.getOrDefault("--chunk-x", "0"));
        int chunkZ = Integer.parseInt(options.getOrDefault("--chunk-z", "0"));
        long seed = Long.parseLong(options.getOrDefault("--seed", "0"));
        int minY = Integer.parseInt(options.getOrDefault("--min-y", "-64"));
        int maxY = Integer.parseInt(options.getOrDefault("--max-y", "320"));
        Path target = Path.of(required(options, "--out"));
        TerrainChunk chunk = new TerrainChunk(chunkX, chunkZ, minY, maxY, seed);
        TerrainBuffer buffer = TerrainBuffer.fill(chunk, compiled.generator());
        buffer.writeTsv(target, chunkX, chunkZ);
        String sha = DocumentCodec.sha256Hex(Files.readAllBytes(target));
        out.println("OK terrain-filled id=" + compiled.document().id() + " documentHash="
                + compiled.documentHash() + " chunk=" + chunkX + "," + chunkZ + " seed=" + seed
                + " blocks=" + buffer.blockCount() + " nonAir=" + buffer.nonAirCount()
                + " writes=" + buffer.writes() + " minY=" + minY + " maxY=" + maxY
                + " sha256=" + sha + " out=" + target.toAbsolutePath());
        return 0;
    }

    private static int terrainSpawn(String[] args, PrintStream out) throws IOException {
        Path input = Path.of(args[1]);
        CompiledTerrainGenerator compiled;
        if (Files.isDirectory(input)) {
            compiled = TerrainBundle.read(input).compiled();
        } else {
            compiled = JavaTerrainCompiler.compile(terrainDocument(args[1]));
        }
        Map<String, String> options = options(args, 2);
        long seed = Long.parseLong(options.getOrDefault("--seed", "0"));
        int minY = Integer.parseInt(options.getOrDefault("--min-y", "-64"));
        int maxY = Integer.parseInt(options.getOrDefault("--max-y", "320"));
        var spawn = compiled.generator().spawn(new TerrainWorld(seed, minY, maxY));
        if (spawn.isEmpty()) {
            out.println("NONE terrain-spawn id=" + compiled.document().id() + " seed=" + seed);
        } else {
            SpawnPoint point = spawn.get();
            out.println("OK terrain-spawn id=" + compiled.document().id() + " x=" + point.x()
                    + " y=" + point.y() + " z=" + point.z());
        }
        return 0;
    }

    private static int terrainPackValidate(String[] args, PrintStream out) throws IOException {
        TerrainPack pack = TerrainPack.read(Path.of(args[1]));
        out.println("OK terrain-pack id=" + pack.id() + " hash=" + pack.hash()
                + " bundleHash=" + pack.bundleHash() + " dataPackDigest=" + pack.dataPackDigest());
        return 0;
    }

    private static int terrainInstallWorld(String[] args, PrintStream out) throws IOException {
        Path pack = Path.of(args[1]);
        Map<String, String> options = options(args, 2);
        Path world = Path.of(required(options, "--world"));
        TerrainWorldStore.Binding binding = null;
        TerrainWorldStore.install(world, pack);
        binding = TerrainWorldStore.readBinding(world);
        out.println("OK terrain-installed-world world=" + world.toAbsolutePath()
                + " id=" + binding.id() + " terrainHash=" + binding.terrainHash()
                + " managedPack=" + binding.managedPack());
        return 0;
    }

    private static int terrainLibraryList(String[] args, PrintStream out) throws IOException {
        List<TerrainPack> packs = TerrainLibrary.list(Path.of(args[1]));
        JsonArray array = new JsonArray();
        for (TerrainPack pack : packs) {
            JsonObject item = new JsonObject();
            item.addProperty("id", pack.id());
            item.addProperty("name", pack.name());
            item.addProperty("hash", pack.hash());
            item.addProperty("bundleHash", pack.bundleHash());
            item.addProperty("documentHash", pack.documentHash());
            array.add(item);
        }
        out.println(GSON.toJson(array));
        return 0;
    }

    private static Set<String> switchNames(Map<String, String> options, String key) {
        if (!options.containsKey(key)) return Set.of();
        Set<String> names = new HashSet<>();
        for (String item : required(options, key).split(",", -1)) {
            String name = item.trim();
            if (name.isEmpty() || !names.add(name)) {
                throw new GeneratorLabException(key + " requires distinct, nonempty switch names");
            }
        }
        return names;
    }

    private static int terrainPackBuild(String[] args, PrintStream out) throws IOException {
        TerrainDocument document = terrainDocument(args[1]);
        Map<String, String> options = options(args, 2);
        Path datapack = Path.of(required(options, "--datapack"));
        Path version = Path.of(required(options, "--version"));
        Map<String, Boolean> switches = new LinkedHashMap<>();
        for (String name : switchNames(options, "--switch")) switches.put(name, true);
        Set<String> confirmed = switchNames(options, "--confirm");
        TerrainPack pack = TerrainPackBuilder.build(document, datapack, version, switches, confirmed);
        out.println("OK terrain-built id=" + pack.id() + " hash=" + pack.hash()
                + " bundleHash=" + pack.bundleHash() + " path=" + pack.directory());
        return 0;
    }

    private static int terrainPackExportZip(String[] args, PrintStream out) throws IOException {
        TerrainPack pack = TerrainPack.read(Path.of(args[1]));
        Map<String, String> options = options(args, 2);
        Path target = Path.of(required(options, "--out"));
        int entries = TerrainPackZip.export(pack, target);
        out.println("OK terrain-pack-export id=" + pack.id() + " hash=" + pack.hash()
                + " entries=" + entries + " out=" + target.toAbsolutePath());
        return 0;
    }

    private static int terrainPackImportZip(String[] args, PrintStream out) throws IOException {
        Map<String, String> options = options(args, 2);
        TerrainPack pack = TerrainPackZip.importZip(Path.of(args[1]),
                Path.of(required(options, "--version")));
        out.println("OK terrain-pack-import id=" + pack.id() + " hash=" + pack.hash()
                + " path=" + pack.directory());
        return 0;
    }

    private static int terrainRepairWorld(String[] args, PrintStream out) throws IOException {
        Path world = Path.of(args[1]);
        Path managed = TerrainWorldStore.restoreManagedPack(world);
        TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
        out.println("OK terrain-repaired-world id=" + binding.id() + " hash=" + binding.terrainHash()
                + " path=" + managed);
        return 0;
    }

    private static int validate(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = documentFromFile(requireDocument(args));
        out.println("OK id=" + document.id() + " hash=" + document.documentHash()
                + " api=" + document.apiVersion() + " capability=" + document.capability()
                + " kind=" + document.kind());
        return 0;
    }

    private static int sample(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = documentFromFile(requireDocument(args));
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
        GeneratorDocument document = documentFromFile(requireDocument(args));
        Map<String, String> options = options(args, 2);
        Path output = Path.of(required(options, "--out"));
        CompiledGenerator generator = JavaGeneratorCompiler.compile(document);
        GeneratorBundle.write(output, generator);
        out.println("OK compiled id=" + document.id() + " hash=" + generator.documentHash()
                + " classes=" + generator.classFiles().size() + " out=" + output.toAbsolutePath());
        return 0;
    }

    private static int templates(PrintStream out) {
        JsonArray array = new JsonArray();
        for (TemplateDefinition definition : Templates.all()) {
            array.add(definition.describe());
        }
        out.println(GSON.toJson(array));
        return 0;
    }

    private static int instantiate(String[] args, PrintStream out) throws IOException {
        Map<String, String> options = options(args, 1);
        String templateId = required(options, "--template");
        String id = required(options, "--id");
        String name = required(options, "--name");
        String description = options.getOrDefault("--description", "");
        JsonObject overrides = new JsonObject();
        String rawParams = options.get("--params");
        if (rawParams != null) {
            JsonElement parsed;
            try {
                parsed = JsonParser.parseString(rawParams);
            } catch (RuntimeException e) {
                throw new GeneratorLabException("--params is not valid JSON: " + e.getMessage(), e);
            }
            if (!(parsed instanceof JsonObject object)) {
                throw new GeneratorLabException("--params must be a JSON object");
            }
            overrides = object;
        }
        Precision precision = Precision.parse(options.getOrDefault("--precision", "portable"), "--precision");
        TemplateInstance instance = Templates.get(templateId).instantiate(id, name, description, overrides, precision);
        Path output = Path.of(required(options, "--out"));
        if (output.toAbsolutePath().getParent() != null) {
            Files.createDirectories(output.toAbsolutePath().getParent());
        }
        Files.writeString(output, TemplateInstanceCodec.pretty(instance) + "\n", StandardCharsets.UTF_8);
        out.println("OK instance id=" + instance.id() + " template=" + instance.templateId() + "@"
                + instance.templateVersion() + " out=" + output.toAbsolutePath());
        return 0;
    }

    private static int materialize(String[] args, PrintStream out) throws IOException {
        String input = requireDocument(args);
        Map<String, String> options = options(args, 2);
        String text = Files.readString(Path.of(input), StandardCharsets.UTF_8);
        GeneratorDocument document = materializeText(text);
        Path output = Path.of(required(options, "--out"));
        if (output.toAbsolutePath().getParent() != null) {
            Files.createDirectories(output.toAbsolutePath().getParent());
        }
        Files.writeString(output, DocumentCodec.prettyJson(document) + "\n", StandardCharsets.UTF_8);
        out.println("OK materialized id=" + document.id() + " hash=" + document.documentHash()
                + " out=" + output.toAbsolutePath());
        return 0;
    }

    private static int preview(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = documentFromFile(requireDocument(args));
        Map<String, String> options = options(args, 2);
        String orientation = required(options, "--orientation");
        BigInteger x = new BigInteger(options.getOrDefault("--x", "0"));
        BigInteger y = new BigInteger(options.getOrDefault("--y", "0"));
        BigInteger z = new BigInteger(options.getOrDefault("--z", "0"));
        int width = Integer.parseInt(options.getOrDefault("--width", "128"));
        int height = Integer.parseInt(options.getOrDefault("--height", "128"));
        int step = Integer.parseInt(options.getOrDefault("--step", "1"));
        long seed = Long.parseLong(options.getOrDefault("--seed", "0"));
        Path output = Path.of(required(options, "--out"));
        CompiledGenerator generator = JavaGeneratorCompiler.compile(document);
        JsonObject preview = PreviewSampler.sample(generator, orientation, x, y, z, width, height, step, seed);
        if (output.toAbsolutePath().getParent() != null) {
            Files.createDirectories(output.toAbsolutePath().getParent());
        }
        Files.writeString(output, GSON.toJson(preview) + "\n", StandardCharsets.UTF_8);
        out.println("OK preview id=" + document.id() + " hash=" + generator.documentHash()
                + " orientation=" + orientation + " " + width + "x" + height + " step=" + step
                + " min=" + preview.get("min") + " max=" + preview.get("max")
                + " nonFinite=" + preview.get("nonFinite") + " out=" + output.toAbsolutePath());
        return 0;
    }

    private static int portableCheck(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = documentFromFile(requireDocument(args));
        var violations = PortableGuard.violations(document);
        if (!violations.isEmpty()) {
            throw new GeneratorLabException("portable check failed:\n" + String.join("\n", violations)
                    + "\nThis is a lint, not a sandbox.");
        }
        out.println("PORTABLE OK id=" + document.id() + " hash=" + document.documentHash());
        return 0;
    }

    private static int export(String[] args, PrintStream out) throws IOException {
        GeneratorDocument document = documentFromFile(requireDocument(args));
        Map<String, String> options = options(args, 2);
        Path runtime = Path.of(required(options, "--runtime"));
        Path outJar = Path.of(required(options, "--out"));
        JsonObject meta = Exporter.export(document, runtime, outJar);
        out.println("OK exported id=" + meta.get("id").getAsString()
                + " documentHash=" + meta.get("documentHash").getAsString()
                + " bundleHash=" + meta.get("bundleHash").getAsString()
                + " out=" + outJar.toAbsolutePath());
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

    /** Loads either a generator document or a template instance (materialized first). */
    private static GeneratorDocument documentFromFile(String path) throws IOException {
        String text = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        return materializeText(text);
    }

    private static GeneratorDocument materializeText(String text) {
        String schema = "";
        try {
            JsonElement root = JsonParser.parseString(text);
            if (root.isJsonObject() && root.getAsJsonObject().get("schema") instanceof JsonElement value
                    && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                schema = value.getAsString();
            }
        } catch (RuntimeException ignored) {
            // fall through to the concrete parser for a useful diagnostic
        }
        if (TemplateInstanceCodec.SCHEMA.equals(schema)) {
            return Templates.materialize(TemplateInstanceCodec.parse(text));
        }
        if (GraphCodec.SCHEMA.equals(schema)) {
            return GraphMaterializer.materialize(GraphCodec.parse(text));
        }
        return DocumentCodec.parse(text);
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
