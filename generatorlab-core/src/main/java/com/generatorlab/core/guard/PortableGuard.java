package com.generatorlab.core.guard;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.doc.GeneratorDocument;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort static screen for the portable export contract.
 *
 * <p>This is a convenience lint, <b>not a sandbox</b>. It rejects obvious
 * non-portable APIs (IO, network, reflection, process/thread, clocks, random,
 * System/Runtime). Deliberately obfuscated code can still bypass it.</p>
 */
public final class PortableGuard {
    private static final List<Rule> RULES = List.of(
            new Rule("System", Pattern.compile("\\bSystem\\s*\\.")),
            new Rule("Runtime", Pattern.compile("\\bRuntime\\s*\\.")),
            new Rule("ProcessBuilder", Pattern.compile("\\bProcessBuilder\\b")),
            new Rule("Thread", Pattern.compile("\\bThread\\b")),
            new Rule("ClassLoader", Pattern.compile("\\bClassLoader\\b")),
            new Rule("Class.forName", Pattern.compile("\\bClass\\s*\\.\\s*forName\\b")),
            new Rule("getClass()", Pattern.compile("\\bgetClass\\s*\\(")),
            new Rule("java.io", Pattern.compile("\\bjava\\s*\\.\\s*io\\b")),
            new Rule("java.nio", Pattern.compile("\\bjava\\s*\\.\\s*nio\\b")),
            new Rule("java.net", Pattern.compile("\\bjava\\s*\\.\\s*net\\b")),
            new Rule("java.lang.reflect", Pattern.compile("\\bjava\\s*\\.\\s*lang\\s*\\.\\s*reflect\\b")),
            new Rule("java.lang.invoke", Pattern.compile("\\bjava\\s*\\.\\s*lang\\s*\\.\\s*invoke\\b")),
            new Rule("java.lang.management", Pattern.compile("\\bjava\\s*\\.\\s*lang\\s*\\.\\s*management\\b")),
            new Rule("java.time", Pattern.compile("\\bjava\\s*\\.\\s*time\\b")),
            new Rule("java.util.Random", Pattern.compile("\\bjava\\s*\\.\\s*util\\s*\\.\\s*Random\\b")),
            new Rule("Math.random", Pattern.compile("\\bMath\\s*\\.\\s*random\\s*\\(")),
            new Rule("Unsafe", Pattern.compile("\\bUnsafe\\b")),
            new Rule("javax.script", Pattern.compile("\\bjavax\\s*\\.\\s*script\\b")),
            new Rule("javax.tools", Pattern.compile("\\bjavax\\s*\\.\\s*tools\\b")));

    private record Rule(String name, Pattern pattern) {
    }

    private PortableGuard() {
    }

    public static List<String> violations(GeneratorDocument document) {
        List<String> found = new ArrayList<>();
        for (var entry : document.sourceFiles().entrySet()) {
            String code = stripCommentsAndLiterals(entry.getValue());
            for (Rule rule : RULES) {
                Matcher matcher = rule.pattern().matcher(code);
                if (matcher.find()) {
                    found.add(entry.getKey() + ": non-portable API '" + rule.name() + "'");
                }
            }
        }
        return found;
    }

    public static void requirePortable(GeneratorDocument document) {
        List<String> found = violations(document);
        if (!found.isEmpty()) {
            throw new GeneratorLabException("portable check failed:\n" + String.join("\n", found)
                    + "\nThis is a lint, not a sandbox.");
        }
    }

    private static String stripCommentsAndLiterals(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            char next = i + 1 < n ? source.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                while (i < n && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && next == '*') {
                i += 2;
                while (i + 1 < n && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(n, i + 2);
            } else if (c == '"' || c == '\'') {
                char quote = c;
                i++;
                while (i < n) {
                    char ch = source.charAt(i++);
                    if (ch == '\\' && i < n) {
                        i++;
                    } else if (ch == quote) {
                        break;
                    }
                }
                out.append(' ');
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
