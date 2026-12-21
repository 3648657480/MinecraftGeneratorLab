# GeneratorLab Terrain Pack v1 — 长计划与已确认边界

状态（2026-12-21）：**M0、M1 已关闭；M2 剩余 paused；M4 编辑器切片进行中**
（TerrainPackBuilder/terrain-pack-build + Terrain tab/真实 2D 预览/构建到版本库已做；
ZIP/源文件重开待做；详情见 STATUS GL3.10 与 TASK）。
规划基准 `generatorlab` 分支 HEAD `9c9f7cb`，MC 26.3 + Fabric Loader 0.19.5。下文的英文部分是
GPT/Codex 在用户确认以下边界后产出的执行计划；
记录在 build（未提交）的原始版本是 `build/generatorlab/v3/codex-terrain-long-plan.md`。

用户确认的决策（约束本工作流，改边界前需再确认）：

1. 第一版用现有 Java 源码编辑器写方块级 `TerrainGenerator`；参数化模板可少量提供。
   不做可视化方块节点图；导出包必须带可重新编辑的源码/配置。
2. 地形包在 manifest 中声明原版 worldgen 开关；用户自定义地形时默认全部关闭，开启需显式确认
   并记录到包/世界元数据。
3. H1 只要求普通主世界坐标；FarLands 宽坐标、移动 frame、自定义 Y 窗口不属于 v1。
4. 允许可选生成器安全出生点（或等价契约），需要覆盖跨区块/校验/失败诊断。
5. v1 预览为方块层 X-Y、X-Z 切片加俯视布局，固定种子可重采样；3D 体素预览以后做。
6. v1 支持普通方块/常见 block state、每区块纯函数确定性生成、坐标数学的跨区块布局；
   block entity、结构模板、自定义方块/生物/资源、biome/surface rule/feature 均以后做。
7. Backrooms 只是能力例子，**不发行** Backrooms 内容/模板；测试只用 build 下的合成 fixture。
8. 地形包库在 `<versionDir>/generatorlab/terrains/<id>/<hash>/`：manifest、可编辑源码/编译类、
   内嵌 `datapack/`、README；H1 世界创建和 Runtime 枚举选择；世界绑定 `id@hash` 并快照。
9. 地形包端到端替换主世界（不新增维度、不 `/execute in`）；下界/末地保持原版，不改配方/资源/
   实体玩法；一个世界一个地形包；只影响新建世界，旧世界不迁移。

规划时仍保留的技术验证项见 M0（内嵌数据包如何只作用于主世界、主世界方块写入钩子的准确阶段/
排序、H1/Runtime 共享语义、H1 零 frame、出生点、光照、快照恢复）。这些是 spike 门，不是
已实现能力。

---

以下为长计划正文（英文）。

# GeneratorLab terrain packs v1

## Resume here

Updated after M0: M0 closed (Runtime + H1 zero-frame pre-registry embedded datapack + buildTerrain block hook probes; evidence in STATUS GL3.10 / build/generatorlab/v3/terrain/M0). Next: M1 — minimal shared TerrainGenerator API/compiler/buffer/CLI and Runtime vertical slice. Planning baseline was generatorlab at 9c9f7cb, MC 26.3, Fabric Loader 0.19.5. GL3.01–03 are closed custom-dimension work. After each round update this pointer with the last verified gate, commit, evidence path and next experiment. STATUS remains the sole status ledger.

## Definition of done

Author Java terrain in the existing editor, preview and deterministically reseed, export/import an editable ZIP, select its exact hash for a new H1 or Runtime world, land safely and reopen both the pack and world. With all switches off, the same seed and pack yield identical canonical block-state volumes in core, H1 and Runtime, including air and signed chunk seams. Reopening after library removal can generate additional chunks using the snapshot. Nether and End remain vanilla. Existing vanilla, density and custom-dimension worlds continue on their established paths. Invalid bindings fail before generation.

Scope is one overworld pack, one supported Minecraft version, standard overworld height (−64 inclusive through 320 exclusive, verify at bind), ordinary int chunk coordinates and zero H1 frame. Cross-chunk layouts are computed from coordinates. Later work includes H1 wide/moving-frame/Y generation, multi-dimension, graph authoring, 3D preview, density overlays/fallback, block entities, structure templates, custom biomes/surface rules/features, blocks/resources/entities and modpack behavior. Keep WorldProfile v1 on its existing custom-dimension path. A preserve-vanilla-base switch is excluded because v1 has a single base block writer.

