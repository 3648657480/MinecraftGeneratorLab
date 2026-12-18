# FarLands G1 Manual

> Version: see repo-root `VERSION` (currently `1.1.0`).
> Install: [INSTALL.md](../INSTALL.md) - Config: [CONFIG.en.md](CONFIG.en.md) - Ledger: [STATUS.md](STATUS.md)
> Rule R8: write the expectation, then check the result. Nothing unverified counts. Evidence for
> every "verified" item here is in `STATUS.md`.

## 1. Install

See [INSTALL.md](../INSTALL.md). In short:

- Minecraft **26.3**, Fabric Loader **0.19.5**, Java **21+** (25 recommended);
- patch your own 26.3 client jar with `patcher-cli-<version>.jar` and replace the version jar;
- put `farlands-g1-mod-<version>.jar` into `mods/`; **do not install Fabric API**;
- disable launcher integrity verification and prefer offline launch;
- the log line `[FarLands-G1] <version> ...` means the mod loaded.

## 2. Features

| Feature | What it does |
|---|---|
| Noise mode `noise` | `pre118` (1.12.2), `post118` (26.2), `mc263` (26.3), `mc263_debug` (26.3 official debug flags), `cwg` (CubicWorldGen) |
| Exact terrain `exact_terrain` | High-precision sampling when a scaled coordinate exceeds 2^36 (default off) |
| Wide coordinates | Absolute `BigInteger` coordinates through sampling/storage; moving-origin local window; movable 384-height Y window |
| Far teleport | Vanilla `/tp` (wide coordinates) and `/farlands wide load|read|unload` |
| Create-world options | Water/lava replacement, structure-start switch, natural-spawn switch, fluid tick limit |
| Performance page | Parallel worldgen, thread count, task cap, prefetch columns, load budget, section precompile, `ten_stack` (experimental) |
| Unlock mode | `-Dfarlands.unlock=true`: render/simulation distance max 96, server view clamp 96, unlimited fluid ticks for new worlds |

## 3. Creating a world

The create-world **FarLands** tab holds the world settings. They are written to
`<world>/farlands.properties` **before terrain generation**. Editing the file while the world is
running has no effect; exit the world, edit, then re-enter.

| Key | Default | Meaning |
|---|---|---|
| `mode` | `aligned` | `vanilla` / `native` / `aligned` (three-state; switching affects only newly generated chunks) |
| `noise` | `mc263` | `pre118` / `post118` / `mc263` / `mc263_debug` / `cwg` |
| `terrain.mode` | `vanilla` | Terrain density chain |
| `terrain.cacheKeys` | `vanilla` | Generation-cache coordinate encoding: `vanilla` / `wide` |
| `fluid_tick_limit` | `2000` | Fluid ticks per game tick; `0` = unlimited |
| `wide_chunk_save` | `false` | Auto-save far-chunk sidecars |
| `replaceDefaultFluid` | `false` | Replace sea-level water |
| `replaceDefaultFluidBlock` | `minecraft:air` | Block to replace water with |
| `replaceUndergroundLava` | `false` | Replace underground lava |
| `replaceUndergroundLavaBlock` | `minecraft:air` | Block to replace lava with |
| `disabledStructureSpawn` | `false` | Disable vanilla structure starts (pre118 already skips them) |
| `disabledEntitySpawn` | `false` | Disable chunk-animal spawns, natural spawning and world-tick natural spawns |
| `exact_terrain` | `false` | High-precision sampling for extreme coordinates |

Noise modes:

| Value | Source | Notes |
|---|---|---|
| `pre118` | 1.12.2 classic terrain | legacy structures (dungeons etc.) not implemented |
| `post118` | 26.2 fold + sampling | a near-world difference of up to 24/20 blocks remains in some saves |
| `mc263` | native 26.3 | cannot reproduce the 26.2 far wall under normal semantics |
| `mc263_debug` | 26.3 + official flags | requires `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true` |
| `cwg` | CubicWorldGen | far lands start at X/Z 12,550,824 and Y 25,101,648 |

