# GeneratorLab H1 v2 定稿（2026-12-20）

> 本文是第二轮设计的唯一权威。v1 原设计留在 `GENERATORLAB.md`；与本文冲突处以本文为准。
> 状态/证据只记 `STATUS.md`，本轮清单在 `TASK.md`。
>
> **2026-12-20 后续更新**：GL2.09–GL2.11 加入了 exact 平面缓存与 opt-in binary64 V1（见 §7.1，
> 结果可能与本文 DECIMAL128 原语有低位差异）；GL2.12–GL2.23 加入了版本校验、三种安装/导出模式、
> 管理器、世界快照和审计修复。当前支持范围与仍未验收的边界以 `STATUS.md` 的 GL2.* 为准。

## 1. 目的

H1 的目的不只是“做一个地形编辑器”：**玩家在 H1 驱动下，在极限坐标测试自己写的噪声，
再把同一个生成器打包带走，在未打补丁的 Minecraft 26.3 + Fabric Loader 0.19.5+ 以 Mod/runtime
形式运行。** H1 提供滑动帧、绝对 BigInteger 坐标与 exact 语义；原版只提供普通坐标域。
生成器代码是流动的，H1 的宽坐标驱动不随包到原版；同一个世界存档也不承诺两端互通。

## 2. 精度双重体制：portable 与 exact 并行

- 两份都保留、都是一等能力，**不设隐藏默认**；新建模板实例/节点图时并列选择
  `precision: portable | exact`。模板/预设可“成对创建”：同一参数生成两个独立实例
  （两个 id、两个包/hash），不是同一包内双实现。
- `portable`：现有 double 原语（`PerlinNoise`、double `GenMath`、旧模板行为）。旧文档无
  `precision` 字段时按 `portable` 处理。
- `exact`：GeneratorLab 自有精确原语，不要求与 pre118/post118/mc263/cwg 的内建 exact
  逐位一致。一个生成器内不混用两套原语；exact 文档只能用 exact 节点/精确原语。
- 三层都支持：手写 Java → 节点图 → 模板。Exact 原语都是纯 Java，随 runtime 打包；
  原版 runtime 也有这些原语，只是只能提供普通坐标。
- 第一版 exact 原语（GeneratorLab 自己的语义）：
  - 坐标：绝对方块整数由 `SamplePoint.x()/y()/z()` 的 `BigInteger` 提供；
  - 格点：`BigDecimal` 缩放坐标的 `floor` 取 `BigInteger` 格点，残差留在 `[0,1)`；
    绝对坐标不经过 double；
  - 哈希：BigInteger 格点低位混合到确定性梯度表（64 位混合，固定常量）；
  - 插值：`BigDecimal` 的 quintic fade / 梯度点积 / 线性插值，`MathContext.DECIMAL128`；
    **坐标缩放与加减乘/lerp 必须不限精度**（不能先用 DECIMAL128 舍入坐标，否则 1e307 的
    个位小数会在进入噪声前被舍掉）；只有除法与噪声残差/插值用 DECIMAL128。此条由
    GL2.04 远域测试暴露并已修正，后续实现必须遵守。
  - 噪声：exact gradient noise、fBm、ridged（归一化规则固定）；算术节点
    `const/x/y/z/add/sub/mul/div/min/max/abs/neg/clamp/lerp`；最终密度按固定规则窄化 float。
  - 运行速度不是第一优先级；结果先正确、可复现。
- 验收 idea：exact 生成器在绝对 X=1e15、1e307、负坐标、移动 Y 窗口；同一绝对坐标换帧原点
  逐格 0/98,304 差异；相邻方块密度不同（有分辨率）；portable 旧基线保持。

## 3. H1 的噪声 provider 统一

- `pre118`、`post118`、`mc263`、`mc263_debug`、`cwg` 与用户生成器都是 **NoiseProvider**：
  统一进选择/配置、能力声明、生命周期、世界绑定、日志、诊断、编辑器列表。
