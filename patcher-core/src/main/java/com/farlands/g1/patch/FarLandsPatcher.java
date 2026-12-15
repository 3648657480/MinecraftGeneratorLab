package com.farlands.g1.patch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Applies all registered {@link ClassPatch}es to a Minecraft client jar.
 *
 * <p>This tool never contains or redistributes Minecraft code. It only reads
 * class bytes from a jar the user provides (their own copy of the game) and
 * rewrites them in place according to the patch set below.</p>
 */
public final class FarLandsPatcher {

    /**
     * Version, read from the jar manifest ({@code Implementation-Version}, set
     * from the repo-root {@code VERSION} at build time) so it is never
     * hardcoded here. Falls back to {@code "dev"} for exploded class dirs.
     */
    public static final String VERSION = resolveVersion();

    private static String resolveVersion() {
        Package pkg = FarLandsPatcher.class.getPackage();
        String v = pkg == null ? null : pkg.getImplementationVersion();
        return v == null || v.isBlank() ? "dev" : v;
    }

    /**
     * Patch-set revision. The dev jar processor caches the patched Minecraft
     * jar keyed on its spec; this constant is part of that key, so ANY change
     * to the patch set (not just the wide/continuity/epoch/unlock flags) must
     * bump it, otherwise dev runs silently reuse a stale patched jar.
     */
    public static final int PATCH_REVISION = 22;

    private final List<ClassPatch> patches = new ArrayList<>();
    /** Skip tally (patch -> classes whose patch threw) for version-port mismatch reports. */
    private final Map<String, Integer> skipCounts = new java.util.LinkedHashMap<>();
    /** Dedup for per-class SKIP log lines (first occurrence per patch + class). */
    private final java.util.Set<String> loggedSkips = new java.util.HashSet<>();

    public FarLandsPatcher register(ClassPatch patch) {
        patches.add(patch);
        return this;
    }

    public static FarLandsPatcher createDefault() {
        boolean wide = Boolean.getBoolean("farlands.wide");
        return createDefault(
            wide,
            Boolean.getBoolean("farlands.continuity"),
            unlockEnabled(),
            flag("farlands.wide2560", false),
            flag("farlands.sample_wide", wide));
    }

    /**
     * Absent property takes the default; an explicit {@code true}/{@code false}
     * overrides it.
     */
    public static boolean flag(String name, boolean defaultValue) {
        String v = System.getProperty(name);
        return v == null || v.isEmpty() ? defaultValue : Boolean.parseBoolean(v);
    }

    /**
     * Opt-in unlock gate. BOTH flags are required so the lab tool can never be
     * switched on by accident: {@code -Dfarlands.unlock=true}
     * {@code -Dfarlands.unlock.i_know_what_im_doing=true}（「我知道我在做什么」）。
     */
    public static boolean unlockEnabled() {
        return Boolean.getBoolean("farlands.unlock")
            && Boolean.getBoolean("farlands.unlock.i_know_what_im_doing");
    }

    /** Explicit-flag variant: lets build tooling key its cache on the flags. */
    public static FarLandsPatcher createDefault(boolean wide, boolean continuity, boolean unlock) {
        return createDefault(wide, continuity, unlock, flag("farlands.wide2560", false),
            flag("farlands.sample_wide", wide));
    }

    /** Explicit variant that includes the 2560-bit identity gate (P3). */
    public static FarLandsPatcher createDefault(boolean wide, boolean continuity, boolean unlock,
            boolean wide2560) {
        return createDefault(wide, continuity, unlock, wide2560,
            flag("farlands.sample_wide", wide));
    }