## Integration anchors

GL3.01 verified a new dimension and data format 121. GL3.02 hooked its final_density. GL3.03 built UI and world installation. editor/src/world.ts reads the target jar and builds dimension resources. world-install.ts requires an existing level.dat and merges dimensions.json. Reuse version/path checks and publication patterns for terrain, with a separate profile and early bootstrap.

GeneratorBundle and JavaGeneratorCompiler currently verify/load a density document and DensityGenerator. Add typed terrain entry points and reuse compiler machinery, class verification and GeneratorPackageSelection ID/hash addressing where equivalent. Keep legacy file schemas, fingerprints and selection. Runtime StandaloneServerMixin binds at createLevels HEAD. StandaloneChunkMapMixin and StandaloneNoiseGeneratorMixin change RandomState and density queries. H1 selection/binding lives in CreateWorldScreenMixin, MinecraftServerConfigMixin, FarConfig, GeneratorLibrary and GeneratorLabRuntime. Trace ChunkMapCwgNoiseMixin, Pre118ChunkStatusMixin and NoiseBasedChunkGeneratorWideOriginMixin for competing injections.

## Pack and Java contract

Install at <versionDir>/generatorlab/terrains/<id>/<hash>/ using the existing validated version root and applicable host overrides. ZIP root is the same layout, with terrain.json, source/<binary-name as path>.java, classes/<binary-name as path>.class, datapack/pack.mcmeta, datapack/data/... and README.md. Require full hash for activation, abbreviate only for display. No dependency jars. Terrain API is separately versioned, with same API/core artifacts on both hosts. Declare supported Minecraft, loader and minimum host capability in metadata, and test old runtimes reject activation or lack the selector. Game toolchains use Java 25; API/core compile with release 21. Certify the actual Java author compiler build and release profile.

    {
      "schema": "generatorlab.terrain/1", "kind": "terrain",
      "id": "example_terrain", "name": "Example terrain",
      "minecraft": "26.3", "dataPackFormat": 121, "terrainApi": 1,
      "compilerProfile": "gl-terrain-javac-1",
      "entryClass": "example.Terrain", "target": "minecraft:overworld",
      "switches": {"carvers": false, "features": false, "structures": false, "mobs": false},
      "confirmedSwitches": [],
      "files": {"source/example/Terrain.java": "<sha256 of exact bytes>"},
      "hash": "<sha256 of canonical manifest excluding hash>"
    }

The files map shown is partial. Require the complete allowlisted tree and hash every member except terrain.json. Fix UTF-8 canonical JSON escaping, key ordering and integer encoding with cross-language golden vectors. Reject duplicate keys, unknown fields, path aliases, extra files and case-fold collisions. Ignore ZIP timestamps for identity. Export compiles editable source using the pinned compiler build with fixed options/classpath, stable file names and annotation processing disabled. Import recompiles and compares the complete class byte map before publishing. Require identical output from two independent working directories. A mismatch or unsupported compiler profile fails with a diagnostic. Runtime verifies hashes, compatibility and class/entry type, and loads verified classes using a JRE. Locally approve executable Java per hash before activation or preview. Display source for inspection. Hashes establish identity. Java runs with process privileges, and a constrained classpath does not provide a sandbox. Compile/preview in disposable workers with deadlines. Listing and ZIP inspection never execute classes.

    public interface TerrainGenerator {
        void generate(TerrainChunk input, TerrainWriter output);
        default Optional<SpawnPoint> spawn(TerrainWorld world) { return Optional.empty(); }
    }
    // TerrainChunk: long seed; int chunkX, chunkZ, minY, maxYExclusive
    // TerrainWorld: long seed; int minY, maxYExclusive
    // TerrainWriter: void setBlock(int localX, int y, int localZ, String state)
    // SpawnPoint: int x, y, z (feet block, centered horizontally)

Fresh instance per invocation. Pure seed/coordinate math, with no IO, neighbors, time, ambient RNG, static mutable state, threads or external libraries. Air by default, last write wins. Local X/Z 0..15, absolute Y in range. Use floorDiv/floorMod for negatives and checked 16L * chunk + local. Enforce ordinary border, generation margins and zero H1 frame before writes. Reject incompatible unlock/window settings and gate any late unsupported frame transition. Use a bounded shared core chunk buffer and normalized palette, validate everything before MC commit. Log diagnostics by hash, chunk and stage.

