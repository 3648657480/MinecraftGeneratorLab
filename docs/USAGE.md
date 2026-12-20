# FarLands G1 使用手册

> 版本：见仓库根目录 `VERSION`（当前 `1.1.0`）。
> 安装：[INSTALL.md](../INSTALL.md)　配置：[CONFIG.md](CONFIG.md)　台账：[STATUS.md](STATUS.md)
> 原则（R8）：先写预期再看结果；不验证的结论不算数。本文所有“已验证”项的证据都在 `STATUS.md`。

> **H1 v2（2026-12-20，in progress，部分覆盖本文旧 §5.1）**：v2 定稿见
> [GENERATORLAB-V2.md](GENERATORLAB-V2.md)，证据见 `STATUS.md` 的 `GL2.*`。变化：`noise` 统一为
> provider，`pre118/post118/mc263/mc263_debug/cwg` 与自定义生成器同级；自定义生成器选择用
> `noise=lab:<id>@<bundleHash>`（不再用 `noise=generatorlab` + `generatorlab.generator`）；
> `generatorlab_runtime` 1.1.0 是原版 26.3 Fabric 通用 runtime，读
> `<版本目录>/generatorlab/packages/<id>/<bundleHash>/`（或 `-Dfarlands.generatorlab.home`），
> 单包自动、多包用 `config/generatorlab.properties` 的 `generator=<id>`；编辑器模板/节点图有
> `exact|portable` 两套并行精度、模板可成对创建，预览坐标用 BigInt 十进制字符串。§5.1 的
> 旧“只 portable / 旧配置键 / 独立导出 jar 主路径”描述以 v2 为准。

## 1. 安装

完整步骤见 [INSTALL.md](../INSTALL.md)，要点：

- Minecraft **26.3**、Fabric Loader **0.19.5**、Java **21+**（推荐 25）；
- 用 `patcher-cli-<版本>.jar` 给自己的 26.3 客户端 jar 打补丁，替换版本 jar；
- `farlands-g1-mod-<版本>.jar` 放入 `mods/`；**不要装 Fabric API**；
- 关闭启动器完整性校验，建议离线启动；
- 日志出现 `[FarLands-G1] <版本> ...` 即加载成功。

## 2. 功能总览

| 功能 | 说明 |
|---|---|
| 噪声模式 `noise` | `pre118`（1.12.2）、`post118`（26.2）、`mc263`（26.3）、`mc263_debug`（26.3 官方调试旗标）、`cwg`（CubicWorldGen） |
| 精确地形 `exact_terrain` | 缩放后坐标绝对值超过 2^36 时启用高精度采样（默认关） |
| 宽坐标 | 绝对 `BigInteger` 坐标贯穿采样/存储；滑动原点局部窗口；可移动的 384 高度 Y 窗口 |
| 远域传送 | 原版 `/tp`（宽坐标）、`/farlands wide load|read|unload` |
| 创建世界选项 | 水/熔岩替换、关闭结构起点、关闭自然生物生成、流体 tick 上限 |
| 性能设置页 | 并行生成、线程数、任务上限、预取列、加载预算、区段预编译、`ten_stack`（实验） |
| 解锁模式 | `-Dfarlands.unlock=true`：渲染/模拟距离上限 96、服务端视距 clamp 96、新世界流体不限 |

## 3. 创建世界

创建世界界面的 **FarLands** 标签页提供全部世界级设置；这些值在**地形生成之前**写入
`<世界>/farlands.properties`。世界运行中改文件不会热生效，请退出世界后修改再进入。

| 键 | 默认 | 说明 |
|---|---|---|
| `mode` | `aligned` | `vanilla` / `native` / `aligned`（三状态；切换只影响新生成区块） |
| `noise` | `mc263` | `pre118` / `post118` / `mc263` / `mc263_debug` / `cwg` |
| `terrain.mode` | `vanilla` | 地形密度链选择 |
| `terrain.cacheKeys` | `vanilla` | 生成缓存坐标编码：`vanilla` / `wide` |
| `fluid_tick_limit` | `2000` | 每 tick 流体 tick 上限；`0` = 不限 |
| `wide_chunk_save` | `false` | 远区块侧车自动保存 |
| `replaceDefaultFluid` | `false` | 替换海平面水 |
| `replaceDefaultFluidBlock` | `minecraft:air` | 水替换成的方块 |
| `replaceUndergroundLava` | `false` | 替换地底熔岩 |
| `replaceUndergroundLavaBlock` | `minecraft:air` | 熔岩替换成的方块 |
| `disabledStructureSpawn` | `false` | 关闭原版结构起点（pre118 原本就跳过） |
| `disabledEntitySpawn` | `false` | 关闭区块生成动物、自然刷怪、世界 tick 自然生成 |
| `exact_terrain` | `false` | 远域高精度采样 |

