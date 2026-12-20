# FarLands G1 — Changelog

> Current version: see repo-root `VERSION` (the single authority).

## H1 / GeneratorLab v2 — 2026-12-20 (unreleased, in progress)

- Unified H1 `noise` provider selection: built-ins and lab generators; `noise=lab:<id>@<bundleHash>`;
  retired `noise=generatorlab` / `generatorlab.generator`; `exact_terrain=true` allowed for lab.
- GeneratorLab-owned exact profile (`ExactGradientNoise`, `ExactMath`; BigInteger lattice +
  BigDecimal residual, unlimited-precision coordinate scaling) with portable/exact parallel
  templates, graph codegen and Electron controls; core 33 tests pass.
- Version-scoped immutable package library `generatorlab/packages/<id>/<bundleHash>/` with
  world snapshot + `bound.json`; H1 copies snapshot, reload uses snapshot even if library is empty.
- Generic vanilla runtime renamed `generatorlab_runtime` 1.1.0: external neutral package loading
  (single auto, multi config), runtime rig (MC 26.3 + Fabric Loader only) matches H1 chunk
  `063b6b5a…` 0/98,304 for portable; multi-package ambiguity rejected.
- Known boundary: H1 exact generator density is frame-invariant at X≈1.6e307 (sampler == core),
  but full chunk blockstate is not frame-invariant because H1 aquifers/carvers/features differ;
  a 4-octave exact probe on vanilla runtime was too slow and hit the server watchdog (not passed).
  Remaining GL2.07 validation/docwork tracked in `docs/TASK.md` / `docs/STATUS.md`.

## H1 / GeneratorLab — 2026-12-19 (unreleased)

### Added

- **GeneratorLab** in H1: pure-Java `generatorlab-api` compatibility layer (`DensityGenerator`,
  `SamplePoint` absolute BigInteger coords, `GenMath`, `PerlinNoise`) and headless
  `generatorlab-core` (strict `generatorlab.document/1` validation, canonical SHA-256, in-memory
  `javac --release 21` compile with API-only classpath, class loading, `generatorlab.bundle/1`
  read/write with class hashes, `generatorlab.preview/1` density slices, CLI).
- Three declarative templates: `heightfield.fbm`, `island.fbm3d`, `mountain.ridged`
  (`generatorlab.instance/1`, schema-generated parameters, version-pinned).
- Graph authoring: `generatorlab.graph/1` strict DAG (17 node types), compiled to Java;
  `portable-check` is a lint (System/IO/network/reflection/thread/random/…), **not** a sandbox.
- Electron + TypeScript desktop editor (`editor/`): Tune presets, Template list, Author node
  graph editor + Java source editor with a first-entry un-sandboxed-code warning, two density
  preview canvases, save/compile/install-to-world, promote template instance to Java snapshot,
  export standalone mod button.
- H1 world integration: `noise=generatorlab` + `generatorlab.generator=<id>`; frozen bundle at
  `<world>/generatorlab/<id>/`; world binding in `generatorlab/bound.json`; missing/tampered/
  mismatched bundles abort with `POLICY VIOLATION`. Only overworld `finalDensity` is replaced;
  no interpolation wrapper; mc263 biomes/surface/carvers/aquifers/features are unchanged.
- Standalone export: `generatorlab-standalone` Fabric runtime (new-world binding marker,
  old worlds skipped, finalDensity injection) + `generatorlab-clean-rig`; CLI `export` builds a
  self-contained Fabric jar for Minecraft 26.3 + Fabric Loader 0.19.5+ (`generatorlab_export`).

### Known limitations (v1)

- `terrain.cwg4` template is paused (would require rewriting vanilla continents/erosion/ridges
  and TerrainProvider splines in the pure-Java core).
- No H1-exact semantics for user generators; portable only, density only.
- Graph → Java materialization only; hand-written Java black-box nodes and arbitrary
  Java → graph parsing are not implemented.
- Electron installer packaging not done (run from source with `npm start`).
- Error-MC-version and duplicate-export-mod rejections rely on Fabric Loader's standard
  metadata rules; no separate install trial was run. Clean-rig acceptance used the Loom
  unpatched dev server, not a launcher-packaged instance.