Accept vanilla resource IDs and explicit properties such as minecraft:oak_log[axis=x]. Reject duplicate/unknown properties, unknown values, tags, NBT, block entities and host-added IDs. Resolve omitted properties through vanilla defaults and output all properties in stable order. Dump the 26.3 registry at build time for core/editor, with defaults, legal complete states and block-entity eligibility. Compare against both live hosts at acceptance and fail on incompatible registry. Use this same normalizer and column query in preview and both adapters.

## Overworld bootstrap and ownership

M0 must prove controlled pre-registry loading. Prefer a generated datapack overriding data/minecraft/worldgen/noise_settings/overworld.json from reviewed 26.3 bases, first with a harmless observable registry sentinel. Keep normal preset, dimension type and biome source. Confirm the enabled pack ID/order and resolved settings before createLevels. Validate that Nether and End use independent stock entries. If the existing key is shared or precedence is unsafe, test overriding the normal preset to reference a private noise key only for its existing overworld slot. If disk discovery is late, try a scoped PackRepository source before codec decode serving snapshot bytes. Require settled restart behavior and protection against other packs overriding protected entries. Restrict payload to exact generated paths and certified recipe bytes. If controlled embedded loading fails, stop at M0.

Prefer replacing overworld noise fill at its actual chunk-status boundary, retaining vanilla generator type and completion semantics. Inspect mapped 26.3 signatures, executor/future and ordering. Use checked MC chunk/section writes, populate heightmaps and fluid/postprocessing bookkeeping required by the measured path, and retain normal lighting. Disable surface rules and aquifers/base noise unconditionally. Trace stages for starts/references/placement, carvers, features and initial mobs and audit retrogen/blending. Redirect getBaseHeight/getBaseColumn and related placement/spawn queries to shared generated columns where required. Scope to a verified world and its overworld generator instance. If this breaks across too many incompatible paths, test a registered ChunkGenerator codec for the existing overworld slot and prove save reload and vanilla-stage delegation before choosing it. Reject late overwrite because earlier stages may already have observed vanilla blocks.

## Selection and pinned storage

Add H1 Terrain Pack selection alongside existing FarLands noise and Runtime selection on its create-world path. Both dedicated hosts accept explicit terrain=<id>@<hash> via their respective config. No single-pack automatic terrain activation. Reject simultaneous explicit density/terrain at creation, incompatible presets and duplicate providers. Default retains existing selections, including lab:<id>@<hash>. Scope integrated choice to the creation transaction and discard it on cancel. Dedicated preflight must hold world storage lock. New means a current authorized creation transaction or a locked unused root with no level/backup, region/entity/POI/dimension history or prior binding. A journal distinguishes a retry from old data. A bound world wins over later config and logs conflicts. Existing saves keep their provider. No migration.

H1 uses generatorlab/terrain/snapshot/ and generatorlab/bound.json. Runtime uses generatorlab-export/terrain/snapshot/ and generatorlab-export/binding.json. Add typed terrain marker and keep untyped legacy parsing. Record exact hash, ID, host, target/API, switches and confirmations, managed pack ID/digest and initial spawn. For disk loading publish datapacks/generatorlab-terrain-<full hash>/ from the snapshot. Check saved enabled-set/precedence on reopen. The alternative repository source has equivalent identity and precedence requirements. Missing managed copy can be reconstructed from exact verified snapshot bytes before registry load. A modified copy fails and requires explicit repair.

Stage under the target filesystem, publish a journal before renaming snapshot and managed pack, write marker last, and verify loaded registries before allowing generation. Roll back only transaction-owned output before generation, and resume an interrupted publication against the same identity after revalidation. Restore missing snapshot only from exact marked identity. Restore missing marker only from unique validated snapshot and corroborating managed pack/world metadata. Refuse ambiguous or tampered state. Manage OS and process locks with consistent lock ordering, no links/reparse points or traversal, no-overwrite atomic renames, staging hidden from discovery and quarantine rename for library delete. Validate real ancestors and case aliases. Fail cleanly on unsupported filesystem semantics.

## Switches, safe spawn and preview

All switches default OFF. Carvers cut authored blocks, features place vanilla biome features, structures enable starts/references/placement together, and mobs enables initial worldgen population only. Gameplay spawning remains vanilla. Prove independent feature and structure placement gates even if they share a stage. Enable a switch via a specific off→on confirmation, remove it on disable, and require exact agreement between true switches and confirmedSwitches. On import show recorded choices and require local approval for the hash and enabled stages before activation. Dedicated approval records the exact choice and enabled set. Persist both in world metadata, with no reopening prompt or mutation for a pinned save. If independent behavior cannot be demonstrated, reopen the exact supported switch set.