噪声模式：

| 值 | 来源 | 备注 |
|---|---|---|
| `pre118` | 1.12.2 经典地形 | 旧版结构（地牢等）未实现 |
| `post118` | 26.2 折叠与采样 | 近域仍有最多 24/20 格差异未修 |
| `mc263` | 26.3 原生 | 正常语义下无法复现 26.2 远域墙 |
| `mc263_debug` | 26.3 + 官方旗标 | 需要 `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true` |
| `cwg` | CubicWorldGen | X/Z 远域起点 12,550,824；Y 25,101,648 |

**精确地形**：`exact_terrain=true` 时，缩放坐标超过 2^36 后切换到高精度路径。代价是每区块数秒
（1e307 量级），默认关闭。启用前先备份世界。

## 4. 解锁模式（实验性）

```
-Dfarlands.unlock=true
```

- 渲染距离 / 模拟距离滑块上限从 32/16 抬到 **96**；
- 服务端 `ChunkMap` 视距 clamp 从 32 抬到 **96**；
- 缺少 `fluid_tick_limit` 键的新世界默认 **0（不限）**；
- 保留顶点上限提升（Java 常量），但只有 Vulkan 下才真正绕过驱动限制；
- 默认关闭；不加旗标时所有行为与之前相同。

风险：区块加载是限速的，所以 96/96 不会瞬间塞满 3.7 万区块；但运行越久，已加载区域越大。
用户实机 96/96 约 1,000–2,000 区块、60+ FPS。内存不足时可能 OOM。风险自担。

## 5. 命令

- `/tp <目标>`：支持宽坐标；目标超出局部窗口时会移动原点帧。
- `/farlands wide load|read|unload <x> <z>`：更新手札里说明的远区块侧车操作（配合
  `wide_chunk_save`）。`read` 只读已保存的侧车。

## 5.1 GeneratorLab（H1）

H1 的 GeneratorLab 允许用声明式模板、节点图或 Java 源码自制密度生成器并加载到主世界。
完整设计见 [GENERATORLAB.md](GENERATORLAB.md)，实现证据见 [STATUS.md](STATUS.md) 的
`GL.*` 条目。v1 只替换主世界 `finalDensity`（密度=正实心、非正空气/流体），群系、表层、
雕刻、含水层与地物仍走 mc263；生成器按方块求值，**没有**插值包装，也没有用户生成器的
H1-exact 大坐标路径。

**桌面编辑器**（`editor/`，Electron + TypeScript，独立进程；不修改运行中的世界）：

```powershell
cd C:\Project-H1
.\gradlew.bat --offline :generatorlab-core:installDist :generatorlab-standalone:build
cd editor
npm install
npm start
```

- ① 调参 **Tune**：打开随附预设（`rolling_hills` / `floating_isles` / `ridge_range`）或已保存实例，
  只调整 schema 暴露的参数；改动后另存为新实例，不覆盖预设。
- ② 模板 **Template**：选官方模板（当前 `heightfield.fbm`、`island.fbm3d`、`mountain.ridged`）
  新建完整密度生成器实例；参数表单由核心 `templates` schema 自动生成，预览 XY/XZ 双画布
  并支持鼠标悬停读密度。
- ③ 编写 **Author**：节点图（`generatorlab.graph/1`，17 种节点）或 Java 源码（只针对
  `com.generatorlab.api` 兼容层；进入 Java 子页会弹未沙箱安全提示，必须勾选知悉才能继续）。
  从 Tune/Template 的“升层到 Author ▸”得到 Java 源码快照。

**安装到世界**：编辑器“安装到世界…”或 `generatorlab-core compile <instance|graph|doc> --out <bundle>`
后把 bundle 放到 `<world>/generatorlab/<id>/`，并在 `<world>/farlands.properties` 写
`noise=generatorlab` 与 `generatorlab.generator=<id>`。世界首次成功加载写
`<world>/generatorlab/bound.json`；之后缺包、class/文档哈希不符、或绑定到不同构建都会以
`POLICY VIOLATION` 拒绝加载。只在世界创建时绑定，**要换生成器请用新世界**（已生成区块不会
重建）。v1 `noise=generatorlab` 固定 mc263 折叠/采样，不能与 `exact_terrain=true` 同用。

