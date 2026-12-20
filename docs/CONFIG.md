# FarLands G1 配置文件指南

> 版本：见仓库根目录 `VERSION`（唯一权威）
> 文体：严格尊重体。本文档是配置的唯一参考：全局模板、创建世界标签页、世界文件与逐项详解。
> 每条后果均标注验证状态。未验证项按红线对待。
> 文中的红线编号（R1-R6）见 [USAGE.md](USAGE.md)。

> **H1 v2 配置变化（2026-12-20）**：`noise=lab:<id>@<bundleHash>` 是自定义生成器的新选择
> （64 hex bundleHash）；`noise=generatorlab`、`generatorlab.generator` 已退役并拒绝。
> `exact_terrain=true` 对 lab provider 允许。生成器包在
> `<版本目录>/generatorlab/packages/<id>/<bundleHash>/`；`-Dfarlands.generatorlab.home=<dir>`
> 直接指定 generatorlab 根；`-Dfarlands.exact_terrain=true` 可覆盖世界设置并在新世界落盘。
> 原版 runtime 多包用 `<实例>/config/generatorlab.properties: generator=<id>`。详见
> [GENERATORLAB-V2.md](GENERATORLAB-V2.md) 与 `STATUS.md` GL2.*。
>
> **当前阶段**：epoch 架构（本地域 / 真实原点 / 归档重定位）已整体退役。配置分成两套**互不重叠**的键：
> - **世界键**（写入 `<世界>\farlands.properties`）：`mode`、`noise`、`terrain.mode`、`terrain.cacheKeys`、`fluid_tick_limit`、`wide_chunk_save`、`replaceDefaultFluid`、`replaceDefaultFluidBlock`、`replaceUndergroundLava`、`replaceUndergroundLavaBlock`、`disabledStructureSpawn`、`disabledEntitySpawn`、`exact_terrain`
> - **全局键**（只写入 `config\farlands-g1.properties`）：`debug`、`f3_*`、`far_*`、`testgen*`、`worldgen_max_batches`，以及性能键 `worldgen_parallel`、`worldgen_threads`、`worldgen_max_tasks_per_tick`、`load_columns`、`load_budget_ms`、`section_precompile`、`ten_stack`
>
> **世界文件里出现任何一个旧 epoch 键 → `POLICY VIOLATION` → 世界加载中止**（fail-fast，不静默忽略）。
> 世界文件里出现全局键 → **忽略并提示**（不会生效）。旧世界不迁移。

---

## 0. 文件基础

配置有三个来源，两套键各自独立：

```
JVM 覆盖    -Dfarlands.<key>=<value>              进程启动时
  > 世界文件  <世界目录>\farlands.properties        世界加载时（只读世界键）
  > 全局模板  config\farlands-g1.properties         模组初始化时创建（只读全局键）
```

### 0.1 全局模板

文件位置：`config\farlands-g1.properties`（Fabric 配置目录）。

生成时机：**模组初始化时**（任何世界存在之前）自动创建，带注释的默认值。

作用：存放**机器级**设置——日志级别与整个测试工具（`testgen*`）。**不包含任何世界键**：
新世界的 `mode` / `fluid_tick_limit` 由世界默认值或创建世界页签决定。

| 状态 | 行为 |
|---|---|
| 文件不存在 | 自动创建（带默认值） |
| 文件存在但缺键 | 启动时补写缺失键（保留已有值） |
| 文件含世界键 | 忽略并提示（世界键按世界存放） |

### 0.2 创建世界标签页

创建世界界面的 FarLands 页签提供 `mode`、`noise`、`fluid_tick_limit`、`wide_chunk_save`，以及流体替换、结构生成和自然生物生成选项。

**执行**：世界创建时，这些值在**地形生成之前**写入 `<世界>\farlands.properties`。
若页签从未改动，世界使用默认值，包括 `mode=aligned`、`noise=mc263` 和 `fluid_tick_limit=2000`。

测试工具不在这里：全部 `testgen*` 选项位于标题页的**全局设置**界面（写入全局模板）。

### 0.3 世界文件

文件位置：`<世界目录>\farlands.properties`。只存放世界键。

