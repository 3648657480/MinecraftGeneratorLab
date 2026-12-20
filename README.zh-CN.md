# FarLands G1

> **中文** | [English](README.md)
> 版本：见仓库根目录 `VERSION`（当前 `1.1.0`）。

一个面向**宽坐标**（wide identity）的 **Minecraft 26.3** 远域工具集：不缩放、不伪造坐标、真实地形。
项目包含 ASM 补丁器（fork jar）、Fabric 模组与运行时支持、配置与创建世界界面。

> **这是 1.1.0 正式版。** 部分功能在 [CHANGELOG.md](CHANGELOG.md) 与手册中标为实验性。
> 远离原点游玩前，请先读 [docs/USAGE.md](docs/USAGE.md)。

> **H1 v2（in progress，2026-12-20）**：GeneratorLab 已按 [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md)
> 改造：`noise=lab:<id>@<bundleHash>` 与内建噪声同层；`exact`/`portable` 并行精度覆盖 Java、节点图、
> 模板；版本目录包库 `<versionDir>/generatorlab/packages`；通用 `generatorlab_runtime` 1.1.0
> 可在未打补丁 MC 26.3 Fabric 读取同一 neutral 包。验收进行中，边界见 `docs/STATUS.md` GL2.*。

**玩家手册**：[中文](docs/USAGE.md) | [English](docs/USAGE.en.md)
**安装**：[INSTALL.md](INSTALL.md)（一页，中文 + English）

## 这是什么（以及不是什么）

本仓库只包含**原创代码**：ASM 补丁库、独立命令行工具、以及带运行时支持（mixin + 辅助类）的
Fabric 模组。**不包含** Minecraft 源码、反编译输出或游戏文件。

补丁器读取**你自己合法获得的** Minecraft 客户端 jar（从 Mojang 下载），在你的机器上原地改写。

## 功能

- **26.3 移植工具链**：ASM 补丁库、命令行补丁器、Fabric 模组。fork jar 做身份补丁（wide + continuity）。
- **噪声模式**（`noise`，创建世界界面选择）：
  `pre118`（1.12.2）、`post118`（26.2）、`mc263`（26.3）、`mc263_debug`（26.3 官方远域调试旗标）、
  `cwg`（CubicWorldGen）。
- **精确地形采样**（`exact_terrain`，默认关闭）：在极端坐标上对 `pre118`、`post118`、`mc263` 与
  `cwg` 启用高精度采样。
- **GeneratorLab（H1）**：桌面 Electron 编辑器（`editor/`，三层：调参 Tune / 模板 Template /
  编写 Author 节点图与 Java 源码）+ 无头 `generatorlab-core` + `generatorlab-api` 兼容层；
  可把 portable 密度生成器安装到 H1 世界（`noise=generatorlab` + `generatorlab.generator`），
  或导出为不依赖 H1 的独立 Fabric 模组（MC 26.3 + Fabric Loader 0.19.5+）。详见
  [docs/GENERATORLAB.md](docs/GENERATORLAB.md) 与 [docs/USAGE.md](docs/USAGE.md) §5.1。
  v1 只自定义 `finalDensity`；仅 portable，不含 H1-exact 用户生成器。
- **宽坐标**：绝对坐标以 `BigInteger` 贯穿地形采样与存储；滑动原点局部窗口；可上下移动的
  384 高度 Y 窗口。支持远域 `/tp` 与 `/farlands wide load|read|unload`。
- **创建世界选项**：替换海平面水与地底熔岩、关闭原版结构起点、禁用自然生物生成、调整
  `fluid_tick_limit`。
- **性能设置页**（需重启）：并行世界生成、线程数、每 tick 任务上限、预取列数、加载预算、
  区段预编译，以及实验性的 `ten_stack` 开关。
- **解锁模式**（`-Dfarlands.unlock=true`，默认关闭）：渲染/模拟距离上限到 96，服务端视距 clamp
  抬到 96，新世界默认不限流体 tick，并保留顶点上限提升。风险自担；见
  [CHANGELOG.md](CHANGELOG.md) 与 [docs/CONFIG.md](docs/CONFIG.md)。
- **配置失败即中止**：每世界 `<世界>/farlands.properties` 与全局
  `config/farlands-g1.properties`，支持 `-Dfarlands.<键>=<值>` JVM 覆盖。非法值与退役 epoch 键
  会中止世界加载（`POLICY VIOLATION`）。

## 环境要求

- **Minecraft 26.3** 与 **Fabric Loader 0.19.5**。
- **Java 21 或更新（推荐 25）**。构建需要 Gradle（仓库自带 wrapper）与 JDK 25。
- 你自己的 **Minecraft 26.3 客户端 jar**。
- **不要安装 Fabric API**：本项目自包含，且其 mixin 与 Fabric API 冲突。mods 里只保留
  `farlands-g1-mod-*.jar`（以及打过补丁的版本 jar）。

## 下载

从 [Releases](https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases) 下载最新的
**预发布**分发包 `FarLands-G1-<版本>.zip`。一个压缩包内含：

