# FarLands G1 Configuration Guide

> Version: see repo-root `VERSION` (the single authority)
> Style: Strict Respect Style. The single configuration reference: global
> template, create-world tabs, world file, and per-key details.
> Every consequence carries a verification status. Unverified items are
> treated as red lines by default. Red-line numbers (R1-R6) are defined in
> [USAGE.en.md](USAGE.en.md).
>
> **Current stage**: the epoch architecture (local domain / real origin /
> archive relocation) is fully retired.
> **any retired epoch key in a world file -> `POLICY VIOLATION` -> the world
> load is aborted** (fail-fast, never silently ignored). Old worlds are not
> migrated.

---

## 0. Basics

Configuration has three sources, in priority order (high -> low):

```
JVM override   -Dfarlands.<key>=<value>              at process start
  > world file   <world folder>\farlands.properties    at world load
    > global template  config\farlands-g1.properties   created at mod init
```

### 0.1 Global template

File: `config\farlands-g1.properties` (Fabric config dir).

Created: **at mod init**, before any world exists, auto-created with documented
defaults.

Purpose: the defaults for new worlds. You can edit it **before creating a
world**; worlds created afterwards inherit those values. A dedicated server has
no screen and uses the global template directly.

| State | Behaviour |
|---|---|
| File missing | Auto-created (with defaults) |
| File present but keys missing | Missing keys are written at startup (existing values kept) |

### 0.2 Create-world tabs

The FarLands tab on the create-world screen offers `mode`, `noise`,
`fluid_tick_limit`, `wide_chunk_save` and the fluid, structure and mob generation
options. Choices are written to
`<world>\farlands.properties` before terrain generation.

### 0.3 World file

File: `<world folder>\farlands.properties`. This is the world's configuration.

| State | Behaviour |
|---|---|
| File missing | Seeded from the global template at world load (new world) |
| File present, keys missing | Missing keys take defaults |
| File present, unreadable | **`POLICY VIOLATION` -> world load aborted** (never falls back to defaults) |
| File present, malformed | **`POLICY VIOLATION` -> world load aborted** (see USAGE R2) |
| File contains a retired epoch key | **`POLICY VIOLATION` -> world load aborted** (see section 0.6) |

### 0.4 When changes apply

**Configuration is never edited from inside a running world.**

| Source | Applies at |
|---|---|
| Create-world tabs | world creation (written to the world file before generation) |
| World file | world load (back to the main menu and in again is enough; no process restart needed) |
| Global template | seed values for **new** worlds only; no effect on existing worlds |
| JVM override | process start (not persisted) |

### 0.5 Backup

**Execute**: copy `farlands.properties` to `farlands.properties.bak` before
editing.

Reason: a malformed file aborts the world load; a backup lets you roll back
instantly.

### 0.6 Retired epoch keys (presence aborts the load)

These keys were removed together with the epoch architecture:

```
epoch_x  epoch_z  auto_relocate  relocate_margin  archive_dir
worldgen_sample_mode  worldgen_sample_clamp  worldgen_far_threshold
pro_sample_offset_x  pro_sample_offset_z  pro_sample_scale  spawnset
```

**Rule**: if a world file contains any of the keys above -> `POLICY VIOLATION`
-> `FarConfig.ConfigException` -> world load aborted. The system **never**
silently ignores an old key and never falls back to defaults.

**Why**: those keys describe a local-domain / origin / archive model that no
longer exists. Running with the old values would make the engine interpret old
saves against wrong assumptions; aborting is the only way to guarantee it does
not continue with a misunderstanding.

**Old worlds**: no migration is provided. Epoch-era worlds were stored against a
local domain + origin, which the current engine does not have; even if you
delete the old keys and it loads, the old chunks are not guaranteed to be
interpreted correctly. Create a fresh world (and the old keys disappear with
it).

---

## 1. Per-key reference

### World generation options

