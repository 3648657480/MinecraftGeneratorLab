package com.generatorlab.core.compile;

import com.generatorlab.api.DensityGenerator;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Compiles a validated {@code kind: java} document against the GeneratorLab API
 * only, then instantiates its entry class.
 */
public final class JavaGeneratorCompiler {
    public static final int RELEASE = 21;

    private JavaGeneratorCompiler() {
    }

    public static CompiledGenerator compile(GeneratorDocument document) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new GeneratorLabException(
                    "Java compilation is unavailable: run the GeneratorLab core with a JDK (21 or newer)");
        }
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager standard = compiler.getStandardFileManager(
                diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
                MemoryFileManager manager = new MemoryFileManager(standard)) {
            List<JavaFileObject> units = new ArrayList<>();
            for (Map.Entry<String, String> entry : document.sourceFiles().entrySet()) {
                units.add(new SourceUnit(entry.getKey(), entry.getValue()));
            }
            List<String> options = List.of(
                    "--release", Integer.toString(RELEASE),
                    "-classpath", apiLocation(),
                    "-proc:none",
                    "-implicit:none",
                    "-g",
                    "-encoding", "UTF-8",
                    "-Xlint:none");
            JavaCompiler.CompilationTask task = compiler.getTask(
                    null, manager, diagnostics, options, null, units);
            boolean ok;
            try {
                ok = Boolean.TRUE.equals(task.call());
            } catch (RuntimeException e) {
                throw new GeneratorLabException("javac failed to run: " + e, e);
            }
            if (!ok || hasErrors(diagnostics)) {
                throw new GeneratorLabException(formatDiagnostics(diagnostics));
            }
            Map<String, byte[]> classes = manager.captureClasses();
            if (!classes.containsKey(document.entryClass())) {
                throw new GeneratorLabException("java compilation did not produce the entry class '"
                        + document.entryClass() + "'");
            }
            return instantiate(document, classes);
        } catch (IOException e) {
            throw new GeneratorLabException("java compilation failed: " + e.getMessage(), e);
        }
    }

    private static CompiledGenerator instantiate(GeneratorDocument document, Map<String, byte[]> classes) {
        MemoryClassLoader loader = new MemoryClassLoader(classes, DensityGenerator.class.getClassLoader());
        Class<?> raw;
        try {
            raw = loader.loadClass(document.entryClass());
        } catch (ClassNotFoundException | LinkageError e) {
            throw new GeneratorLabException("cannot load entry class '" + document.entryClass() + "': " + e, e);
        }
        if (!DensityGenerator.class.isAssignableFrom(raw)) {
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' must implement com.generatorlab.api.DensityGenerator");
        }
        if (raw.isInterface() || Modifier.isAbstract(raw.getModifiers())) {
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' must be a concrete class");
        }
        if (!Modifier.isPublic(raw.getModifiers())) {
            throw new GeneratorLabException("entry class '" + document.entryClass() + "' must be public");
        }
        Constructor<?> constructor;
        try {
            constructor = raw.getDeclaredConstructor();
        } catch (NoSuchMethodException e) {
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' must declare a public no-argument constructor");
        }
        if (!Modifier.isPublic(constructor.getModifiers())) {
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' constructor must be public");
        }
        DensityGenerator generator;
        try {
            generator = (DensityGenerator) constructor.newInstance();
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new GeneratorLabException("entry class '" + document.entryClass()
                    + "' constructor threw " + cause, cause);
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new GeneratorLabException("cannot instantiate entry class '" + document.entryClass()
                    + "': " + e, e);
        }
        return new CompiledGenerator(document, DocumentCodec.hash(document), classes, loader, generator);
    }

    /**
     * Instantiates a document from already compiled class bytes (used by the
     * frozen generator bundle reader). The classes still go through the same
     * interface, visibility and constructor checks as a fresh compilation.
     */
    public static CompiledGenerator load(GeneratorDocument document, Map<String, byte[]> classes) {
        if (!classes.containsKey(document.entryClass())) {
            throw new GeneratorLabException("compiled classes do not contain the entry class '"
                    + document.entryClass() + "'");
        }
        return instantiate(document, classes);
    }

    private static String apiLocation() {
        var source = DensityGenerator.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null) {
            throw new GeneratorLabException("cannot locate the generatorlab-api classes for javac");
        }
        try {
            return Path.of(source.getLocation().toURI()).toAbsolutePath().toString();
        } catch (Exception e) {
            throw new GeneratorLabException("cannot resolve generatorlab-api location: " + e, e);
        }
    }

    private static boolean hasErrors(DiagnosticCollector<JavaFileObject> diagnostics) {
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                return true;
            }
        }
        return false;
    }

    private static String formatDiagnostics(DiagnosticCollector<JavaFileObject> diagnostics) {
        StringBuilder out = new StringBuilder("java compilation failed");
        int errors = 0;
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() != Diagnostic.Kind.ERROR) {
                continue;
            }
            errors++;
            out.append('\n');
            if (diagnostic.getSource() != null) {
                out.append(diagnostic.getSource().getName()).append(':');
            }
            out.append(diagnostic.getLineNumber()).append(':').append(diagnostic.getColumnNumber())
                    .append(": ").append(diagnostic.getMessage(Locale.ROOT));
        }
        if (errors == 0) {
            out.append("\n(no error diagnostics were reported)");
        }
        return out.toString();
    }

    private static final class SourceUnit extends SimpleJavaFileObject {
        private final String path;
        private final String code;

        SourceUnit(String path, String code) {
            super(URI.create("string:///" + path), Kind.SOURCE);
            this.path = path;
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return code;
        }

        @Override
        public String getName() {
            return path;
        }
    }

    private static final class MemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager>
            implements AutoCloseable {
        private final Map<String, ByteArrayOutputStream> outputs = new LinkedHashMap<>();

        MemoryFileManager(StandardJavaFileManager standard) {
            super(standard);
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className,
                JavaFileObject.Kind kind, FileObject sibling) {
            if (kind != JavaFileObject.Kind.CLASS) {
                throw new IllegalArgumentException("unexpected output kind " + kind);
            }
            return new SimpleJavaFileObject(
                    URI.create("mem:///" + className.replace('.', '/') + ".class"), kind) {
                @Override
                public OutputStream openOutputStream() {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    outputs.put(className, bytes);
                    return bytes;
                }

                @Override
                public String getName() {
                    return className;
                }
            };
        }

        Map<String, byte[]> captureClasses() {
            Map<String, byte[]> result = new LinkedHashMap<>();
            for (Map.Entry<String, ByteArrayOutputStream> entry : outputs.entrySet()) {
                result.put(entry.getKey(), entry.getValue().toByteArray());
            }
            return result;
        }
    }
}
