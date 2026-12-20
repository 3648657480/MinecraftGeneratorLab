package com.farlands.g1.worldgen.generatorlab;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Owns the frozen GeneratorLab bundle for the currently loaded world and
 * records the generator binding on first use.
 */
public final class GeneratorLabRuntime {
    public static final String BINDING_SCHEMA = "generatorlab.binding/1";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private static volatile LoadedGenerator active;

    private GeneratorLabRuntime() {
    }

    /**
     * Loads and verifies the world's frozen snapshot for the selected
     * {@code id@bundleHash}. The first use copies the immutable package from the
     * version-scoped library into {@code <world>/generatorlab/<id>/}; later
     * loads only use that snapshot. An existing binding must match the snapshot
     * exactly (id, document hash and bundle hash) and cannot switch generator
     * builds inside the same world.
     */
    public static synchronized LoadedGenerator activate(Path worldDir, String id, String bundleHash) {
        Path root = worldDir.resolve("generatorlab");
        Path bundleDir = root.resolve(id);
        Path bindingFile = root.resolve("bound.json");
        Binding bound = null;
        if (Files.isRegularFile(bindingFile)) {
            try {
                bound = GSON.fromJson(Files.readString(bindingFile, StandardCharsets.UTF_8), Binding.class);
            } catch (Exception e) {
                throw new GeneratorLabException("world generator binding is unreadable: " + bindingFile
                        + " (" + e.getMessage() + ")");
            }
            if (bound == null || !BINDING_SCHEMA.equals(bound.schema())) {
                throw new GeneratorLabException("world generator binding is invalid: " + bindingFile);
            }
            if (!id.equals(bound.id()) || !bundleHash.equals(bound.bundleHash())) {
                throw new GeneratorLabException("world is bound to a different generator build ("
                        + bound.id() + " document=" + bound.documentHash() + " bundle=" + bound.bundleHash()
                        + "); selected provider is " + id + " bundle=" + bundleHash
                        + ". Use a new world for a new generator build.");
            }
        }

        LoadedGenerator loaded;
        if (Files.isDirectory(bundleDir)) {
            loaded = GeneratorBundle.read(bundleDir);
            GeneratorLibrary.verify(id, bundleHash, loaded);
        } else if (bound != null) {
            loaded = GeneratorLibrary.snapshot(bound.id(), bound.bundleHash(), bundleDir);
        } else {
            loaded = GeneratorLibrary.snapshot(id, bundleHash, bundleDir);
        }

        Binding expected = new Binding(BINDING_SCHEMA, id, loaded.documentHash(), loaded.bundleHash());
        if (bound != null) {
            if (!expected.documentHash().equals(bound.documentHash())
                    || !expected.bundleHash().equals(bound.bundleHash())) {
                throw new GeneratorLabException("world generator snapshot does not match its binding: "
                        + bindingFile + " (bound=" + bound.documentHash() + "/" + bound.bundleHash()
                        + ", snapshot=" + loaded.documentHash() + "/" + loaded.bundleHash() + ")");
            }
        } else {
            try {
                Files.createDirectories(root);
                writeAtomic(bindingFile, GSON.toJson(expected) + "\n");
            } catch (IOException e) {
                throw new GeneratorLabException("cannot write world generator binding: " + e.getMessage(), e);
            }
        }
        active = loaded;
        return loaded;
    }

    private static void writeAtomic(Path target, String text) throws IOException {
        Path temp = target.resolveSibling(target.getFileName() + ".tmp-"
                + ProcessHandle.current().pid() + "-" + System.nanoTime());
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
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