**导出独立模组**：编辑器“导出独立模组…”或核心
`export <project> --runtime generatorlab-standalone/build/libs/generatorlab-standalone-*.jar --out <jar>`。
导出物是自包含 Fabric 模组（`generatorlab_export`），目标 **Minecraft 26.3 + Fabric Loader 0.19.5+**，
不依赖 H1/G1 或 Fabric API。它只接受 portable 生成器；只替换主世界 `finalDensity`；只对新世界
生效（旧世界跳过，不写标记），世界绑定到 `generatorlab-export/binding.json`。每个游戏实例
只应安装一个导出模组（固定 mod id，第二个会被 Fabric Loader 当作重复 mod 拒绝）。

**已知边界**：`terrain.cwg4` 模板（对照内建 cwg 密度链）未实现；手写 Java 黑盒节点与任意
Java→节点图反解析未实现；Electron 安装包打包与错误 MC 版本/重复 mod 的独立双装试次未做。
导出/验收使用 Fabric Loom 的干净运行环境（未打补丁 MC 26.3，仅 `generatorlab_export`），
不是图形客户端。

## 6. 红线（先读再调）

### R1 旧 epoch 配置键
旧键（`epoch_x`、`epoch_z`、`auto_relocate`、`archive_dir` 等）出现 → `POLICY VIOLATION` →
世界加载中止。旧世界不迁移，请新建世界。

### R2 非法配置值
拼写错误、越界值、非法方块 ID → 中止加载。系统不会带着错误配置继续跑。

### R3 `debug=3` 长期开启
大量日志。只用于短时诊断，用完调回。

### R4 `fluid_tick_limit=0` 在异常地形
默认 2000。流体不限在异常地形（大量流体）下会持续占满 CPU。解锁模式会默认把新世界设为 0，
如在意性能请手动改回。

### R5 在不可替代存档里切换 `mode` / `noise`
只影响新生成区块，新旧地形会不连续。实验请用新世界。

### R6 在远域长时间游玩
远域几何很重；高视距（尤其解锁 96）会显著增加内存与渲染负担。短看可以，长玩注意监控内存。

## 7. 已知限制

- `pre118` 未实现旧版结构（矿井、村庄、要塞、零散遗迹、海底神殿、林地府邸）；`pre118` 跳过现代结构起点。
  旧版地牢、湖泊、矿脉、树、花草、生物与冰雪已实现。
- `post118` 某些真实存档存在最多 24/20 格的近域差异（未修）。
- 精确地形慢；CWG 精确路径模组内单区块 TERRAIN 约 3.9–5.2 s（1e15–1.79e308 量级）。
- `mc263` 正常语义无法复现 26.2 远域墙。
- CWG 精确路径已验证到 `Double.MAX_VALUE`（约 1.79e308）并跨过 2^1023 边界；post118／mc263 精确路径已验证到 1e307。
- 96/96 解锁未做自动化实机测试；仅用户实机观察与上限/读回验证。

## 8. 故障排查

| 现象 | 处理 |
|---|---|
| 世界加载中止，日志 `POLICY VIOLATION` | 检查世界/全局配置，修正非法键或值 |
| 没有 FarLands 标签页 | 确认 mod 已加载；移除 Fabric API；检查版本是否 26.3 |
| 进世界黑屏/加载很久 | 远域区块生成慢；关掉 `exact_terrain` 或降低视距 |
| 解锁失效 | 检查 JVM 参数是否加在**游戏进程**上，日志应有 `unlock-v1` 行 |
| 顶点限制警告 | 使用 Vulkan 图形后端 |

## 9. 文档

[CONFIG.md](CONFIG.md)（逐项配置）、[STATUS.md](STATUS.md)（台账与证据）、
[WORKFLOW.md](WORKFLOW.md)（构建流程）、[GENERATOR-OPTIONS.md](GENERATOR-OPTIONS.md)（噪声设计）、
[CWG-CONCEPT.md](CWG-CONCEPT.md) 等 CWG 笔记。`temp/` 下为历史记录，不是当前操作说明。