| World key | Default | Effect |
|---|---|---|
| `exact_terrain` | `false` | Enable exact coordinates and saturated lattice sampling for distant pre118, cwg and modern noise. Available on the FarLands create-world tab. |
| `replaceDefaultFluid` | `false` | Replace sea-level water in newly generated Overworld chunks |
| `replaceDefaultFluidBlock` | `minecraft:air` | Target block for sea-level water |
| `replaceUndergroundLava` | `false` | Replace lava below sea level in newly generated Overworld chunks |
| `replaceUndergroundLavaBlock` | `minecraft:air` | Target block for underground lava |
| `disabledStructureSpawn` | `false` | Stop creating new vanilla structure starts |
| `disabledEntitySpawn` | `false` | Disable chunk-generation animals, regular natural spawning and world-ticked custom spawners |

`exact_terrain` accepts `true` or `false`. In `pre118`, `post118`, `mc263`, its debug mode and `cwg`, the precise path applies when the absolute value of any scaled sample axis strictly exceeds 2^36. Pre118 checks X/Z per octave, retains int32 lattice saturation and wraparound, and uses one scale per chunk to bring extreme densities into range for double interpolation. The default horizontal scale for modern blended noise is 171.103. Modern sampling preserves the mode's folding and int32 lattice saturation and caps very large magnitudes at the float graph boundary while preserving their signs. CWG checks all three axes at the top octave of each of its four noise families (first triggering block coordinate about 401,626,370 on X/Z and 803,252,740 on Y). It keeps the same gradient table, hash, octave order and int32 saturation, and evaluates the complete density chain exactly before narrowing to float. The exact path uses no signed 1024-bit integer container: coordinates are evaluated as arbitrary-precision BigDecimal, verified up to `Double.MAX_VALUE` (~1.79e308) and across the 2^1023 boundary; in-mod single-chunk TERRAIN timings are in `STATUS.md` CWGX.04.

In each column, sea-level water is the continuous run of water blocks going down from absolute Y = sea level minus one. Underground lava is any lava block below the Overworld sea level. Waterlogged blocks and frozen surfaces are preserved. The pass places the target's default block state after aquifers, surface rules, carving and the chunk's own features, before lighting initialization. CWG currently fills noise cavities with air, so dry chunks have zero replacements. Loading already generated chunks preserves their blocks.

The structure switch uses vanilla structure-start semantics. The pre118 Overworld already skips vanilla structure starts and continues to place legacy feature dungeons. The mob switch also suppresses legacy pre118 animal placement. Existing entities, players, commands, block spawners and breeding use their existing paths.

These are world keys in `<world>/farlands.properties`. Missing keys in old worlds use the defaults shown above. Block IDs must exist in the block registry, including while the corresponding switch is off. Use `-Dfarlands.<key>=<value>` for a temporary override.

### `terrain.mode`

Defaults to `vanilla`, which runs the vanilla interpolated density chain and
feeds absolute X/Z to the terrain samplers in a shifted frame. At extreme
distances, converting to double can collapse neighboring sampling coordinates.
The existing `mode` setting still controls Far Lands folding independently.
Update the companion fork alongside the mod. Build it from a clean game JAR
with the matching patcher.

Set `terrain.mode=vanilla` in the world's `farlands.properties`, or override it
with `-Dfarlands.terrain.mode=vanilla`. The reserved value `cwg` rejects world
loading and logs an `UnsupportedOperationException`. The client shows an
error message, and dedicated startup exits before starting the world.

### `terrain.cacheKeys`

Set `terrain.cacheKeys=vanilla` or `terrain.cacheKeys=wide` in the world's
`farlands.properties`. The JVM option `-Dfarlands.terrain.cacheKeys=wide`
takes precedence over the world file. An invalid value rejects world loading.

- `vanilla` is the default. Generation caches use vanilla's absolute-coordinate
  encoding, including 26/12/26-bit truncation for block positions and the
  respective vanilla encodings for sections and surface samples.
- `wide` retains full position identity in generation caches. Far aquifers
  sample their actual centers, which can change the generated terrain. Cache
  semantics at a given absolute position are independent of the local frame.