- `docs/STATUS.md` GL.* has evidence; overall ledger stream remains in progress for those
  paused follow-ups.

## 1.1.0 — 2026-12-18 (stable)

First stable release of the 1.1 line. The code is unchanged from
1.1.0-beta.1; since that beta the following verification and documentation
updates were added.

### Verified

- **CWG exact terrain upper range**: with `exact_terrain=true`, `cwg` chunks at
  absolute X = 10^308 (beyond the signed 1024-bit range), near
  `Double.MAX_VALUE` (~1.79e308), the negative side, and both sides of 2^1023
  generate FULL; frame shifts (+3 chunk origin) and repeated generation differ
  by 0/98,304 blocks, and saving then reloading the same world returns
  0/98,304 differences. With `exact_terrain=false` those extreme samples are
  all air.
- **CWG exact in-mod timing**: one TERRAIN chunk, single worker, cold JVM,
  single measurement: near double 2,654 ms; near with the exact switch enabled
  2,703 ms (exact path not triggered); 1e15 exact 3,921 ms; 1e307 exact
  4,395 ms; 1e308 exact 4,397 ms; ~1.79e308 exact 5,168 ms.
- **No signed 1024-bit limit**: the exact path evaluates coordinates as
  arbitrary-precision `BigDecimal`; coordinates beyond 2^1023 are not rejected.
  Details and hashes: docs/STATUS.md CWGX.01–06.

### Known limitations

- `pre118` legacy structures (mineshafts, villages, strongholds, scattered
  structures, ocean monuments, woodland mansions) are not implemented; modern
  structure starts are skipped in `pre118`.
- `post118` still has a near-world difference of up to 24/20 blocks against the
  26.2 reference in some real saves (not fixed).
- Exact terrain generation is slow (seconds per chunk): CWG exact 3.9–5.2 s per
  TERRAIN chunk at 1e15–1.79e308; post118/mc263 exact are verified to 1e307.
- `mc263` cannot reproduce the 26.2 far wall under normal semantics.
- CWG.04b is paused: at an absolute Y window of 1e6 the reference density
  formula gives all air.
- `96/96` unlock is experimental: one user run stayed around 1,000–2,000
  loaded chunks at 60+ FPS because chunk loading is rate-limited; no automated
  96/96 world has been generated.

## 1.1.0-beta.1 — 2026-12-15 (first beta, pre-release)

### Added

- **Noise modes** selectable in the create-world FarLands tab:
  `pre118` (1.12.2 classic terrain), `post118` (26.2), `mc263` (26.3),
  `mc263_debug` (26.3 + official far-lands debug flags) and `cwg`
  (CubicWorldGen overworld noise).
- **CWG worldgen**: selector/low/high/depth noises, official density chain,
  playable double path and an optional exact path. CWG far lands begin at
  X/Z 12,550,824 and Y 25,101,648.
- **Exact terrain sampling** (`exact_terrain`, default off): high-precision
  sampling once a scaled coordinate exceeds 2^36, for `pre118`, `post118`,
  `mc263` and `cwg`. Tested at 1e15/1e18 with no block changes, and at 1e307
  with the exact path actually active.
- **Infinite Y window**: the 384-height window can move vertically; positive
  and negative million-block teleports, placement, mining and restart of the
  same world were verified.
- **Wide teleport**: `/tp` parses wide target coordinates (BigInteger) and
  moves the frame; `/farlands wide load|read|unload` sidecar commands.
- **Create-world options**: replace sea-level water / underground lava with a 
  chosen block, disable vanilla structure starts, disable natural entity
  spawning.
- **Global performance page** with seven settings (all require restart):
  `worldgen_parallel`, `worldgen_threads`, `worldgen_max_tasks_per_tick`,
  `load_columns`, `load_budget_ms`, `section_precompile`, and the experimental
  `ten_stack` (not validated).
- **Unlock mode** (`-Dfarlands.unlock=true`, off by default): render and
  simulation distance sliders up to 96, server view-distance clamp raised to
  96, new worlds default to `fluid_tick_limit=0`, and the existing vertex-cap
  lift; warns when the graphics backend is not Vulkan.

