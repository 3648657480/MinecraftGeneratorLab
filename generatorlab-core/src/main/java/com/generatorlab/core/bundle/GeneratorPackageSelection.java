package com.generatorlab.core.bundle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Discovery uses the same id/hash directory grammar in both runtimes. */
public final class GeneratorPackageSelection {
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private GeneratorPackageSelection() {
    }

    public static List<Path> discover(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return List.of();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("invalid generator package root: " + root);
        }
        List<Path> packages = new ArrayList<>();
        try (Stream<Path> ids = Files.list(root)) {
            for (Path id : ids.filter(dir -> ID.matcher(dir.getFileName().toString()).matches())
                    .filter(dir -> Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                try (Stream<Path> hashes = Files.list(id)) {
                    hashes.filter(dir -> HASH.matcher(dir.getFileName().toString()).matches())
                            .filter(dir -> Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS))
                            .sorted().forEach(packages::add);
                }
            }
        }
        return List.copyOf(packages);
    }

    public static Optional<Path> select(List<Path> packages, String selection) {
        if (selection.isEmpty()) {
            if (packages.size() > 1) {
                throw new IllegalArgumentException("multiple generator packages; set generator=<id>@<bundleHash>");
            }
            return packages.stream().findFirst();
        }
        String[] parts = selection.split("@", -1);
        if (parts.length > 2 || !ID.matcher(parts[0]).matches()
                || (parts.length == 2 && !HASH.matcher(parts[1]).matches())) {
            throw new IllegalArgumentException("invalid generator selection: " + selection);
        }
        List<Path> matches = packages.stream().filter(candidate -> parts[0].equals(
                candidate.getParent().getFileName().toString())
                && (parts.length == 1 || parts[1].equals(candidate.getFileName().toString()))).toList();
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("generator selection '" + selection + "' not found");
        }
        if (matches.size() != 1) {
            throw new IllegalArgumentException("generator selection '" + selection
                    + "' matches more than one package; add @<bundleHash>");
        }
        return Optional.of(matches.getFirst());
    }
}
