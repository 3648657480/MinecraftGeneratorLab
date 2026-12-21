package com.generatorlab.core.compile;

import com.generatorlab.api.terrain.TerrainGenerator;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.terrain.TerrainDocument;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** Compiles/loads a terrain document against only generatorlab-api + terrain API. */
public final class JavaTerrainCompiler {
    private JavaTerrainCompiler() {
    }

    public static CompiledTerrainGenerator compile(TerrainDocument document) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new GeneratorLabException(
                    "Java compilation is unavailable: run core with a JDK (21 or newer)");
        }
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager standard = compiler.getStandardFileManager(
                diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
                JavaGeneratorCompiler.MemoryFileManager manager =
                        new JavaGeneratorCompiler.MemoryFileManager(standard)) {
            List<JavaFileObject> units = new ArrayList<>();
            for (Map.Entry<String, String> entry : document.sourceFiles().entrySet()) {
                units.add(new JavaGeneratorCompiler.SourceUnit(entry.getKey(), entry.getValue()));
            }
            List<String> options = List.of(
                    "--release", Integer.toString(JavaGeneratorCompiler.RELEASE),
                    "-classpath", JavaGeneratorCompiler.apiLocation(),
                    "-proc:none", "-implicit:none", "-g", "-encoding", "UTF-8", "-Xlint:none");
            JavaCompiler.CompilationTask task = compiler.getTask(null, manager, diagnostics, options, null, units);
            boolean ok;
            try {
                ok = Boolean.TRUE.equals(task.call());
            } catch (RuntimeException e) {
                throw new GeneratorLabException("javac failed to run: " + e, e);
            }
            if (!ok || JavaGeneratorCompiler.hasErrors(diagnostics)) {
                throw new GeneratorLabException(JavaGeneratorCompiler.formatDiagnostics(diagnostics));
            }
            Map<String, byte[]> classes = manager.captureClasses();
            if (!classes.containsKey(document.entryClass())) {
                throw new GeneratorLabException("terrain javac did not produce entry class '"
                        + document.entryClass() + "'");
            }
            return instantiate(document, classes);
        } catch (IOException e) {
            throw new GeneratorLabException("terrain javac failed: " + e.getMessage(), e);
        }
    }

    public static CompiledTerrainGenerator load(TerrainDocument document, Map<String, byte[]> classes) {
        if (!classes.containsKey(document.entryClass())) {
            throw new GeneratorLabException("compiled terrain classes do not contain entry class '"
                    + document.entryClass() + "'");
        }
        return instantiate(document, classes);
    }

    private static CompiledTerrainGenerator instantiate(TerrainDocument document, Map<String, byte[]> classes) {
        MemoryClassLoader loader = new MemoryClassLoader(classes, TerrainGenerator.class.getClassLoader());
        Class<?> raw;
        try {
            raw = loader.loadClass(document.entryClass());
        } catch (ClassNotFoundException | LinkageError e) {
            throw new GeneratorLabException("cannot load terrain entry class '" + document.entryClass()
                    + "': " + e, e);
        }
        if (!TerrainGenerator.class.isAssignableFrom(raw)) {
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' must implement com.generatorlab.api.terrain.TerrainGenerator");
        }
        if (raw.isInterface() || Modifier.isAbstract(raw.getModifiers())) {
            throw new GeneratorLabException("terrain entry class '" + document.entryClass()
                    + "' must be a concrete class");
        }
        if (!Modifier.isPublic(raw.getModifiers())) {
            throw new GeneratorLabException("terrain entry class '" + document.entryClass()
                    + "' must be public");
        }
        Constructor<?> constructor;
        try {
            constructor = raw.getDeclaredConstructor();
        } catch (NoSuchMethodException e) {
            throw new GeneratorLabException("terrain entry class '" + document.entryClass()
                    + "' must declare a public no-argument constructor");
        }
        if (!Modifier.isPublic(constructor.getModifiers())) {
            throw new GeneratorLabException("terrain entry constructor must be public");
        }
        TerrainGenerator generator;
        try {
            generator = (TerrainGenerator) constructor.newInstance();
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new GeneratorLabException("terrain entry constructor threw " + cause, cause);
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new GeneratorLabException("cannot instantiate terrain entry '" + document.entryClass()
                    + "': " + e, e);
        }
        Map<String, byte[]> copy = new LinkedHashMap<>(classes);
        return new CompiledTerrainGenerator(document, copy, loader, generator);
    }
}