Use explicit generator spawn when present. Otherwise scan a deterministic bounded radius of 32 blocks around origin, in distance/coordinate order, choosing a topmost safe candidate. Validate on final generated and lit chunks after enabled stages, with solid safe support, two clear blocks, collision/fluid/hazard and adjacent landing checks over borders. Bound tickets to the validation neighborhood and release them. Invalid explicit spawn or exhausted search fails creation with diagnosis. Hook verified initial spawn point, account for vanilla randomization of actual first placement, and verify a real client landing. Gate on safe scheduling with no self-dependent chunk future. Save resolved spawn and retain normal subsequent gameplay behavior.

Editor worker runs identical classes and buffer/normalizer without Minecraft. Provide X–Y at fixed Z, X–Z at fixed Y and top-down highest non-air colored state with Y, hover state and axes. Show pre-decoration preview status for enabled vanilla writers. Transport long seed as a checked decimal string, support explicit and deterministic repeated reseeds. Cancel obsolete requests, ignore stale results and bound caches. Start with 64 chunks/256×256 cells and 5 s worker deadline after compile/launch, tuned against measurements. Reopen restores editable source, profile, switch confirmations and identity. An edit exports a distinct hash.

## Execution rounds

Use build/generatorlab/v3/terrain/Mn/ for numbered experiments, synthetic fixtures and evidence. Before each milestone write TASK checkboxes, acceptance expectations and setup. Log shared state before modification (HEAD, rig path, effective JVM/settings, patch/build identity, with secrets redacted). Fix seed 1729, signed chunks (0,0), (−1,0), (0,−1), (−1,−1), (1,0) and the same height interval. Use fresh worlds and one experimental variable per round. Instrument after two failed theories. Build successfully before deployment and verify the running code/version/flush. Record observed results against expectations. Pause with an explicit boundary/restart condition and record blockers in TASK while completing independent items. Close only with verified evidence. Commit usable code and STATUS/TASK together per gate, or ledger-only for disposable probes. Push each closed gate when the user-controlled proxy is on, record pending pushes otherwise. Use the repo proxy check and wrapper for any later external Codex use.

### M0 — Prove overworld datapack and block hook on 26.3 (medium, highest uncertainty)

- Scope/files. Instrument disposable runtime/clean rigs and the identity-patched H1 rig with a temporary hook under build. Inspect mapped pack discovery, WorldLoader, LevelStem/preset resolution, createLevels, noise fill/column queries, statuses, spawn and lighting. Trace the existing host integration sites named above and capture exact mapped signatures, mixin ordering and dedicated/integrated creation timing. Preserve and restore shared rig state. Label this a probe.
- Experiments. 00 vanilla baseline. 01 embedded override only, expecting an overworld registry sentinel, stock Nether/End settings and no additional level. 02 same override plus block writer, expecting the authored floor and markers on both sides of −1/0/15/16 plus native fill suppression. 03 onward independently gate each residual vanilla writer while keeping prior successful changes fixed. Sample stage entry and post-stage volumes, height queries and block/sky light. Verify normal and dedicated startup deadlines. Repeat the winning sequence on H1 at zero frame with its own baseline. Trace or probe integrated world creation before registry load. For failures measure dispatch and resource provenance before revising hooks.
- Gate. RCON in default overworld context reaches sentinel blocks and generated regions in normal world/region. Saved full volume equals synthetic fixture with air, no unwritten vanilla blocks, expected height/light, no extra level, unchanged Nether/End samples and matching fresh/restart loaded pack. Prove known pre-decode selection and viable spawn interception on both hosts. Evidence includes logs, volume/diff, enabled pack list and resolved registries. If alternate datapack routes fail, stop before M1.
- Pause/restart. Restore rig config and remove temporary deployable probe. Keep trace/fixture/logs under build. Restart from the last passing numbered trial once the failing registry or hook stage is identified. Commit docs(generatorlab): record 26.3 terrain takeover spike.

### M1 — Minimal Runtime vertical slice (medium)