| 状态 | 行为 |
|---|---|
| 文件不存在 | 世界加载时使用世界默认值（新世界） |
| 文件存在但缺键 | 缺失键取默认值 |
| 文件含全局键 | **忽略并提示**（全局设置见 §0.1） |
| 文件存在但读取失败 | **`POLICY VIOLATION` → 世界加载中止**（不回落默认值）|
| 文件存在且格式错误 | **`POLICY VIOLATION` → 世界加载中止**（见 USAGE R2） |
| 文件含旧 epoch 键 | **`POLICY VIOLATION` → 世界加载中止**（见 §0.6） |

### 0.4 生效时机

**配置绝不在运行中的世界内改动。**

| 来源 | 生效时机 |
|---|---|
| 创建世界标签页 | 世界创建时（地形生成前写入世界文件） |
| 世界文件 | 世界加载时（退出到主菜单再进入即可，不必重启进程） |
| 全局模板 | 控制日志、F3、测试工具与性能设置；不影响世界地形/流体 |
| JVM 覆盖 | 进程启动时（不落盘） |

### 0.5 备份

**执行**：编辑前复制一份 `farlands.properties.bak`。

原因：格式错误会导致世界加载中止；有备份可立即回退。

### 0.6 已退役的 epoch 键（出现即中止）

下列键随 epoch 架构整体移除：

```
epoch_x  epoch_z  auto_relocate  relocate_margin  archive_dir
worldgen_sample_mode  worldgen_sample_clamp  worldgen_far_threshold
pro_sample_offset_x  pro_sample_offset_z  pro_sample_scale  spawnset
```

**规则**：世界文件里出现上面任何一个键 → `POLICY VIOLATION` → 抛
`FarConfig.ConfigException` → 世界加载中止。系统**不会**静默忽略旧键，也不会退回默认值。

**为什么**：这些键描述的是已经不存在的本地域 / 原点 / 归档语义。继续按旧值运行，
会让引擎以错误的假设解释旧存档；中止加载是唯一能保证"不带着误解继续跑"的做法。

**旧世界**：不提供迁移。epoch 时代的世界按本地域 + 原点存储，当前引擎没有这套概念；
即使手动删掉旧键让它加载，也不能保证旧区块被正确解释。请新建世界（也就不会再遇到旧键）。

---

## 1. 逐项详解

### 世界生成选项

| 世界键 | 默认值 | 效果 |
|---|---|---|
| `exact_terrain` | `false` | 为 pre118、cwg 和现代噪声启用远域精确坐标与饱和晶格采样，可在创建世界的 FarLands 页签选择 |
| `replaceDefaultFluid` | `false` | 替换主世界新生成区块中的海平面水 |
| `replaceDefaultFluidBlock` | `minecraft:air` | 海平面水的目标方块 |
| `replaceUndergroundLava` | `false` | 替换主世界新生成区块中海平面以下的熔岩 |
| `replaceUndergroundLavaBlock` | `minecraft:air` | 地底熔岩的目标方块 |
| `disabledStructureSpawn` | `false` | 停止创建新的原版结构起点 |
| `disabledEntitySpawn` | `false` | 禁用区块生成动物、常规自然刷怪与按世界 tick 的特殊自然生成 |
| `generatorlab.generator` | 空 | `noise=generatorlab` 时必填：`<world>/generatorlab/<id>/` 冻结生成器包 id（`[a-z][a-z0-9_]{1,31}`）；v1 只支持 portable；详见 [GENERATORLAB.md](GENERATORLAB.md) |

`exact_terrain` 接受 `true` 或 `false`。在 `pre118`、`post118`、`mc263`、其调试模式与 `cwg` 中，任一缩放后采样轴绝对值严格超过 2^36 时启用。pre118 按八度检查 X/Z，保留 int32 晶格饱和和回绕，极大的密度按区块统一缩放后进入 double 插值。现代混合噪声的默认水平比例为 171.103，沿用该模式的折叠及 int32 晶格饱和规则，极大的结果进入 float 密度图前保留符号并限制幅值。CWG 按四路噪声各自最高阶的缩放坐标检查三轴（X/Z 首个触发方块坐标约 401,626,370，Y 约 803,252,740）；使用同一张梯度表、哈希、八度顺序与 int32 饱和，精确计算完整密度链后再缩放入 float。精确路径不用有符号 1024 位整数容器，坐标以 BigDecimal 任意精度参与计算，已验证到 `Double.MAX_VALUE`（约 1.79e308）与 2^1023 两侧；模组内单区块 TERRAIN 计时见 `STATUS.md` CWGX.04。

