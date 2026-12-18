# FarLands G1 使用手册

> 版本：见仓库根目录 `VERSION`（当前 `1.1.0`）。
> 安装：[INSTALL.md](../INSTALL.md)　配置：[CONFIG.md](CONFIG.md)　台账：[STATUS.md](STATUS.md)
> 原则（R8）：先写预期再看结果；不验证的结论不算数。本文所有“已验证”项的证据都在 `STATUS.md`。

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