- Files/scope. Add terrain types in generatorlab-api/.../api/, terrain codec/compiler/buffer/CLI and core tests in generatorlab-core, and the selected standalone adapter/mixins/resources. Generate the declared editable bundle and default-off synthetic fixture. Bootstrap only an explicitly pre-staged disposable world through M0’s route. Keep activation developer-only.
- Gate. Compile → package → verify → boot → generate → save → reload. Full signed-seam volume comparison with CLI, height/light checks and repeat in reverse chunk order/concurrency. Core rejects unsupported API/entry, invalid state and out-of-range writes before commit. Record compiler reproducibility, registry equivalence and legacy smoke.
- Pause/restart. Preserve the fixture identity and prohibit player activation. Resume when the pinned compiler and pre-staged server can both reproduce the baseline. Commit feat(generatorlab): add terrain bundle and shared chunk execution.

### M2 — Runtime creation selection and binding (medium)

- Files/scope. StandaloneGeneratorRuntime.java, StandaloneServerMixin.java, early integrated/dedicated bootstrap hooks and resources, and core world binding support. Wire explicit hash picker/config, snapshot and managed pack publication before registry loading.
- Gate. Real dedicated and integrated new-world creation select between two hashes of one ID. Markers, effective registries and content match after restart. Cancel selection and retry, reject bad hashes and incompatible presets, ignore selection on old worlds and confirm vanilla/density default paths. Keep experimental activation gated.
- Pause/restart. Preserve passing Runtime fixture/config and leave legacy paths available. Resume once early selection tests can run on both entry points. Commit feat(runtime): bind terrain packs before world creation.

### M3 — H1 creation, adapter and parity (medium to large)

- Files/scope. CreateWorldScreenMixin.java, FarConfig.java, MinecraftServerConfigMixin.java, GeneratorLibrary.java, GeneratorLabRuntime.java and targeted mixins/resources. Reuse same buffer and state/commit semantics. Prove no duplicate Runtime injection with H1, and use matching wide+continuity patched jar and mod.
- Gate. Real integrated choice and dedicated config, same hash/seed volumes and evidence as Runtime, including seams, height/light and signed coords. Existing H1 built-ins and density baseline pass. Reject nonzero/moving frame, unlock/custom-Y, conflicting providers and invalid presets. Check real version-root discovery.
- Pause/restart. H1 activation stays experimental. Resume with verified matching patched jar and launcher profile. Commit feat(h1): select and generate pinned overworld terrain packs.

### M4 — Authoring, preview and ZIP round trip (large)

- Files/scope. editor/src/main.ts, preload.ts, core.ts, renderer/app.ts and matching view/styles, new terrain.ts and terrain-install.ts, version-path/publish helpers and Node tests. Author/reopen through source editor, three block-level views, preview worker, deterministic seed controls, ZIP export/import and manager for both host families.
- Gate. Electron smoke captures all three views, repeat/reseed equality/change as appropriate, cancellation, compile error then fix, ZIP→install→reopen→edit→new hash with old version retained. Node validates layout, roots, rollback and worker errors. Host reuse of exported hash produces full expected volumes and sampled slice parity.
- Pause/restart. Record the last passing CLI or IPC step and preserve build fixture. Resume with pinned compiler and Electron smoke available. Commit feat(editor): author preview and exchange terrain packs.

### M5a — Safe initial spawn on both hosts (medium)

- Files/scope. Core spawn contract/helper, both early spawn hooks, binding metadata and editor error presentation. Implement bounded post-generation validation plus deterministic fallback.
- Gate. Valid explicit spawn across a signed chunk border, invalid explicit rejection, deterministic fallback and void failure. Assert checked neighboring positions, actual client landing, restart coordinates, released tickets and clean recovery after failed creation. Use full staged output in tests once M5b enables stages.
- Pause/restart. Experimental activation stays gated. Resume with the failing placement or dependency traced and a viable safe scheduling point. Commit feat(generatorlab): verify safe terrain spawn.

### M5b — Confirmed vanilla stages (medium)

- Files/scope. Both adapter stage gates, core manifest/binding rules and editor confirmations with creation summary.
- Gate. Use separate same-seed worlds for each independent switch, and a combined confirmed world. Counters and placement evidence show each enabled stage at coordinates known to exercise it, all-off volume is exact and other gates remain disabled. Test forgery/missing extra confirmations, deactivation, local import approval, frozen restart choices, spawn after enabled stages and preview labeling. Resolve any coupled switch behavior before closure.
- Pause/restart. Keep unverified switches unavailable and activation experimental. Resume with dispatch/counter traces or revised schema approval. Commit feat(generatorlab): require confirmation for vanilla terrain stages.