**Exact terrain**: with `exact_terrain=true`, sampling switches to the high-precision path once a
scaled coordinate exceeds 2^36. Cost is seconds per chunk at 1e307; default off. Back up worlds
before enabling it.

## 4. Unlock mode (experimental)

```
-Dfarlands.unlock=true
```

- render/simulation distance slider maxima rise from 32/16 to **96**;
- the server `ChunkMap` view-distance clamp is raised from 32 to **96**;
- new worlds without a `fluid_tick_limit` key default to **0 (unlimited)**;
- the vertex-cap lift stays (Java constant); only Vulkan actually bypasses the driver limit;
- off by default; without the flag nothing changes.

Risk: chunk loading is rate-limited, so 96/96 does not fill 37,000 chunks instantly, but the
loaded area keeps growing the longer the world runs. A user run at 96/96 stayed around
1,000-2,000 loaded chunks at 60+ FPS. Low memory can still cause OOM. Use at your own risk.

## 5. Commands

- `/tp <target>`: accepts wide coordinates; the engine moves the origin frame when the target
  leaves the local window.
- `/farlands wide load|read|unload <x> <z>`: far-chunk sidecar operations (with
  `wide_chunk_save`). See the ledger for details.

## 6. Red lines (read before changing settings)

### R1 old epoch config keys
Retired keys (`epoch_x`, `epoch_z`, `auto_relocate`, `archive_dir`, ...) -> `POLICY VIOLATION` ->
world load aborted. Old worlds are not migrated; create a new world.

### R2 invalid config values
Typos, out-of-range values, unknown block IDs -> load aborted. The system does not continue with
a broken config.

### R3 `debug=3` long-term
Very verbose logging. Use briefly for diagnosis, then set it back.

### R4 `fluid_tick_limit=0` in abnormal terrain
Default 2000. Unlimited fluid ticks in abnormal (fluid-heavy) terrain can keep the CPU busy.
Unlock mode defaults new worlds to 0; set it back if that matters to you.

### R5 switching `mode` / `noise` in irreplaceable worlds
Only affects newly generated chunks, so terrain becomes discontinuous. Experiment in new worlds.

### R6 long play far from the origin
Far-domain geometry is heavy; high render distance (especially unlock 96) increases memory and
render load. Short visits are fine; watch memory for long sessions.

## 7. Known limitations

- `pre118` legacy structures (mineshafts, villages, strongholds, scattered structures, ocean monuments, woodland mansions) are not implemented; `pre118` skips modern structure starts. Dungeons, lakes, ores, trees, flora, passive mobs and snow/ice are implemented.
- `post118` still has up to 24/20-block near-world differences in some real saves (not fixed).
- Exact terrain is slow; in-mod single-chunk TERRAIN time for the CWG exact path is about 3.9-5.2 s at 1e15-1.79e308.
- `mc263` cannot reproduce the 26.2 far wall under normal semantics.
- The CWG exact path is verified up to `Double.MAX_VALUE` (~1.79e308) and across the 2^1023 boundary; post118/mc263 exact paths are verified to 1e307.
- 96/96 unlock has no automated in-world test; only user observation and limit/readback checks.

## 8. Troubleshooting

| Symptom | What to do |
|---|---|
| World load aborted, log says `POLICY VIOLATION` | fix the world/global config (bad key or value) |
| No FarLands tab | confirm the mod loaded, remove Fabric API, confirm Minecraft 26.3 |
| Black screen / long load | far chunk generation is slow; turn off `exact_terrain` or lower the distance |
| Unlock has no effect | check the JVM flag is on the game process; the log should show `unlock-v1` lines |
| Vertex-limit warning | use the Vulkan graphics backend |

## 9. Documentation

[CONFIG.en.md](CONFIG.en.md), [STATUS.md](STATUS.md), [WORKFLOW.md](WORKFLOW.md),
[GENERATOR-OPTIONS.md](GENERATOR-OPTIONS.md), [CWG-CONCEPT.md](CWG-CONCEPT.md) and the other CWG
notes. `temp/` holds historical records, not current instructions.