海平面水按柱定义。从绝对高度 `seaLevel - 1` 向下，只替换连续的水方块。熔岩按绝对高度判断，取主世界中 `Y < seaLevel` 的熔岩方块。含水方块和结冰表层保留。替换使用目标方块的默认状态，在含水层、地表、雕刻及本区块地物完成后、初始化照明前执行。CWG 当前使用空气填充噪声空腔，因此干区块的替换量为零。已生成区块的加载路径保留原有方块。

结构开关使用原版结构起点语义。pre118 主世界原本就跳过原版结构起点，旧版地牢等地物沿用现有生成路径。生物开关也拦截 pre118 旧版动物放置。既有实体、玩家、命令、生怪笼与繁殖沿用各自路径。

上述键保存在 `<世界>/farlands.properties`，旧存档缺键时使用表中默认值。方块 ID 必须在方块注册表中存在，开关关闭时也校验 ID。可通过 `-Dfarlands.<键>=<值>` 临时覆盖。

### `terrain.mode`

默认 `vanilla`。地形使用原版的插值密度链，远帧将绝对 X/Z 传入采样器。绝对坐标转换为 double 后，超远域可以失去相邻方块的采样差异。原有 `mode` 仍独立控制边境折叠行为。安装时使用同版补丁器从干净的游戏 JAR 构建配套 fork，随 mod 一起更新。

可直接编辑世界文件中的 `terrain.mode=vanilla`，或用 `-Dfarlands.terrain.mode=vanilla` 覆盖。保留值 `cwg` 会以 `UnsupportedOperationException` 拒绝加载并写入日志。单人客户端显示错误提示，专服在启动世界前退出。

### `terrain.cacheKeys`

在世界的 `farlands.properties` 中设置 `terrain.cacheKeys=vanilla` 或 `terrain.cacheKeys=wide`。JVM 参数 `-Dfarlands.terrain.cacheKeys=wide` 优先于世界文件。非法值会拒绝世界加载。

- `vanilla`（默认）沿用原版生成缓存的绝对坐标编码。其中方块位置按 X/Y/Z 26/12/26 位截断，区段和表面采样缓存沿用各自的原版编码。
- `wide` 保留生成缓存的位置精度。含水层中心在远域按实际位置采样，生成结果可随模式改变。同一绝对位置的生成缓存语义与所选局部帧无关。

### 1.1 `mode`（三状态开关）

| 项 | 值 |
|---|---|
| 含义 | 地形生成器行为档位（三状态切换） |
| 类型 | `vanilla` / `native` / `aligned` |
| 默认 | `aligned` |
| 验证 | 非法值 → ConfigException：**已实现**；A/B/C 等价性：**历史无头复核**（记录见 `STATUS.md`） |

| 值 | 行为 | 用途 |
|---|---|---|
| `vanilla` | **原版 26.3 地形生成器**（不注入真实坐标） | A 态：正常基线 / 对照 |
| `native` | 原版管线 + **跳过坐标折返**（`GradientNoise.wrap`）+ **关流体**（3 方法 4 点） | B 态：官方调试"Like"模式（对照参照） |
| `aligned` | **本引擎**（宽身份方向；真实坐标注入通道待 P2） | C 态：交付本体 |

**怎么用**：改 `farlands.properties` 的 `mode=`（或创建世界"地形"页选择）后重进世界；
或用 `-Dfarlands.mode=<值>` 全局覆盖。只影响**新生成**区块。

**语义边界**：三种模式都**没有** epoch / laps / 本地域；`aligned` 走的是宽身份方向，
不是旧的"本地域 + 原点"路径。`mode` 只切换**地形生成器**。