    /** Explicit variant including the P2 per-chunk-origin sampler gate. */
    public static FarLandsPatcher createDefault(boolean wide, boolean continuity, boolean unlock,
            boolean wide2560, boolean sampleWide) {
        FarLandsPatcher p = new FarLandsPatcher();
        // 路线图隔离：每条线一个开关，只有通过交界点验收才并入默认构建。
        //   A 稳定线（默认）: 仅稳定性修复 + 访问器
        //   B 容器宽化线: -Dfarlands.wide
        //   D 生成连续性线: -Dfarlands.continuity
        if (continuity && !wide) {
            throw new IllegalArgumentException("farlands.continuity 依赖 farlands.wide（B 线容器宽化）");
        }
        // P3: 2560-bit identity (WideSectionKey2560 / WideChunkPos). Opt-in and NOT
        // part of the default set: it replaces ChunkPos/SectionPos equals/hashCode
        // with wide identity, which can reorder hash-based iteration (worldgen
        // feature order), so it needs its own gate and its own oracle baseline.
        if (wide2560 && !wide) {
            throw new IllegalArgumentException("farlands.wide2560 依赖 farlands.wide（B 线容器宽化）");
        }
        // The moving-origin terrain worker publishes absolute coordinates here.
        // Samplers in a zero frame still see the original local coordinates.
        if (sampleWide && !wide) {
            throw new IllegalArgumentException("farlands.sample_wide 依赖 farlands.wide（B 线容器宽化）");
        }
        if (!flag("farlands.no_vec3i", false)) {
            p.register(new Vec3iPatch());
        }
        if (wide) {
            p.register(new Vec3iWidePatch());
            p.register(new BlockPosPatch());
            p.register(new BlockPosPackingPatch());
            p.register(new ChunkPosPatch());
            // Escape hatch for bisection: -Dfarlands.no_section_repack=true
            if (!flag("farlands.no_section_repack", false)) {
                p.register(new SectionPosPatch());
            }
            // Hard horizontal world bound (ChunkPos.isValid). Without this every
            // block read beyond ~33.55M blocks returns VOID_AIR, which breaks ray
            // tracing / interactions even though chunks render and collide.
            p.register(new WorldBoundsPatch());
            p.register(new BlockPosCodecPatch());
            p.register(new FarStructureSkipPatch());
            p.register(new HorizontalLimitPatch());
            if (wide2560) {
                // Identity layer runs AFTER the container widening: ChunkPosPatch
                // adds the long fields / (JJ) constructor these patches rely on.
                p.register(new ChunkPosWideIdentityPatch());
                p.register(new SectionPosWideIdentityPatch());
            }
        }
        if (continuity) {
            p.register(new AquiferContextPatch());
            p.register(new AquiferLatticePatch());
        }
        if (sampleWide) {
            p.register(new WideSamplerPatch());
        }
        p.register(new GradientNoiseFoldPatch());
        p.register(new GsuPatch());
        if (!flag("farlands.no_aabb", false)) {
            p.register(new AabbClipPatch());
        }
        if (!flag("farlands.no_collisions", false)) {
            p.register(new BlockCollisionsPatch());
        }
        // Disabled by default: its COMPUTE_FRAMES rewrite produced striped
        // missing chunk sections even at normal coordinates. Opt in only for
        // far-structure experiments with -Dfarlands.bbox_patch=true.
        if (flag("farlands.bbox_patch", false)) {
            p.register(new BoundingBoxPatch());
        }
        // 26.3: the client renderer/cache was rewritten and the client-side
        // patch group is not ported yet - default OFF (enable with
        // -Dfarlands.client_patches=true once the client side is ported).
        if (flag("farlands.client_patches", false)) {
            p.register(new ClientChunkCachePatch());
            p.register(new ClientChunkCacheStoragePatch());
            p.register(new ViewAreaPatch());
            p.register(new SectionOcclusionGraphPatch());
        }
        // F3 real-coordinate display: standalone client patch (rewrites only
        // DebugEntryPosition#display) that loads fine on 26.3 - kept outside
        // the unported client-render group.
        if (!flag("farlands.no_debugentry", false)) {
            p.register(new DebugEntryPositionPatch());
        }
        if (!flag("farlands.no_wgr", false)) {
            p.register(new WgrPatch());
        }
        if (unlock) {
            // UNLOCK: opt-in lab tool, never registered by default (see docs/UNLOCK-DESIGN.md)
            p.register(new OptionsUnlockPatch());
        }
        return p;
    }

    public List<ClassPatch> patches() {
        return Collections.unmodifiableList(patches);
    }

    public byte[] patchClass(String internalName, byte[] original) {
        // Temporary escape hatch for A/B testing: run with -Dfarlands.patch_none=true.
        if (Boolean.getBoolean("farlands.patch_none")) {
            return original;
        }
        byte[][] holder = new byte[1][];
        patchClassAndDescribe(internalName, original, holder);
        return holder[0];
    }