- `patcher-cli-<版本>.jar` —— 给你的客户端 jar 打补丁的命令行工具
- `farlands-g1-mod-<版本>.jar` —— Fabric 模组
- `docs/`（玩家指南）+ `INSTALL.md` + `README` + `LICENSE.txt` + `VERSION` + `CHANGELOG.md`

解压后按 [INSTALL.md](INSTALL.md) 操作。**无需自行构建。**

## 快速安装（完整步骤见 INSTALL.md）

1. 备份你的 26.3 客户端 jar。
2. 生成 fork jar：
   ```
   java -jar patcher-cli-<版本>.jar --in "<你的 26.3 客户端 jar>" --out "<输出 jar>"
   ```
   命令行默认已开启所需的 wide + continuity 补丁。
3. 用 fork jar 替换 Fabric 版本目录中的版本 jar；关闭启动器的文件完整性校验，建议离线启动。
4. 把 `farlands-g1-mod-<版本>.jar` 放入该版本的 `mods/`（不要装 Fabric API）。
5. 启动；出现 `[FarLands-G1] <版本> ...` 横幅即成功。
6. 创建世界，使用创建世界界面的 **FarLands** 标签页。

## 游戏内

- **传送**：原版 `/tp` 支持宽坐标；引擎会移动原点帧，使目标落在局部窗口内。
- **侧车命令**：`/farlands wide load|read|unload <x> <z>`（配合 `wide_chunk_save`）。
- **解锁模式**：在启动器 JVM 参数里加 `-Dfarlands.unlock=true`，再到视频设置把渲染/模拟距离
  调到 96。不加旗标时上限仍是 32/16，行为不变。

## 已知限制

- `pre118` 未实现旧版结构（矿井、村庄、要塞、零散遗迹、海底神殿、林地府邸）；`pre118` 跳过现代结构起点。
  旧版地牢、湖泊、矿脉、树、花草、生物与冰雪已实现。
- `post118` 在某些真实存档里对 26.2 参照仍有最多 24/20 格的近域差异（未修）。
- 精确地形生成很慢（每区块数秒）；CWG 精确路径已验证到 `Double.MAX_VALUE`（约 1.79e308），
  模组内单区块 TERRAIN 约 3.9–5.2 s（1e15–1.79e308 量级）；post118／mc263 精确路径已验证到 1e307。
- 96/96 解锁是实验性的。区块加载速度有限，已加载区域增长缓慢；内存与 tick 负担取决于运行时长。
- `mc263_debug` 需要
  `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true`。
- `mc263` 在正常语义下无法复现 26.2 远域墙；记录见 [docs/STATUS.md](docs/STATUS.md)。

## 从源码构建（仅开发者）

```
gradlew clean build
```

产物在 `patcher-cli/build/libs/` 与 `mod/build/libs/`。

GeneratorLab 还有独立的无头核心与编辑器：

```
gradlew.bat :generatorlab-core:installDist :generatorlab-standalone:build
cd editor && npm install && npm start
```

导出独立模组使用核心 CLI `export <project> --runtime generatorlab-standalone/build/libs/generatorlab-standalone-*.jar --out <jar>`
或编辑器的“导出独立模组…”。核心测试在 `generatorlab-core/build/test-results/`；用法与已知边界见
[docs/USAGE.md](docs/USAGE.md) §5.1。

## 文档

- [INSTALL.md](INSTALL.md) —— 一页安装（中文 + English）
- [docs/USAGE.md](docs/USAGE.md) / [docs/USAGE.en.md](docs/USAGE.en.md) —— 玩家手册（功能、命令、
  配置入口、安全红线）
- [docs/CONFIG.md](docs/CONFIG.md) / [docs/CONFIG.en.md](docs/CONFIG.en.md) —— 配置参考、预设、
  性能键与解锁模式
- [docs/STATUS.md](docs/STATUS.md) —— 唯一工作台账（全部验收证据与已知限制）
- [docs/WORKFLOW.md](docs/WORKFLOW.md) —— 构建/测试/部署流程
- [docs/GENERATOR-OPTIONS.md](docs/GENERATOR-OPTIONS.md) —— 噪声/生成器设计记录
- [docs/PRECISION-SAMPLING.md](docs/PRECISION-SAMPLING.md) —— 精度采样设计记录
- CWG 笔记：[docs/CWG-CONCEPT.md](docs/CWG-CONCEPT.md)、
  [docs/CWG-0-to-1.md](docs/CWG-0-to-1.md)、
  [docs/CWG-PREREQ-0-to-1.md](docs/CWG-PREREQ-0-to-1.md)、
  [docs/CAUSE-READING-GUIDE.md](docs/CAUSE-READING-GUIDE.md)
- [temp/](temp/) —— 历史设计/过程记录（仅存档，不是当前操作说明）
- [AGENTS.md](AGENTS.md) —— 约束性工作准则（R7–R12）与五条铁律

## 许可

MIT。本项目不附带任何 Minecraft 素材；所有 Minecraft 代码都在用户机器上由用户自己的副本本地打补丁。