### Fixed

- Elytra destinations inside CWG mountains were lifted to the surface.
- Waiting for a chunk after a far teleport could keep the old frame's entity
  sections for 28–46 s; the old frame now unloads through the vanilla queue.

### Known limitations

- `pre118` legacy structures (dungeons etc.) are not implemented; modern
  structure starts are skipped in `pre118`.
- `post118` still has a near-world difference of up to 24/20 blocks against
  the 26.2 reference in some real saves (not fixed).
- Exact terrain generation is slow (seconds per chunk at 1e307); the CWG
  exact path has no in-mod timing yet.
- `unlock` at 96/96 is experimental: no 96/96 world was generated in the
  automated verification; a user run at 96/96 stayed around 1,000–2,000
  loaded chunks with 60+ FPS because chunk loading is rate-limited.

### Changed (breaking) — epoch retired

- **The epoch / local-domain architecture is removed.** Deleted: the
  `epoch_x` / `epoch_z` / `auto_relocate` / `relocate_margin` /
  `archive_dir` / `worldgen_sample_*` / `pro_sample_*` / `spawnset` config
  keys; the `/realtp` command and archive relocation; `ChunkPosEpochPatch`,
  `NoiseChunkPatch`, `NoiseSamplerRealPatch`, `FunctionContextRealPatch`;
  the epoch / spawn / relocation mixins; `FarLandsEpoch`, `FarRelocate`,
  `FarBlendedSampler`. `FarProjection` remains as a stateless identity seam
  for patched call sites.
- **Old world configs are rejected, not migrated.** A world carrying any
  retired key aborts the load with `POLICY VIOLATION` ->
  `FarConfig.ConfigException` (normal crash report, orderly shutdown).
- **`mode` is kept**: `vanilla` / `native` / `aligned`. `aligned` now means
  "this engine (wide-identity direction)"; there is no epoch behind it yet.
- **Banner**: `<version> no-epoch build (wide identity)`.
- **Patch set**: `PATCH_REVISION 12`; the Loom spec no longer keys on the
  epoch / noise-double flags.
- **Opt-in experiments** (default off): 2560-bit identity
  (`-Dfarlands.wide2560`) and the far-section sidecar
  (`-Dfarlands.y.window`).
- Docs rewritten for the new state: `USAGE`, `CONFIG`, `THREE-STATES`,
  `MIGRATION`, `WORKFLOW`, `README`, `AGENTS`. Epoch-era records
  (`PORT-26.3`, `EXPERIMENTS`, `REVIEW`, `ROADMAP`, `archive/`) are marked
  historical, not rewritten.

## 1.0.3

### Fixed

- **Invalid configuration no longer hard-kills the JVM.** `FarConfig` policy
  violations (`POLICY VIOLATION`) used to call `Runtime.halt(1)`, which skips
  the JVM shutdown sequence (shutdown hooks never run). They now throw
  `FarConfig.ConfigException`, which propagates through the world-load path
  into a normal crash report and the orderly shutdown sequence: the world load
  still aborts, but there is no JVM-level kill.
- **A world `farlands.properties` that exists but cannot be read now aborts
  the load** instead of falling back to defaults - a silent fallback could
  place the epoch at (0,0) and corrupt an existing world.
- **A legacy `farlands_epoch.txt` that exists but cannot be parsed now aborts
  the load** instead of being silently ignored.

### Docs

- `AGENTS.md`, `docs/USAGE.md/.en.md`, `docs/CONFIG.md/.en.md`,
  `docs/THREE-STATES.md`, `docs/IN-GAME-TESTS.md`, `docs/MIGRATION.md`: policy
  violation semantics updated (`Runtime.halt(1)` -> `ConfigException` +
  world-load abort); error tables now cover "file present but unreadable".

## 1.0.2

### Fixed

- **First `/realtp` after a relocation could land off-target**: the reload placed
  the player at the epoch's local spawn (the target floored to the epoch grid and
  Y forced to the spawn height), so the first out-of-window `/realtp` was off by
  up to 16 blocks; only a second (now in-window) call snapped to the exact spot.
  The relocation request now carries the exact residual position and the join
  lands on the requested point.