### M6 — Recovery and release hardening (large)

- Files/scope. Core transactions/ZIP validation, both bootstrap and binding adapters, editor manager, TASK/STATUS, config and player-facing docs. Split into complete recovery and release gates if needed.
- Gate. Freeze A, install B, quarantine A, reopen A and generate new chunks, select B in new world. On each host test marker recovery, exact snapshot restore, missing/modified managed pack, precedence/reload, failure after each publish step, stale journal and locks. Reject tampered source/class/tree/state, incompatible MC/API/runtime, traversal, links/reparse points, archive/decompression limits and case aliases with external sentinel unchanged. Exercise two concurrent manager operations and a world lock. Verify no migration and run performance/legacy matrix below. Remove experimental guard only after every promised path passes.
- Pause/restart. Keep terrain pre-release if any guard, recovery or parity check fails. Resume from numbered failure with both hosts available. Commit fix(generatorlab): harden terrain pack publication and recovery, then docs(generatorlab): close terrain pack v1 acceptance if release documentation is a separate usable gate.

## Test and performance matrix

- Java: ./gradlew.bat :generatorlab-api:build :generatorlab-core:test :generatorlab-standalone:build :mod:build. Core equivalence, compiler diagnostics, normalization, ordering, atomic commit boundary and invalid inputs. Editor: npm test, npm run build, npm run smoke from editor/. Include Node import/manager and Electron IPC/visual evidence. Keep synthetic packages/worlds only in build, including test-generated fixtures.
- Headless: clean and H1 disposable rig instances, local RCON with distinct ports and worlds. Verify running jar hash/metadata and hook marker before forceload. RCON execute-if-block and actual player coordinates, save-all flush and clean stop. Dump saved region states in canonical coordinate order including air, then hash and report first differing coordinate and state. Capture sky/block light, heightmaps and stage status. Compare both hosts to core on default-off cases. Compare Nether/End to their own vanilla controls and run existing GL3 custom-dimension, old density marker, one/multiple density packs and H1 noise/wide regression checks on separate worlds. Record exact rig coordinate and Fabric metadata separately.
- Budget: record warmed p50/p95/max, peak heap and watchdog margin in fixed 64-chunk runs, with generation, palette resolution, commit, lighting and flush timed separately. Default fixture targets p95 ≤100 ms for generate/validate/commit and 64 chunks lit ≤30 s on the recorded acceptance machine, preview warm p95 ≤2 s. Start with a 98,304-cell volume and at most four writes per cell equivalent, 8 MiB per source/class member, 32 MiB unpacked and 512 entries. Test a dense stress fixture with production watchdog enabled, bound caches/allocations, and record baseline before revising budgets. Preview workers time out independently. An arbitrary non-returning trusted Java generator remains a process/watchdog failure mode. Never publish an unvalidated partial buffer.
- Artifacts: expected/observed inputs, invocations, hashes, build/loader markers, logs, first-difference samples, stats and exit codes. Claims apply to named versions, seeds, coordinates and stage settings.

## Risks and sequencing

| Risk | Mitigation and decision |
|---|---|
| Early datapack load or competing provider | M0 must prove pre-decode selection and precedence on both rigs. Stop if controlled embedded loading cannot be established. |
| Shared vanilla stage or column/lighting leak | Instrument lifecycle and prove each gate with block evidence. Reopen the supported switch set if the stages cannot be separated. |
| Arbitrary Java or registry drift | Explicit hash trust, source/class reproduction, pinned registry/state catalog and compatibility checks. |
| Interrupted publication and old-save misclassification | Exact journal, ownership checks, lock discipline and fault injection before and after each publication point. |
| World spawn deadlock or player randomization | Bound tickets, trace futures and record actual first landing on a live client. |
| H1 moves out of zero frame or double converts | Match patch identity and verify early host guards, one provider and zero frame at chunk application. |

M0 owns the highest technical uncertainty. M1–M3 are the critical path. M4 is the broadest editor round. M5 requires two closed vertical cuts. M6 is evidence-heavy and reuses earlier immutable fixture identities. Keep player-facing paths gated when pausing.

## User confirmation

None needed to start M0. Ask if observed behavior requires changing a confirmed product boundary, such as dropping the controlled embedded datapack path or changing the switch workflow. The user controls proxy availability for pushes.