**与真旗标的关系**：使用默认折叠时，`native` 对应 26.3 的 `-DMC_DEBUG_ENABLED -DMC_DEBUG_ENABLE_FARLANDS
-DMC_DEBUG_DISABLE_LIQUID_SPREADING -DMC_DEBUG_DISABLE_FLUID_GENERATION`
（无需 JVM 参数；`noise=mc263_debug` 才需要官方旗标，详见 `STATUS.md`）。

启用官方边境之地旗标时，世界需显式选择 `noise=mc263_debug`，或沿用 `mode=native` 与 mc263 折叠的组合。其他组合会触发 `POLICY VIOLATION`。

#### 世界噪声模式

在创建世界的 FarLands 页签选择“噪声”，或编辑存档的 `farlands.properties`。旧存档缺省为 `mc263`。重新进入世界后，该设置应用于新生成的区块。

创建时选择 `pre118` 会在存档的 `farlands.properties` 写入 `noise=pre118`。已包含该配置的存档可直接打开。

| `noise` | 折叠与采样 |
| --- | --- |
| `mc263` | 默认，沿用 26.3 路径。 |
| `post118` | 折叠和采样均使用 `mc262`。采样将精确绝对方块坐标一次转换为最近的 double，中点取偶数尾位。 |
| `mc263_debug` | 26.3 官方调试路径。启动时需同时传入 `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true`。 |
| `cwg` | 主世界 CubicWorldGen double 地形密度，4/8/4 插值，含水层只返回空气。群系、表层、雕刻和地物沿用 26.3。 |
| `pre118` | 以 1.12.2 默认主世界为基础，关闭旧八度噪声的水平坐标折叠。仅用于主世界噪声生成器。生成并雕刻地形后，按绝对区块坐标回放水湖、熔岩湖、地牢、群系前置装饰、常规矿脉、水底沙斑／黏土斑／砂砾斑、树木、巨型蘑菇、花草、枯灌木、睡莲、小蘑菇、甘蔗、南瓜、仙人掌、水泉与熔岩泉，以及群系后置装饰。群系后置包括山地绿宝石与虫蚀石、丛林西瓜及藤蔓坐标抽样、沙漠井和沙漠／沼泽化石。随后按旧群系名单生成被动生物，并按逐列降水高度、温度和方块光照生成冰雪。旧群系映射到现有群系，每 4 格采样后写入存档。逐阶段对照条件与剩余结构见 [状态账本](STATUS.md)。 |
| `cwg` | 主世界 CubicWorldGen double 地形密度，4/8/4 插值，含水层只返回空气。群系、表层、雕刻和地物沿用 26.3。 |
| `generatorlab` | H1 的 GeneratorLab 自定义密度生成器。必须同时设 `generatorlab.generator=<id>`；读取世界目录 `generatorlab/<id>/` 的冻结包（文档、编译 class、manifest 哈希）并写 `generatorlab/bound.json` 绑定，缺包/哈希不符/绑定不符均 `POLICY VIOLATION`。只替换主世界 `finalDensity`；固定 mc263 折叠/采样；`exact_terrain=true` 与 mc262 覆盖会被拒绝。群系、表层、雕刻、含水层、地物仍为 mc263。详见 [GENERATORLAB.md](GENERATORLAB.md)。 |

`-Dfarlands.noise=<值>` 可覆盖世界选择。诊断参数 `-Dfarlands.noise.fold=mc263|mc262` 和 `-Dfarlands.noise.sampling=mc263|mc262` 可分别覆盖对应路径。选择 mc262 采样时，折叠也须为 mc262。折叠后超出 int 晶格时，兼容采样采用 26.2 的饱和 int 取整和 double 插值，写入 float 密度图前限制幅值为 2^120。官方调试旗标与 mc262 折叠互斥。

---

### 1.2 `fluid_tick_limit`

| 项 | 值 |
|---|---|
| 含义 | 每游戏 tick 允许的流体 tick 次数上限 |
| 类型 | ≥ 0 的整数（0 = 无限） |
| 默认 | `2000` |
| 验证 | 无限流 → CPU 持续满载：**已测试**（Watchdog 堆栈） |