### 1.1 `mode` (three-state switch)

| Item | Value |
|---|---|
| Meaning | Terrain-generator behavior state (the three-state switch) |
| Type | `vanilla` / `native` / `aligned` |
| Default | `aligned` |
| Verification | Invalid value -> ConfigException: **implemented**; A/B/C equivalence: **historically headless-reviewed** (see `STATUS.md`) |

| Value | Behavior | For |
|---|---|---|
| `vanilla` | **Plain 26.3 terrain generator** (no real-coordinate injection) | State A: baseline / control |
| `native` | Vanilla pipeline + **coordinate fold skipped** (`GradientNoise.wrap`) + **fluids off** (3 methods, 4 sites) | State B: official debug "Like" mode (reference) |
| `aligned` | **Our engine** (wide identity direction; real-coordinate injection channel pending P2) | State C: delivery target |

**How**: edit `mode=` in `farlands.properties` (or pick it on the create-world
"Terrain" page) and re-enter the world - newly generated chunks only; or
override globally with `-Dfarlands.mode=<value>`.

**Semantic boundary**: none of the three modes has epoch / laps / a local
domain; `aligned` follows the wide-identity direction, not the old "local
domain + origin" path. `mode` only switches the **terrain generator**.

**Relation to the real flags**: with the default fold, `native` corresponds to 26.3's `-DMC_DEBUG_ENABLED
-DMC_DEBUG_ENABLE_FARLANDS -DMC_DEBUG_DISABLE_LIQUID_SPREADING
-DMC_DEBUG_DISABLE_FLUID_GENERATION` (no JVM args needed; only `noise=mc263_debug`
requires the official flags; see `STATUS.md`).

With the official Far Lands flags enabled, select `noise=mc263_debug` or use
`mode=native` with the mc263 fold. Other combinations trigger `POLICY VIOLATION`.

#### World noise mode

Select Noise on the FarLands tab when creating a world, or edit the save's `farlands.properties`. Existing saves without the key use `mc263`. Reopen the world to apply the setting to newly generated chunks.

Selecting `pre118` during creation writes `noise=pre118` to the save's `farlands.properties`. Saves that already contain this setting can be opened directly.

| `noise` | Folding and sampling |
| --- | --- |
| `mc263` | Default 26.3 path. |
| `post118` | Selects `mc262` for folding and sampling. Sampling converts the exact absolute block coordinate once to the nearest double, with ties rounded to even. |
| `mc263_debug` | Official 26.3 debug path. Launch with both `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true`. |
| `cwg` | CubicWorldGen double terrain density in the Overworld, with 4/8/4 interpolation and air-only aquifers. Biomes, surface rules, carvers and features use the 26.3 generator. |
| `pre118` | Uses the 1.12.2 default Overworld pipeline with horizontal octave wrapping disabled. Applies to noise-based Overworld generation. After terrain and carvers, it replays water lakes, lava lakes, dungeons, biome-specific pre-decoration, standard mineral deposits, underwater sand, clay and gravel patches, trees, huge mushrooms, flowers, grasses, dead bushes, lily pads, small mushrooms, sugar cane, pumpkins, cacti, water and lava springs, and biome-specific post-decoration using absolute chunk coordinates. Post-decoration includes mountain emeralds and infested stone, jungle melons and vine coordinate draws, desert wells, and desert and swamp fossils. Passive mobs then spawn from legacy biome lists. Ice and snow follow per-column precipitation height, temperature, and block light. Legacy biome IDs map to current biomes on the four-block storage grid. The [status ledger](STATUS.md) records the comparison conditions and remaining structure work. |
| `cwg` | Unimplemented. World creation and loading reject this value. |

`-Dfarlands.noise=<value>` overrides the world selection. The diagnostic properties `-Dfarlands.noise.fold=mc263|mc262` and `-Dfarlands.noise.sampling=mc263|mc262` override their respective backends. The mc262 sampler requires mc262 folding. When folded inputs exceed the int lattice, compatible sampling uses the 26.2 saturating floor and double interpolation, with density capped at a magnitude of 2^120 before entering the float graph. The official debug flags are incompatible with mc262 folding.

---

### 1.2 `fluid_tick_limit`

| Item | Value |
|---|---|
| Meaning | Max fluid ticks per game tick |
| Type | integer >= 0 (0 = unlimited) |
| Default | `2000` |
| Verification | Unlimited -> CPU saturation: **tested** (watchdog stack) |

**How to use**:

- Default 2000: imperceptible in normal terrain; prevents CPU saturation in
  anomalous terrain (water-column worlds).
- Larger (`10000`): faster fluid flow; risk of CPU pressure in anomalous
  terrain (see R4).
- `0`: disable the limit. **Normal terrain only**; anomalous terrain + 0 = red
  line R4.

**Wrong-value consequence**: negative -> **`POLICY VIOLATION` -> world load aborted**;
`0` + anomalous terrain -> the server thread stays saturated, AppHang (tested).

**Why**: every fluid block runs a recursive slope search (4-8 levels x 3
directions). A water-column world has millions of fluid blocks; unlimited =
CPU saturation.

---

### 1.3 `debug`

| Item | Value |
|---|---|
| Meaning | Log level (functional: controls runtime log output) |
| Type | `0` / `1` / `2` / `3` |
| Default | `0` |
| Verification | Out of range -> ConfigException: **tested**; `>=2` rate-limit log: **implemented** |

**How to use**:

| Value | Output | For |
|---|---|---|
| `0` | Off (key events only) | Normal play |
| `>=1` | Basic events (level reserved; current output is mostly at `>=2`) | Routine diagnostics |
| `>=2` | The above + fluid tick-limit hits (`fluid tick limit hit (N/tick)`) | Deep diagnostics |
| `3` | Highest level (reserved; the per-sample/per-chunk trace logs were removed with the epoch) | Short diagnostics (R3) |

Levels are **cumulative**: `debug=2` emits both `>=1` and `>=2`; `debug=3` adds
the highest level on top.

**Wrong-value consequence**: out of 0-3 -> **`POLICY VIOLATION` -> world load aborted**.

**Why four levels**: 0/1/2/3 have fixed semantics; out-of-range is an error
(not "auto-clamp to 3").

---

### 1.4 Test-harness keys (experiment / headless)

> **WARNING**: these keys are **experiment / headless controls**, not normal
> play options. `testgen_stop` **saves and halts the integrated server** after a
> test; use **test worlds only**. Consequences are yours.

| Key | Default | Meaning | Consequence |
|---|---|---|---|
| `testgen` | `""` | Chunk regions to force-generate, format `cx,cz,n;cx,cz,n` (`n` = n x n region, default 1) | Prints a deterministic fingerprint: `wgHash` = SHA-256 of WORLD_SURFACE_WG + OCEAN_FLOOR_WG heightmaps + the quart biome grid, plus topY, biome and block probes. This is the A/B instrument |
| `testgen_stop` | `false` | After testgen, wait `testgen_settle` ticks, then save and halt the integrated server | Scripted runs; **saves and terminates the game** |
| `testgen_settle` | `200` | Settle ticks before the save | Larger is slower; too small may leave chunks unsettled |
| `testspawn` | `false` | Run the spawn-search path headlessly | Reproduces world-entry failures (spawn-search anomalies) |

**How to use**:

- A/B comparison: change only `mode` and compare the two `wgHash` values -
  equal hashes mean identical terrain.
- Crash reproduction: `testspawn=true` runs the spawn search headlessly; a stack
  trace in the log reproduces it.
- These keys also work as JVM `-D` flags: `-Dfarlands.testgen=...` (JVM wins
  over the file, see section 3).

**Wrong-value consequence**: negative `testgen_settle` -> **`POLICY VIOLATION` ->
world load aborted**. The `testgen` **format** is currently **not validated at
load**: a bad format fails at the testgen stage and prints `gen FAILED` (the JVM
is not aborted); non-boolean `testgen_stop` / `testspawn` text parses as `false`
via `Boolean.parseBoolean` (no abort).

### 1.5 Global performance settings (title screen -> Global settings -> Performance)

Stored in the global template and **effective after a restart**; an invalid value
triggers `POLICY VIOLATION` at startup. Override temporarily with
`-Dfarlands.<key>=<value>` (legacy keys such as `-Dfarlands.worldgen.parallel`
still work).

| Key | Default | Meaning |
|---|---|---|
| `worldgen_parallel` | `false` | Parallel world generation (experimental) |
| `worldgen_threads` | `0` | Generation threads; 0 = auto (cores/2, at least 2); manual 1-64 |
| `worldgen_max_tasks_per_tick` | `2000` | Generation tasks per tick |
| `load_columns` | `96` | Moving-origin prefetch column budget |
| `load_budget_ms` | `12` | Prefetch time budget per tick (ms) |
| `section_precompile` | `true` | Section precompile |
| `ten_stack` | `false` | Six experimental optimizations; **not accepted**, marked red in the UI |

The screen offers Conservative / Default / Aggressive presets; the defaults match this table.

---

## 2. Presets

Fill in the create-world tabs, or write only the differing keys into the world
file.

### P1 Standard (default)

For: normal play.

```properties
mode=aligned
fluid_tick_limit=2000
debug=0
```

### P2 Safe / conservative

For: irreplaceable worlds; stable exploration only.

```properties
fluid_tick_limit=1000
debug=0
```

(rest default. This only lowers the fluid limit; no retired epoch keys.)

### P3 Performance first

For: weak machines (iGPU / low RAM).

```properties
fluid_tick_limit=500
debug=0
```

(Also: lower the in-game render distance to 8-10. Phenomenon zones remain
heavy - see R6.)

### P4 Headless test

For: deterministic generation comparisons in **test worlds only**.

```properties
testgen=0,0
testgen_stop=true
testgen_settle=200
```

(`testgen_stop=true` saves and quits the game; do not run it on a normal save.)

### P5 Diagnostics

For: troubleshooting (short sessions).

```properties
debug=2
```

(Set back to 0 after reproducing. **Do not** run `debug=3` long-term - R3.)

---

## 3. JVM overrides

Usage:

```powershell
java -Dfarlands.mode=aligned -Dfarlands.debug=1 -jar <launcher>
```

Rules:

- Key form: `-Dfarlands.<config key>=<value>` (one-to-one with the file keys:
  `mode`, `fluid_tick_limit`, `debug`, `testgen`, `testgen_stop`,
  `testgen_settle`, `testspawn`).
- Note the JVM names: `-Dfarlands.testgen`, `-Dfarlands.testgen.stop`,
  `-Dfarlands.testgen.settle`.
- Priority: JVM overrides the world file, which overrides the global template
  (JVM flags are not persisted).
- Use for: temporary tests without editing the file.
- **Warning**: JVM flags go through the same policy checks; invalid values
  abort the world load the same way.
- Retired epoch JVM keys are no longer read (setting them has no effect); a
  world file containing an old key aborts the load (section 0.6).

### Unlock mode (`-Dfarlands.unlock=true`)

- This is the only JVM flag; it is off by default, and all paths are unchanged when absent.
- When enabled: the client `Options` render/simulation distance maxima are raised from 32/16 to **96** (so the sliders reach 96); `ChunkMap.setServerViewDistance`'s [2, 32] clamp is raised to 96; new worlds without a `fluid_tick_limit` key default to **0 (unlimited)**.
- Use at your own risk: 96/96 is about 37,000 chunk columns; extrapolating from the 20 setting that is roughly 16–32 GB of heap and about 22x the random ticks, so OOM or long stalls are possible. Lifting the vertex cap only works with Vulkan (under OGL the raised Java constant in `BufferBuilderGrowMixin` does not bypass the driver).
- Logs: client `[FarLands] unlock-v1 distance option max 32 -> 96`, `[FarLands] unlock-v1 loaded options renderDistance=... simulationDistance=...`, `UNLOCK ENABLED`; server `[FarLands] unlock-v1 fluid_tick_limit=...`, `[FarLands] unlock-v1 server view distance clamp 32 -> 96`.

---

## 4. Error handling

| Error | System behaviour |
|---|---|
| Global template missing | Auto-created at mod init |
| World file missing | Seeded from the global template at world load (new world) |
| World file present but unreadable | `POLICY VIOLATION` -> **world load aborted** (no default fallback) |
| World file contains a retired epoch key | `POLICY VIOLATION` -> **world load aborted** (old worlds are not migrated) |
| Missing keys | Defaults |
| Malformed (non-number/non-boolean) | `POLICY VIOLATION` -> **world load aborted** (`ConfigException`) |
| Out-of-range (debug=5, negatives) | `POLICY VIOLATION` -> **world load aborted** (`ConfigException`) |

**Execute**: after `POLICY VIOLATION`, read the specific message in the log
(it names the offending key and value), fix, restart. The abort goes through
the normal crash report / shutdown sequence (hooks run) - the process is
never hard-killed. When an old world reports a retired key: there is no
migration path - create a fresh world instead of trying to rebuild epoch
semantics by hand.

---

## 5. Scenario Q&A

**Q: After upgrading, my old world will not load and the log says `policy violation`.**
A: Its `farlands.properties` still carries retired epoch keys. Old worlds are
**not migrated**; the current engine has no local domain/origin, and deleting
the keys will not make epoch-era chunks interpret correctly. Create a fresh
world.

**Q: How do I switch the three states?**
A: Set `mode=vanilla|native|aligned` (or use the create-world "Terrain" page),
or `-Dfarlands.mode=...`; newly generated chunks only.

**Q: I want walking to never interrupt.**
A: There is no "auto relocation while walking" any more - relocation was
retired with the epoch. You walk exactly as far as the coordinates allow.

**Q: I want to visit the far domain to see the phenomena.**
A: Use `/tp <x> <y> <z>` (wide coordinates are supported; the origin frame moves
when the target leaves the local window) or `/farlands wide load|read|unload <x> <z>`.
`/realtp` was removed together with archive relocation.

**Q: My machine stutters.**
A: P3 + lower render distance. Phenomenon zones stay heavy (R6).

**Q: Does `debug=3` corrupt worlds?**
A: No, but it produces large logs (disk pressure). **Not measured - treated
as a red line** (R3).

---

## 6. Create-world screen + global template

### 6.1 Tabs

The FarLands tab writes to the world file before generation. The title screen's
global settings manage `debug`, F3 display, the test harness and performance settings.

**Screen behavior**:

- A red warning asks you to read `docs/CONFIG.md` first and states that a wrong value aborts the game.
- **Inputs stay disabled until you tick "I have read the manual and filled per it"**.
- Language is automatic: Chinese for a Chinese game, English otherwise.

### 6.2 Global template

- Path: `config\farlands-g1.properties` (Fabric config dir)
- Auto-created at mod init (before any world), with documented defaults
- New worlds (with or without the screen) inherit it; performance keys (section 1.5) are machine-level and take effect after a restart
- A dedicated server has no screen and uses the global template directly

### 6.3 Changing an existing world

**Execute**: leave the world -> edit `<world>\farlands.properties` (or the
global template) -> re-enter the world.

**Configuration is never edited from inside a running world.** Retired epoch
keys cannot be "made usable again": the current build has no such semantics,
and their presence aborts the load (section 0.6).

---

## 7. Experimental switches (not config keys, default off)

These switches are not written to `farlands.properties`; they are opt-in
experimental capabilities, **not a user manual**:

- `-Dfarlands.wide2560=true`: enable the 2560-bit identity patch set (wide
  identity direction) while patching; off by default.
- `-Dfarlands.y.window=true`: enable far-segment sidecar storage at runtime;
  off by default (requires the wide2560 patch set).

Both belong to the later wide-identity stage; behavior and limits follow the
corresponding design notes.
