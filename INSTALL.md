# Install FarLands G1 1.1.0-beta.1

> Full manual: [docs/USAGE.en.md](docs/USAGE.en.md) / [中文](docs/USAGE.md)
> Configuration: [docs/CONFIG.en.md](docs/CONFIG.en.md) / [中文](docs/CONFIG.md)

This is a pre-release. Read the known limitations in [CHANGELOG.md](CHANGELOG.md).

## Requirements

- Minecraft **26.3**, Fabric Loader **0.19.5**, Java **21+** (25 recommended).
- A **named/mojmap 26.3 client jar** (for example the `26.3` version jar of
  your Fabric profile), and your own legitimate game copy.
- The bundle `FarLands-G1-1.1.0-beta.1.zip` containing
  `patcher-cli-1.1.0-beta.1.jar`, `farlands-g1-mod-1.1.0-beta.1.jar`, docs and
  this file.
- **Do not install Fabric API.** This project is self-contained and its mixins
  conflict with Fabric API.

## Steps

1. **Back up** the 26.3 version jar (`26.3.jar` -> `26.3.jar.bak`).
2. **Patch** your own client jar (the output path must not exist):
   ```
   java -jar patcher-cli-1.1.0-beta.1.jar --in "path/to/26.3.jar" --out "path/to/26.3-fork.jar"
   ```
   Recent Java may be needed for the `java` on PATH; use the full JDK 21+ path
   if `java -version` reports 1.8. The CLI enables the required wide + continuity
   patches by default.
3. **Replace** the profile's version jar with `26.3-fork.jar` (keep the fork's
   own backup). Disable the launcher's file integrity verification, and prefer
   launching offline - the jar is no longer Mojang-signed.
4. **Mod**: put `farlands-g1-mod-1.1.0-beta.1.jar` into the profile's `mods/`
   folder. Do not add Fabric API.
5. **Launch** with Fabric Loader 0.19.5 for Minecraft 26.3. The log/banner
   `[FarLands-G1] 1.1.0-beta.1 ...` means the mod loaded.
6. **Create a world** and use the **FarLands** tab on the create-world screen
   (mode, noise, exact terrain, fluid/lava replacement, spawn switches, ...).

## Optional: unlock mode (experimental)

Add the JVM argument `-Dfarlands.unlock=true` in the launcher, then set the
render/simulation distance in video settings (max 96). New worlds default to
`fluid_tick_limit=0` while the flag is on. Only Vulkan can actually lift the
vertex cap. Without the flag, distances stay at 32/16.

---

# 安装 FarLands G1 1.1.0-beta.1（中文）

> 完整手册：[docs/USAGE.md](docs/USAGE.md)
> 配置：[docs/CONFIG.md](docs/CONFIG.md)

这是预发布版。已知限制见 [CHANGELOG.md](CHANGELOG.md)。

## 环境要求

- Minecraft **26.3**、Fabric Loader **0.19.5**、Java **21+**（推荐 25）。
- 你自己合法获得的 **26.3 命名（mojmap）客户端 jar**（例如 Fabric 版本目录里的
  `26.3.jar`）。
- 分发包 `FarLands-G1-1.1.0-beta.1.zip`，内含
  `patcher-cli-1.1.0-beta.1.jar`、`farlands-g1-mod-1.1.0-beta.1.jar`、文档与本文件。
- **不要安装 Fabric API**：本项目自包含，且其 mixin 与 Fabric API 冲突。

## 步骤

1. **备份** 26.3 版本 jar（`26.3.jar` → `26.3.jar.bak`）。
2. **打补丁**（输出路径不能已存在）：
   ```
   java -jar patcher-cli-1.1.0-beta.1.jar --in "<你的 26.3.jar>" --out "<输出 fork jar>"
   ```
   如果 `java -version` 显示 1.8，请改用 JDK 21+ 的完整路径。命令行默认开启所需的
   wide + continuity 补丁。
3. 用 fork jar 替换版本目录中的版本 jar。关闭启动器的文件完整性校验，建议离线启动
   （fork 已不再带 Mojang 签名）。
4. 把 `farlands-g1-mod-1.1.0-beta.1.jar` 放入该版本的 `mods/`；不要放 Fabric API。
5. 用面向 Minecraft 26.3 的 Fabric Loader 0.19.5 启动。日志出现
   `[FarLands-G1] 1.1.0-beta.1 ...` 即模组已加载。
6. 创建世界，使用创建世界界面的 **FarLands** 标签页（模式、噪声、精确地形、流体/熔岩替换、
   spawn 开关等）。

## 可选：解锁模式（实验性）

在启动器 JVM 参数里加 `-Dfarlands.unlock=true`，再到视频设置把渲染/模拟距离调到 96（上限 96）。
开启时新世界默认 `fluid_tick_limit=0`。顶点上限只在 Vulkan 下真正解除。不加旗标时距离上限
仍是 32/16。