**怎么用**：

- 默认 2000：正常世界无感知；异常地形（水柱世界）防止 CPU 占用飙升。
- 调大（如 `10000`）：流体流动更快，风险是异常地形下 CPU 压力（见 R4）。
- `0`：关闭限流。**仅在正常地形使用**；异常地形 + 0 = R4 红线。

**错误后果**：负数 → **`POLICY VIOLATION` → 世界加载中止**；`0` + 异常地形 → 服务器线程持续满载、AppHang（已测试）。

**为什么**：每个流体方块触发递归坡度搜索（深度 4-8 层 × 3 方向）。水柱世界的水方块数以百万计，不限流 = CPU 持续满载。

---

### 1.3 `debug`

| 项 | 值 |
|---|---|
| 含义 | 日志级别（功能性：控制运行期日志输出） |
| 类型 | `0` / `1` / `2` / `3` |
| 默认 | `0` |
| 验证 | 超范围 → ConfigException：**已测试**；`≥2` 的限流日志：**已实现** |

**怎么用**：

| 值 | 输出 | 适用 |
|---|---|---|
| `0` | 关闭（仅关键事件） | 正常游玩 |
| `≥1` | 基础事件（档位保留；当前主要输出见 `≥2`） | 常规排查 |
| `≥2` | 上式 + 流体限流命中（`fluid tick limit hit (N/tick)`） | 深度排查 |
| `3` | 最高档（保留；逐采样/逐区块追踪日志已随 epoch 退役移除） | 短时诊断（R3） |

各级为**累加**：`debug=2` 同时输出 `≥1` 与 `≥2` 的内容；`debug=3` 再叠加最高档内容。

**错误后果**：超出 0-3 → **`POLICY VIOLATION` → 世界加载中止**。

**为什么 4 档**：0/1/2/3 语义固定，越界是错误（不是"自动 clamp 到 3"）。

---

### 1.4 测试工具键（实验 / headless）

> **作用域**：下列键全部是**全局键**，只写在 `config\farlands-g1.properties`（标题页"全局设置"界面）。\n> 世界文件里出现这些键会被忽略并提示。\n>\n> **警告**：下列键是**实验 / 无头（headless）控制**，不是普通游玩选项。
> `testgen_stop` 会在测试后**保存并 halt 整合服务器**；只用于**测试世界**。后果自负。

| 键 | 默认 | 含义 | 后果 |
|---|---|---|---|
| `testgen` | `""` | 强制生成的区块区域，格式 `cx,cz,n;cx,cz,n`（`n` = n×n 区域，默认 1） | 生成后打印确定性指纹：`wgHash` = WORLD_SURFACE_WG + OCEAN_FLOOR_WG 高度图 + quart 生物群系网格的 SHA-256，另附 topY、biome 与方块探针。这是 A/B 对照仪器 |
| `testgen_stop` | `false` | testgen 后等待 `testgen_settle` tick，再保存并 halt 整合服务器 | 脚本化运行；**会保存并终止游戏** |
| `testgen_settle` | `200` | 保存前的沉降 tick 数 | 越大越慢；过小可能区块未完成沉降 |
| `testgen_spawn` | `false` | 无头运行出生点搜索路径 | 复现进入世界失败（出生点搜索异常） |

**怎么用**：

- A/B 对照：只改 `mode`，比较两次 `wgHash`——哈希相同即地形一致。
- 崩溃复现：`testgen_spawn=true` 无头跑出生点搜索；日志出现堆栈即复现。
- 这些键同样可作为 JVM `-D` 标志：`-Dfarlands.testgen=…`（JVM 覆盖文件，见 §3）。

**错误后果**：`testgen_settle` 为负 → **`POLICY VIOLATION` → 世界加载中止**。
`testgen` 的**格式**目前**不在加载时校验**：坏格式会在 testgen 阶段失败并打印 `gen FAILED`（不中断 JVM）；
`testgen_stop` / `testgen_spawn` 的非布尔文本按 `Boolean.parseBoolean` 解析为 `false`（不中止）。

### 1.5 全局性能设置（标题页 全局设置 → 性能）

