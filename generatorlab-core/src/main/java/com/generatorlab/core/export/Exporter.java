package com.generatorlab.core.export;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.guard.PortableGuard;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Assembles a self-contained GeneratorLab export jar from the prebuilt
 * standalone runtime jar plus one compiled generator.
 */
public final class Exporter {
    public static final String EXPORT_SCHEMA = "generatorlab.export/1";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private Exporter() {
    }

    public static JsonObject export(GeneratorDocument document, Path runtimeJar, Path outJar) throws IOException {
        PortableGuard.requirePortable(document);
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(document);
        if (!Files.isRegularFile(runtimeJar)) {
            throw new GeneratorLabException("standalone runtime jar not found: " + runtimeJar);
        }
        if (runtimeJar.toAbsolutePath().normalize().equals(outJar.toAbsolutePath().normalize())) {
            throw new GeneratorLabException("export output must not overwrite the runtime jar");
        }
        Map<String, String> classHashes = new LinkedHashMap<>();
        List<String> names = new ArrayList<>(compiled.classFiles().keySet());
        Collections.sort(names);
        for (String name : names) {
            classHashes.put(name, DocumentCodec.sha256Hex(compiled.classFiles().get(name)));
        }
        String bundleHash = GeneratorBundle.fingerprint(compiled.documentHash(), classHashes);
        JsonObject meta = new JsonObject();
        meta.addProperty("schema", EXPORT_SCHEMA);
        meta.addProperty("id", document.id());
        meta.addProperty("name", document.name());
        meta.addProperty("apiVersion", GeneratorLabApi.VERSION);
        meta.addProperty("capability", document.capability());
        meta.addProperty("entryClass", document.entryClass());
        meta.addProperty("documentHash", compiled.documentHash());
        meta.addProperty("bundleHash", bundleHash);
        meta.addProperty("runtime", "generatorlab-standalone-v1");
        meta.addProperty("minecraft", "26.3");
        meta.addProperty("fabricLoader", ">=0.19.5");
        meta.addProperty("exporter", "generatorlab-core");
        JsonObject hashes = new JsonObject();
        for (Map.Entry<String, String> entry : classHashes.entrySet()) {
            hashes.addProperty(entry.getKey(), entry.getValue());
        }
        meta.add("classHashes", hashes);

        if (outJar.toAbsolutePath().getParent() != null) {
            Files.createDirectories(outJar.toAbsolutePath().getParent());
        }
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(runtimeJar));
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(outJar))) {
            Set<String> written = new HashSet<>();
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (name.equals("fabric.mod.json")) {
                    JsonObject mod = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                            .getAsJsonObject();
                    mod.addProperty("name", "GeneratorLab: " + document.name());
                    String version = mod.get("version").getAsString();
                    mod.addProperty("version", version + "+" + compiled.documentHash().substring(0, 8));
                    writeEntry(out, "fabric.mod.json", GSON.toJson(mod).getBytes(StandardCharsets.UTF_8));
                    written.add("fabric.mod.json");
                    continue;
                }
                if (name.equals("generatorlab-export.json") || name.startsWith("META-INF/")
                        && (name.endsWith(".SF") || name.endsWith(".DSA") || name.endsWith(".RSA"))) {
                    continue;
                }
                if (name.startsWith("META-INF/jars/") && name.endsWith(".jar")) {
                    // Flatten our pure-Java API/core nested jars into the export jar so it is a
                    // single self-contained mod (Fabric dev runtimes do not load nested jars).
                    byte[] nested = in.readAllBytes();
                    try (ZipInputStream nestedIn = new ZipInputStream(new ByteArrayInputStream(nested))) {
                        ZipEntry nestedEntry;
                        while ((nestedEntry = nestedIn.getNextEntry()) != null) {
                            String nestedName = nestedEntry.getName();
                            if (nestedEntry.isDirectory() || nestedName.equals("META-INF/MANIFEST.MF")
                                    || nestedName.equals("fabric.mod.json")
                                    || nestedName.equals("module-info.class") || written.contains(nestedName)) {
                                continue;
                            }
                            writeEntry(out, nestedName, nestedIn.readAllBytes());
                            written.add(nestedName);
                        }
                    }
                    continue;
                }
                if (written.contains(name)) {
                    continue;
                }
                if (compiled.classFiles().containsKey(name.substring(0, Math.max(0, name.length() - 6))
                        .replace('/', '.')) && name.endsWith(".class")) {
                    continue;
                }
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                in.transferTo(buffer);
                writeEntry(out, name, buffer.toByteArray());
                written.add(name);
            }
            for (Map.Entry<String, byte[]> classEntry : compiled.classFiles().entrySet()) {
                writeEntry(out, classEntry.getKey().replace('.', '/') + ".class", classEntry.getValue());
            }
            writeEntry(out, "generatorlab-export.json", GSON.toJson(meta).getBytes(StandardCharsets.UTF_8));
            writeEntry(out, "generatorlab-export/generator.json",
                    (DocumentCodec.canonicalJson(document) + "\n").getBytes(StandardCharsets.UTF_8));
        }
        return meta;
    }

    private static void writeEntry(ZipOutputStream out, String name, byte[] bytes) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(bytes);
        out.closeEntry();
    }
}