### Docs / licensing

- `LICENSE.txt`: the copyright holder is now filled in (was blank).
- `docs/archive/WIDE-DESIGN.md`: the "128-bit storage key" section is explicitly
  marked as an unimplemented draft; external performance feedback (no `Long128`
  in fastutil) recorded.

## 1.0.1

> **FATAL - upgrade required.** `1.0.0` contains a far-domain crash
> (`Requested chunk unavailable during world generation`): the `WgrPatch` guard
> never actually applied, so structure decoration beyond the local window
> crashes chunk generation. `1.0.1` fixes that, the `/realtp` one-ULP sampling
> bug, and the integer subsystems that repeated with the 2^32 local window.
> **If the startup banner shows `1.0.0`, update to `1.0.1`.**

### Terrain / far-domain fixes

- **Far-domain crash `Requested chunk unavailable during world generation`**:
  `WgrPatch`'s idempotency check keyed on the constant `134000000`, which
  vanilla's own `WorldGenRegion.getChunk` guard already contains -> the patch
  always saw itself as applied and **never injected anything**; in the
  local/epoch engine the region center is small, so the hard-fail branch was
  always taken and structure decoration (e.g.
  `MineshaftPieces.isInInvalidLocation` querying a biome outside the region)
  crashed chunk generation. The guard now keys on our own injected
  `FarProjection.isEpochActive` call and returns the center chunk while the
  epoch is active.
- **`/realtp` sampled one ULP off at extreme distances**: the epoch was floored
  to a 16-block grid; at extreme magnitudes that can cross a double bucket
  boundary (round-half-even then picks the lower double), so the target was
  sampled one ULP low and the far lands did not trigger.
  `floorTo16PreservingBucket` now aligns the epoch to the target's own double
  bucket when the floor would change the bucket.
- **Three patcher idempotency checks could be fooled by vanilla patterns**
  (`AabbClipPatch` on `move(DDD)` - present in vanilla `AABB.clip`;
  `BlockCollisionsPatch` on a method named `real`; `BoundingBoxPatch` on
  `Math.clamp`). Rewritten to key on their own injected markers.
- **Dev jar cache key included only the flags** (`wide/continuity/epoch/unlock`),
  so changing the patch set reused a stale patched jar. `PATCH_REVISION` added
  to `G1JarProcessor.Spec`.

### Integer subsystems real-coordinate-ized (B line)

Several generation subsystems still used the LOCAL int coordinate as if it were
the world coordinate, so far-domain terrain / biomes / structures / ores
repeated with the 2^32 local window while the main noise already used the real
coordinate. Fixed individually (epoch-gated; origin bit-identical): End island
density (`EndIslandMath`), carvers, features/decoration, biome climate
(`Climate$Sampler` via `RealContext`), surface material (`SurfaceSystem`),
density-chain `FindTopSurface`, carver aquifer (`WorldCarver`), The End biome
source, geodes, structure seeding (`Structure$GenerationContext` /
`StructurePlacement` / ocean monument / stronghold), ore veins, surface-rule
noise (2D/3D) and vertical-gradient random.

- **End island wide `getHeightValue` bit-exactness**: the pure-double wide
  version diverged from vanilla for `section >= 32768` (vanilla's `int` square
  overflows and the End world border is inside that range). `EndIslandMath` now
  uses the vanilla `int` path for `|section| <= 2^28` and the wide path only
  beyond.

### Cleanup

- Removed 8 unregistered / duplicate dead classes (incl. `DensityNoisePatch`,
  `WorldGenRegionEpochPatch` and four never-registered mixins).
- `FarProjection`: removed ~130 lines of unused conversion helpers and a
  corrupted comment.
- Stopped tracking build outputs / logs / rig run data (incl. a committed rcon
  and management secret) and extended `.gitignore`.
- Aligned docs (`EXPERIMENTS.md`, `FARLANDS-MECHANISM.md`, `CONFIG.md`) and the
  `exp-run.ps1` defaults (Delay=300 / Settle=400 / BgThreads=1) with the code.

### Research note - far-lands onset