写入全局模板，**重启后生效**；非法值在启动时触发 `POLICY VIOLATION`。可在启动时用
`-Dfarlands.<键>=<值>` 临时覆盖（旧的 `-Dfarlands.worldgen.parallel` 等键仍然兼容）。

| 键 | 默认 | 说明 |
|---|---|---|
| `worldgen_parallel` | `false` | 并行世界生成（实验性） |
| `worldgen_threads` | `0` | 生成线程数；0 自动（核数/2，至少 2）；可手动 1–64 |
| `worldgen_max_tasks_per_tick` | `2000` | 每 tick 生成任务上限 |
| `load_columns` | `96` | 滑动原点预取列预算 |
| `load_budget_ms` | `12` | 每 tick 预取时间预算（毫秒） |
| `section_precompile` | `true` | 区段预编译 |
| `ten_stack` | `false` | 六项实验性优化；**未验收**，UI 标红 |

界面提供 保守 / 默认 / 激进 三档预设；默认值与本表一致。

---

## 2. 预设组合

在创建世界标签页填入，或在世界文件中只写差异项。

### P1 标准（默认）

适用：正常游玩。

世界文件：\n```properties
mode=aligned
fluid_tick_limit=2000
```

### P2 安全保守

适用：不可替代的存档；只想稳定探索。

```properties
fluid_tick_limit=1000
```

（其余默认。只降低流体限流；不涉及旧 epoch 键。）

### P3 性能优先

适用：机器较弱（核显/低内存）。

```properties
fluid_tick_limit=500
```

（配合：游戏内渲染距离降至 8-10。现象区仍然吃力——见 R6。）

### P4 无头测试

适用：只用于**测试世界**的确定性生成对照。

全局文件（`config/farlands-g1.properties`）：\n```properties
testgen=0,0
testgen_stop=true
testgen_settle=200
```

（`testgen_stop=true` 会保存并退出游戏；别拿正常存档跑。）

### P5 诊断

适用：排查问题（短时）。

```properties
debug=2
```

（复现问题后改回 0。**禁止**长期 `debug=3`——R3。）

---

## 3. JVM 覆盖

用法：

```powershell
java -Dfarlands.mode=aligned -Dfarlands.debug=1 -jar <游戏启动器>
```

规则：

- 键名：`-Dfarlands.<配置键>=<值>`（与文件键一一对应：`mode`、`fluid_tick_limit`、`debug`、`testgen`、`testgen_stop`、`testgen_settle`、`testgen_spawn`）。
- 注意 `testgen` 的 JVM 键名是 `-Dfarlands.testgen`，停表键是 `-Dfarlands.testgen.stop`，沉降键是 `-Dfarlands.testgen.settle`。
- 优先级：JVM 覆盖世界文件，世界文件覆盖全局模板（JVM 不落盘）。
- 用途：临时测试，不想改文件。
- **警告**：JVM 参数同样经过 policy 检查；非法值一样抛异常中止加载。
- 旧 epoch 的 JVM 键不再读取（写了也不生效）；世界文件里出现旧键则直接中止（§0.6）。

### 解锁模式（`-Dfarlands.unlock=true`）

- 只有这一个 JVM 旗标，缺省关闭；关闭时所有路径与现在完全相同。
- 开启后：客户端 `Options` 的渲染/模拟距离上限从 32/16 抬到 **96**（滑块可调范围随之到 96）；服务端 `ChunkMap.setServerViewDistance` 的 [2, 32] clamp 抬到 96；新世界缺少 `fluid_tick_limit` 键时默认 **0（不限）**。
- 风险自担：96/96 约 3.7 万列区块；按 20 档推算约 16–32 GB 堆、随机 tick 约 22 倍，可能 OOM 或长时间卡顿。顶点上限的解除只在 Vulkan 下有效（OGL 下 `BufferBuilderGrowMixin` 的 Java 常量提升不会绕开驱动）。
- 日志：客户端 `[FarLands] unlock-v1 distance option max 32 -> 96`、`[FarLands] unlock-v1 loaded options renderDistance=… simulationDistance=…`、`UNLOCK ENABLED`；服务端 `[FarLands] unlock-v1 fluid_tick_limit=…`、`[FarLands] unlock-v1 server view distance clamp 32 -> 96`。

