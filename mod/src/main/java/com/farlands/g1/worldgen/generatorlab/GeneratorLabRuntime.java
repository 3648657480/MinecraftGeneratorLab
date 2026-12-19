package com.farlands.g1.worldgen.generatorlab;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Owns the frozen GeneratorLab bundle for the currently loaded world and
 * records the generator binding on first use.
 */
public final class GeneratorLabRuntime {
    public static final String BINDING_SCHEMA = "generatorlab.binding/1";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private static volatile LoadedGenerator active;

    private GeneratorLabRuntime() {
    }

    /**
     * Loads and verifies {@code <world>/generatorlab/<id>/}. If this world has
     * no binding yet it is created; an existing binding must match the bundle
     * exactly (id, document hash and bundle hash).
     */
    public static synchronized LoadedGenerator activate(Path worldDir, String id) {
        if (!ID.matcher(id).matches()) {
            throw new GeneratorLabException("invalid generator id '" + id
                    + "' (must match [a-z][a-z0-9_]{1,31})");
        }
        Path root = worldDir.resolve("generatorlab");
        Path bundleDir = root.resolve(id);
        LoadedGenerator loaded = GeneratorBundle.read(bundleDir);
        if (!id.equals(loaded.document().id())) {
            throw new GeneratorLabException("bundle directory '" + id + "' contains generator '"
                    + loaded.document().id() + "'");
        }
        Path bindingFile = root.resolve("bound.json");
        Binding expected = new Binding(BINDING_SCHEMA, id, loaded.documentHash(), loaded.bundleHash());
        if (Files.isRegularFile(bindingFile)) {
            Binding bound;
            try {
                bound = GSON.fromJson(Files.readString(bindingFile, StandardCharsets.UTF_8), Binding.class);
            } catch (Exception e) {
                throw new GeneratorLabException("world generator binding is unreadable: " + bindingFile
                        + " (" + e.getMessage() + ")");
            }
            if (bound == null || !BINDING_SCHEMA.equals(bound.schema()) || !id.equals(bound.id())
                    || !loaded.documentHash().equals(bound.documentHash())
                    || !loaded.bundleHash().equals(bound.bundleHash())) {
                throw new GeneratorLabException("world is bound to a different generator build ("
                        + (bound == null ? "null" : bound.id() + " document=" + bound.documentHash()
                                + " bundle=" + bound.bundleHash())
                        + "); installed bundle is " + id + " document=" + loaded.documentHash()
                        + " bundle=" + loaded.bundleHash() + ". Use a new world for a new generator build.");
            }
        } else {
            try {
                Files.createDirectories(root);
                Files.writeString(bindingFile, GSON.toJson(expected) + "\n", StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new GeneratorLabException("cannot write world generator binding: " + e.getMessage(), e);
            }
        }
        active = loaded;
        return loaded;
    }

    public static synchronized void clear() {
        active = null;
    }

    public static LoadedGenerator active() {
        return active;
    }

    public static boolean isActive() {
        return active != null;
    }

    private record Binding(String schema, String id, String documentHash, String bundleHash) {
    }
}