- 内部仍按能力分型：`pre118` 是 legacy 地形 provider（自己地形/群系/装饰，不改成密度图）；
  `post118`/`mc263` 是折叠采样变体；`cwg` 是各自密度路由；用户生成器是 finalDensity provider。
  能力接口决定内核走哪条适配器。
- 世界配置 `noise` 的取值：内建 id 不变；自定义生成器用
  `lab:<id>@<bundleHash>`（64 hex，bundleHash 含 class hash）。v1 的
  `noise=generatorlab` + `generatorlab.generator=<id>` 特殊旁路删除（旧预发布配置拒绝并提示迁移）。
- `exact_terrain` 对 provider 按能力适用；用户生成器不再被拒绝 `exact_terrain=true`。
  H1 的 modern 精确路由继续生效；`GeneratorLabDensity` 使用绝对 X/Z BigInteger；
  移动 Y 窗口时必须取绝对 Y（对齐 CWG 的绝对 Y 机制），不能把局部 Y 当绝对 Y。
- 高精度 provider 的 world binding：绑定 id + documentHash + bundleHash；portable/exact 各自
  两份文档/hash。内建 provider 仍按原规则。

## 4. 版本目录生成器库（H1）

- 目录：`<版本目录>/generatorlab/packages/<id>/<bundleHash>/`，不可变；同 id 多 hash 并存。
  包沿用 `generatorlab.bundle/1`：`generator.json` + `manifest.json`（classHashes/bundleHash）
  + `classes/`，建议附源码快照。**包不含 api/core/runtime/mixin**（v1 的导出 fat jar 不是库格式）。
- H1 自己定位当前运行的版本目录（从运行 jar/版本 id），不依赖启动器 gameDir/隔离开关；
  定位失败或专服用 `-Dfarlands.generatorlab.home=<dir>`（兼容 `-Dgeneratorlab.home`）覆盖。
- 世界绑定：`<world>/generatorlab/<id>/` 快照 + `bound.json`（id/documentHash/bundleHash）。
  首次绑定从库复制快照；之后只认快照/绑定 hash。更新库中同 id 新 hash 不影响旧世界；
  快照被删可从库中相同 hash 恢复，否则明确拒绝。库/世界校验失败 `POLICY VIOLATION`。
- 多个包：H1 创建世界/配置选 `lab:<id>@<hash>`；不自动取“最新版”。旧库版本保留即可复现。

## 5. 运行时无关生成器包 + 实例侧兼容

- Lab 导出 **neutral generator package**：规范化文档、源码快照、已针对稳定 `generatorlab-api`
  编译的 class、元数据（apiVersion、precision、capability、documentHash、bundleHash）。
  不包含 api/core 副本、adapter、mixin；一个包可同时用于 H1 与原版。
- 兼容工作发生在实例 runtime：选择驱动、校验 API/能力、把生成器接到该实例的密度/坐标入口。
- **H1** 从版本库直接读包；H1 驱动给绝对 BigInteger 坐标/帧/exact。
- **原版**：实例安装一次通用 `generatorlab_runtime` Mod（MC 26.3 + Fabric Loader 0.19.5+）；
  它读同一版本目录约定下的包（或 `generatorlab.home` 指定目录），使用 vanilla 驱动。
  包不要求是独立 Fabric Mod；同时保留一种可选的自包含分享 jar（runtime + 一个包），
  但主线是包 + 共享 runtime。同一个包/同一 id/hash 两端一致。
- 版本兼容：runtime/api 版本锁定；包记录所需 apiVersion/runtime；不匹配就拒绝并在日志说明。
  首版目标只有 MC 26.3 + Fabric Loader 0.19.5+。旧文档 portable 继续可读。
- 原版多包选择：世界 marker 的 id+hash 优先；新世界只装一个包则自动使用；多个包时用
  `config/generatorlab.properties` 的 `generator=<id>` 指定（或明确 hash 语法），未指定则拒绝并提示。
  H1 的世界选择走 provider 配置/创建世界 UI。