- Machine test (`topY` scan, 2 seeds) places the main-noise destruction at the
  double bucket `k0 = 1808764368955220493860864` (the chronicle / INF bucket),
  within 1 ULP and seed-independent. The previously recorded value
  `1.80876436895000e24` is 19448 ULP below the onset and is superseded.
- Added a default-off diagnostic `-Dfarlands.diag.exactwrap=true` (exact
  `PerlinNoise.wrap`) to isolate the wrap mechanism's terrain impact.

### Other

- **UNLOCK lab module (opt-in, NOT in the default build)**: `OptionsUnlockPatch`
  raises the render/simulation distance caps (32/16 -> 96); gated by
  `-Dfarlands.unlock` AND `-Dfarlands.unlock.i_know_what_im_doing`; the client
  logs a Vulkan gate warning at startup. See docs/UNLOCK-DESIGN.md.
  **Runtime in-game test NOT performed (maintainer declined: high risk).**

## 1.0.0

Single version authority and configuration before world creation.

- **Single version authority**: repo-root `VERSION` (currently `1.0.0`) is the
  only authoritative version. It flows into `fabric.mod.json`, the jar names
  (`patcher-cli-1.0.0.jar`, `farlands-g1-mod-1.0.0.jar`) and the runtime banner
  `[FarLands-G1] <version> epoch build (realtp + relocate)`.
- **Global config template**: `config/farlands-g1.properties` (Fabric config
  dir) is auto-created at mod init, before any world exists, with documented
  defaults. New worlds inherit it - configuration is usable before world
  creation.
- **Create-world tabs**: the create-world screen gained three FarLands tabs (via
  a `CreateWorldScreen` mixin):
  - "FarLands": `epoch_x`, `epoch_z`, `auto_relocate`, `relocate_margin`,
    `debug`, plus the "Save as global default" button.
  - "Terrain": `worldgen_sample_mode`, `worldgen_sample_clamp`,
    `worldgen_far_threshold`, `pro_sample_offset_x`, `pro_sample_offset_z`,
    `pro_sample_scale`.
  - "Test": `testgen`, `testgen_stop`, `testgen_settle`, `testspawn`,
    `spawnset` (headless experiment controls).
- **Config audit**: removed the dead relocate\_discard\_over key (nothing read
  it); `debug` is now functional (`>=1` relocation summary, `>=2` fluid
  tick-limit hits, `>=3` per-sample terrain-transform log). The five
  test-harness keys (`testgen`, `testgen_stop`, `testgen_settle`, `testspawn`,
  `spawnset`) are now writable outside the JVM; `-Dfarlands.testgen` etc. still
  work and win.
- **World file written before generation**: on world creation,
  `<world>/farlands.properties` is written from those tabs before terrain
  generation. If the tabs were never touched, the world file is seeded from the
  global template when the world loads.
- **Removed `/farlands`**: the command (its mixin and its config methods) is
  deleted. Configuration is never edited from inside a running world - edit a
  file outside the world, then re-enter.
- **Pro options**: `pro_sample_offset_x/z` and `pro_sample_scale` are
  experimental and high-impact; defaults are strict no-ops.

## Historical

### v0.3 (J3 milestone)

A Minecraft 26.2 Far Lands toolkit: an ASM bytecode patcher + Fabric mod that
pushes the playable world to ±2^31 (2.1 billion blocks) at real coordinates.

#### What works (playable)

- ✅ Full playability within ±2^31: real terrain, working collisions, no
  seam chasm (the classic Far Lands lava trench is gone), no OOM, no freeze
- ✅ Both half-axes generate unique terrain (no more mirroring)
- ✅ Generation pipeline continuity fixes (aquifer grid, surface rules,
  noise sampling)
- ✅ Headless server test harness (`tools/server-test.ps1`)
- ⚠️ Fluid interaction (swimming/lava) is skipped beyond ±2 billion blocks
  (known limitation)

#### How to use

See `temp/ROADMAP.md` (archived) for build and deployment steps.

#### Status

- Milestones J1 / J2 / J3 verified and committed
- Next stage (E line, in progress): extend playable range toward 2^63
  (sliding epoch)

#### Notes

- You must supply your own Minecraft 26.2 client jar (this tool does not
  bundle the game).