    /**
     * Patches a class and returns the name of the patch that changed it (null if unchanged).
     *
     * <p>Fault tolerance: a patch that throws — normally because its target
     * method/field does not exist on a different game version — is SKIPPED and
     * tallied instead of aborting the run, so a version port can be scanned for
     * its full mismatch list.</p>
     */
    public String patchClassAndDescribe(String internalName, byte[] original, byte[][] output) {
        byte[] current = original;
        String changedBy = null;
        for (ClassPatch patch : patches) {
            if (!patch.matches(internalName)) {
                continue;
            }
            byte[] out;
            try {
                out = patch.apply(current);
            } catch (Throwable t) {
                String who = patch.describe(internalName);
                skipCounts.merge(who, 1, Integer::sum);
                if (loggedSkips.add(who + " @ " + internalName)) {
                    System.out.println("[FarLands-G1][patch] SKIP " + who + " on " + internalName
                        + " (" + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : ": " + t.getMessage()) + ")");
                    System.out.flush();
                }
                continue;
            }
            if (out != current) {
                changedBy = patch.describe(internalName);
            }
            current = out;
        }
        output[0] = current;
        return changedBy;
    }

    /**
     * Reads {@code input} jar, applies patches, writes {@code output} jar.
     *
     * @return a report of how many classes were patched
     */
    public PatchReport patchJar(Path input, Path output) throws IOException {
        Map<String, Integer> counts = new HashMap<>();
        int patchedClasses = 0;
        int totalClasses = 0;

        if (input.toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize())) {
            throw new IOException("input and output must differ: " + input);
        }

        // Pre-flight: the input must be a complete, readable zip (central
        // directory / END record). A truncated or corrupt jar (e.g. a previous
        // interrupted patch) would otherwise be silently re-emitted as a small,
        // unusable jar - exactly the "produces only ~8 MB" trap.
        try (java.util.zip.ZipFile ignored = new java.util.zip.ZipFile(input.toFile())) {
            ignored.size();
        } catch (IOException e) {
            throw new IOException("Input jar is not a valid/complete zip (corrupt or truncated): "
                + input + " - restore it from your backup and retry.", e);
        }

        // Write to a sibling temp file, validate it, then move it into place.
        // An interrupted run (Ctrl-C, OOM, closed window) can then never leave a
        // half-written, unreadable jar where the launcher expects a valid one.
        Path tmp = output.resolveSibling(output.getFileName() + ".part");
        Files.deleteIfExists(tmp);
        try {
            // Read via ZipFile (central directory) rather than ZipInputStream:
            // the sequential reader can mis-handle data descriptors / skip
            // entries, leaving the output jar missing or corrupting resources
            // (e.g. lang files / textures). ZipFile is authoritative, and we
            // preserve each entry's compression method and directory entries.
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(input.toFile());
                 ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
                java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry entry = en.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory()) {
                        zos.putNextEntry(new ZipEntry(name)); // keep directory entries
                        zos.closeEntry();
                        continue;
                    }
                    if (isSignatureEntry(name)) {
                        continue; // drop jar signature files: modified bytes would fail digest checks
                    }
                    byte[] data;
                    try (java.io.InputStream is = zf.getInputStream(entry)) {
                        data = is.readAllBytes();
                    }
                    byte[] out = data;
                    if (name.endsWith(".class")) {
                        totalClasses++;
                        String internal = name.substring(0, name.length() - ".class".length());
                        byte[][] outHolder = new byte[1][];
                        String changedBy = patchClassAndDescribe(internal, data, outHolder);
                        out = outHolder[0];
                        if (changedBy != null) {
                            patchedClasses++;
                            counts.merge(changedBy, 1, Integer::sum);
                        }
                    }
                    ZipEntry ne = new ZipEntry(name);
                    ne.setMethod(entry.getMethod());
                    if (entry.getMethod() == ZipEntry.STORED) {
                        ne.setSize(out.length);
                        ne.setCompressedSize(out.length);
                        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                        crc.update(out);
                        ne.setCrc(crc.getValue());
                    }
                    zos.putNextEntry(ne);
                    zos.write(out);
                    zos.closeEntry();
                }
            }
            // Validate: the temp must be a readable zip with entries.
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(tmp.toFile())) {
                if (zf.size() == 0) {
                    throw new IOException("patched jar has no entries");
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        try {
            Files.move(tmp, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return new PatchReport(totalClasses, patchedClasses, counts, skipCounts);
    }

    private static boolean isSignatureEntry(String name) {
        if (!name.startsWith("META-INF/")) {
            return false;
        }
        String upper = name.toUpperCase(java.util.Locale.ROOT);
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC");
    }

    public record PatchReport(int totalClasses, int patchedClasses, Map<String, Integer> patchCounts,
                              Map<String, Integer> skipCounts) {
        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("Scanned ").append(totalClasses).append(" classes, patched ").append(patchedClasses).append(":\n");
            patchCounts.forEach((k, v) -> sb.append("  - ").append(k).append(": ").append(v).append('\n'));
            if (!skipCounts.isEmpty()) {
                sb.append("  SKIPPED (target missing / patch error):\n");
                skipCounts.forEach((k, v) -> sb.append("  ! ").append(k).append(": ").append(v).append('\n'));
            }
            return sb.toString();
        }
    }
}