## 6. 坐标驱动与第三方兼容

- 内部只保留 **H1 驱动 / vanilla 驱动** 两条路径，有清晰 seam，不先建通用第三方 SPI。
- 第三方坐标破限 Mod 兼容**暂不做**；不为不存在/未确认的 API 写适配器。
  若将来要做，优先候选是 Ultimate Scaler（INF32768/UltimateScaler）；届时按它实际的
  坐标重映射/偏移方式做专用适配并单独验收。当前它标注支持 1.21–1.21.8，H1 目标是 26.3。
(The above replaces the earlier provisional CoordinateDriver SPI plan.)

## 7. 本轮实现顺序（里程碑，详见 TASK.md）

1. `GL2.00` 本文 + v2 TASK/STATUS。
2. `GL2.01` exact API 原语（BigInteger/BigDecimal）+ 测试。
3. `GL2.02` H1 provider 统一（含 `noise=lab:<id>@<hash>`、精确路径/绝对 Y、删除旧 special path）。
4. `GL2.03` 版本目录库 + 世界快照/绑定 + H1 定位/覆盖。
5. `GL2.04` 模板/节点图 precision 并行 + exact 变体 + 成对创建。
6. `GL2.05` Electron：精度选择/成对创建、BigInt 坐标预览、安装到版本库、导出 neutral 包。
7. `GL2.06` 通用 `generatorlab_runtime`（H1/vanilla 驱动）、多包选择、可选分享 jar。
8. `GL2.07` 验收：H1 exact 1e15/1e307/换帧逐格 0/98,304；portable 回归；同一包原版普通坐标对照；
   旧世界/多包/错版本拒绝；文档/账本。

## 7.1 性能优化后的 exact 语义（GL2.09 / GL2.10，2026-12-20）

- `ExactGradientNoise.sampleVolume(Runnable)` 提供线程局部的体积采样缓存，仅在一次同步
  `sampleVolume` 内复用；键包含完整坐标/scale/seed/octaves/参数，退出或异常时恢复，不跨帧、
  不跨 generator 共享。旧 `fbm`/`ridged`/`sample` 的 DECIMAL128 输出由 raw-float 基线锁定。
- 为让 3D 噪声可玩，新增 **opt-in** `ExactGradientNoise.fbmBinary64V1(...)`（version 1）：
  八度的坐标缩放、floor/格点选择仍用精确 BigDecimal；格内残差转 binary64，fade/梯度/插值/
  振幅归一化用 IEEE 754 binary64。因此它可能与 DECIMAL128 的 `fbm` 有低位差异，且格点附近的
  极小噪声可能被舍入为 0。旧 `fbm` 仍保留 DECIMAL128，不被替换。
- `island.fbm3d` 的 exact 模板与 exact 节点图的 `noise.fbm` 现在发射 `fbmBinary64V1(...)`；
  exact 节点图的 `noise.ridged` 发射 `ridgedBinary64V1(...)`（同一 opt-in binary64 语义）。
  exact 高度场模板与 `mountain.ridged` 模板及其它原语仍是 DECIMAL128。一次 98,304 格 H1 区块对比（seed 1729,
  chunk (3,−2), exact island 默认参数）在 binary64 与 DECIMAL128 下**保存方块状态全相同**，
  这只是该固定样例的结果，不是逐位等价承诺。需要严格 DECIMAL128 的旧生成器包/旧文档不自动
  改写；重新从模板生成会得到新的 documentHash/bundleHash。

## 8. 明确不做/仍 paused

- 第三方坐标破限 Mod 适配（含 Ultimate Scaler）——暂缓，不是 v2 阻塞项。
- CWG 四路模板与内置 cwg 密度的逐位对照——仍 paused。
- 任意 Java→节点图反解析、手写 Java 黑盒节点——仍 paused。
- Electron 安装包打包、错误 MC 版本/重复 runtime 的独立双装试次——仍 paused，除非后续另行启动。
- exact 原语与内建精确噪声逐位一致——不做承诺。
