# MinecraftGeneratorLab

> **GeneratorLab** is a Minecraft 26.3 world-generation studio: an Electron editor
> with templates, node graphs and Java generators; portable and exact profiles;
> neutral generator packages; the H1 patched-world runtime and a generic Fabric
> runtime; version-library installs, world snapshots and a generator manager.
> Design: [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md). Current scope,
> verification evidence and paused boundaries: [docs/STATUS.md](docs/STATUS.md)
> (`GL2.*` entries).

This repository was split out of the FarLands G1.1 repository. It still contains
the underlying H1 patcher and mod; the remainder of this README documents that
foundation. GeneratorLab development happens on this repository only.

## FarLands G1 foundation

> [中文说明](README.zh-CN.md) | **English**
> Version: see repo-root `VERSION` (currently `1.1.0`).

A **Minecraft 26.3** port of the Far Lands toolset, aimed at wide coordinates
(wide identity): no scaling and no fake coordinates, real terrain. The project
ships an ASM patcher (fork jar), a Fabric mod with runtime support, and a
self-contained configuration/UI layer.

> **This is the 1.1.0 stable release.** Some features are marked experimental in
> the [changelog](CHANGELOG.md) and in the manuals. Read
> [docs/USAGE.en.md](docs/USAGE.en.md) before playing far from the origin.

**Player guides**: [English](docs/USAGE.en.md) | [中文](docs/USAGE.md)
**Install**: [INSTALL.md](INSTALL.md) (one page, English + 中文)

## What this project is (and is not)

This repository contains **only original code**: an ASM patcher library, a
standalone CLI, and a Fabric mod with runtime support (mixins + helpers). It
contains **no Minecraft source code, no decompiled output, and no game files**.

The patcher reads class bytes from a Minecraft client jar **you supply
yourself** (your own legitimately obtained copy, downloaded from Mojang) and
rewrites them in place on your machine.

## Features

- **26.3 port toolchain**: an ASM patcher library, a standalone CLI and a
  Fabric mod (mixins + helpers). The fork jar is identity-patched (wide +
  continuity).
- **Noise modes** (`noise`, selected in the create-world screen):
  `pre118` (1.12.2), `post118` (26.2), `mc263` (26.3), `mc263_debug` (26.3
  official far-lands debug flags) and `cwg` (CubicWorldGen).
- **Exact terrain sampling** (`exact_terrain`, default off): high-precision
  sampling at extreme coordinates for `pre118`, `post118`, `mc263` and `cwg`.
- **Wide coordinates**: absolute `BigInteger` identity through terrain
  sampling and storage, a moving-origin local window, and a movable 384-height
  Y window. Wide `/tp` and `/farlands wide load|read|unload` are supported.
- **Create-world options**: replace sea-level water and underground lava with
  a chosen block, disable vanilla structure starts, disable natural entity
  spawning, tune `fluid_tick_limit`.
- **Performance page** (restart required): parallel worldgen, thread count,
  per-tick task cap, prefetch columns, load budget, section precompile and the
  experimental `ten_stack` switch.
- **Unlock mode** (`-Dfarlands.unlock=true`, off by default): render and
  simulation distance up to 96, server view-distance clamp lifted to 96, new
  worlds default to unlimited fluid ticks, and the vertex-cap lift. Use it at
  your own risk; see [CHANGELOG.md](CHANGELOG.md) and
  [docs/CONFIG.en.md](docs/CONFIG.en.md).
- **Configuration with fail-fast policy**: per-world
  `<world>/farlands.properties` and global `config/farlands-g1.properties`,
  with `-Dfarlands.<key>=<value>` JVM overrides. Invalid values and retired
  epoch keys abort the world load (`POLICY VIOLATION`).

## Requirements

- **Minecraft 26.3** and **Fabric Loader 0.19.5**.
- **Java 21 or newer (25 recommended)**. Building requires Gradle (wrapper
  included) and JDK 25.
- Your own legitimately obtained **Minecraft 26.3 client jar**.
- **Do not install Fabric API**: this project is self-contained and its
  mixins conflict with Fabric API. Keep only `farlands-g1-mod-*.jar` (plus
  the patched client jar) in the profile.

## Download

Grab the latest **pre-release** bundle `FarLands-G1-<version>.zip` from the
[Releases](https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases)
page. One archive contains:

- `patcher-cli-<version>.jar` - the command-line patcher for your own client jar
- `farlands-g1-mod-<version>.jar` - the Fabric mod
- `docs/` (player guides) + `INSTALL.md` + `README` + `LICENSE.txt` + `VERSION` + `CHANGELOG.md`

Unzip and follow [INSTALL.md](INSTALL.md). **You do not need to build this
project.**

## Quick install (full steps in INSTALL.md)

1. Back up your 26.3 client jar.
2. Create the fork jar:
   ```
   java -jar patcher-cli-<version>.jar --in "<your 26.3 client jar>" --out "<patched jar>"
   ```
   The CLI enables the required wide + continuity patches by default.
3. Replace the version jar in the Fabric profile with the patched jar.
   Disable your launcher's file integrity verification, and prefer launching
   offline.
4. Put `farlands-g1-mod-<version>.jar` into the profile's `mods/` folder
   (no Fabric API).
5. Launch. The startup banner `[FarLands-G1] <version> ...` shows success.
6. Create a world and use the **FarLands** tab on the create-world screen.

## In-game

- **Teleport**: vanilla `/tp` accepts wide coordinates; the engine moves its
  origin frame to keep the destination inside the local window.
- **Sidecar commands**: `/farlands wide load|read|unload <x> <z>` for the
  opt-in far-chunk sidecar (`wide_chunk_save`). See the manual.
- **Unlock mode**: add `-Dfarlands.unlock=true` to the launcher JVM arguments,
  then set render/simulation distance to 96 in video settings. Without the
  flag the limits remain 32/16 and nothing changes.

## Known limitations

- `pre118` legacy structures (mineshafts, villages, strongholds, scattered
  structures, ocean monuments, woodland mansions) are not implemented; modern
  structure starts are skipped in `pre118`. Dungeons, lakes, ores, trees,
  flora, passive mobs and snow/ice are implemented.
- `post118` still has a near-world difference of up to 24/20 blocks against
  the 26.2 reference in some real saves (not fixed).
- Exact terrain generation is slow (seconds per chunk). The CWG exact path is
  verified up to `Double.MAX_VALUE` (~1.79e308), with in-mod single-chunk
  TERRAIN time about 3.9-5.2 s at 1e15-1.79e308; post118/mc263 exact paths are
  verified to 1e307.
- `96/96` unlock is experimental. Chunk loading is rate-limited, so the loaded
  area grows slowly; memory and tick load depend on how long the world runs.
- `mc263_debug` requires
  `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true`.
- `mc263` cannot reproduce the 26.2 far-lands wall under normal semantics;
  this is recorded in [docs/STATUS.md](docs/STATUS.md).

## Build from source (developers only)

```
gradlew clean build
```

Artifacts land in `patcher-cli/build/libs/` and `mod/build/libs/`. Only
needed if you want to change the code or compile it yourself.

## Documentation

- [INSTALL.md](INSTALL.md) - one-page install (English + 中文)
- [docs/USAGE.en.md](docs/USAGE.en.md) / [docs/USAGE.md](docs/USAGE.md) -
  player guides (features, commands, configuration entry point, safety rules)
- [docs/CONFIG.en.md](docs/CONFIG.en.md) / [docs/CONFIG.md](docs/CONFIG.md) -
  configuration reference, presets, performance keys and unlock mode
- [docs/STATUS.md](docs/STATUS.md) - the single workstream ledger (all
  verification evidence and known limitations)
- [docs/WORKFLOW.md](docs/WORKFLOW.md) - build/test/deploy workflow
- [docs/GENERATOR-OPTIONS.md](docs/GENERATOR-OPTIONS.md) - noise/generator
  design record
- [docs/PRECISION-SAMPLING.md](docs/PRECISION-SAMPLING.md) - precision
  sampling design note
- CWG notes: [docs/CWG-CONCEPT.md](docs/CWG-CONCEPT.md),
  [docs/CWG-0-to-1.md](docs/CWG-0-to-1.md),
  [docs/CWG-PREREQ-0-to-1.md](docs/CWG-PREREQ-0-to-1.md),
  [docs/CAUSE-READING-GUIDE.md](docs/CAUSE-READING-GUIDE.md)
- [temp/](temp/) - archived design/process notes from earlier rounds
  (historical, not current instructions)
- [AGENTS.md](AGENTS.md) - binding working rules (R7-R12) and the five iron
  rules

## License

MIT. This project ships no Minecraft assets; all Minecraft code is patched
locally on the user's machine from the user's own copy.