---

## 4. 配置错误处理

| 错误类型 | 系统行为 |
|---|---|
| 全局模板缺失 | 模组初始化时自动创建 |
| 世界文件不存在 | 世界加载时从全局模板播种（新世界） |
| 世界文件存在但无法读取 | `POLICY VIOLATION` → **世界加载中止**（不回落默认值）|
| 世界文件含已退役 epoch 键 | `POLICY VIOLATION` → **世界加载中止**（旧世界不迁移） |
| 缺键 | 取默认值 |
| 格式错误（非数字/非布尔） | `POLICY VIOLATION` → **世界加载中止**（抛 `ConfigException`）|
| 值越界（debug=5、负数等） | `POLICY VIOLATION` → **世界加载中止**（抛 `ConfigException`）|

**执行**：看到 `POLICY VIOLATION` 后，检查日志里的具体消息（含错误键与值），修正后重启。
中止走正常崩溃报告/关停流程（shutdown hooks 会执行），不会强杀进程。
旧世界报旧键时：没有迁移路径——请新建世界，不要尝试手工重建 epoch 语义。

---

## 5. 场景问答

**问：我升级后旧世界打不开了，日志说 `policy violation`。**
答：该世界的 `farlands.properties` 里还有旧 epoch 键。旧世界**不迁移**；当前引擎没有本地域/原点，
删键也不会让 epoch 时代的存档正确解释。请新建世界。

**问：我想切换三状态。**
答：改 `mode=vanilla|native|aligned`（或创建世界"地形"页），或用 `-Dfarlands.mode=…`；只影响新生成区块。

**问：我想让走路永不打断。**
答：现在没有"走路自动重定位"这回事——重定位已随 epoch 退役。走多远就是多远。

**问：我想去远域看现象。**
答：用 `/tp <x> <y> <z>`（支持宽坐标；目标超出局部窗口时会移动原点帧），或
`/farlands wide load|read|unload <x> <z>`。`/realtp` 随归档重定位一起移除。

**问：我机器卡。**
答：P3 + 降渲染距离。现象区仍会吃力（R6）。

**问：`debug=3` 会不会坏档？**
答：不会坏档，但会产生大量日志（磁盘压力）。**未实测——按红线对待**（R3）。

---

## 6. 创建世界界面 + 全局模板

### 6.1 标签页

创建世界界面的 FarLands 页签在生成前写入世界文件。标题页的全局设置管理 `debug`、F3 显示、测试工具与性能设置。

**界面行为**：

- 顶部红色警告要求先阅读 `docs/CONFIG.md`，并提示"错误值会让游戏立即中断"。
- **必须勾选"我已阅读手册，并照手册填写"**，输入项才可编辑；未勾选时全部禁用。
- 语言自动：Minecraft 语言为中文时显示中文，其他语言显示英文。

### 6.2 全局模板

- 路径：`config\farlands-g1.properties`（Fabric 配置目录）
- 由模组初始化时自动创建（任何世界之前），带注释默认值
- 新世界（有界面或无界面）都从它继承；性能键（§1.5）只作用于本机，重启后生效
- 专用服务器没有创建界面，直接使用全局模板

### 6.3 修改已有世界

**执行**：退出世界 → 编辑 `<世界>\farlands.properties`（或全局模板）→ 重新进入世界。

**配置绝不在运行中的世界内改动。** 旧 epoch 键不能"改回可用"：当前版本没有对应语义，
世界文件里出现旧键即中止（§0.6）。

---

## 7. 实验性开关（非配置键，默认关）

以下开关不写入 `farlands.properties`，属 opt-in 实验能力，**不是用户手册**：

- `-Dfarlands.wide2560=true`：打补丁时启用 2560 身份补丁集（宽身份方向），默认关。
- `-Dfarlands.y.window=true`：运行时启用远段 sidecar 存储，默认关（依赖 wide2560 补丁集）。

两者都属后续宽身份阶段的基础设施；行为与限制以对应设计文档为准。
