# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-12-20

## GeneratorLab / H1 v2（GL2.00–GL2.07 主交付 closed；paused 项见下）

- **closed（v2 主交付）**。第二轮设计定稿见 [GENERATORLAB-V2.md](GENERATORLAB-V2.md)，本轮清单
  [TASK.md](TASK.md)。动机：v1 只做 portable 密度，没有实现用户生成器在 H1 极限坐标测试；
  目标改成“一份运行时无关的生成器包，H1 用绝对坐标/exact 驱动测试极限，原版 26.3 Fabric
  用通用 runtime 的 vanilla 驱动直接玩”。
- 已定边界：内建 pre118 等与用户生成器统一到 NoiseProvider 层（不重写内建算法）；
  portable/exact 双体制并行、三层都支持、exact 语义由 GeneratorLab 自己定义；
  H1 版本目录不可变包库 + 世界钉 hash 快照；Lab 导出 neutral 包，兼容工作在实例 runtime；
  主线是共享 `generatorlab_runtime` + 包，同时保留可选自包含分享 jar；
  第三方坐标破限 Mod 暂缓（将来优先 Ultimate Scaler，不预写适配器）。
- 验收结果：exact 生成器在 H1 的 1e15/1e307、正/负坐标、换帧原点、移动 Y origin 做的是
  **密度层逐点 raw bits 0 差异**（H1 sampler == core）；整个区块全方块状态在 1e307 并不帧无关
  （差异来自 H1 其它世界生成阶段，已记录，不算 GeneratorLab 密度）；同一个包在原版普通坐标域
  可跑（`rolling_hills` portable、`exact_slab` h1-exact）；portable 与四个内建模式回归 0 差异；
  缺包/篡改/退役配置/多包歧义被拒。v1 的 closed 记录保持原样。
- **paused 附属项（不阻塞 v2 主交付，边界与重启条件）**：(1) 真实启动器的版本目录默认定位只
  在 `-Dfarlands.generatorlab.home` 覆盖路径实跑，隔离关闭实机定位待真实启动器 profile；
  (2) Electron“安装到 H1 版本库”原生目录对话框没有自动化/实机点击，重启条件为有人工 GUI 会话；
  (3) 真正 wide2560 `farlands.y.window` 世界生成未装（日志 ignored），仅验证 frame origin.y 传递；
  重启条件为 wide2560 补丁集；(4) `mc263_debug` 需官方 Far Lands 旗标未重跑。4 八度 `exact_hills`
  在原版 runtime 上因慢触发 Server Watchdog 的失败保留为性能边界，不影响轻量 `exact_slab` 的通过。

GL2.00（docs，完成）：新增 `docs/GENERATORLAB-V2.md`（v2 唯一权威）；重写 TASK 为
GL2.00–GL2.07；STATUS 标 in progress。旧 v1 文档/证据保留作历史。

GL2.01（exact 原语，完成）：`generatorlab-api` 新增 `com.generatorlab.api.exact.ExactMath`
（DECIMAL128 add/sub/mul/div/min/max/abs/neg/clamp/lerp/number，以及固定窄化规则
clamp ±1e30 后 float）和 `ExactGradientNoise`（已缩放 BigDecimal 坐标→FLOOR 的 BigInteger
格点 + 残差；BigInteger 坐标低位 64 位混合哈希→16 个梯度；BigDecimal quintic fade/点积/
三线性插值；fbm/ridged 按幅度归一化）。语义是 GeneratorLab 自己的，**不**对齐 vanilla/CWG
内建精确算法。单测 6 新增（总计 30，0 fail）：同 seed 确定，seed 敏感；负坐标与 Y 变化；
fbm∈[-1,1]、ridged∈[0,1]；x=10^307 相邻方块差 `0.000004675849140767…`（同一坐标用旧
`PerlinNoise` 的 double 值比较为 `portableCollapsed=true`，证明旧 portable 在极限会塌而
exact 不塌）；`ExactMath` 运算/窄化。证据：
[gl2-01-tests.log](../build/generatorlab/v2/gl2-01-tests.log)（日志中 `EXACT_RESOLUTION`）。
测试尚未接入 H1 世界（GL2.02/07）。

GL2.02–03（provider 统一 + 版本库/世界快照，实现，收尾验收见 GL2.07）：`FarConfig` 的 `noise`
现接受 `lab:<id>@<bundleHash>`（64 位小写 hex），拒绝 v1 `noise=generatorlab` 与旧的
`generatorlab.generator` 键并提示迁移；内建 id 不变；lab 仍要求 fold/sampling=mc263。
`noise=lab:...` 走同一个 provider 选择/日志/绑定路径（`[FarLands] lab-provider-v1 ...`），
`exact_terrain=true` 不再被拒绝；`GeneratorLabDensity` 的 Y 改走 `exactCwgY`，且
`NoiseBasedChunkGeneratorWideOriginMixin` 对 lab provider 也套 `withCwgSectionY`（与实际 Y 窗口
验收见后续）。新增 `GeneratorLibrary`：默认从 Minecraft 类码源定位版本目录下的
`generatorlab/packages/<id>/<hash>/`，或 `-Dfarlands.generatorlab.home`／`-Dgeneratorlab.home`
直接指定 generatorlab 根；`GeneratorLabRuntime.activate(worldDir,id,hash)` 首次从库校验/复制
快照到 `<world>/generatorlab/<id>/`，之后只认快照与 `bound.json`（id/documentHash/bundleHash）；
库中同 id 新 hash 不影响旧世界；快照/绑定不符异常。新增 `farlands.exact_terrain` JVM 覆盖，
且新世界会把有效 `noise` 选择持久化到 `farlands.properties`（修复 v1 JVM 覆盖不落盘）。

- 实测 1：新世界 `world-v2-lab`、`noise=lab:rolling_hills@6741cc…`、库包由 core CLI
  `compile` 生成（与 v1 相同 docHash `c0deba0b…`、bundleHash `6741cc05…`）。日志有
  `lab-provider-v1 ... capability=portable`、`world-noise-v1 noise=lab:...`、
  `generatorlab-noise-v2 seed=1729`。区块 (3,−2) 98,304 格状态 SHA-256
  `063b6b5a86f105144707dc586189162b347ec8785d6469866ea1e0dad9b3ee3d`，与 v1 基线 **0 差异**；
  [h1-portable-fresh.log](../build/generatorlab/v2/h1-portable-fresh.log) ·
  [h1-portable-fresh-states/summary.json](../build/generatorlab/v2/h1-portable-fresh-states/summary.json)。
- 实测 2：把 world-v2-lab 的 `farlands.properties` 改为同一 `noise=lab:...`、`exact_terrain=true`，
  **把库路径指向空目录**后重启（不删世界）：仍只从世界快照加载成功；日志
  `exact-terrain-v1 enabled=true`、`generatorlab-noise-v2`，保存后 (3,−2) 状态 SHA 仍为
  `063b6b5a…`（0 差异）。证明世界快照独立于库且 `exact_terrain` 对 lab provider 放行。
  [h1-portable-reload-exact.log](../build/generatorlab/v2/h1-portable-reload-exact.log) ·
  [h1-portable-reload-states/summary.json](../build/generatorlab/v2/h1-portable-reload-states/summary.json)。
- H1-exact 手写探针 `exact_hills`（build 内，非交付；docHash `c7589785…`、bundleHash `8ac04f55…`，
  capability=h1-exact），用 `ExactGradientNoise.fbm` 对绝对 BigInteger X/Z 求值、BigDecimal 窄化。
  在 1.6e15（区块绝对 100000000000000,0，origin section 10^14）跑 `testgen.grid=1` 生成 FULL，
  日志有 `h1-exact`、`exact-terrain-v1 enabled=true`、`[Bench] frame origin=(100000000000000,0,0)`、
  `center topY=63`。同种子同绝对区块换 origin 到 `100000000000010` 生成后：
  地形/基底（石头、水、土等）相同，**411 行差异全部是树/草/花/叶/地表苔藓等 feature/地表装饰**
  （B 有树、A 没有；均未见基底实心地形差异），地形-only 逐格验收与帧无关性仍在 GL2.07 紧接
  核实；不能用这份结果声称“全方块状态 0/98,304”。证据：
  [h1-exact-far15.log](../build/generatorlab/v2/h1-exact-far15.log)、
  [h1-exact-far15-b.log](../build/generatorlab/v2/h1-exact-far15-b.log) 与
 `build/generatorlab/v2/h1-exact-far15*-states/`。

GL2.04（precision 并行，实现中）：新增 `Precision` enum；`TemplateInstance`/`TemplateInstanceCodec`
新增可选 `precision`（缺省 portable，旧文档兼容；新序列化显式写 `portable`）；`TemplateDefinition`
emitter 按 precision 分派，三个模板各有 portable/exact 代码生成，模板描述列
`precisions:["portable","exact"]`；`GraphDocument`/`GraphCodec` 新增 `precision`，缺省 portable；
GraphMaterializer 的 exact 分支用 BigDecimal+ExactMath/ExactGradientNoise，不调用 xd/yd/zd。
CLI `instantiate` 新增 `--precision portable|exact`。新增 `ExactProfilesTest` 3 项：三个模板默认
参数 exact/portable 两份、exact 源码无 double 坐标访问、x≈1e307 处相邻方块 float 密度不同；
exact graph 同测；旧 instance JSON 无 precision 解析为 portable；非法 precision 拒绝。
**关键修正**：初版 `ExactMath` 的 add/sub/mul/lerp 用 DECIMAL128，导致模板 exact 在 1e307 处
坐标缩放先被舍入到 34 位、个位残差丢失（`ExactProfilesTest` 首跑 2 失败）；改成坐标缩放与
加减乘/lerp 不限精度，仅除法及噪声残差/插值用 DECIMAL128；`ExactGradientNoise.fbm/ridged`
的 lacunarity 缩放也改不限精度；模板 exact 发射取消坐标 multiply 的 MathContext。
修正后 `:generatorlab-core:test` 33 tests / 0 fail（log：gl2-04-tests.log）。CLI instantiate
新增 `--precision`。模板/graph exact 的样例数值来自 `ExactProfilesTest`：x=10^307+64 处相邻
方块的 float 密度不同（三个模板 + exact graph 都通过）。

**H1 1e307 实测与一个必须写明的边界**：将 `exact_hills` 探针改不限精度坐标缩放后重编
（docHash `b0219578…`、bundleHash `a3914668…`），在新世界 `world-v2-far307` 以
section origin `10^306`（绝对块 X≈1.6e307）、目标绝对 chunk `10^306,0` 跑 `testgen.grid=1`
FULL，成功并保存：`center topY=63`；帧 B 把 origin 改为 `10^306+10`、同绝对目标：
`center topY=69`。两帧全方块状态 98,304 中 **404 行不同**；用 seam 的 TERRAIN-only 模式
（同样两帧）也只剩 **56 行不同**，全是 Y=12..16 的 water/air/stone/diorite（H1 的含水层/雕刻等
非 GeneratorLab 阶段），A/B terrain fingerprint 分别 `2ca6296a…` 与 `51ce6f4d…` 不一致。
因此**不能**声称“H1 1e307 全方块状态换帧逐格 0/98,304”。

但密度层已直接证实帧无关：H1 `farlands.testgen.labprobe` 探针（build 内诊断，testgen 用）在同一
绝对块 X=1.6e307、Y=64 的连续四列 X+0..3 上，两帧 localChunk 0 与 -10 的 H1 sampler
float raw bits 完全相同：`0, 1053752411, 1062462201, 1067654801`；且每点
`H1 sampler == active.compiled().sample(absolute) == true`。证据：
[h1-exact-far307-labprobe-a.log](../build/generatorlab/v2/h1-exact-far307-labprobe-a.log)、
[h1-exact-far307-labprobe-b.log](../build/generatorlab/v2/h1-exact-far307-labprobe-b.log)、
[h1-exact-far307-seam-a.log](../build/generatorlab/v2/h1-exact-far307-seam-a.log)、
[h1-exact-far307-seam-b.log](../build/generatorlab/v2/h1-exact-far307-seam-b.log)、
[h1-exact-far307-dump.log](../build/generatorlab/v2/h1-exact-far307-dump.log)、
[h1-exact-far307-b-dump.log](../build/generatorlab/v2/h1-exact-far307-b-dump.log)。
结论边界：GeneratorLab 的 exact 噪声与 H1 传给它的绝对坐标在 1.6e307 换帧逐点一致；
世界落地后其它 H1 阶段仍可能按帧不同，这不在本生成器/本轮可修范围；若用户要求全方块
同帧一致，是另一个 H1 世界生成议题，不能算作 GeneratorLab 已通过。

GL2.05（Electron 双精度/版本库，进行中）：`editor` 的类型与 `core.ts` 接入 precision；
`TemplateInfo` 带 `precisions`；模板侧栏每个模板并列显示 `Exact（H1 极限）` 与
`Portable（原版兼容）` 两个新建按钮，`newFromTemplate(template, precision)` 把 precision 写入
instance；Author 节点图头部新增精度 `<select>`，切换写 `graph.precision` 并重新预览（Java 页禁用）。
预览坐标 `xOrigin/zOrigin/verticalBottomY/sliceY` 从 number 改为 BigInt 十进制字符串输入
（`type=text`，校验 `^[+-]?\\d+$`，不转 JS number）；hover 坐标用 `BigInt(base)+offset` 输出。
“安装到世界…”改为“安装到 H1 版本库…”：选择 `versions/<版本>` 目录，core 编译后把 bundle 复制到
`<versionDir>/generatorlab/packages/<id>/<bundleHash>/`（临时目录后 rename），不再改世界或
写旧 `noise=generatorlab` 配置。已验证：`npm run build` 成功；`npm test` 3 pass；Electron smoke
通过（输出同旧 smoke 字段，未新增 precision 断言）。后续补齐：模板卡新增“成对创建…”，
经新 IPC `glab:save-instances` 让用户选目录后写两份独立 JSON（`<base>_exact.glab.json` /
`<base>_portable.glab.json`，同参数、不同 id/precision）；Tune 编辑器 `inst-template` 行追加
`portable|exact` 显示。再次 `npm run build` 成功、`npm test` 3 pass、Electron smoke 通过
（[editor-build2.log](../build/generatorlab/v2/editor-build2.log)、
[editor-test2.log](../build/generatorlab/v2/editor-test2.log)、
[editor-smoke2.log](../build/generatorlab/v2/editor-smoke2.log)）。
**仍未完成**：UI 级大坐标输入/预览与安装库端到端冒烟（renderer/IPC 已实现但未自动化点击验证）。

GL2.06（neutral 包 + 通用 runtime，进行中）：`generatorlab-standalone` 的 runtime 现在在
没有 `/generatorlab-export.json` 时进入**外部包模式**：从 `generatorlab/packages/<id>/<hash>/`
（或 `-Dfarlands.generatorlab.home`）扫描；只装一个包时自动选；多个包时读
`config/generatorlab.properties` 的 `generator=<id>`（可带 `@<hash>`）；用
`GeneratorBundle.read` 校验后取 `CompiledGenerator.generator()`，无嵌入生成器也设定
id/name/documentHash/bundleHash 并激活 current 的 vanilla 驱动。允许 capability=`h1-exact`
（embedded 与 external 都允许）。新增 `tools/build-generatorlab-runtime.py`：把
`generatorlab-standalone` 的 api/core 嵌套 jar 摊平成通用 runtime jar（Fabric Loom dev 不加载嵌套
jar）；本次产出 `build/generatorlab/v2/runtime/generatorlab-runtime-flat.jar`。新增验收-only
`generatorlab-runtime-rig`（settings 已 include）：MC 26.3 + Fabric Loader + 上述 runtime jar，
**无 GeneratorLab 源码/无嵌入生成器**；带 `-Dfarlands.generatorlab.home=runtime-library` 启动，
日志 `loaded-external id=rolling_hills ... capability=portable ... package=...`、
`active=new-world`、`router seed=1729`、`Done (4.933s)`；RCON forceload (3,−2) 保存后
98,304 格状态 SHA-256 `063b6b5a…`，与 H1 portable 基线 **0 差异**；世界写
`generatorlab-export/binding.json`。证据：
[runtime-rig-server.log](../build/generatorlab/v2/runtime-rig-server.log)、
[runtime-rig-rcon.log](../build/generatorlab/v2/runtime-rig-rcon.log)、
[runtime-rig-dump.log](../build/generatorlab/v2/runtime-rig-dump.log)。
**仍待完成**：把 runtime 作为真正共享 Mod 的稳定 mod id/发布名（当前沿用 `generatorlab_export`
1.1.0）、多个包冲突的 runtime 实跑负向、H1 里同一 neutral 包的实跑（H1 库已读同一格式，但
exact_hills 探针不是模板输出）、编辑器“导出 neutral 包”UI 与旧 `export` fat jar 的定位、成对创建。

GL2.06 后续：`generatorlab-standalone/src/main/resources/fabric.mod.json` 的 mod id 改为
**`generatorlab_runtime`**（name `GeneratorLab Runtime`）；重建 `:generatorlab-standalone:build`
并用 `tools/build-generatorlab-runtime.py` 重新摊平（115,746 字节）→ runtime-rig 改依赖本地 Maven
`com.generatorlab:runtime:1.0.1`。新世界 `world-runtime2` 实跑：mods 列表
`generatorlab_runtime 1.1.0`，日志 `loaded-external id=rolling_hills ... capability=portable`、
`active=new-world`、RCON 保存后状态 SHA `063b6b5a…` 与 H1 基线 **0 差异**
（[runtime-rig2-server.log](../build/generatorlab/v2/runtime-rig2-server.log)、
[runtime-rig2-rcon.log](../build/generatorlab/v2/runtime-rig2-rcon.log)、
[runtime-rig2-dump.log](../build/generatorlab/v2/runtime-rig2-dump.log)）。
多包负向实跑：库同时有 `rolling_hills` 与 `exact_hills`、无 `config/generatorlab.properties`
时启动失败，`multiple generator packages ... set generator=<id> ...`（
[runtime-rig-multi.log](../build/generatorlab/v2/runtime-rig-multi.log)）。旧 M5 fallback 的
自包含 fat jar 仍由 `Exporter` 用 runtime jar 生成（其 mod id 现在也随 runtime 为
`generatorlab_runtime`，与“每实例一份 runtime”一致；未重跑旧 clean-rig 分享 jar 验收）。
`generatorlab-runtime-rig/run/` 已加入 `.gitignore`。

GL2.06 多包正向：`runtime-library-multi` 同时有 `rolling_hills` 与 `exact_hills`，在
`run/config/generatorlab.properties` 写 `generator=rolling_hills`，新世界 `world-runtime-multi-config`
运行：日志 `loaded-external id=rolling_hills ... capability=portable`、`active=new-world`，
RCON 保存后状态 SHA `063b6b5a…`，与 H1 基线 **0 差异**。证据：
[runtime-rig-multi-config.log](../build/generatorlab/v2/runtime-rig-multi-config.log)、
[runtime-rig-multi-config-dump.log](../build/generatorlab/v2/runtime-rig-multi-config-dump.log)。

**未通过/性能边界**：把 `capability=h1-exact` 的 `exact_hills`（4 八度 fBm，BigDecimal 每样本实时算）
作为中性包放原版 runtime，单包加载成功（`loaded-external ... capability=h1-exact`、
`active=new-world`）；但 RCON `forceload` 在服务器线程上生成这一区块超过 60 s，被 vanilla
Server Watchdog 以 `Watchdog (Watching Server)` 杀掉，未保存 FULL，**没有**完成“同一 exact 包在
原版普通坐标域”的逐格验收。`exact_hills` 是 build 内探针，不优化、不代表模板性能；这条只说明
4 八度 BigDecimal 生成器目前很慢，原版 runtime 的 exact 包支持未实测通过。证据：
[runtime-rig-exact.log](../build/generatorlab/v2/runtime-rig-exact.log)、
[crash-2026-12-20_11.37.14-server.txt](../generatorlab-runtime-rig/run/crash-reports/crash-2026-12-20_11.37.14-server.txt)
（run dir 忽略，仅本机可读；日志同样记录了该崩溃）。

**补测通过（轻量 exact_slab）**：新增 build 内探针 `exact_slab`（`ExactGradientNoise.sample`
1 八度、BigDecimal，capability=h1-exact；docHash `f0fb3d1a…`、bundleHash `2e3862cd…`），证明
capability=h1-exact 的 neutral 包在原版普通坐标域可继续验证。H1 新世界
`world-v2-exact-slab`（`noise=lab:exact_slab@2e3862cd…`、`exact_terrain=true`）与 vanilla
`generatorlab_runtime` runtime-rig（只装 runtime，单包自动选中）分别经 RCON forceload (3,−2)
生成并保存；两边的 98,304 格状态 SHA-256 **同为**
`c0838c8e3e61574e126fbe05c4211aa6391c2fdb93bb0f15c5148549f0747a96`（0 差异；non_air 33,803、
top 68）。日志 `loaded-external ... capability=h1-exact`（runtime）与 `lab-provider-v1 ...
capability=h1-exact`、`exact-terrain-v1 enabled=true`（H1）。代价：单区块生成约 24 s，RCON 客户端
等待会超时（需重连 save/stop；H1 无原版 Server Watchdog）。证据：
[h1-exact-slab.log](../build/generatorlab/v2/h1-exact-slab.log)、
[h1-exact-slab-dump.log](../build/generatorlab/v2/h1-exact-slab-dump.log)、
[runtime-rig-exact-slab.log](../build/generatorlab/v2/runtime-rig-exact-slab.log)、
[runtime-rig-exact-slab-dump.log](../build/generatorlab/v2/runtime-rig-exact-slab-dump.log)。
结论更新：原版 runtime 的 exact 包普通坐标域**已通过**（轻量 1 八度包）；4 八度 `exact_hills`
的 vanilla 失败单独保留为性能限制，不覆盖此结果。更早的 1e307 密度帧无关证据仍是 `exact_hills`。

**内建模式回归（v2 FarConfig 改动的回归抽样）**：固定种子 1729、新世界、结构关闭、单后台线程，
`testgen=3,-2` 后 RCON save/flush/stop；与 v1 同方法落盘 TSV 逐字节比较：
- `mc263`（默认）：SHA `1c50e0741ce7c146d494709a692e77026ee8816433959bad19073316231f64dd`，一致 0 差异（
  [h1-builtin-mc263.log](../build/generatorlab/v2/h1-builtin-mc263.log)）；
- `post118`：同 SHA `1c50e074…`，一致；
- `pre118`：SHA `8e4d1ed77bda78c2f40def4b2f6e4e1fff93e4d5a74a9a7a87606aac59571fa4`，一致；
- `cwg`：SHA `b3aa3fdce466a614d0041a3784fbc1598b77bfc6e1a3ad8c4a98a7d8d806dfe3`，一致。
日志均在 `build/generatorlab/v2/h1-builtin-<mode>.log`，新 TSV 在对应 `h1-builtin-<mode>-states/`。
`mc263_debug` 需官方 Far Lands 旗标，未重跑；其余四个内建模式回归通过。

GL2.07 负向补测（均 `POLICY VIOLATION`，未进入 Done/未运行世界）：
- `-Dfarlands.noise=generatorlab` 新世界：`noise=generatorlab is retired; use noise=lab:<id>@<bundleHash>`（
  [h1-old-noise-rejected.log](../build/generatorlab/v2/h1-old-noise-rejected.log)）。
- 复制 `world-v2-lab` 为 `world-v2-lab-tamper`，翻转快照 `Generator_rolling_hills.class` 一个字节，
  `noise=lab:rolling_hills@6741cc…` 启动：`class hash mismatch for 'generatorlab.generated.Generator_rolling_hills'`
  （[h1-tampered-snapshot-rejected.log](../build/generatorlab/v2/h1-tampered-snapshot-rejected.log)）。
- 新世界选 `noise=lab:rolling_hills@000…0`（库中无此 hash、无世界快照）：`generator package is not
  installed ...`（[h1-missing-package-rejected.log](../build/generatorlab/v2/h1-missing-package-rejected.log)）。
尚未补：API 版本不符、库更新同 id 新 hash 的旧世界不受影响（已用空库 reload 验证快照独立）、
多 hash 同 id 世界选择。旧 `noise=generatorlab` 与 `generatorlab.generator` 退役拒绝已实测。

GL2.07（终验/文档，进行中）：本轮把 v2 显著变化写入 `USAGE.md`、`CONFIG.md`、`README.zh-CN.md`、
`CHANGELOG.md`、`AGENTS.md` 顶部/对应段（v2 定稿链接、`noise=lab:<id>@<bundleHash>`、旧键退役、
exact/portable、版本库、`generatorlab_runtime`、已知边界）。离线构建
`:generatorlab-api:build :generatorlab-core:test :generatorlab-core:installDist :generatorlab-standalone:build :mod:build frameCoordinateCheck`
→ `BUILD SUCCESSFUL`（36s；frame 检查 PASS；log：
[final-build-round2.log](../build/generatorlab/v2/final-build-round2.log)）。本轮已完成但**未全部
通过**：负坐标/移动 Y 窗口密度帧无关、世界快照缺包/篡改/API 不符等负向、普通原版 runtime 的
exact 包逐格验收、编辑器 UI 端到端点击、最终全量离线构建与本账本 closed 标记仍未完成；
v2 保持 in progress，不把上述边界写成已通过。

**Electron UI 冒烟（v2）**：扩展 `--smoke`：切到 Template 页，验证三个模板各出现
`Exact… / Portable… / 成对创建…` 三个按钮（`templateControls`）；点击 `heightfield.fbm` 的 Exact，
`inst-template` 显示 `heightfield.fbm@1 · 2D heightfield · exact`，预览就绪（`documentHash` 前缀
`03a1bc755343…`）；把 X 原点输入改成 BigInt 字符串 `10000000000000000`（>2^53），触发了
“正在计算预览…”并回到“预览就绪”，`xOrigin` 仍为该字符串，没有转成 JS number。证据：
[editor-v2-precision-bigint.json](../build/generatorlab/m4/editor-v2-precision-bigint.json)、
[editor-v2-exact-bigint.png](../build/generatorlab/m4/editor-v2-exact-bigint.png)、
[editor-smoke3.log](../build/generatorlab/v2/editor-smoke3.log)。说明：UI 大坐标冒烟用的是 1e16
（验证 BigInt 输入非 JS number 路径）；1e307 的 exact 采样/模板由 JUnit `ExactPrimitivesTest`/
`ExactProfilesTest` 覆盖。安装到 H1 版本库的 IPC 仍未通过原生目录对话框做端到端点击测试。

**负坐标与移动 Y origin 的密度帧无关（labprobe）**：
- 负坐标：绝对 X≈−1.6e307（section origin A=−10^306；B=−10^306+10，同绝对目标），
  两帧 `farlands.testgen.labprobe` 连续四列（X+0..3，Y=64）的 H1 sampler raw bits 完全相同：
  `0, 1053752411, 1062462201, 1067654801`，且每点 H1 sampler == core。证据
  `build/generatorlab/v2/h1-exact-far307-neg-labprobe-{a,b}.log`。
- 移动 Y origin：A `testgen.origin=0,1000000,0`、labprobe Y=64；B `0,1000001,0`、labprobe Y=48；
  两者都得到绝对 Y=16,000,064，X+0..3 的 bits 完全相同（`−881581056, −881581056, −881581057,
  −881581057`），且每点 H1 sampler == core。证据
  `build/generatorlab/v2/h1-exact-ywin-labprobe-{a,b}.log`。
  **限制**：日志同时有 `[FARLANDS-Y] farlands.y.window ignored: the wide2560 patch set is not
  installed`，所以这次只验证了 frame origin.y 移动时密度/绝对 Y 传递，不是实际 wide2560
  垂直窗口世界生成；该完整 Y-window 验收列为 paused。
结合正坐标 1e307 两帧结果，密度层帧无关已覆盖正/负 X 和移动 Y origin；全方块状态仍未要求通过。



## GL3.10 Terrain Pack v1（v1 标准已交付；post-v1 硬化/验证 backlog 见下）

用户否决把 Backrooms 当产品功能/内置模板：它只是“任意方块结构地形”的能力例子；也不做新增
维度/`execute in`。新标准是用户用编辑器写出任意方块级地形，导出为版本目录内嵌数据包的地形包，
在 Runtime 与 H1 中选择并直接替换主世界。WorldProfile v1 的自定义维度走独立实验能力，不作为
本工作流主线。

已确认边界（2026-12-21 用户答复）：

1. 第一版用现有 Java 编辑器写方块级 `TerrainGenerator`，可少量参数化模板；不做可视化方块图。
2. manifest 声明原版 worldgen 开关；用户自定义地形默认关闭，开启需确认并记录。
3. H1 只要求普通主世界坐标，不要求 FarLands 宽坐标/移动 frame/自定义 Y。
4. 可选生成器安全出生点契约。
5. 2D 方块级 X-Y/X-Z/俯视预览，3D 以后。
6. 普通方块/常见 block state、每区块纯函数、跨区块坐标数学；block entity/结构模板/自定义
   biome/surface rule/feature 以后。
7. Backrooms 不发行；测试只用 build 下合成 fixture。
8. 地形包放 `<versionDir>/generatorlab/terrains/<id>/<hash>/`：manifest、可编辑源码/编译类、
   内嵌 `datapack/`、README；H1 世界创建与 Runtime 选择；世界绑定 id@hash 并快照。
9. 直接替换主世界，一个世界一个包，只影响新建世界；下界/末地/玩法/资源保持原版；旧世界不迁移。

GPT/Codex 已产出执行长计划并已把中文决策基线 + 英文计划落盘：
[TERRAIN-PACK-V1.md](TERRAIN-PACK-V1.md)。原始 artifact
`build/generatorlab/v3/codex-terrain-long-plan.md`（未提交）。计划定义 DoD、包/API 形状、M0–M6
门（每门含文件范围/判据/暂停重启边界）、测试/性能矩阵、风险。

**M0 技术门关闭**（主世界数据包 pre-registry 装载 + 方块写入钩子在 Runtime/H1 零 frame 均通过；
剩余观测边界移后续门）。M0 探针、构建、世界、日志在
`build/generatorlab/v3/terrain/M0/`（未提交）。**M1 已关闭**（API/compiler/bundle/CLI/Runtime
最小竖切 + 逆序/并发 gate）。**M2–M6 已有大量实现与验收证据，但未最终关闭**：Runtime
dedicated config/CLI 选择、binding/snapshot/managed datapack、H1 dedicated selection 与
headless create-world picker、编辑器三视图/构建/ZIP/源码重编辑与 Param Flat 源码模板、
独立 features/structures 开关、mobs 默认关、Runtime/H1 可选安全 spawn、install 锁/回滚/
恢复、junction 拒绝等均已落地。当前矩阵（Round 59）：core **59/0**、editor **29/29**、
H1 `terrainPickerCheck` PASS、Runtime 1.0.25 smoke、Electron `TERRAIN SMOKE OK`；旧 H1
density exact-island 与 Runtime rolling_hills 路径回归通过。

**v1 交付结论（2026-12-23）**：用户确认的核心标准已交付并留有验收证据：可重编辑 Java
`TerrainGenerator` + Param Flat 源码模板、三视图真实 2D 预览（含 spawn 元数据/画布
marker）、`generatorlab/terrains/<id>/<hash>/` 版本库包 + 内嵌 datapack + ZIP 交换、
Runtime/H1 新世界选择与 binding/snapshot、主世界替换（普通坐标、零 frame 守卫）、
features/structures/mobs 默认关与确认、可选安全 spawn、install 锁/回滚/恢复与 junction
拒绝；测试不发行 Backrooms 产品内容。剩余工作转为 **post-v1 硬化/验证 backlog**：
图形 integrated client 实点（本机 native `0xC0000005`）、原生 Electron 文件对话框、
`carvers` 未暴露、完整 M6 异常注入/性能/跨平台矩阵。它们不再阻塞本次 v1 交付宣告。

- **M0.1 主世界 noise_settings override 生效**：从 26.3 jar 克隆
  `data/minecraft/worldgen/noise_settings/overworld.json`，只把 `default_block` 从
  `minecraft:stone` 改为 `minecraft:gold_block`，放进世界 `datapacks/m0pack/`，
  空生成器库、无 `config/generatorlab.properties`，新世界 `world-m0-datapack` 启动
  `Done (4.020s)`，发现 `file/m0pack`。RCON forceload (0,0)，save/stop 后 chunk (0,0)
  dump：`non_air=32405, highest=62`，块计数中 `minecraft:gold_block=11884`
  （另有 deepslate/tuff 等原版块）。证明世界数据包覆盖的是主世界 noise settings，而不是新增
  dimension。证据：`m0.1-server.log`、`m0.1-rcon.log`、`m0.1-dump.log`、
  `m0.1-overworld-states/chunk.tsv`。
- **M0.2 block hook probe**：临时新增环境变量门控的 `StandaloneTerrainProbeMixin`，
  `@Inject` 到 `NoiseBasedChunkGenerator.buildTerrain` HEAD，取消原版地形并直接写
  `LevelChunkSection`，图案：所有列 y=0 `gold_block`；y=1..5 在绝对坐标
  `worldX mod16∈{0,15}` 写 `emerald_block`、`worldZ mod16∈{0,15}` 写 `diamond_block`；
  y=1 非墙格偶数 `x+z` 写 `lapis_block`；prime heightmaps 后返回 completedFuture(chunk)。
  probe runtime 1.0.8（本地 Maven 坐标），rig 临时切 1.0.8。首次 **未关 features** 的
  `world-m0-hook`（datapack 把 overworld biome_source 固定为 `minecraft:the_void`）
  dump 显示我们图案正常，但出现了 `minecraft:stone`（每 chunk 64–255）和 1 个 cobblestone，
  说明只取消 buildTerrain 不足以阻止原版 feature/decor 阶段，不能当作 M0 关闭。
- **M0.3 关闭 decoration 阶段后零残留**：环境变量
  `GENERATORLAB_TERRAIN_PROBE_FEATURES=off` 使 `StandaloneTerrainFeatureProbeMixin`
  取消 `ChunkGenerator.applyBiomeDecoration`（HEAD cancel，WorldGenLevel 仅 overworld），
  新世界 `world-m0-hook2` 同样 datapack/seed=1729。RCON forceload 六个覆盖 signed seam
  的 chunk（[-1,-1]..[1,0]），保存后逐 chunk dump：5 个 chunk 各
  `non_air=654`、`gold=256, diamond=160, emerald=140, lapis=98, air=97650`，无 stone/cobble；
  对 491,520 个方块逐格按绝对坐标期望公式校验 `mismatches=0`。证据：
  `m0.2-*`（泄漏实验）、`m0.3-*`（通过）、`m0.3-pattern-verify.log`。
- **M0.4 重启/其他维度**：同世界 `world-m0-hook2` 重启（同 probe 环境变量）`Done (0.682s)`，
  再 forceload 新 overworld chunk (2,0)，保存 dump 仍 exact：`654 non_air，
  gold 256/diamond 160/emerald 140/lapis 98`，pattern verify 0 mismatch、SHA
  `043b4b52…`。同世界强制加载 Nether chunk (0,0)：`netherrack=13798, lava=1805,
  bedrock=1549, blackstone=169 …`，无任何 probe 哨兵 block；End chunk (0,0)：
  `end_stone=12157`，无哨兵。证据：`m0.4-restart.log`、`m0.4-rcon.log`、
  `m0.4-overworld-dump.log`、`m0.4-pattern-verify.log`、`m0.4-nether-end-*.log`。
  本次 restart 只证明了新生成 chunk 仍走 probe；M0.1 的 noise_settings override 在重启时仍生效
  尚未单独观测。
- **状态清理**：临时 probe 源码/混入配置/rig 版本升级已从 tracked 源码还原；保存为
  `m0-runtime-probe-tracked.patch` 与 `probe-source/` 供复查。rig `server.properties` 恢复
  `level-name=world-runtime-snapshot-test2`，config 恢复 `generator=rolling_hills`；探针世界和
  `world-m0-*` 留在 rig run（build ignored）。
- **M0.5 H1 零 frame 侧通过**：在 `mod` 临时加同一对 probe mixin（package
  `com.farlands.g1.mixin`，`farlands-world.mixins.json` 注册），`mod/run/world-m0-h1`
  新世界预置 `farlands.properties` 为 `noise=mc263, terrain.mode=vanilla, exact_terrain=false`，
  数据包 `m0-hook-datapack`，环境变量 `GENERATORLAB_TERRAIN_PROBE=1` / `..._FEATURES=off`，
  `:mod:runServer`。日志：`[GeneratorLab] M0 H1 terrain probe wrote chunk [0, 0] minY=-64`；
  `[FarLands] world-noise-v1 noise=mc263`；`MovingOriginStorage` 明确
  `[FarStore] origin path=...\world-m0-h1\dimensions\minecraft\overworld\farlands-origin.txt
  section=Address[x=0, y=0, z=0]` 与 `[Frame] ... startup ... section=Address[x=0,y=0,z=0]`
  （三个维度都是 zero frame）；`Done (1.198s)`。RCON forceload 6 chunk 后 dump 5 个 signed seam
  chunk（[-1,-1]..[1,0]）逐格校验：491,520 blocks，**0 mismatch**，计数与 Runtime 相同
  （air 488250、gold 1280、diamond 800、emerald 700、lapis 490，每 chunk 654 non-air）。
  **H1 与 Runtime 5 个 chunk 的 SHA-256 完全相同**：c810d864…、663a951f…、42bc9486…、
  a70742b7…、33242385…（较 Runtime M0.3 的同坐标列表）。证据：
  `m0-h1-server-featgate.log`、`m0-h1-rcon.log`、`m0-h1-states/dump.log`、
  `m0-h1-pattern-verify.log`、`m0-h1-compile.log`。
- 出生点观察：两套 probe 世界保存的 `level.dat` 的 `Data.spawn.pos` 都是 `[96, 6, 16]`，
  其中 y=5 是 diamond_block、y=6/7 是 air；即服务端把 spawn 放到了 probe 墙顶的可站立面
  （仅保存后读取，未用游戏客户端实际登录/落地）。证据：`m0-spawn-check2.log`、
  `m0-spawn-{runtime,h1}-chunk_6_1/`。
- **M0.6 版本库内嵌数据包 pre-registry 装载通过（Runtime + H1）**：目录 mock
  `build/generatorlab/v3/terrain/M0/version-mock/generatorlab/terrains/m0probe/<64a>/`，
  内嵌 `datapack/` 为 M0.1 的 overworld `noise_settings` override；新世界 `world-m0-bootstrap`
  的 `world/datapacks/` **为空**。临时 probe 在 `WorldLoader.load` HEAD 读 env
  `GENERATORLAB_M0_TERRAIN_PACK_ROOT`，把该 root 作为 `FolderRepositorySource`
  （server data）加进 `PackRepository.sources`，reload 后启用发现的新 pack：
  `[GeneratorLab] M0 bootstrap root=...\terrains\m0probe\<64a> ... packId=file/datapack
  enabled=true selected=[file/datapack, ...]`。Runtime 服务端启动 3.472s，新世界无手工
  datapack 时 chunk (0,0) SHA 仍为 `e8af30c3…`、gold_block=11884、non_air=32405。
- 同 bootstrap 在 H1 新世界 `world-m0-bootstrap-h1`（`world/datapacks/` 也为空，零 frame）：
  `mod` 放同样 probe 并在 `farlands-world.mixins.json` 注册；`Done (8.157s)`，启动日志同样
  `packId=file/datapack enabled=true`；chunk (0,0) SHA 同样 `e8af30c3…`、gold_block=11884、
  non_air=32405。说明版本库根目录的 embedded datapack 在 registry 加载前就进入
  PackRepository，不依赖复制到 `world/datapacks`，且两 hosts 对主世界生效一致。
- **重启与维度隔离**：Runtime/H1 同世界重启后再次注入同一 root，新 overworld chunk (1,0)
  两者 SHA 均为 `386acfe6…`、gold_block=9248、non_air=31182（`world-m0-bootstrap` 与
  `world-m0-bootstrap-h1`）；H1 重启后强制加载 Nether/End 样本分别
  `45c72729…/4fefb710…`（netherrack/lava…，end_stone，无 probe block），与 Runtime 样本一致。
  H1 restart 日志每个维度 `[Frame] ... section=Address[x=0,y=0,z=0]`。证据：
  `m0-bootstrap-server*.log`、`m0-bootstrap-rcon*.log`、`m0-bootstrap-dump*.log`、
  `m0-bootstrap-counts*.log`、`m0-h1-bootstrap-*.log`、`m0-h1-bootstrap-restart-*.log`、
  `m0-h1-bootstrap-nether-end-counts.log`。
- **M0 边界（不宣称已验证）**：未测游戏客户端 integrated create-world 流程，只测无头服务端；
  light 数值未逐扇区测量（保存块 NBT `isLightOn=1` 但未读 light array）；真实玩家客户端出生
  落地未做（只确认 `level.dat` spawn 与脚下/上方方块）。这些进入 M2/M3/M5a/M6 的回归清单，
  不作为 M0 已通过项。探针源码已还原（Runtime/bootstrap patches 在 `bootstrap-probe-*`；
  H1 方块 probe 在 `m0-h1-probe-tracked.patch`/`h1-probe-source/`）；rig `server.properties`
  和 config 均恢复原状（runtime `world-runtime-snapshot-test2` / `generator=rolling_hills`；
  H1 `world-v2-perf-island-after`）；探针世界留 build/rig run。

### GL3.10 M1（closed）：共享 TerrainGenerator API / compiler / buffer / CLI / Runtime 竖切

证据目录 `build/generatorlab/v3/terrain/M1/`（未提交）。

- **API**（`com.generatorlab.api.terrain`）：`TerrainGenerator.generate(TerrainChunk, TerrainWriter)` +
  optional `spawn(TerrainWorld)`；`TerrainChunk(seed, chunkX, chunkZ, minY, maxYExclusive)`、
  `TerrainWriter.setBlock(localX, y, localZ, blockState)`、`SpawnPoint`、`TerrainApi`
  VERSION=1/label。约定确定性、纯函数、无静态可变状态/IO/线程/外部库。
- **core**：`TerrainDocumentCodec` schema `generatorlab.terrain.document/1`（id/name/desc/
  terrainApi=1/kind=java/source entryClass+files；严格路径/大小/字段）；`TerrainBuffer`
  （16×16×height，默认空气，越界/非法 block-state/未知 property 拒绝，property 重排 canonical）；
  `TerrainBundle` schema `generatorlab.terrain.bundle/1`（terrain-document.json、
  terrain-manifest.json、classes/；校验 documentHash/class hashes/bundleHash，篡改拒绝）；
  `JavaTerrainCompiler`（复用 `JavaGeneratorCompiler` 的 javac、选项、diagnostics、MemoryClassLoader
  基础；entry 必须实现 terrain `TerrainGenerator`）；CLI `terrain-validate` /
  `terrain-compile <doc> --out` / `terrain-fill <doc|bundle> --chunk-x --chunk-z --seed
  --min-y --max-y --out`。legacy density API/CLI 不改语义。
- **core tests**：新增 `TerrainCoreTest` 4 项通过（compile/fill deterministic + signed coords、
  invalid writes/states reject、bundle tamper rejection、CLI compile/fill TSV）；全 core
  **44 tests / 0 failure**（含原 40 项 legacy；`m1-core-test-summary.txt`、`m1-core-full-test.log`）。
  CLI 两次独立进程编译同一 doc：bundleHash `fd53dcd6…`、class hash `3a4835ae…`、class bytes
  相同（`m1-compiler-repro.log`）。fixture 文档 hash `006612b6…`。
- **Runtime M1 developer gate**：`StandaloneTerrainRuntime` 在 mod init 读 env
  `GENERATORLAB_M1_TERRAIN_PACK_ROOT`，`TerrainBundle.read(root)`；日志
  `generatorlab-terrain-v1 active id=m1_fixture documentHash=006612b6… bundleHash=fd53dcd6…`。
  `StandaloneTerrainMixin` 在 `NoiseBasedChunkGenerator.buildTerrain` HEAD 用 `TerrainBuffer.fill`
  生成并把非 air 状态经 MC `BlockStateParser`/`BuiltInRegistries.BLOCK` 写 sections + prime heightmaps，
  返回 completedFuture(chunk)；`StandaloneTerrainFeatureMixin` 取消 active terrain 的
  `applyBiomeDecoration`（默认 off）；`StandaloneTerrainBootstrapMixin` 复用 M0 pre-registry 路径
  把 fixture 的 `datapack/` 加入 PackRepository 并启用（`enabled=true selected=[file/datapack]`）。
  运行时版本 1.0.12（flat jar 172,683 bytes），rig build.gradle 临时/提交切换需 build 方生成该坐标。
- **真实 26.3 验收**：fixture root = `build/generatorlab/v3/terrain/M1/fixture-pack`
  （`terrain-document.json` + `terrain-manifest.json` + `classes/` + `datapack/`）；新世界
  `world-m1-runtime`（空生成器库、无 `config/generatorlab.properties`）启动 `Done (0.779s)`，
  日志 `generatorlab-terrain-v1 chunk=5,0 seed=1729 blocks=415…` 等。RCON forceload [-16,-16]..[31,15]
  后 save/stop；dump 五个 signed seam chunk，与 CLI `terrain-fill` 同为 seed=1729、minY=-64、
  maxY=320 的 98,304 行 TSV 逐行（排序后）`equal_sorted=True`：chunk (0,0), (-1,0), (0,-1),
  (-1,-1), (1,0) 全部；nonAir 416/415，最高 y=5。重启同一世界 `Done (0.505s)`，再生成
  chunk (2,0)，与 CLI chunk 2,0 同样 98,304 行 `equal_sorted=True`。证据：
  `m1-runtime-server.log`、`m1-runtime-rcon.log`、`m1-runtime-restart*.log`、
  `m1-parity-cli-runtime.log`、`m1-parity-restart.log`、`runtime-states/`、
  `cli-volumes/`。
- **M1 逆序/并发 gate**：新世界 `world-m1-concurrency`；按 `(12,12)→(11,12)→(12,11)→(11,11)`
  逆序 RCON 请求远 chunk，服务端 worker 生成并保存；每个 98,304 行与 CLI `terrain-fill`
  排序后逐行 `equal_sorted=True`（nonAir 416/415，最高 y=5）；`Done (0.829s)`；
  日志四 chunk 由 Worker-Main-1 生成。证据：
  `build/generatorlab/v3/terrain/M1/concurrency/{server.log,rcon.log,parity.log}`、
  `runtime-states/`、`cli/`。Runtime rig 的 server.properties/config 已恢复。
- **M1 边界（不宣称已验证）**：light array 数值未逐格观测（保存 chunk 只有 `isLightOn=1`；
  列入 M6 回归）；完整 26.3 block-state 注册表等价未生成，当前只覆盖 fixture 的
  gold/lapis/diamond + `oak_log[axis=x]`，运行时会经 `BlockStateParser` 拒绝未知状态；
  本轮没有做全注册表等价。Runtime 激活仍是 env developer gate，无用户选择/快照/绑定
  （M2）；H1 适配 (M3)；`terrain-fill` 的 spawn 逻辑/2D/3D 编辑器 (M4/M5a/M5b)。M1 已按已完成
  的 gate 关闭，不把未测 light/registry 算作已验证。探针 fixture 不发行、不叫 Backrooms；
  所有 fixture/世界/日志都在 `build/`。

### GL3.10 M2 进行中：TerrainPack manifest/hash、world binding/snapshot、managed datapack

证据目录 `build/generatorlab/v3/terrain/M2/`（未提交）。M2 尚未关闭，剩余选择入口等见 TASK。

- **TerrainPack / world store (core)**：`TerrainPack` 校验 `terrain.json`
  schema `generatorlab.terrain/1`、id/name、bundle hash/document hash、datapack digest 与 terrain
  hash（hash=sha256(`generatorlab.terrain/1\nid\nbundleHash\ndataPackDigest\n`)）；
  `dataPackDigest` 按 relative path + NUL + sha256(bytes) 的排序树摘要。`TerrainWorldStore`：
  snapshot `generatorlab-export/terrain/snapshot/`、binding
  `generatorlab-export/terrain/binding.json`（schema `generatorlab.terrain.binding/1`）、
  managed pack `datapacks/generatorlab-terrain-<terrainHash>/`；install 先复制 snapshot/managed
  再写 binding；ensureManagedPack 仅在 managed 缺失时从 snapshot 重建，存在但 digest 不匹配即拒绝。
  新 CLI `terrain-pack-validate`、`terrain-install-world <pack> --world <worldDir>`。
  当前 fixture pack hash `fb532aa3b0150e8a…`、dataPackDigest `8cdfd7f4e73c39b5…`，
  bundleHash `fd53dcd6…`。
- **core tests**：`TerrainCoreTest` 增至 5 项；全 core **45 tests / 0 failure**
  （`m2-core-test-summary.txt`）。新测试：pack seal/hash、world binding、managed 缺失重建、
  modified managed 拒绝、datapack 增文件 → pack digest mismatch 拒绝。
- **Runtime world-bound dev gate**（env `GENERATORLAB_M2_WORLD_DIR`）：
  - CLI `terrain-install-world` 把 fixture pack 安装到新世界 `world-m2-a`（managed pack +
    snapshot + binding；`m2-install-world.log`），无 density generator 绑定；
  - 以 env world dir 启动 26.3 服务端（空库、无 config）：`Done (0.596s)`，日志
    `bound-world id=m1_fixture terrainHash=fb532aa3… bundleHash=fd53dcd6… snapshot=…`、
    `world-bootstrap … packId=file/generatorlab-terrain-fb532aa3… enabled=true selected=[…]`、
    `generatorlab-standalone-v1 terrain-bound world=true density=skipped terrainHash=…`；
  - RCON forceload 5 signed seam chunk 后 save/dump：每个 98,304 行与 M1 CLI `terrain-fill`
    排序后逐行 `equal_sorted=True`（`m2-world-a-parity.log`，states 在 `world-a-states/`）；
  - 删除 managed datapack 后重启：由 snapshot 重建并再次启用（`Done (0.387s)`，
    `m2-world-a-restart.log`），新 chunk (2,0) 与 CLI `equal_sorted=True`
    （`m2-world-a-restart-parity.log`）。
- **同一 id 两 hash 选择**：版本库 `terrains/m1_fixture/<hash>/` 同时放 A（`fb532aa3…`，
  bundle `fd53dcd6…`、gold floor）与 B（`0ea7ecb9…`，bundle `c1e382b1…`，源码把
  gold_block 换成 emerald_block，同 datapack digest）。CLI 安装到新世界 `world-m2-b` 后，
  Runtime bound-world/world-bootstrap 选择 B（日志 `terrainHash=0ea7ecb9…`、`packId=file/
  generatorlab-terrain-0ea7ecb9…`、density=skipped），chunk (0,0) 与 CLI B 的 98,304 行
  `equal_sorted=True`；与 A 同坐标体积 `equal=False`，B gold=0、emerald=256。
  证据：`m2-world-b-server.log`、`m2-world-b-parity.log`、`cli-b-chunk_0_0.tsv`、
  `world-b-chunk_0_0/`。core 测试新增 terrain.json hash 被改成全 0 时 `TerrainPack.read`
  拒绝（5/5 通过）。
- **版本库枚举与 dedicated 自动定位**：`TerrainLibrary.list/find` + CLI
  `terrain-library-list <versionDir>`；M2 mock 版本库返回 A/B 两 hash（id `m1_fixture`，按 hash
  排序；路径名与 pack id/hash 不符拒绝）。Runtime 1.0.14 的
  `StandaloneTerrainRuntime.locateWorldDir()` 在 dedicated（Fabric EnvType.SERVER）读取
  `cwd/server.properties` 的 level-name；`world-m2-a` 不带 `GENERATORLAB_M2_WORLD_DIR` 和
  `GENERATORLAB_M1_TERRAIN_PACK_ROOT` 启动仍 `bound-world terrainHash=fb532aa3…`、
  `world-bootstrap … enabled=true`、`terrain-bound world=true density=skipped`、
  `Done (0.481s)`（`m2-auto-world-server.log`）。集成客户端仍需要 env，等待真正 UI hook。
- **旧/未绑定世界不迁移**：新世界 `world-m2-plain`（无 terrain binding、空库、无 config、
  无 env）启动 `Done (3.362s)`，日志无 generatorlab-terrain/bound/world-bootstrap；
  forceload chunk (0,0) `non_air=32405`、deepslate/stone/water，`gold_block=0`/
  `emerald_block=0`，不是 fixture（`m2-plain-*.log`、`plain-chunk_0_0/`）。
- **density 默认路径回归**：`world-m2-density`（无 terrain binding、config
  generator=rolling_hills、library runtime-library-customdim）`Done (3.653s)`，日志
  `active=new-world id=rolling_hills …`、`router seed=1729 … dimension=minecraft:overworld`，
  无 terrain-bound（`m2-density-regression.log`、`m2-density-rcon.log`）。Runtime rig
  server.properties/config 恢复原状。
- **Runtime config 选择（dedicated 新世界）**：Runtime 1.0.16 在 mod init 读
  `config/generatorlab.properties` 的 `terrain=<id>@<64hex>`；仅当 dedicated 世界目录不存在或
  为空（没有 level.dat/region/dimensions/datapacks 等）才从
  `libraryRoot/terrains/<id>/<hash>` 安装；已有地形绑定或已有世界直接忽略选择并记日志。
  新世界 `world-m2-select`（无 env、无 CLI 预安装）日志
  `selected terrain=m1_fixture@fb532aa3… for new world=…`、
  `bound-world id=m1_fixture terrainHash=fb532aa3…`、`world-bootstrap … enabled=true`、
  `terrain-bound world=true density=skipped`、`Done (0.633s)`；chunk (0,0) 与 CLI A 98,304
  行 `equal_sorted=True`（`m2-select-*.log`、`select-chunk_0_0/`）。
  同一 config 指向已有未绑定世界 `world-m2-plain`：
  `terrain config selection ignored for existing/newly-bound world=…`，无 terrain-bound，
  Done (1.830s)（`m2-select-oldworld.log`）。TerrainLibrary 现在接受 versionDir 或
  generatorlab library root，修复了 config selection 第一次用 libraryRoot 查找时的路径错误。
- **invalid hash 与重试**：新世界 `world-m2-retry` 配置 hash 为 64 个 0，mod init 失败
  `GeneratorLab terrain config selection failed` / `terrain pack is not a local directory:
  …terrains\m1_fixture\000…`；失败后 `world-m2-retry` 目录和 binding 均不存在（未创建）。
  仅把 config 改回有效 A hash，同世界名重试：`selected terrain=… for new world=…`、
  `bound-world …`、`world-bootstrap … enabled=true`、`terrain-bound density=skipped`、
  `Done (0.634s)`；chunk (0,0) 与 CLI A 98,304 行 `equal_sorted=True`
  （`m2-retry-invalid.log`、`m2-retry-valid.log`、`m2-retry-parity.log`、`retry-chunk_0_0/`）。
  这覆盖了 bad hash 拒绝与失败后重试；`preset` 尚无声明，不能校验。
- **M2 未完成 / 边界**：用户可见 GUI picker / 集成客户端 creation timing（目前是 CLI
  install/枚举 + dedicated config/env 选择）；invalid preset（当前无 preset 字段）；
  install 不是完整事务
  （snapshot、managed 先复制后写 binding，失败恢复与锁未证明，M6 硬化）；只支持一个 overworld
  terrain pack，WorldProfile 自定义维度路径继续独立保留。**暂停项**：GUI picker / 集成客户端
  creation timing；重启条件：M4 编辑器地形页/安装入口接上 TerrainWorldStore + TerrainPackBuilder。
- **Runtime config 冲突拒绝（本轮）**：新 world `world-m5-config-conflict` 同时写
  `generator=rolling_hills` 与 `terrain=m1_fixture@fb532aa3…`，Runtime 1.0.24 启动失败：
  `IllegalStateException: config/generatorlab.properties cannot set both generator and terrain`，
  且 world 未写 binding（`m5-runtime-config-conflict.log`）。测试后 server.properties/config
  已从 M5 备份恢复。M2 的 GUI picker / integrated timing 与 invalid preset 边界仍在。

### GL3.10 M4 后端起步：TerrainPackBuilder + CLI terrain-pack-build

证据目录 `build/generatorlab/v3/terrain/M4/`（未提交）。

- `TerrainPackBuilder.build(TerrainDocument, datapackDir, versionDir)`：编译文档、写
  TerrainBundle、复制 embedded datapack、算 dataPackDigest、生成 terrain.json（schema/
  id/name/hash/bundleHash/documentHash/dataPackDigest）、经临时 staging 目录发布到
  `<versionDir>/generatorlab/terrains/<id>/<hash>/`；同 hash 幂等，不覆盖不同 pack；未写
  ZIP/编辑器 UI/源码重开。
- CLI `terrain-pack-build <terrain-document.json> --datapack <dir> --version <versionDir>`。
  `TerrainCoreTest.terrainPackBuilderSealsIntoVersionLibrary` 新增并通过；terrain 测试
  **6 个通过**（全 core 仍通过；当前文件 `m4-builder-test1.log`，XML `TerrainCoreTest.xml`
  tests=6 failures=0）。用 M1 fixture doc + m0-hook datapack 经 CLI 经 builder 重建得到已有
  A hash `fb532aa3…`（幂等；`m4-pack-build-cli.log`）。
- 下一步：M4 编辑器 terrain 页面（源码编辑、seed/chunk、XY/XZ/俯视 2D 预览、重采样、
  ZIP 导出/安装/重新打开）。M3 H1 适配待 M4 或 M2 关闭后开始。

### GL3.10 M4 编辑器 Terrain 第一切片（in progress；ZIP/源码文档已接，原生对话框实点/UI smoke 未做）

Codex/GPT 在本轮实现，lead 独立复跑 `npm test` 22/22 与 Electron smoke（`TERRAIN SMOKE OK`），
并复核截图。git tracked 改动：editor `core.ts/main.ts/preload.ts/renderer/{app.ts,index.html,styles.css,terrain-page.ts}`、
新 `terrain.ts/terrain-preview.ts/terrain-worker.ts`、`editor/test/terrain.test.mjs`、README；
core `TerrainPackBuilder` 改为非替换 move（不覆盖不同 pack）。证据与源码补丁在
`build/generatorlab/v3/terrain/M4/`（未提交）。

- **第 5 标签「⑤ 地形 Terrain」**：旧 Tune/Template/Author/World 四页不动；表单可编辑 id/name、
  entryClass、Java TerrainGenerator 源码（starter 是 synthetic pattern，不是 Backrooms）、
  signed 64-bit seed 文本、chunkX/Z、XY 局部 Z、XY 显示窗口、XZ 固定 Y。源码真实经 core
  `terrain-fill` 在临时 doc 上编译/填充（-64..319，98,304 格），不是前端假数据。
- **2D 方块预览**：`terrain-preview.ts` 解析 CLI TSV，生成 X-Y 垂直（默认 16×49，Y -16..32）、
  X-Z 水平（16×16，Y=0）、top-down 最高非空气（16×16，带 y）三画布；调色板覆盖 gold/lapis/
  diamond/emerald/oak_log/stone 等并有确定性 fallback；悬停显示坐标/方块；预览按钮重采样。
  旧请求失效、CLI 30s deadline、源码诊断展示；预览需要勾选信任 Java 源码。
- **构建到版本库…**：选 26.3 Fabric Loader 版本目录、确认后经 core `terrain-pack-build` 用
  `TerrainPackBuilder` 发布到 `<versionDir>/generatorlab/terrains/<id>/<hash>/`；embedded
  datapack 只有 `pack.mcmeta`（min/max_format 121），对 runtime M2 默认失败/取消 feature 足够。
  返回 id/hash/path 并显示 Runtime M2 dedicated 配置 `terrain=<id>@<hash>`（新世界）；
  已有世界不迁移。不改源码内容/覆盖旧 hash。
- **验证**：`npm test` 22 通过（新增 4 个 terrain preview/parser/color/input 测试；旧 18 仍在）；
  Electron smoke exit 0，五页均访问，Terrain 预览/重采样/诊断/构建断言通过；
  `editor-terrain-smoke.json`：seed1729/chunk0,0 →416 nonAir、画布 16×49/16×16/16×16；
  seed1728 checker 颜色变化；chunk(-1,0) log 变 lapis；非法源码有 javac 诊断；同源码重建
  `pattern_terrain` hash `02c3d355…` 幂等、改显示名变 `70dea614…`、旧包仍 `terrain-pack-validate`。
  截图 `editor-terrain-smoke.png` 已读。`lead-editor-test.log`、`lead-editor-smoke.log` 为
  lead 独立复跑。
- **ZIP 交换（core）**：`TerrainPackZip.export/importZip`（zip root = pack 目录内容；
  拒绝绝对路径/`..`/反斜杠/重复项，MAX_ENTRIES=512、MAX_TOTAL_BYTES=32 MiB；导入写临时
  staging、`TerrainPack.read` 验证后移到 `generatorlab/terrains/<id>/<hash>`，同 hash 幂等）。
  CLI `terrain-pack-export-zip`、`terrain-pack-import-zip`。TerrainCoreTest 新增
  `terrainPackZipRoundTripPreservesIdentity`，terrain tests 7、全 core **47 / 0 failures**。
  实测 A pack 导出 `terrain-export-test.zip`（3323 bytes、6 entries），导入新版本目录得到
  同一 hash `fb532aa3…`（`m4-zip-*.log`、`zip-export-cli.log`、`zip-import-cli.log`）。
- **编辑器 ZIP / 源码文档**：新增按钮「保存源码…」「打开源码…」「导出地形包 ZIP…」
  （构建成功后启用）「导入地形包 ZIP…」；main IPC `glab:terrain-export-zip` /
  `glab:terrain-import-zip`（ZIP 与版本目录原生对话框）/ `glab:terrain-save-document` /
  `glab:terrain-open-document`（JSON 对话框 + `terrainDraftFromDocument` 校验）；preload 暴露对应
  bridge；打开源码回填并清 trust/lastPack，导入显示 packDir 与 `terrain=<id>@<hash>` 提示。
  `npm test` **23/23**（新增 document round-trip 测试），Electron smoke 仍 exit 0
  `TERRAIN SMOKE OK`（`m4-zip-editor-test2.log`、`m4-zip-smoke.log`）。未 click 新按钮的原生
  对话框，故 ZIP/保存/打开按钮的 UI 端到端 smoke 未验。
- **导入 pack 自动回填源码**：main IPC `glab:terrain-load-pack-document` 调
  `loadTerrainPackDraft(packDir)` 读 `<packDir>/terrain-document.json` 并走
  `terrainDraftFromDocument` 校验；renderer 导入 ZIP 成功后回填 id/name/entryClass/source，
  清 trust、清 preview、请求重新预览；`npm test` **24/24**（新增 pack-document reload 测试；
  `m4-import-draft-test.log`）。Electron 未重跑（此改动不触发 native dialog）。
- **M4 未做**：原生目录/确认/文件对话框实点、ZIP/保存/打开按钮的 UI E2E；Minecraft 客户端
  目视；H1 选择/激活属 M3 后续；GUI 世界 picker 仍是 M2 paused 边界。导入 pack 现在会回填源码。
- **源码模板选择**：Terrain 页新增下拉，`terrainTemplates()` 提供 Pattern、Flat、Void
  三个可编辑源码模板；选择回填 id/name/entryClass/source，清 trust/preview/lastPack。
  editor npm **26/26**、Electron smoke `TERRAIN SMOKE OK`
  （`m4-template-selector-test.log`、`m4-template-selector-smoke.log`）。
- **参数化 Flat 模板（本轮）**：新增 Param Flat，模板方块/Y 输入经
  `terrainParameterizedFlat` 验证（block resource id、Y -64..319，非法回退 stone/0）生成
  `SURFACE_BLOCK`/`LAYER_Y` Java 常量源码；可编辑再预览。editor npm **27/27**、
  Electron smoke `TERRAIN SMOKE OK`（`m4-param-template-test.log`、
  `m4-param-template-smoke.log`）。参数不单独持久化到 TerrainDocument；不是通用参数
  schema/实例系统。
- **M4 ZIP round-trip 端到端（本轮）**：扩展 Electron smoke（内部调用真实
  export/import worker，绕过原生对话框）验证 build → ZIP 5 entries → import 到独立
  valid 263 版本目录（hash 不变）→ load draft 与原始相等 → 改名校验生成新 hash
  `89ee3023…` → 旧 packDir 仍在且新旧 pack 均 validate。`TERRAIN SMOKE OK`，JSON 有
  exported/imported/reopened/roundTripEdited（`m4-roundtrip-smoke.log`、
  `editor-terrain-smoke.json`）。npm test 第一次在既有 install rollback 测试遇到
  Windows `ENOTEMPTY` 临时目录清理 flake，第二次 27/27；flake 记录在 TASK。
  原生对话框仍未自动化实点。
- **install 测试清理 flake（本轮）**：`editor/test/install.test.mjs` 的 temp `fs.rm`
  统一加 `maxRetries: 10, retryDelay: 100`；npm test 27/27
  （`m4-install-flake-fix.log`）。属于测试清理稳定性，不改变产品逻辑。
- **编辑器地形库浏览（本轮）**：Terrain 页新增「从版本库打开…」与 pack 下拉。main IPC
  `glab:terrain-library-list` 弹版本目录选择、validate 263、调用 core
  `terrain-library-list` JSON，返回带 packDir 的列表；`glab:terrain-library-open` 使用
  loadTerrainPackDraft；renderer 自动载入首包/切换下拉回填 id/name/entryClass/source，
  清 trust/preview。npm 27/27、Electron smoke `TERRAIN SMOKE OK`
  （`m4-library-browser-test.log`、`m4-library-browser-smoke.log`）。原生版本目录选择
  对话框未自动化实点。
- **源码文档 I/O helper（本轮）**：main 的 save/open document handlers 改为调用
  `saveTerrainDocumentDraft`/`readTerrainDocumentDraft`，并新增磁盘 round-trip 单测；
  npm **28/28**、Electron smoke `TERRAIN SMOKE OK`（`m4-document-io-test.log`、
  `m4-document-io-smoke.log`）。原生保存/打开对话框仍未自动化实点。
- **预览 spawn 元数据（本轮）**：core CLI 新增 `terrain-spawn`；预览 worker 额外调用它并
  在 Terrain meta 显示 `Spawn (x,y,z)` 或 `Spawn none`；parseTerrainSpawn 单测通过，
  CLI 实测 spawn_terrain 7,6,9 / m1_fixture NONE。editor npm **29/29**、Electron smoke
  `TERRAIN SMOKE OK`（`m4-spawn-preview-*.log`）。只是预览元数据，不做画布标记，也不
 替代 Runtime/H1 的真实单点安全校验。
- **预览 spawn 画布 marker（本轮）**：renderer 在 XY（要求 spawn.z=切片 Z 且 y 在窗口）、
  XZ（要求 spawn.y=sliceY）、top（要求 spawn 列在 chunk）上用红色描边标出建议出生点；
  其他视图不显示该 marker。npm **29/29**、Electron smoke `TERRAIN SMOKE OK`
  （`m4-spawn-marker-test.log`、`m4-spawn-marker-smoke.log`）。这是建议点可视化，不是
  solid/air 安全验证；真实校验仍在 Runtime/H1。
- **Terrain 源码编辑器升级（本轮）**：Terrain 源码改为与 Author Java 编辑器同款
  `.code-editor`：`terrain-gutter` 行号、`terrain-highlight` Java 语法 overlay、透明
  `#terrain-source`、共享 `updateCodeEditorView/syncCodeEditorScroll`、Tab 插 4 空格；
  源码模板/打开/导入/版库回填均刷新高亮。editor npm 29/29、Electron smoke
  `TERRAIN SMOKE OK`，smoke screenshot 已查看见行号与语法着色
  （`m4-terrain-code-editor-test.log`、`m4-terrain-code-editor-smoke.log`）。
- **Round 55 v1 验收矩阵**：Gradle api/core/standalone/mod build + installDist 成功
  （31s，`terrain-picker-check-v1 PASS`）；editor npm **28/28**、Electron smoke
  `TERRAIN SMOKE OK`。证据 `build/generatorlab/v3/terrain/M6/m6-v1-acceptance-gradle.log`、
  `m6-v1-acceptance-editor.log`、`m6-v1-acceptance-smoke.log`。核心用户标准已实现并有
  回归证据；正式关闭仍受图形 client 实点、carvers 未暴露、M6 全矩阵/最终评审约束，
  不把本矩阵当作全部里程碑关闭。
- **旧路径回归（本轮）**：H1 原有 baseline `world-v2-perf-island-after` 启动正常：
  `world-noise-v1 noise=lab:exact_island_fast@bd32c2ec…`、`exact-terrain-v1 enabled=true`、
  `[Frame] … zero-frame-v1`、Done (0.832s)（`m6-legacy-h1-server.log`）。Runtime 原有
  density 世界 `world-m2-density` + `generator=rolling_hills` + customdim library 启动：
  `loaded-external/active=marker id=rolling_hills bundleHash=6741cc05…`、router seed=1729、
  Done (0.449s)，没有 terrain-bound skip（`m6-legacy-runtime-density-server.log`）。
  两 rig server.properties 已恢复；说明新增 terrain 路径未覆盖旧密度/自定义维度入口。

### GL3.10 M3 dedicated H1 地形适配（in progress；H1 创建界面/宽 frame 门未做）

证据目录 `build/generatorlab/v3/terrain/M3/`（未提交）。H1 适配复用 core 的
TerrainGenerator/TerrainBuffer/TerrainWorldStore/TerrainPack 和与 Runtime 相同的
`generatorlab-export/terrain/binding.json` + snapshot + managed datapack 格式。

- 新 `com.farlands.g1.worldgen.terrain.H1TerrainRuntime`：`locateWorldDir`（server.properties
  level-name，或 env `GENERATORLAB_H1_TERRAIN_WORLD_DIR`）→ readBinding → `TerrainPack.read`
  snapshot 校验 → loaded；`fillChunk` 用 `TerrainBuffer.fill` + `BlockStateParser` 写 sections/
  block counts/prime heightmaps。
- 新 mixins：`H1TerrainBootstrapMixin`（WorldLoader.load HEAD，ensureManagedPack、reload
  PackRepository、enable managed pack，pre-registry）、`H1TerrainGenerationMixin`
  （NoiseBasedChunkGenerator.buildTerrain HEAD cancel+fill）、`H1TerrainDecorationMixin`
  （默认 off 取消 applyBiomeDecoration）；注册 `farlands-world.mixins.json`。
- 实测：pack A 用 CLI `terrain-install-world` 安装到 `mod/run/world-m3-h1-terrain` 并复用
  world-v2-mc263 的 farlands.properties；H1 `:mod:runServer` 无 env，日志
  `[GeneratorLab] generatorlab-h1-terrain-v1 bound-world id=m1_fixture terrainHash=fb532aa3…`、
  `world-bootstrap … packId=file/generatorlab-terrain-fb532aa3… enabled=true`；
  `[Frame] ... section=Address[x=0,y=0,z=0]`、`noise=mc263`、`Done (1.041s)`。
  RCON forceload 五个 signed seam chunk，逐 chunk 与 M1 CLI A 的 98,304 行排序后
  `equal_sorted=True`（H1_ALL_EQUAL True）；SHA 同 Runtime 的
  d3b2b154…/b9fbdeb0…/f5c68cd2…/224383d9…/c17feac7…。证据：`m3-h1-compile1.log`、
  `m3-h1-server.log`、`m3-h1-rcon.log`、`m3-h1-parity.log`、`h1-states/`。
  测试后 H1 `server.properties` 已恢复 `world-v2-perf-island-after`。
- **H1 新世界 `farlands.properties` 选择**：`H1TerrainRuntime.installFromWorldProperties` 在
  `H1TerrainBootstrapMixin` 的 WorldLoader.load HEAD 先执行：仅当世界没有
  binding/level.dat/region/dimensions/generatorlab/datapacks 数据、且 farlands.properties 有
  `terrain=<id>@<64hex>` 时，从 `GeneratorLibrary.root()/terrains` 找 pack、调
  TerrainWorldStore.install；若同时 `noise=lab:…` 拒绝。新世界 `world-m3-h1-select` 只放
  `farlands.properties`（复制 world-v2-mc263 的 noise=mc263 等）+ terrain=A 配置，
  无 CLI 预安装；H1 启动日志 `selected terrain=m1_fixture@fb532aa3… for new world=…`、
  `bound-world …`、`world-bootstrap … enabled=true`、`Done (1.013s)`。RCON forceload+saved
  chunk (0,0) 与 CLI A 98,304 行 `equal_sorted=True`（SHA d3b2b154…，non_air 416，
  highest y=5）。测试时临时复制 version-mock/generatorlab 到 `mod/run/generatorlab`，
  已移除；`mod/run/server.properties` 已恢复。证据：`m3-h1-select-*.log`、
  `h1-select-chunk_0_0/`。
- **H1 冲突拒绝与零 frame 保护**：新世界 `world-m3-h1-conflict` 的 farlands.properties
  同时 `terrain=m1_fixture@fb532aa3…` 与 `noise=lab:exact_island_fast@000…`；H1 在
  datapack 加载阶段失败：`Failed to load datapacks, can't proceed with server load` /
  `java.lang.IllegalStateException: farlands.properties cannot select both terrain and a
  GeneratorLab density noise`；未写 binding（`m3-h1-conflict.log`）。
  `H1TerrainRuntime.fillChunk` 新增 `FarRandom.frame().isIdentity()` 守卫（非零/移动 frame
  抛 IllegalStateException），零 frame 的 `world-m3-h1-select` 重启 `Done (0.682s)` 并继续由
  Worker 生成 H1 terrain chunk（`m3-h1-frame-guard-server.log`；RCON chunk (2,0) dump
  与 CLI A 行集一致），说明零 frame 正常路径未被 guard 阻断。**未实际构造非零/移动 frame
  世界验证失败路径**，因此不宣称那一半已验证。
- **M3 未完成**：H1 创建世界界面的地形包选择入口（当前 CLI 预安装 + dedicated 自动绑定）；
  实际非零/移动 frame 失败用例、宽坐标、其他冲突 provider；集成客户端 timing；M3 未关闭。
  farlands.properties 配置选择、`noise=lab:` 冲突拒绝已通过；零 frame guard 已写并零 frame
  正常路径通过，失败路径未测。

### GL3.10 M5 起步：worldgen 开关声明 + confirmedSwitches + vanillaDecoration 实测

证据目录 `build/generatorlab/v3/terrain/M5/`（未提交）。M5 远未全部完成；目前只做了合并的
`vanillaDecoration` 一个开关。

- `TerrainPack` manifest 可选 `switches`（唯一白名单 `vanillaDecoration`，缺省 false）与
  `confirmedSwitches` 字符串数组，读取时要求 confirmedSwitches 精确等于 true 的 switch；
  未知 switch 或非 bool 拒绝。hash 在 enabled 为空时沿用旧 formula（旧 pack A/B 不变）；
  enabled 非空时把排序后的 switch 名加入 hash 输入。`TerrainWorldStore.Binding` 增加
  `enabledSwitches`，readBinding 据此重算 hash；旧 binding 无此字段兼容（仍按 legacy hash）。
- `TerrainPackBuilder.build(document, datapack, versionDir, switches, confirmed)`；CLI
  `terrain-pack-build … --switch vanillaDecoration --confirm vanillaDecoration`；未 confirm 的
  enabled switch 抛异常。core 新 `vanillaDecorationSwitchRequiresMatchingConfirmation`；terrain
  tests 8、全 core **48/0**（`m5-switch-test4.log`、`m5-core-test-summary.txt`）。Runtime 1.0.18。
- Runtime/H1 decoration mixin 现读 `vanillaDecorationEnabled()`：默认 false 仍取消
  applyBiomeDecoration；enabled 时不取消。Runtime 实测：pack `m1_fixture` A 源码 + 同
  datapack + confirmed `vanillaDecoration`，hash `0e1a606a…`（vs off `fb532aa3…`）；
  CLI install 到 `world-m5-enabled`，Done (0.695s)，forceload 保存 chunk (0,0)
  `non_air=672`（off/CLI A 416），`stone=255`、`cobblestone=1`（the_void
  `void_start_platform` 被触发），SHA `02ced004…`；证明 switch 真正改变 generation。
  证据：`m5-enabled-build.log`、`m5-enabled-install2.log`、`m5-enabled-server2.log`、
  `m5-enabled-rcon.log`、`m5-enabled-dump.log`、`m5-enabled-parity.log`、`enabled-chunk_0_0/`。
  Runtime rig server.properties/config 已恢复。
- **M5 未做 / 边界**：没有实现独立 `carvers`、`features`、`structures`、`mobs` 开关；
  `vanillaDecoration` 是 vanilla biome decoration 阶段（features + structure placement），
  carvers 仍在被取消的 buildTerrain 内、initial mobs 未验证。伪造 confirmation 没有独立
  攻击测试（仅 core 精确匹配 + 缺确认拒绝）；M5a 目前只做单点 solid/headroom 校验，
  没有附近安全点搜索、H1 不安全 spawn 独立证据或编辑器 spawn
  声明/配置。下一步继续开关/安全出生点。
- **编辑器开关确认（本轮）**：Terrain 页 checkbox「开启原版 vanilla decoration（默认关…）」；
  `terrainBuild(draft, switches)` IPC，main 校验白名单/不重复，版本确认之后再弹
  「确认开启原版 worldgen 开关」warning（默认按钮取消）；确认才向 core CLI 传
  `--switch` + `--confirm`。`TerrainBuild.switches` 显示已启用开关；导入 ZIP 从
  terrain.json 读 switches。`npm test` 24/24；Electron smoke `TERRAIN SMOKE OK`：直接调用
  worker 的 enabled build 断言 hash ≠ default、terrain.json switches=true、
  confirmedSwitches=[vanillaDecoration]、validate 通过（`editor-terrain-smoke.json`、
  `m5-editor-switch-smoke2.log`）。**原生 warning 对话框没有自动化点击**；独立
  carvers/features/structures/mobs 开关仍待做。
- **伪造/不匹配 confirmation 拒绝**：builder 传 confirmed 多出未启用 switch 抛
  GeneratorLabException；将已启用 pack 的 terrain.json 的 confirmedSwitches 改为 []
  （保留 switched true 与旧 hash）后 `TerrainPack.read` 抛错，恢复原 manifest 后可读。
  断言并入 `vanillaDecorationSwitchRequiresMatchingConfirmation`；TerrainCoreTest 8/0，
  证据 `m5-forged-confirm-test.log`。**边界**：这是 manifest 精确匹配校验，不是加密签名；
  手工同时改 switches + confirmedSwitches 并重算 hash 的 pack 仍会被当作用户已确认的 pack。
- **H1 enabled switch 实测（本轮）**：`mod/run/world-m5-h1-enabled` 安装 enabled pack
  `0e1a606a…` + farlands.properties；H1 bound-world/world-bootstrap enabled=true、
  Done (1.205s)；forceload chunk (0,0) 保存后 non_air=672、stone=255、cobblestone=1，
  SHA `02ced004…` 与 Runtime enabled 完全相同（`m5-h1-enabled-server.log`、
  `m5-h1-enabled-dump.log`、`m5-h1-enabled-parity.log`）。H1 server.properties 已恢复。

- **`mobs` 开关（Runtime 1.0.23）**：`AVAILABLE_SWITCHES` 加入 `mobs`，默认 false；
  Runtime `StandaloneMobSwitchMixin` 与 H1 `H1TerrainMobMixin` 在
  `NoiseBasedChunkGenerator.spawnOriginalMobs` HEAD 对 active overworld 在
  `!mobsEnabled()` 时取消；CLI 支持逗号分隔 `--switch/--confirm` 列表。core 测试断言
  plain.mobsEnabled=false、mobs 缺确认拒绝、mobs=true 且 hash 改变；TerrainCoreTest 10、
  全 core **50/0**（`m5-mobs-compile-test.log`）。Runtime 1.0.23 构建、H1 compile 通过；
  `world-m2-a` 默认 off 启动 Done (0.622s)（`m5-mobs-regression-server.log`），rig 已恢复。
  **未实测 entity count、enabled mobs 是否真的生成怪、H1 mobs 行为**；`carvers`、
  `features`、`structures` 独立开关仍未做。
- **mobs 实体观测（先未决、后解决）**：新增 normal-biome 最小 datapack + `grass_terrain`
  （y=0 grass_block）fixture；off pack hash `53aac2e0…`、mobs-enabled `b473876a…`。
  Runtime 1.0.24 两个 fresh world 启动分别 Done (2.181s)/(2.116s)，RCON
  `execute in minecraft:overworld run execute if entity @e[type=!minecraft:player]`
  两边都 `Test failed`。随后在两端分别 `forceload add 256 0` 强制新 chunk (16,0) 再查：
  **off `Test failed`，on `Test passed. Count: 4`**，证明 Runtime mobs 开关在新 chunk
  初始生物生成中实际生效。证据 `m5-mobs-off-second-rcon.log`、
  `m5-mobs-on-second-rcon.log`（及 earlier `m5-mobs-off/on-*.log`）；Runtime rig
  server.properties/config 已恢复。**H1 也补测（本轮）**：world-m5-h1-mobs-off/on，
  `forceload add 256 0` 新 chunk 后 off `Test failed`、on `Test passed. Count: 4`；
  H1 Done off 3.469s / on 3.095s；H1 server.properties 已恢复。证据
  `m5-h1-mobs-off/on-rcon.log`、`m5-h1-mobs-off/on-server.log`。

- **独立 features/structures 开关（本轮，Codex/GPT）**：AVAILABLE_SWITCHES 现为
  `{vanillaDecoration, features, structures, mobs}`。legacy vanillaDecoration 执行时展开
  为 features+structures，不改变 manifest/confirmation/hash 的名称；granular 只启用对应
  阶段。Runtime/H1 mixin 在 structures=false 时 cancel `createStructures`/`createReferences`；
  以 `ModifyExpressionValue` 对 `shouldGenerateStructures` 与 BiomeGenerationSettings.features()
  应用 terrain 许可，保留 vanilla step order/seed/world veto。编辑器三 checkbox + CLI
  逗号列表 + 打开文档清 switches + ZIP 恢复。lead 独立复跑 core **54/0**、editor **25/25**、
  `:mod:terrainPickerCheck` PASS（`lead-independent-switch-check.log`、
  `lead-independent-switch-editor.log`）；Codex `:mod:build` 和 Runtime 1.0.24 通过。
  本轮 lead 又在 `:generatorlab-core:installDist` 后重跑 Electron smoke：
  `TERRAIN SMOKE OK`（`lead-independent-switch-smoke.log`）。
  dedicated 18-trial（Runtime/H1 成对）关键值：off 416；features-only 672
  (stone255/cobble1)；structures-only（test-only fortress probe）7,557（nether_bricks
  7,092, starts/references 1/1）；features+structures 7,813；legacy true 7,813 同 SHA；
  world veto 抑制 fortress 只留 features 672。features-only 相对 off 仅 256 行不同；
  dual/legacy 逐行相同。证据 `codex-independent-switches-report.md`、
  `independent-verify.log`、`independent-trials-1..4.log`、`independent-editor-*.log`。
  **边界**：`carvers` 仍未提供（generateCarvers 在 buildTerrain 内，无独立安全 pass）；
  trial 是特定 fresh world/chunk；没有图形客户端/其他生物群系/其他维度/非零 frame 证据。

### GL3.10 post-v1 Terrain v2 方向（进行中，未发布）

- 用户确认：Terrain Pack v1 整体推翻重来，保留“写地形→预览→生成→游戏内选择”
  目标，但从零做最小新版；当前 Beta 6 先从 NAS 和 GitHub 下架。
- 已下架 NAS `generatorlab-terrain` 的 `1.1.0-beta.6`，删除 GitHub
  `v1.1.0-terrain-beta.6` release/tag；未上传任何 v2 包。
- 旧 Terrain Pack 页面与旧 smoke 已物理移除；H1 Noise 列表只保留 5 种内置噪声和
  `lab:` 生成器；不注册 `/generatorlab terrain`；旧 Terrain 底层类/IPC 待清。
- Terrain v2 编辑器预览原型：④ World 俯视布局图（自由/网格房间，区域色 + 墙/门）
  与 ⑤ Terrain 高度场（Flat/Rolling/Ridge/Islands/Void）；纯函数 3 项测试、
  Electron smoke 两页画布断言通过；**尚未接入运行时、未构建、未发布**。
- 节点图端口拖拽接线修复完成并过 Electron smoke（x → bx.b 连接验证）。

### GL3.10 post-v1 Beta 6：原版 Fabric Runtime 的创建世界 Noise 页

- Beta 6 原地重写（仅 vanilla Runtime）：单标签「噪声」、单下拉、无重复说明；
  仅有 1 个生成器包且未配置时直接选中该包；无包时一行提示。
  已把 H1/G1.1 的客户端文案修改回退到本次修订前，未重新构建 H1 功能改动。
  `:generatorlab-standalone:build` 成功，`:mod:terrainPickerCheck` PASS。
- H1/G1.1 清理（同一 Beta 6）：`CreateWorldScreenMixin` 只注册原来的
  `FarLandsWorldTab`；删除重复的 `FarLandsNoiseTab` / `FarLandsTerrainTab` 源码；
  `:mod:clean :mod:build` 成功，jar 内无这两个重复 tab class。

- 定位：用户说的「安装到原版」是 editor 安装到未打 H1 补丁的 Minecraft 26.3 +
  Fabric 0.19.5 的 standalone Runtime 模式；此前只有 H1 有 Noise tab，Runtime 没有。
- 新增 `StandaloneNoiseTab`（vanilla 创建世界页）枚举
  `<versionDir>/generatorlab/packages/<id>/<hash>`，选择写
  `config/generatorlab.properties` 的 `generator=<id>@<hash>`；自动项删 generator；
  写 generator 时移除 terrain；不改已有世界 binding/snapshot。
- `StandaloneCreateWorldScreenMixin` 注册为 standalone mixin config 的 `client`；
  `:generatorlab-standalone:compileJava` / `:generatorlab-standalone:build` 成功，
  jar 内确认 StandaloneNoiseTab / StandaloneCreateWorldScreenMixin。
- Beta 6 最终修订：H1 `GeneratorLibrary.root()` 改为从 Fabric Loader 的
  `farlands-g1` mod origin (`mods/`) 解析版本库；Noise 按钮改为原版
  `ObjectSelectionList` 可滚动列表（含 5 内置噪声、`lab:` 生成器、Terrain pack），
  删除重复的 Noise/Terrain 标签页和独立 Terrain 按钮。真图形界面用户确认“可以了”。
  最终 ZIP SHA256 `017c6b93…42e4f33`。5 种内置噪声仅 H1 支持，原版 Runtime 不能提供。

### GL3.10 post-v1 Beta 5：创建世界 Noise 页

- 新增 `FarLandsNoiseTab`，独立「噪声 Noise」tab：列出内置 5 个噪声 +
  `GeneratorLibrary.providerOptions()` 的已安装 GeneratorLab `lab:<id>@<hash>`
  生成器；CycleButton 宽度 300，调用 `WorldDraft.selectNoise`；选 lab 清空 terrain，
  选 Terrain 包时 noise 自动 mc263。
- CreateWorldScreenMixin 顺序：FarLands / Noise / Terrain；`:mod:terrainPickerCheck`
  PASS、`:mod:build` 成功。Beta 5 ZIP SHA256 `b53d5298…451ca45`，NAS 已发。
- 说明：这是对用户原意（主世界以哪个噪声生成）的修正；Beta 3/4 的运行时开关和
  Terrain 页仍保留。

### GL3.10 post-v1 Beta 4：创建世界 Terrain 页

- H1 `CreateWorldScreenMixin` 在 FarLands 旁增加 `FarLandsTerrainTab`，页面内
  features / structures / mobs 三态（默认跟随包 / 开 / 关）；`WorldDraft` 保存并
  `writeTo` 写入新世界 `generatorlab-export/terrain/runtime-switches.properties`。
- `terrainPickerCheck` 新增 draft→write→install→activate 断言：生效值
  `features=true, structures=false`，写入后 draft 已清空；不改 pack hash。
- `:mod:terrainPickerCheck` PASS；`:mod:build` 首次 frameCoordinateCheck 临时目录清理
  flake 失败，重跑成功（日志 `m3-terrain-create-tab-build{,2}.log`）。
- Beta 4 ZIP SHA256 `f3ebd7f6…d2eefb`，NAS 链接
  `.../1.1.0-beta.4/GeneratorLab-Terrain-Beta-4-Windows-x64.zip`；Beta 3 游戏内命令保留。

### GL3.10 post-v1 Beta 3：游戏内 terrain 开关命令

- 新增 core `TerrainWorldSwitches`：`<world>/generatorlab-export/terrain/runtime-switches.properties`
  保存每世界 `features/structures/mobs` 覆盖；不改冻结 pack/manifest/hash；支持 default 删除覆盖。
- H1/Runtime 的 effective switch 读取覆盖；H1 `CommandsWideMixin` 与 standalone
  `StandaloneTerrainCommandMixin` 注册 `/generatorlab terrain status|switch ...`，
  `switch <name> on confirm` 才开启，`off` 强制关，`default` 回 manifest，
  需要权限等级 2；只影响之后新生成区块，重启保持。
- H1 RCON 实测 status/features on confirm/structures off/features default/
  mobs on confirm → stop → restart 后仍 `mobs=true(override)` → default 清除；
  Runtime RCON status/features on confirm/status/features default 通过。
- core **60/0**、`:mod:terrainPickerCheck` PASS；Beta 3 便携包已发 NAS
  `.../1.1.0-beta.3/GeneratorLab-Terrain-Beta-3-Windows-x64.zip`
  SHA256 `9a92d0f5…d353f0`。

### GL3.10 M5a 起步：TerrainGenerator 可选 spawn 覆盖 Runtime 世界出生点（含单点安全校验）

Runtime 1.0.19（`generatorlab-runtime-rig/build.gradle`）。`StandaloneServerMixin` 在
`createLevels` RETURN 调 `StandaloneTerrainRuntime.applySpawn`：用 overworld 的
seed/minY/height 构造 `TerrainWorld`，调用 `TerrainGenerator.spawn(TerrainWorld)`；
非空时检查 y 在世界边界内，写
`server.getWorldData().overworldData().setSpawn(LevelData.RespawnData.of(OVERWORLD,
new BlockPos(x,y,z),0,0))` 并打印 `[GeneratorLab] terrain spawn applied x,y,z`。默认
`spawn()` 返回 empty 时不覆盖原版出生点（A pack 仍走原路径）。

- 测试 fixture `spawn-document.json`（PatternTerrain 改名 SpawnTerrain，重写 spawn 返回
  `SpawnPoint(7,6,9)`），pack hash `9e757faa…`；CLI install 到 `world-m5-spawn`，Runtime
  启动日志 bound-world/world-bootstrap/`terrain spawn applied 7,6,9`/`Done (0.742s)`。
  保存后 `level.dat` 的 `Data.spawn` = `pos=[7,6,9]`, dimension overworld, yaw/pitch 0
  （`m5-spawn-leveldat.log`）。证据：`m5-spawn-compile1.log`、`m5-spawn-build.log`、
  `m5-spawn-pack-build.log`、`m5-spawn-install.log`、`m5-spawn-server.log`、
  `m5-spawn-rcon.log`、`m5-spawn-leveldat.log`。
- **边界**：单点校验脚底 solidRender + feet/head air + 目标 block Y 边界并加载目标 chunk；
  没有附近安全点搜索/更广碰撞形状校验/持久化校验结果；H1 spawn 未接线；没有编辑器表单/
  确认/文档说明；M5a 未关闭。
- **安全校验更新（Runtime 1.0.20）**：`applySpawn` 先 `getChunk(feet>>4)` 加载目标区块，
  再要求脚下 `below.isSolidRender()` 与 feet/head `isAir()`；失败时日志
  `terrain spawn rejected unsafe point 8,6,8; keeping vanilla spawn` 并保持原版出生点。
  有效 fixture (7,6,9，脚下 oak_log) 仍 `terrain spawn applied 7,6,9`、Done (1.082s)。
  新 fixture `bad_spawn_terrain` 返回 (8,6,8)（脚下空气），Run Done (0.889s) 且 rejected；
  保存后 level.dat `spawn.pos=[96,3,16]`（vanilla 搜索），不是 (8,6,8)。证据：
  `m5-spawn-safe-compile.log`、`m5-spawn-safe-build.log`、`m5-spawn-safe-server.log`、
  `m5-bad-spawn-pack-build.log`、`m5-bad-spawn-server.log`、`m5-bad-spawn-leveldat.log`。
  Runtime rig server.properties/config 已恢复。当前仍没有附近安全点搜索/更广校验/H1 spawn/编辑器配置，
  M5a 未关闭。
- **H1 spawn 接线**：`H1TerrainRuntime.applySpawn`（与 Runtime 同逻辑：seed/minY/height、
  `spawn(TerrainWorld)`、chunk 加载、Y 边界、脚下 solidRender、feet+head air、写 overworld
  RespawnData）由新 `H1TerrainSpawnMixin`（MinecraftServer.createLevels RETURN）调用。
  新世界 `mod/run/world-m5-h1-spawn` 用 CLI 安装 spawn_terrain pack `9e757faa…` +
  world-v2-mc263 farlands.properties；H1 `:mod:runServer` 日志
  `[GeneratorLab] generatorlab-h1-terrain-v1 terrain spawn applied 7,6,9` / `Done (1.365s)`；
  保存后 `level.dat Data.spawn.pos=[7,6,9]`、dimension overworld（`m5-h1-spawn-leveldat.log`）。
  证据：`m5-h1-spawn-compile.log`、`m5-h1-spawn-install.log`、`m5-h1-spawn-server.log`、
  `m5-h1-spawn-rcon.log`、`m5-h1-spawn-leveldat.log`；H1 rig server.properties 已恢复。未单独
  未跑附近安全点搜索；编辑器 spawn 配置仍没有，M5a 未关闭。
  **H1 不安全 fallback 实测（本轮）**：新世界 `mod/run/world-m5-h1-spawn-bad` 安装
  `bad_spawn_terrain`（spawn 8,6,8，脚下空气）+ world-v2-mc263 farlands.properties；
  H1 日志 `terrain spawn rejected unsafe point 8,6,8; keeping vanilla spawn` /
  Done (1.330s)；保存后 `level.dat spawn.pos=[96,3,16]`，不是 8,6,8。
  证据 `m5-h1-bad-spawn-install.log`、`m5-h1-bad-spawn-server.log`、
  `m5-h1-bad-spawn-rcon.log`、`m5-h1-bad-spawn-leveldat.log`；H1 server.properties 已恢复。

### GL3.10 M6 起步：TerrainWorldStore install staging 与失败回滚

证据目录 `build/generatorlab/v3/terrain/M6/`（未提交）。`TerrainWorldStore.install` 现在：
先复制 pack 到 `world/generatorlab-export/terrain/.snapshot-stage-*/snapshot`，
`TerrainPack.read` 验证后 move 到正式 snapshot；`ensureManagedPack` 先复制到
`world/datapacks/.terrain-datapack-*/datapack`，校验 dataPackDigest 后 move 到 managed；
binding 写临时文件后 move 到 binding.json（同目录、先校验后发布）。对于此前没有 terrain
binding 的新安装，若 snapshot/managed 发布后任一步失败，会删除本次新建的 snapshot/managed，
避免半成品阻塞重试。已有 binding 的情况未证明回滚。

- 新测试 `terrainInstallRollsBackNewSnapshotOnManagedFailure`：先放一个同 managed 名的
  blocker 文件 → install 抛 IOException（FileAlreadyExistsException）→ snapshot 和 binding
  都不存在 → 删除 blocker → 同 pack 重试成功，binding hash 正确、managed 为目录。
  TerrainCoreTest **9**、全 core **49 / 0 failures**（`m6-rollback-test2.log`、
  `m6-core-full-test.log`、`m6-core-test-summary.txt`）。Runtime 1.0.21 已构建并切到
  rig，H1 compile 通过；没有在此次 store 改动后重跑 Runtime/H1 server 矩阵。
- **M6 未完成**：其他异常注入、恢复矩阵、最终全矩阵回归和文档关闭仍未做。M6 未关闭。
- **managed 损坏恢复（本轮）**：新增 `TerrainWorldStore.restoreManagedPack` 与 CLI
  `terrain-repair-world <worldDir>`。先验证 binding + snapshot 的 hash/bundle/document/
  dataPackDigest/enabledSwitches；managed 缺失或 digest 不符时删除并以 snapshot datapack
  staging 重建，校验 digest 后发布。正常 `ensureManagedPack` 仍拒绝篡改（不自动静默修复）。
  测试在既有 tamper 断言后调用 restoreManagedPack，再 ensureManagedPack 通过；
  TerrainCoreTest 11、全 core **51/0**（`m6-repair-test1.log`）。没有测试 CLI 实跑或
  磁盘完全缺失/symlink 场景；已有 binding 的失败保护见下条，全矩阵仍待做。
- **已有 binding 的安装失败保护（本轮）**：安装 A 后删除 managed 并放 blocker，第二次
  install 抛 IOException；binding 文件字节不变、readBinding hash 不变、snapshot hash 仍
  为 A；删除 blocker 后 ensureManagedPack 重建 managed 且 digest 与 pack 一致。新测试
  `terrainInstallWithExistingBindingFailureKeepsOldWorldReadable`；TerrainCoreTest **12**、
  全 core **52/0**（`m6-existing-binding-test.log`）。这只证明该失败路径不改动已有
  binding/snapshot；其他异常注入与全矩阵仍未做，M6 未关闭。
- **额外拒绝补强（本轮）**：`corruptedBindingAndSnapshotAreRejected` 覆盖 binding 非法
  JSON、binding hash 改成 0、snapshot manifest hash 改成 0，均抛
  GeneratorLabException；恢复后 ensureManagedPack 通过。`TerrainPackZip.importZip` 对
  entry 名做大小写折叠去重，拒绝 `a.txt`/`A.txt` 别名和 `../outside.txt` 穿越，外部
  sentinel 不存在。TerrainCoreTest **13**、全 core **56 / 0 failures**
  （`m6-corrupt-validation-test.log`、`m6-zip-alias-test.log`）。仍未做完整异常注入、
  链接/reparse、性能/旧路径全矩阵和最终关闭评审，M6 未关闭。
- **使用文档（本轮）**：新增 `docs/TERRAIN-PACK-GUIDE.md` 并在 README 链接；文档按已
  验证事实写出 Java 地形、编辑器流程、开关确认、Runtime/H1 新世界选择、安全出生点、
binding/snapshot/repair 和未完成边界（含 carvers 不可启用、mobs 已在 Runtime/H1 实测、图形
  integrated client 未验收）。未改变功能。
- **release matrix 快照（本轮）**：Gradle `:generatorlab-api:build :generatorlab-core:test
  :generatorlab-standalone:build :mod:build` 成功（33s，`terrain-picker-check-v1 PASS`，
  core 56/0）；刷新 `:generatorlab-core:installDist` 后 editor npm 25/25、Electron smoke
  `TERRAIN SMOKE OK`。证据 `build/generatorlab/v3/terrain/M6/m6-release-matrix-*.log` /
  `m6-release-matrix-summary.txt`。仍无性能预算、旧路径/wide 全矩阵、真实图形 client
  验收；不能据此关闭 M6。
- **不迁移现有世界（本轮）**：同 id 的 A/B（B 多一个 datapack 文件）产生不同 hash；
  已安装 A 的 world 再次 install B 抛错，binding/snapshot 保持 A 且 ensureManagedPack
  通过；再次 install A 幂等。新增 `terrainInstallDoesNotMigrateExistingWorldToDifferentPack`，
  core **57 / 0 failures**（`m6-no-migration-test.log`）。
- **H1 64-chunk 性能探针（本轮）**：fresh `world-m6-perf`，terrain=A、noise=mc263，
  `-Dfarlands.testgen=0,0 -Dfarlands.testgen.grid=8`（串行、单 bg 线程）：
  `[Bench] grid=8 n=64 totalMs=564.738 p50=5.256 p95=15.185 max=165.351
  chunksPerSec=113.327 origin=(0,0,0) seed=1729 pathInterp=0`，Done (0.972s)。
  这是 testgen FULL 网格计时，不是完整 light/palette/flush/客户端预算；仅作为一个
  可复现基线。证据 `build/generatorlab/v3/terrain/M6/m6-perf-h1-server.log`；
  server 自动停止，H1 server.properties/library 已恢复。
- **Windows junction/reparse 拒绝（本轮）**：发现 `Files.isSymbolicLink` 对 Windows
  directory junction 返回 false 且 NOFOLLOW `isDirectory=true`，原 copyTree 会接受并
  产生空目录；现 `TerrainPackBuilder.copyTree`/`TerrainWorldStore.copyTree` 以
  `BasicFileAttributes(NOFOLLOW)` 检查 `isSymbolicLink || isOther` 并抛
  GeneratorLabException。新测试 `terrainPackBuilderRejectsJunctionInsideDatapack` 用
  `cmd /c mklink /J` 在 datapack 内建 junction；TerrainCoreTest **14**、全 core **58/0**
  （`m6-junction-test3.log`、`junction-probe.log`）。仍未覆盖其他 reparse 类型/非 Windows。
- **读取路径 junction 拒绝（本轮）**：`TerrainPack.treeDigest` 在 digest walk 中对每个
  entry 检查 `BasicFileAttributes(NOFOLLOW).isSymbolicLink()||isOther()`，对库内已存在
  junction 不再静默遍历/哈希。扩展前轮 junction 测试：合法 pack 生成后再放 junction，
  `TerrainPack.read` 抛 GeneratorLabException；core **58/0**
  （`m6-junction-read-test.log`）。仍未覆盖其他 reparse 类型/非 Windows。
- **Round 47 最终矩阵**：Gradle api/core/standalone/mod build + installDist 成功（38s，
  terrain-picker-check-v1 PASS，core 58/0）；Runtime 1.0.25 flat jar 210,341 bytes 重建，
  world-m2-a 启动 bound-world/terrain-bound/Done (0.472s)；editor npm **27/27**、
  Electron smoke `TERRAIN SMOKE OK`。证据 `build/generatorlab/v3/terrain/M6/m6-final-*`
  （包括 `m6-final-runtime-125-server.log`）；rig 状态恢复。图形 client 实点仍受本机
  0xC0000005 阻塞；性能/其他异常注入全矩阵仍未完成，不能据此关闭 M6。
- **最终发布点失败回滚（本轮）**：world 的 `generatorlab-export/terrain/binding.json`
  用目录占位，install 在最终 binding move 处失败；新建 snapshot 与 managed 被回滚清理，
  不留半成品；删除占位后同 pack 重试成功并 readBinding 正确。新测试
  `terrainInstallRollsBackWhenBindingTargetBlocks`，全 core **59 / 0 failures**
  （`m6-binding-target-test.log`）。
- **图形客户端重试**：full rebuild 后再次 `:mod:runClient`，同样在 OpenGL/LWJGL 初始化、
  `Reloading ResourceManager: vanilla` 后以 `-1073741819 (0xC0000005)` 退出；证据
  `m3-h1-client-ui-retry.log`，临时 `mod/run/generatorlab` 已移除。仍没有图形 UI 证据。
- **安装文件锁（Runtime 1.0.22）**：`TerrainWorldStore.install` 在
  `world/generatorlab-export/terrain/.install.lock` 上 `FileChannel.tryLock`，占用或
  同 JVM OverlappingFileLockException 抛 GeneratorLabException；try-with 自动释放。
  新测试 `terrainInstallRejectsConcurrentFileLock`：测试持锁时 install 拒绝，释放后同一
  pack install 成功、readBinding hash 正确。TerrainCoreTest **10**、全 core
  **50 / 0 failures**（`m6-lock-test1.log`、`m6-lock-full-build.log`、
  `m6-core-test-summary2.txt`）；Runtime 1.0.22、H1 compile 通过；未重跑 server 矩阵。
  锁是 OS 文件锁；本轮补了真正跨进程锁定验证（下条）；已有 binding 失败保护与 managed
  损坏恢复见后续条目；全矩阵回归仍未做，M6 未关闭。
- **跨进程锁实测（本轮）**：`TerrainLockProbe` 子 JVM 打开并 `FileChannel.lock()` 同一个
  `terrain/.install.lock`（持 30s）；父测试确认子进程 alive 后 `TerrainWorldStore.install`
  抛 GeneratorLabException；`destroyForcibly`/`waitFor` 子进程后同 pack 重试成功，
  readBinding hash 正确。TerrainCoreTest **11**、全 core **51 / 0 failures**
  （`m6-cross-process-lock-test.log`、`m6-cross-lock-full.log`、
  `m6-core-test-summary3.txt`）。

### GL3.10 Round 29 回归快照（非最终矩阵；目标仍未完成）

本轮只复跑已有入口，不改功能：

- `:generatorlab-core:installDist` 成功；`editor` npm test **24/24**、Electron smoke
  **`TERRAIN SMOKE OK`**（`m6-final-installDist.log`、`m6-final-editor-test.log`、
  `m6-final-editor-smoke.log`）。
- Runtime 1.0.23 在已绑定 `world-m2-a` 启动：`terrain-bound … density=skipped` /
  `Done (0.622s)`（此前轮 M5 mobs regression 证据 `m5-mobs-regression-server.log`）。
- H1 当前代码在已绑定 `world-m3-h1-select` 启动：`bound-world id=m1_fixture
  terrainHash=fb532aa3…`、`world-bootstrap … enabled=true`、`Done (0.927s)`
  （`m6-final-h1-server.log`）；H1 `server.properties` 已恢复。
- 当前 core 全量：**51 tests / 0 failures**（TerrainCoreTest 11）；证据
  `m6-cross-lock-full.log`、`m6-core-test-summary3.txt`。

**仍未完成 / 不能宣称整体完成**：M2 的用户可见 GUI picker 与集成客户端 timing；
M3 的 H1 创建界面选择、实际非零/移动 frame 失败、宽坐标/其他冲突 provider；M4 的
原生对话框实点/ZIP 按钮 UI E2E；M5 的独立 `carvers`、`features`、`structures` 开关、
编辑器独立开关 UI、mobs entity-count 证据、H1 不安全 spawn 单独证据、附近安全点搜索；
M6 的已有 binding 失败回滚、managed 部分损坏恢复、全矩阵回归与最终关闭评审。
因此 goal 保持 active，不标 complete；这轮只提供下一轮/收尾的回归基线。

### GL3.10 M3 H1 创建世界地形 picker（Codex/GPT timing 修复 + headless 检查通过）

Codex/GPT 审查发现基线创建的 picker 有真实时序 bug：26.3 正常 create-world 在写出
farlands.properties 后不会再次调用 `WorldLoader.load`，原 pendingWorldDir 方案既错过首次
加载，也可能让后续加载误用旧目录。已修复为在 `CreateWorldScreenMixin.createNewWorld`
的 storage handoff redirect 中直接处理：

- `WorldDraft.selectNoise`/`WorldDraft.KEYS` 加入 terrain；`FarLandsWorldTab` Noise
  picker 枚举 `TerrainLibrary.list(GeneratorLibrary.root())` 的
  `terrain:<id>@<hash>`，选中写 terrain 并设 noise=mc263，切回普通 noise 清空 terrain。
- `H1TerrainRuntime.installForCreation(world)`（create-world 专用，允许 vanilla 复制的
  packs，仍拒绝 region/dimensions/generatorlab/binding）安装 snapshot；terrain 选择经
  `H1TerrainCreation.load` 在 managed datapack 下重新加载 registry/stem，支持 preset
  override/custom dimensions，要求 overworld 为 NoiseBasedChunkGenerator；普通选择仍走
  原 `createLevelFromExistingSettings`。
- reopen：`H1TerrainReopenMixin` 恢复 managed pack；`ClientTerrainModeMixin` 在 disconnect
  后 `activateForLoad`/deactivate；未选中 managed pack 拒绝；旧 pending dir 全局态已移除，
  dedicated locate 仅 server。`H1TerrainRuntime` 增加 `deactivate` 与 package seed 入口。
- **Headless 验收**：新 `:mod:terrainPickerCheck`（独立 source set，`check` 依赖）走真实
  draft writer/library/TerrainWorldStore/H1 block writer。四类 fresh world：无 level.dat、
  dummy level.dat、显式 client creation、new storage access + copied pack；全部安装成功，
  与 fixture 98,304 格 0 mismatch、non_air=416。copied-pack case 经真实 registry load，
  overworld 被 pack 压成 `minecraft:the_void`，seed/structures 保持。重复安装、
  region/dimensions/generatorlab guards、terrain+density conflict、切换普通 noise、
  snapshot 恢复、disabled managed pack、Nether 隔离、后续普通世界 reset 均通过。
  lead 独立跑 `:mod:terrainPickerCheck` → `terrain-picker-check-v1 PASS`（20s）
  （`lead-h1-picker-check.log`）；Codex `:mod:build` 成功，Fabric Knot headless
  client/server probe passed（`codex-h1-picker-review-report.md`、`picker-review/`）。
- **仍缺**：没有实际图形 `:mod:runClient` 点击/进入 integrated world、没有一次真实
  integrated server FULL chunk save/live reopen；dummy level.dat 只是存在性检查；编辑/
  自定义 preset 分支及 live UI 仍需客户端验收。M3 未关闭。
- **非零 frame 实际拒绝（本轮）**：fresh `mod/run/world-m3-h1-nonzero` 只放
  farlands.properties（terrain=m1_fixture@fb532aa3… + noise=mc263），用 H1 testgen
  `-Dfarlands.testgen=17,0 -Dfarlands.testgen.grid=1 -Dfarlands.testgen.origin=1,0,0`
  启动 server（临时复制 version-mock/generatorlab）。日志出现
  `[Worker-Main-1/ERROR] ReportedException: Exception generating new chunk`，Caused by
  `IllegalStateException: H1 terrain packs require the zero world frame; wide/moving frame
  is not supported`，栈含 `NoiseBasedChunkGenerator.buildTerrain`；未成功生成 FULL。
  server 已终止、临时 library 已移除、H1 server.properties 已恢复。证据
  `build/generatorlab/v3/terrain/M3/m3-h1-nonzero-server.log`。这一项从 M3 remaining
  移到已做；宽坐标/其他冲突 provider/图形 UI 仍未验收。
- **图形客户端尝试（2026-12-22 10:57，未成功）**：临时复制 version-mock/generatorlab 到
  `mod/run/generatorlab` 后执行 `:mod:runClient`。日志显示 SDL windows 窗口创建、OpenGL
  3.3.0 驱动和 LWJGL 3.4.3-snapshot 初始化，开始 ResourceManager 字体重载后 Gradle 以
  `-1073741819 (0xC0000005)` 退出；没有 client crash-report 或 hs_err，未进入可操作画面。
  临时 library 已删除；`build/generatorlab/v3/terrain/M3/m3-h1-client-ui.log` 留存。
  这阻断的是图形 UI 实点/live reopen 证据，不改变前面 headless picker PASS 的结论；M3 未关闭。

## GL3.03 WorldProfile 自定义维度产品层第一版（closed）

- 编辑器「④ 世界 World」提供 `generatorlab.world/1` 表单和实时 JSON。导出与安装从所选
  26.3 版本的客户端 jar 克隆原版维度类型、噪声设置，保留原版 `final_density`，生成格式
  121 的 `datapacks/generatorlab-<维度名>-<ID 摘要>/`。存档安装合并
  `generatorlab-export/dimensions.json` 并写入 `GENERATORLAB-WORLD-README.md`。
- `npm test` 18/18 通过，覆盖 ZIP、合并、冲突和数据包发布失败后的回滚。Electron smoke
  通过全部四页，脚本验证 World 页的 schema、维度 ID 编辑与预览。
  证据位于 `build/generatorlab/v3/` 的 `worldprofile-npm-test.log`、
  `worldprofile-electron-smoke.log`、`editor-world-smoke.json` 和 `editor-world-smoke.png`。
  lead 独立复跑：`lead-worldprofile-test2.log` 18/18、`lead-worldprofile-smoke.log` 通过，
  重新查看 `editor-world-smoke.png`（World 页表单 + JSON 预览）。
- 26.3 无头服务端验收使用新世界 `world-worldprofile-accept`，种子 1729，Fabric Loader
  0.19.5，`rolling_hills`。导出的数据包从 Gradle 缓存的原版客户端 jar 生成。RCON 确认
  `generatorlab:worldprofile_accept` 的 (0, 0) 已强制加载，router 日志为 `rolling_hills`，
  保存后 `r.0.0.mca` 为 843776 字节，(0, 0) 有已生成的区块和方块状态。
  `server.properties` 已逐字节还原，`level-name=world-runtime-snapshot-test2`。
  同目录保存 `worldprofile-server-baseline.json`、`worldprofile-server.log`、
  `worldprofile-rcon.log` 和 `worldprofile-server-evidence.json`。
- 边界：该流程面向 standalone，所有列出的维度共用世界当前绑定的生成器。H1、每维度快照或
  绑定、WorldProfile 文件存取均不在本轮范围。本轮未做 Minecraft 客户端视觉验收或 Electron
  原生对话框手动点击测试。
- 版本标识说明：rig 的本地 Maven 试装坐标是 `com.generatorlab:runtime:1.0.7`，而仓库
  `VERSION` 与 `fabric.mod.json` 的 Fabric 元数据版本是 `1.1.0`（整个 H1/GeneratorLab
  1.1.0 项目同此版本）。验收跑的就是这个含 GL3.02 注入改动的 runtime 构建；不需要寻找
  人为的“1.0.7 Fabric 元数据”产物。面向玩家的 README 已改为“含 GL3.02 注入的构建”，
  不再把内部试装坐标当成发布版本。Maven 坐标 1.0.7 与 UI 运行时构建对应同一 jar。

## GL3.02 自定义维度 runtime 注入 generator（closed）

验证自定义维度不只是能加载，而且能让 GeneratorLab 生成器接管该维度的 final_density。

- `StandaloneGeneratorRuntime` 读取世界内 `generatorlab-export/dimensions.json`
  （probe schema `generatorlab.dimensions/1`，`dimensions` 字符串数组）；`ChunkMap` 的
  `RandomState.create` hook 从“只 overworld”改为 `appliesTo(level.dimension())`：overworld 或
  配置列出的自定义维度都替换为 active GeneratorLab `NoiseRouter`（只替换 `final_density`）。
  `dimension.id` 进入 router 日志。未配置的自定义维度仍走原版 router。
- 真实 26.3 无头验收（Fabric Loader 0.19.5，runtime 1.0.7，世界 `world-customdim-glab`）：
  - `dimensions.json` 写 `["glabtest:test_custom"]`；library 单包 `rolling_hills`
    （bundleHash `6741cc05…`，doc `c0deba0b…`）；
  - 新世界启动日志：`extra-dimensions=[glabtest:test_custom]`、`active=new-world id=rolling_hills`、
    `router … dimension=minecraft:overworld` 和 `router … dimension=glabtest:test_custom`；
  - RCON `execute in glabtest:test_custom run forceload add 0 0` 成功；`forceload query` 确认；
  - 保存后 `world/dimensions/glabtest/test_custom/region/*.mca` 存在。用 dump_states 对 chunk
    (0,0) 统计：注入后 `non_air=33512, highest_non_air_y=69, sha256=5f9021d6…`；同一 test_custom
    的 datapack probe（`final_density=0.0`，未注入）`non_air=11782, highest_non_air_y=62,
    sha256=832b8a3f…`。结果明显不同，证明生成器真正接管该维度而不只是加载数据包。
  - 证据：`build/generatorlab/v3/customdim-server.log`、`customdim-rcon.log`、
    `customdim-glab-dump.log`、`customdim-zero-dump.log`；编译/构建日志 `customdim-compile.log`、
    `customdim-build.log`。runtime 摊平 jar 132,396 字节（1.0.7），rig 已切 1.0.7。
- 边界：`dimensions.json` 是手工 probe 配置，**尚不是** WorldProfile/schema/编辑器；
  只验证一个 active 生成器给列出的全部自定义维度共用；没有给非 overworld 维度单独做快照/绑定；
  没有 H1、world preset 路径或用户 GUI。后续要把这个 probe 提升为版本世界安装/WorldProfile。
  测试后 runtime-rig 的 `server.properties` level-name 已恢复。

## GL3.01 自定义维度数据包 spike（closed）

下一步「普通生成器编辑器/自定义维度」的第一个服务端 spike，目标只是确认 26.3 的数据包加载路径，
还没有把 GeneratorLab Java 生成器接进新维度。

- 26.3 客户端 jar 的 `version.json` 给出 `pack_version.data_major=121`；`pack.mcmeta` 写
  `min_format/max_format: 121`。原版 `worldgen/noise_settings/overworld.json` 的 26.3 字段是
  `material_rule`、`noise {min_y,height}`、8 项 `noise_router`（含 `final_density`）；
  `dimension_type/overworld.json` 带 `attributes`/`timelines`；默认维度在
  `worldgen/world_preset/normal.json`（jar 内也有 68 biome / 242 feature / 274 placed_feature 等）。
- 最小数据包 `glabtest`（`pack.mcmeta` + `data/glabtest/dimension/test_world.json`）放进世界的
  `datapacks/` 后，`generatorlab-runtime-rig`（MC 26.3 + Fabric Loader 0.19.5，空生成器库）启动；
  RCON：
  `execute in glabtest:test_world run forceload add 0 0` → marked chunk；`forceload query` 确认；
  保存后生成 `world/dimensions/glabtest/test_world/region/r*.mca`。无 ERROR/未解析警告。
- 再测自定义类型：从原版 `dimension_type/overworld.json` 克隆成 `glabtest:test_type`，从
  `noise_settings/overworld.json` 克隆成 `glabtest:test_settings` 并把 `final_density` 改成 `0.0`，
  新维度 `glabtest:test_custom` 引用两者。服务端再次启动 Done (2.155s)，RCON forceload 成功，
  保存后 `dimensions/glabtest/test_custom/region/r*.mca` 存在（约 0.7–0.8MB/region），无解析错误。
  说明 **26.3 的 `dimension` 目录方式（无需新 world preset）仍可用**，自定义
  `dimension_type` 与 `noise_settings` 都被接受。此 probe 的 `final_density=0.0` 只用于验证解析，
  没有用它做地形质量断言。
- 产物/证据：`build/generatorlab/v3/spike-pack/`、`spike-server-2.log`（原版设置维度）、
  `spike-server-custom.log`（自定义类型/noise_settings）、`spike-rcon-dim.log`、`spike-rcon-custom.log`。
  测试用的 runtime-rig `config/generatorlab.properties` 曾暂移（避免空库被旧 rolling_hills 配置拦住）后已恢复；
  `server.properties` level-name 已恢复 `world-runtime-snapshot-test2`。spike 世界留在 rig run 目录。
- **未做**：GeneratorLab Java 生成器接入自定义维度（datapack JSON 只能引用原版 JSON density function；
  要让 `final_density` 用 `GeneratorLabDensity`，下一步需要在 runtime 注册维度并用 mixin/registry
  把该维度的 `NoiseRouter.final_density` 指向生成器，或注册自定义 density function codec）；
  未做 H1、未做 world preset 方式、未做编辑页/WorldProfile schema。

## GL2.24 编辑器前端体验重做（closed；人工点选未做）

内测反馈：整体前端样式难看；节点操作没有视口；Java 源码没有行号/高亮；滚动逻辑奇怪。

- **视觉**：重写 `editor/src/renderer/styles.css` 为石墨深灰配色（Blender/Photoshop 式工作区）：
  56px 顶栏、更小圆角、细边框、低饱和强调色、紧凑面板/控件、细滚动条和明显 focus 状态；
  `overscroll-behavior: contain`，侧栏/内容/代码/图视口各自滚动，互不串滚。
- **节点视图口**：`graph-world` 包住视口内容并 `translate/scale`；空白拖动平移、滚轮以鼠标为中心缩放
  （0.3–2.6）、HUD 放大/缩小/适配视图/100%；节点拖拽坐标按 zoom 换算；选中节点连线用强调色；
  首次载入自动 fit 全部节点。旧固定 1600×1000 滚动画布已移除。
- **Java 源码编辑器**：代码区改成行号 gutter + 高亮层 + 透明 textarea 叠加；支持注释/字符串/字符/
  annotation/Java 关键字/类型/数字着色，左右与垂直滚动同步、Tab 插入 4 空格、`wrap=off`、固定高度。
  `renderJavaEditor` 与输入事件都刷新行号/高亮。
- **证据**：`npm test` 13/13（[ui-test1.log](../build/generatorlab/v2/ui-test1.log)）、Electron smoke
  通过（[ui-smoke1.log](../build/generatorlab/v2/ui-smoke1.log)）；新截图
  `build/generatorlab/m3/editor-smoke.png`、`build/generatorlab/m4/editor-author-graph.png`、
  `editor-author-java.png`。smoke JSON 记录图视口 `viewport=871`、zoom 按钮 64%→77%、非空 transform；
  Java gutter 22 行、highlight spans 39。未做真实人工滚轮/拖动点击验收，字体跨系统未验收。

## GL2.23 剩余审计修复（closed：P0/P1 主体；剩余 P2/发行 paused）

- 版本 JSON、客户端 JAR 和版本内写入路径检查普通文件类型、真实路径与祖先，拒绝 junction
  和歧义元数据。管理器由主进程绑定窗口、会话及所选版本；移除包时在版本内
  `generatorlab/quarantine/` 保留原目录，旧世界缺少快照时可恢复原 id/hash 路径。
- H1 校验原始备份和 marker，验证关键 wide/continuity 类确实修改，记录新安装配套的
  mod/patcher SHA-256。新增安装进程内串行、运行期错误回滚、同 hash 内容核对和按 JAR
  元数据识别已改名模组。安装检测到可识别的共享 gameDir 时拒绝写入，发现其他模组时保留 Fabric API。
- standalone 显式配置始终优先；缺失指定包报错。孤立快照先校验后恢复 binding，
  既有 marker 缺失快照时仍从精确 id/hash 的版本库补建。H1 和 standalone 共用 Java
  库路径枚举规则，H1 标签读取前验证包，不加载生成类。
- Windows `npm test` **13/13**，覆盖越界 id、junction、伪造管理会话、隔离、回滚及并发、
  marker/备份/配套校验、改名 runtime、共享 gameDir 和 ZIP。离线 core tests、
  `:mod:compileJava`、`:generatorlab-standalone:compileJava` 通过。对实际
  Project-H1-1 HMCL 配置进行只读校验，仍解析到其本地 JAR。
  本地缓存 26.3 JAR 副本用 patcher 1.1.0 报告处理 19 个类，18 个类字节有差异，
  关键类验证和 ZIP CRC 检查通过，第二次安装跳过 patcher。该副本报告 GsuPatch 跳过，
  未启动游戏。
- lead 独立验收：editor `npm test` **13/13**（[lead-editor-test15.log](../build/generatorlab/v2/lead-editor-test15.log)）、
  core **40 tests / 0 failures** + `:mod:compileJava` + `:generatorlab-standalone:compileJava` 通过
  （[lead-batch-build.log](../build/generatorlab/v2/lead-batch-build.log)）、Electron smoke 通过
  （[lead-editor-smoke15.log](../build/generatorlab/v2/lead-editor-smoke15.log)）。把 standalone
  runtime 1.0.6 装进 rig 做真实验收：新世界生成 `generatorlab-export/snapshot`；停服后移走库包并
  删除 `binding.json`，同世界重启日志 `restored binding from ...snapshot`，快照恢复绑定且正常启动
  （[lead-snapshot2-first.log](../build/generatorlab/v2/lead-snapshot2-first.log)、
  [lead-snapshot2-second.log](../build/generatorlab/v2/lead-snapshot2-second.log)）。
- **仍 paused/未完成（不阻塞 GL2.23 主体关闭）**：图形界面实点与发行打包、真实启动器的实际
  gameDir/隔离矩阵、崩溃后跨进程持久化事务、H1 旧 marker 的首次真实世界补建、删除后 README
  刷新、编辑器扫描与 Java 全量校验完全一致、H1 长标签/失效选择、ZIP 流式写入。
  真实世界已验证的是 standalone 1.0.6 的快照删库+孤立快照恢复；H1 的同类路径本轮未重跑。
  详细交接见 [audit handoff](../build/generatorlab/v2/codex-batch-fix-report.md)。

## GL2.22 版本生成器管理器（closed，GUI 未实点）

- 编辑器侧栏新增「管理版本生成器…」：先选版本目录（仍要求 JSON 内容为 MC 26.3 + Fabric
  0.19.5）；弹窗列出 H1 内置五项（`pre118/post118/mc263/mc263_debug/cwg`，标明不可删除）、
  版本库里的自定义生成器（名称、id、完整 bundleHash）。每项可删除；「添加当前生成器到此版本」
  会编译当前 Tune/Template 实例或 Author 项目并加入该版本。新增 IPC：`glab:manager-open` /
  `manager-add` / `manager-delete`。
- 后端 `listVersionGenerators` / `deleteVersionGenerator`：拒绝内置 id、非法 id/hash、越界路径、
  符号链接和非目录；只删 `<versionDir>/generatorlab/packages/<id>/<hash>`，空 id 目录顺手清理，
  不触碰世界快照。`manager-add` 根据 marker/farlands-g1 自动走 H1（已有补丁不重打）或独立
  Fabric 模式（runtime 复用校验仍生效）。删除不会重写安装时生成的 README 列表（下一次安装会
  重写）；管理器 GUI 没有人工点击，后端单测通过。
- 测试：新增 manager 用例（列两个包、删一个、空 id 目录清理、拒绝 `pre118` 与 `../evil`），
  `npm test` **9 项通过**（[editor-test14.log](../build/generatorlab/v2/editor-test14.log)）、
  Electron smoke 通过（[editor-smoke14.log](../build/generatorlab/v2/editor-smoke14.log)）。
  对用户实际 `Project-H1-1` 只读 `listVersionGenerators` 返回 `floating_isles` 与 `test`
  两个包（名称“浮空岛群 Floating Isles”）。

## GL2.21 独立 runtime 世界快照（closed）

- 独立 Fabric runtime 之前只在 marker 里记 `id@hash`，世界仍读版本库；删包会坏档。现在
  `StandaloneGeneratorRuntime.bindWorld` 将新世界选中的包复制到
  `<world>/generatorlab-export/snapshot/`；存在 marker 时**优先只读该快照**，不再查库。
  旧 marker 没有快照而库里还有包时，首次加载自动补建快照；快照和库都没有才报错。
  H1 先前已有 `<world>/generatorlab/<id>/` + `bound.json` 快照/绑定，沿用不动。
- 实测：runtime 1.0.5（新摊平 jar 127,097 字节）独立世界 `world-runtime-snapshot-test` 首次启动
  日志 `snapshot id=rolling_hills … path=…generatorlab-export\snapshot`，世界下生成
  `snapshot/manifest.json|generator.json|classes`；停服后把版本库的 rolling_hills 包移走
  （`.removed-for-test`），同世界重启日志 `active=marker id=rolling_hills`，没有异常，说明删库包
  不再导致世界报废。证据 [snapshot-runtime-first.log](../build/generatorlab/v2/snapshot-runtime-first.log)、
  [snapshot-runtime-second.log](../build/generatorlab/v2/snapshot-runtime-second.log)。
  `:generatorlab-standalone:build` 与 runtime-rig 使用 1.0.5（`generatorlab-runtime-rig/build.gradle`）。

## GL2.20 H1 创建世界噪声选择显示生成器名（closed，GUI 未实点）

用户反馈世界里噪声选择显示的是 `lab:<id>@<hash>`。`GeneratorLibrary.providerOptions()` 现在
读取每个包的 `generator.json` 的 `name`，返回 `ProviderOption(value,label)`；label 默认是
名称（缺失回退 id），同名不同 hash 时追加 `· <hash 前 8 位>` 以区分；`providerSelections()`
保持返回原值，写入配置/选择仍是 `lab:<id>@<hash>`。`FarLandsWorldTab` 的 noise CycleButton
改为按 label 显示，不再把 hash 当标题；内建五项显示不变。`:mod:compileJava` 与 `:mod:build`
通过（[world-name-labels-compile.log](../build/generatorlab/v2/world-name-labels-compile.log)、
[world-name-labels-build.log](../build/generatorlab/v2/world-name-labels-build.log)）；
没有做创建世界 GUI 实点。版本身份要重新用编辑器点一次 H1 安装才会覆盖旧 H1 模组并用上新显示。

## GL2.19 H1 自动禁用 Fabric API 与自动打开 README（closed）

- **自动禁用 Fabric API**：H1 安装成功发布包后扫描版本自己的 `mods/` 中
  `/^fabric-api.*\.jar$/i`，逐个改名为 `<name>.jar.disabled`（重名加随机后缀），使 Fabric
  Loader 不再加载；README 会列出已禁用文件名与恢复方法；重复安装会继续返回已禁用的列表。
  H1 之外仍不主动改其它模式/其它 mod。
- **自动打开 README**：Electron 主进程在 H1 或独立版安装成功后 `shell.openPath(readmePath)`；
  返回的打开错误通过 `readmeOpenError` 回传，renderer 状态显示“已打开 README”或打开失败原因
  （安装本身仍算成功）。没有做 GUI 实点，只有编译/逻辑测试。
- 测试：H1 流程加入 `fabric-api-0.170.0+26.3.jar`，验证被改名为 `.jar.disabled`、原文件消失、
  README 包含禁用记录；`npm test` 8 项通过（[editor-test13.log](../build/generatorlab/v2/editor-test13.log)），
  Electron smoke 通过（[editor-smoke13.log](../build/generatorlab/v2/editor-smoke13.log)）。

## GL2.18 HMCL 合并版本 JSON（patches[]）识别（closed）

用户实测版本 `D:\Minecraft\.minecraft\versions\Project-H1-1` 仍被拒：其
`Project-H1-1.json` 由 HMCL 生成，顶层没有 `clientVersion`、`inheritsFrom` 或
`com.mojang:minecraft:*` library；MC 26.3 与 Fabric 0.19.5 写在
`patches: [{id:"game",version:"26.3"},{id:"fabric",version:"0.19.5"},...]`。
`validateFabric263VersionDirectory` 现在从版本 JSON 的 `patches` 读取 game/fabric 版本作为
fallback（仍只信 JSON 内容，不看目录/id），并去掉 JSON 文本 BOM 后解析；Fabric Loader 也
可从 `patches[fabric]` 解析。新增 HMCL patch 风格正/负向测试。对用户实际目录只读验证通过：
`versionId=Project-H1-1, clientVersion=26.3, loaderVersion=0.19.5`,
`jar=Project-H1-1.jar`。`npm test` 8 项通过
（[editor-test12.log](../build/generatorlab/v2/editor-test12.log)）。该版本内还有
`fabric-api-0.170.0+26.3.jar`；H1 说明要求不要装 Fabric API，如启动异常先移除它。

## GL2.17 版本识别不再从目录/id 推断 MC 版本（closed）

用户指出版本识别不应只看名字。`validateFabric263VersionDirectory` 删除了 `versionId` 前缀
匹配的 fallback；现在 Minecraft 版本必须来自版本 JSON 的 `clientVersion`、`inheritsFrom`
或 `libraries` 中 `com.mojang|net.minecraft:minecraft:<版本>` 的内容。仅有名为
`26.3-Fabric 0.19.5` 的目录/id、JSON 没写版本 → 拒绝。Fabric Loader 0.19.5 仍从 JSON
`libraries` 的 `net.fabricmc:fabric-loader:` 解析；mainClass/jar 仍按内容检查。
新增测试：名称伪装 26.3、但 JSON 无版本字段的版本被拒绝；JSON 写 `inheritsFrom: 26.3` 通过；
`clientVersion: 26.2`、Loader 0.19.4 仍被拒绝。`npm test` 8 项通过
（[editor-test11.log](../build/generatorlab/v2/editor-test11.log)）。

## GL2.16 独立版本已有 runtime 兼容性检测（closed）

修正 GL2.15 的“已有 runtime 直接复用”缺少校验的缺陷：独立版本安装若发现一个现存
`generatorlab-(standalone|runtime)-*.jar`，必须与当前 Lab 附带的 runtime **SHA-256 完全一致**
才复用；不一致就抛错并拒绝写入生成器包（不复制/不覆盖/不备份现有 runtime）。错误信息给出
两边哈希前缀、现有文件名和应替换的 Lab runtime 文件名。发现多个 runtime 模组也直接拒绝
（避免 Loader 加载哪个不确定）。没有 runtime 时才创建目录、释放 Lab runtime，随后发布包。
新增测试：同内容 runtime 可复用并安装第二个包；把现存 runtime 改成不兼容 sentinel 后拒绝且
目标包目录不存在；放两个 runtime 后拒绝。`npm test` 8 项通过（
[editor-test10.log](../build/generatorlab/v2/editor-test10.log)）、Electron smoke 通过
（[editor-smoke10.log](../build/generatorlab/v2/editor-smoke10.log)）。

## GL2.15 多生成器与独立 runtime 复用（closed；runtime 复用条件由 GL2.16 收紧）

- **一个 H1 版本多个噪声**：安装第二个/后续生成器只发布新的
  `generatorlab/packages/<id>/<hash>/`；已有 `GENERATORLAB-H1-INSTALL.json` 且补丁 jar SHA 匹配时
  不调用 patcher、不重复备份。多个包各自有 `lab:<id>@<hash>`，一个世界仍只能选一个。
  `GENERATORLAB-H1-README.md` 现在列出该版本里所有已安装生成器（扫描 packages），不再只写最后
  安装的那个；本次安装的会单独列为示例。新增测试验证安装第二个包后 patcher 调用次数仍为 1，
  两个包目录都保留，README 同时包含两个 `lab:` 值。
- **独立版本安装顺序/已有 runtime 复用**：先建立 `generatorlab/packages/`，已有
  `generatorlab-(standalone|runtime)-*.jar` 时复用该 mod（不复制/备份/覆盖）；没有 runtime 才
  释放本次 runtime；随后才发布生成器包。测试确认 runtime 内容/路径未变、两个包都在、README
  列表含两者。**注意**：GL2.15 初版没有兼容性检查；GL2.16 已补：现存 runtime 必须与当前 Lab
  附带 runtime 的 SHA-256 相同，否则拒绝写包；多个 runtime 也拒绝。
- 证据：`editor-test9.log`（8 项通过）、`editor-smoke9.log`（通过）。

## GL2.14 三种本地安装/导出模式（closed）

用户 2026-12-20 新方案：**不做 Lab 自带启动器**，Lab 只在本机选择已有版本目录，按三种模式
安装或导出。编辑器入口按钮改为「安装 / 导出 ZIP…」，主进程弹三选一。

- **版本识别（GL2.12 修订）**：`validateFabric263VersionDirectory` 要求版本 JSON 的
  `mainClass` 是 Fabric Loader、`libraries` 有 `net.fabricmc:fabric-loader:0.19.5`、
  `clientVersion`/`inheritsFrom`（或 id 前缀）为 `26.3`，并有 `<id>.jar` 或 `<目录名>.jar`。
  错 MC、错 Loader、缺 jar、普通文件夹都拒绝，不写文件。
- **H1 启动（就地打补丁）**：选择干净的 26.3 + Fabric 0.19.5 版本；先备份版本 jar 为
  `<jar>.before-generatorlab`，用真实 `patcher-cli`（`-Dfarlands.wide=true
  -Dfarlands.continuity=true`）输出到临时 jar；要求补丁报告 `patched > 0`；校验 zip 头后
  替换版本 jar，写 `GENERATORLAB-H1-INSTALL.json`（原/补丁 SHA-256、备份、生成器 hash）。
  再把 `farlands-g1-mod` 放进 `mods/`（旧 farlands 模组改名备份）、发布
  `generatorlab/packages/<id>/<hash>/`，写 `GENERATORLAB-H1-README.md`（法律声明、启动/选择、
  恢复方法）。有 marker 且版本 jar SHA 匹配时不重打补丁；hash 不匹配、已有 H1 模组却无 marker、
  已装独立 runtime 等混装情况拒绝。真补丁器端到端冒烟：用缓存 26.3 Loom jar 在伪造版本目录跑
  `installH1Version`，`patch 19 classes`，备份/标记/README/包均生成
  （[install-smoke-real.log](../build/generatorlab/v2/install-smoke-real.log)）；没有做游戏内启动。
- **独立版本（Fabric）**：验证同一 Fabric 条件；拒绝已有 H1 marker/farlands-g1；不碰版本 jar。
  复制 `generatorlab-standalone-1.1.0.jar`（fabric id `generatorlab_runtime`）到 `mods/`
  （旧 runtime 模组备份），发布生成器包，写 `GENERATORLAB-STANDALONE-README.md`（法律声明、
  单包自动/多包 `config/generatorlab.properties`、卸载）。
- **导出 ZIP**：保存对话框 + `validateExportPath` 拒绝空路径、盘根、Windows 非法字符/保留名、
  目录目标、不存在父目录；写临时 zip 后 rename。zip 含 `README.md`、生成器包、
  `standalone/mods` runtime、`h1/mods` farlands-g1、`h1/patcher-cli-*.jar`。自写 ZIP writer
  （UTF-8 名、deflate/store、CRC32、中央目录）已用 Python `zipfile` 独立读回 7 个条目、
  `testzip None`（[zip-smoke-entries.log](../build/generatorlab/v2/zip-smoke-entries.log)）。
- **测试**：`editor/test/install.test.mjs` + `publish.test.mjs` 共 8 项通过（H1 stub patcher
  备份/补丁/模组/包/README/幂等；独立版文件树/拒绝 H1 marker；ZIP 条目/非法路径拒绝），
  日志 [editor-test8.log](../build/generatorlab/v2/editor-test8.log)；Electron smoke 通过
  （[editor-smoke8.log](../build/generatorlab/v2/editor-smoke8.log)）。
- **未验证边界**：三个原生对话框没有 GUI 实点；没有用真实 26.3 官方客户端完整启动 H1/独立版；
  patcher/模组/运行时取的是 dev `build/libs` 产物（未做发行打包）。均不阻塞本轮文件链路验收。

## GL2.13 安装路线决定（paused：Lab 内嵌微型启动器）

用户 2026-12-20 决定：不做 Lab 内嵌微型启动器；不在 Lab 内置 Minecraft 下载、不实现登录/
免登录启动。玩家仍用其他启动器准备版本；后续用户改为允许 Lab 在本地已有版本上打补丁和安装，
已由 GL2.14 实现（不需要 Lab 启动器或下载游戏）。重启条件：用户以后明确要做内嵌下载/启动。
本次用户误点导致的 `C:\Project-H1\generatorlab/` 误写目录已删除（该目录未跟踪、不是有效版本）。

## GL2.12 Lab 版本目录校验（closed；GL2.14 已修订为 Fabric 26.3 校验）

（此节记录旧 H1-mod 校验；GL2.14 已改为 26.3 + Fabric Loader 0.19.5 + jar 的校验，见上。）
用户实测发现“安装到 H1 版本库”会往任意选中目录写包。`editor/src/publish.ts` 新增
`validateH1VersionDirectory`，`glab:install-library` 在编译/写包前强制检查：
目录存在；其中存在带 `id/mainClass/libraries`（非空）的版本 JSON；版本目录中有
`<id>.jar` 或 `<目录名>.jar`；在版本目录的 `mods/`、上一级 `versions/mods/` 或
游戏根 `mods/` 中存在 `farlands*.jar`（H1 模组证据）。不满足即抛错并不写文件，任意文件夹
（包括之前建议过的 `mod/run`）会被拒绝；那个建议是错的。新增 editor 单测覆盖“非版本目录拒绝、
无 H1 mod 拒绝、有版本 JSON+jar+H1 mod 接受”，`npm test` **5 项通过**，Electron smoke 通过
（[editor-test7.log](../build/generatorlab/v2/editor-test7.log)、
[editor-smoke7.log](../build/generatorlab/v2/editor-smoke7.log)）。

## GL2.11 3D exact ridged（binary64 V1 接入 graph，closed）

- `ExactGradientNoise` 新增 opt-in `ridgedBinary64V1(...)`：与 fbm V1 相同，octave 坐标缩放/
  格点选择仍用精确 BigDecimal，格内计算与归一化用 binary64；默认 DECIMAL128 `ridged` 不动。
- exact 节点图的 `noise.ridged` 改发射 `BigDecimal.valueOf(ridgedBinary64V1(...))`；`mountain.ridged`
  模板仍是 DECIMAL128（2D，已有平面缓存）。新增 JUnit `ridgedBinary64V1StaysCloseAndKeepsFarResolution`：
  近/远坐标与 DECIMAL128 偏差 ≤2e-14，x/y/z 各相邻格仍有差异；core tests 通过
  （[perf3-ridged-tests.log](../build/generatorlab/v2/perf3-ridged-tests.log)）。
- 微基准（98,304 个 4 八度 ridged 样本，seed 1729，含每样本 BigDecimal 坐标缩放）：
  原点 2,444→79 ms；+1e307 2,617→690 ms；−1e307 2,593→748 ms；两版累计和一致到显示精度。
  远域仍有约 0.7s/98,304 样本的坐标缩放 BigDecimal 开销（这是这个微基准里的剩余热点）。
  证据 [perf3-ridge-bench.log](../build/generatorlab/v2/perf3-ridge-bench.log)。
  未另跑 3D ridged 的 H1/vanilla 区块端到端（本轮只 microbench+单测）；如需再补。
- 文档 [GENERATORLAB-V2.md](GENERATORLAB-V2.md) §7.1 已说明 binary64 语义差异同样适用于 ridged。

## GL2.10 3D exact 性能（binary64 V1 接入 island/fbm，closed）

Codex CLI 第二轮（[Codex 报告](../build/generatorlab/v2/codex-perf2-final.md)）：
- `ExactGradientNoise` 新增 **opt-in** `fbmBinary64V1(BigDecimal x,y,z,octaves,persistence,lacunarity)`：
  octave 坐标缩放/floor/格点选择仍用精确 BigDecimal；格内残差、fade、梯度、插值、振幅归一化用
  binary64。默认 `fbm`/`ridged` 仍是原 DECIMAL128（旧 raw-float 基线已通过）。边界单测
  `binary64V1CanRoundAwayNoiseNearALatticeBoundary` 明确记录：在 `-1.00000000000000001` 上
  DECIMAL128 为 `0xa33877aa`，binary64 会舍入成 0；这是显式语义差别，不声称逐位等价。
- `Templates.exactIsland` 的 fBm 改调 `fbmBinary64V1`；`GraphMaterializer` 的 exact `noise.fbm`
  同样改调（`ridged` 仍 DECIMAL128）。新 template/graph 文档 hash 改变了；旧的已绑定 exact
  生成器包仍保留旧代码。文档 [GENERATORLAB-V2.md](GENERATORLAB-V2.md) 已加 §7.1 说明。
- 实测 H1（新世界，seed 1729，`testgen.grid=1`，chunk (3,−2)，exact island 默认参数）：
  old DECIMAL128 bundle `[Bench] totalMs=37166.198`，新 binary64 bundle `totalMs=2421.033`；
  两次保存后的 98,304 格状态 SHA 都是 `cfdb452e957951ef03b44a3076d13c8df4286c655ca916f7b9950ae45f013ba2`
  （该固定样例全相同）。证据
  [perf-h1-exact-island-before.log](../build/generatorlab/v2/perf-h1-exact-island-before.log)、
  [perf-h1-exact-island-after.log](../build/generatorlab/v2/perf-h1-exact-island-after.log)、
  [before-states](../build/generatorlab/v2/perf-h1-exact-island-before-states/summary.json)、
  [after-states](../build/generatorlab/v2/perf-h1-exact-island-after-states/summary.json)。
- vanilla `generatorlab_runtime` 1.0.4（125,501 字节摊平 jar，含 binary64 API）：同新包
  `exact_island_fast`（docHash `af6246ce…`、bundleHash `bd32c2ec…`）新世界 forceload 全墙钟
  **3,797 ms**；保存后区块状态 SHA 与 H1 after 相同 `cfdb452e…`；日志只有一次
  `Can't keep up ... 3249ms` 警告，无 Watchdog/异常
  （[perf-runtime-exact-island.log](../build/generatorlab/v2/perf-runtime-exact-island.log)、
  [perf-runtime-exact-island-rcon.log](../build/generatorlab/v2/perf-runtime-exact-island-rcon.log)、
  [perf-runtime-exact-island-dump.log](../build/generatorlab/v2/perf-runtime-exact-island-dump.log)）。
- 微基准（Codex，98,304 samples）：island 3D fBm DECIMAL128 1,514/1,572/1,531 ms (near/+1e307/−1e307)
  → binary64 V1 82/95/75 ms；H1 matched 对比 14.03s→1.43s（另一轮历史基线 37.17s）。纯 3D
  ridged 仍走 DECIMAL128，可能是后续热点；其它 exact 值及 H1/vanilla 的线性高度场仍由前轮
  plane cache 优化。
- 构建：core tests、mod compile、standalone build 通过；`perf2-wire-tests.log`、`perf2-standalone-build.log`
  在 build/generatorlab/v2。此优化变更 exact 模板/图生成结果的可能低位差异（样例状态相同但不承诺）。

## GL2.09 exact 性能优化（closed；3D fBm 已由 GL2.10 接手）

Codex CLI 按性能提示实现（[Codex 报告](../build/generatorlab/v2/codex-perf-final.md)，未 commit）：
- `ExactGradientNoise` 新增 `sampleVolume(Runnable)` 线程局部 volume 缓存：同一次 `sampleVolume`
  内复用精确轴拆分/fade（axis cache）与 y=0 平面噪声/fBm/ridged 结果（plane cache，键含
  seedHash、完整 BigDecimal 坐标、octaves/persistence/lacunarity/ridged，scale 也参与键）；
  `ExactGradientNoise` 的旧逐块结果被新单测的 884,736 个 raw-float 基线逐位锁定（含负格点、
  signed-long wrap、±1e307）。`GeneratorLabDensity` 与 `StandaloneGeneratorDensity` 的
  `sampleVolume` 分别把 `sampleVolumeNaive` 包在该作用域内；标量路径无缓存也保持原输出。
- 微基准（98,304 个 Z/X/Y 采样，seed 1729，3 次中位数）：`exact_slab` 近原点 267→192 ms、
  +1e307 376→66 ms、−1e307 370→50 ms；`exact_hills`（4 八度）近原点 1,063→58 ms、
  +1e307 1,454→47 ms、−1e307 1,459→49 ms；纯 3D fBm 4 八度仍 1,533→1,264 ms（提升小，仍是
  BigDecimal 逐体素/逐八度热点）。基准在 build/generatorlab（不提交），源
  `build/exact-perf/Bench.java`。
- H1 端到端（新世界、`testgen.grid=1`，seed 1729，近原点）：`exact_slab` `[Bench] grid=1
  totalMs=1266.088 p50=13.268`；`exact_hills` totalMs=1434.936 p50=12.181（优化前同
  `exact_slab` RCON forceload 曾记录约 24.6s server behind）。证据
  [perf-h1-exact-slab.log](../build/generatorlab/v2/perf-h1-exact-slab.log)、
  [perf-h1-exact-hills.log](../build/generatorlab/v2/perf-h1-exact-hills.log)。
- vanilla `generatorlab_runtime` 1.0.3（121,762 字节摊平 jar）：
  `exact_slab` RCON forceload 全墙钟 **4,224 ms**（旧为 >20s 超时/约 24.0s server behind），
  保存后区块 SHA 仍为 `c0838c8e…`，与优化前 golden **0 差异**；
  `exact_hills`（4 八度）forceload **2,622 ms** 完成，不再触发 Server Watchdog（此前 >60s
  被杀），日志只有 `Can't keep up ... 2158ms` 警告，区块保存 SHA `bcd968b3…`。证据
  [perf-runtime-exact-slab.log](../build/generatorlab/v2/perf-runtime-exact-slab.log)、
  [perf-runtime-exact-slab-rcon.log](../build/generatorlab/v2/perf-runtime-exact-slab-rcon.log)、
  [perf-runtime-exact-slab-dump.log](../build/generatorlab/v2/perf-runtime-exact-slab-dump.log)、
  [perf-runtime-exact-hills.log](../build/generatorlab/v2/perf-runtime-exact-hills.log)、
  [perf-runtime-exact-hills-rcon.log](../build/generatorlab/v2/perf-runtime-exact-hills-rcon.log)、
  [perf-runtime-exact-hills-dump.log](../build/generatorlab/v2/perf-runtime-exact-hills-dump.log)。
- 结论：y=0 的高度场/手写 exact_slab 与 exact_hills 已从不可用（Watchdog）变为秒级可用；
  **3D fBm（island 模板那种 y 真实参与的噪声）仍慢**，只从约 1.5s 降到 1.26s/98,304 采样。
  本轮 raw-bit 回归通过（`perf-patch-build.log`、[perf-patch-build.log](../build/generatorlab/v2/perf-patch-build.log)）。

## GL2.08 Codex 审查修复（closed；性能优化由 GL2.09 接手）

Codex CLI（`.codex/.sandbox-bin/codex.exe` 0.171.0-alpha.13.2；缺 code-mode host，补齐并用
`--dangerously-bypass-approvals-and-sandbox` 做只读审查）给出 [审查报告](../build/generatorlab/v2/codex-review-final3.md)，
指出 v2 已标记 closed 后仍存在的真实缺陷。已确认并修复两个 P0：

- **P0-1 H1 绑定绕过**：`FarConfig.load` 现在看到 `<world>/generatorlab/bound.json` 时，若 `noise`
  不是 `lab:` provider，直接 POLICY VIOLATION；把已绑定世界 `world-v2-bound-switch` 的
  `farlands.properties` 改成 `noise=mc263` 启动，日志 `world is bound to a GeneratorLab generator
  (.\world-v2-bound-switch\.generatorlab\bound.json); noise=mc263 is not allowed ...`，未进入 Done。
  证据 [h1-bound-switch-rejected.log](../build/generatorlab/v2/h1-bound-switch-rejected.log)。
- **P0-2 vanilla 选包顺序/零包回退**：`StandaloneGeneratorRuntime` 在 external mode 下 mod init 只
  记 `external runtime ready; packages resolved at world binding`；`bindWorld` 先读世界 marker，
  marker 存在就按 marker 的 `id@bundleHash` 精确加载，忽略多包与全局 config；marker 不存在且
  为旧世界就跳过；新世界才按单包自动/多包 config 选。绑定 marker 的写改为 temp+atomic move。
  实测：(a) 绑定 `exact_slab` 的世界 + 空库 → `world marker requires generator package
  exact_slab@2e3862cd… but it is not installed ...`，不再回退原版；(b) 同一世界 + 多包库 +
  `config/generatorlab.properties generator=rolling_hills`（故意不同）→ 仍 `loaded-external
  id=exact_slab`、`active=marker id=exact_slab`，marker 优先；(c) 新世界单包 `rolling_hills`
  → `active=new-world id=rolling_hills` 仍正常。runtime jar 重新摊平为 116,797 字节、本地 Maven
  `com.generatorlab:runtime:1.0.2`；证据
  [p0-runtime-bound-empty-library.log](../build/generatorlab/v2/p0-runtime-bound-empty-library.log)、
  [p0-runtime-marker-wins.log](../build/generatorlab/v2/p0-runtime-marker-wins.log)、
  [p0-runtime-new-world-auto.log](../build/generatorlab/v2/p0-runtime-new-world-auto.log)。

**仍待修复（Codex P1/P2）**：H1 snapshot 复制与 Electron install 非原子/并发 staging；快照与安装
的失败恢复；exact 模板/图参数十进制入口经 double；Electron seed 大整数与预览响应竞态；H1 创建世界
选择器只列内建噪声；包清单缺 runtime 兼容版本字段；性能（exact_slab 约 24s/区块）优化。v2 主交付
的早先结论不作废，但这些缺陷使 v2 不能算完全收口，GL2.08 继续 active。

GL2.08 P1 进展：
- **H1 快照/绑定原子化**：`GeneratorLibrary.snapshot` 先复制并验证到同目录 `.tmp-<pid>-<nano>`，
  成功后 `ATOMIC_MOVE` 到最终快照路径，失败清理 staging；`GeneratorLabRuntime` 写 `bound.json`
  也改为 temp + atomic move。新世界 `world-v2-postp1`（v2 修正后首次快照创建）启动成功并生成
  `generatorlab/rolling_hills` 与 `bound.json`（[p1-h1-fresh-snapshot.log](../build/generatorlab/v2/p1-h1-fresh-snapshot.log)）。
  vanilla 的 marker 写入上一段已原子化。**尚未做** Electron install 的原子/并发 staging 改善。
- **exact 十进制入口**：模板 `Params.decimal(key)` 取原始 JSON 数字文本，三个 exact 模板发射器
  改用它而不是 `double` 格式化；graph exact 分支的 persistence/lacunarity 改为原始
  `getAsString()` 文本。新增 JUnit `exactTemplatePreservesRawDecimalParameterText`：长小数
  `0.0000012345678901234567890123456789` 经 instance 解析/exact 物化后仍原样出现在生成 Java 中；
  `:generatorlab-core:test` 通过（[p1-core-tests.log](../build/generatorlab/v2/p1-core-tests.log)）。
  validation 的 double 范围检查仍在，但发射不再经过 double 舍入；图 const 发射原本已用
  getAsBigDecimal。
- **Electron seed/预览竞态**：`PreviewView.seed` 改为字符串，seed 输入文本框只收有符号十进制
  整数并原样传给 CLI；Tune/Author 的 preview 在 await 前快照 `viewAtRequest`，完成后写入
  `lastPreview.view` / `authorLastPreview.view` 不再读取已变化的全局 `view`。`npm run build`、
  `Electron --smoke` 通过（[editor-build4.log](../build/generatorlab/v2/editor-build4.log)、
  [editor-smoke4.log](../build/generatorlab/v2/editor-smoke4.log)）。

- **Electron 安装发布 staging**：新增 `editor/src/publish.ts` `publishLibraryPackage`。先复制到
  唯一临时目录 `.tmp-<pid>-<time>-<rand>` 并校验 staged manifest=compiled manifest；同 hash
  已存在且 manifest 一致则幂等返回（`created:false`）；corrupt/不一致旧目录先改名为
  `.bak-*`，rename staging 成功后再删除备份，rename 失败回滚旧目录并清 staging。main.ts 的
  `glab:install-library` 改调该函数。新增 `editor/test/publish.test.mjs` 覆盖发布、幂等、坏目标替换，
  `npm test` **4 项全过**（[editor-test5.log](../build/generatorlab/v2/editor-test5.log)），
  Electron smoke 仍通过（[editor-smoke5.log](../build/generatorlab/v2/editor-smoke5.log)）。

- **H1 创建世界 provider 选择**：`GeneratorLibrary.providerSelections()` 扫描版本库里合法的
  `packages/<id>/<hash>/manifest.json`，返回 `lab:<id>@<hash>`；`FarLandsWorldTab` 的 noise
  CycleButton 在内建五项后追加这些 lab 选择。`:mod:compileJava` 通过；创建世界页只做过编译
  未做图形界面实点（重启条件：有 GUI 会话时验证选择写入 draft 与 `noise=lab:...` 配置）。
- **包 runtime 兼容字段**：`GeneratorBundle.write` 在 manifest 写 `runtime:
  generatorlab-runtime/1`；`GeneratorBundle.read` 遇到该字段不等于此值就拒绝，缺失该字段的
  旧 bundle 按 legacy 接受（不更改旧 documentHash/bundleHash）。core 测试与 mod 编译通过
  （[p1-runtime-compat-tests.log](../build/generatorlab/v2/p1-runtime-compat-tests.log)）。

- **大 seed UI 冒烟**：扩展 Electron smoke：在 exact 模板预览后把 seed 输入设为
  `9007199254740993`（>2^53），触忙并回到就绪；最终摘要 `graph.meta/java.meta` 均显示
  `种子 9007199254740993`，说明该字符串穿过 renderer→preview→状态/Author 显示，未被 JS
  number 舍入。`npm test` 4 pass、smoke 通过（[editor-test6.log](../build/generatorlab/v2/editor-test6.log)、
  [editor-smoke6.log](../build/generatorlab/v2/editor-smoke6.log)、
  [editor-v2-precision-bigint.json](../build/generatorlab/m4/editor-v2-precision-bigint.json) 的 `bigSeed`）。
- **embedded export 的 runtime 校验**：`Exporter` 的 `generatorlab.export/1` metadata 本来就有
  `runtime: generatorlab-standalone-v1`；`StandaloneGeneratorRuntime.initialize` 现对该字段存在时
  要求等于自身 `VERSION`，不支持则拒绝（旧无字段 metadata 按 legacy 接受）。neutral manifest
  的 `runtime` 字段与此项共同覆盖两套包格式。`:generatorlab-standalone:compileJava` 通过。

**收尾**：Codex 审查的两个 P0 与列出的 P1 正确性问题已修复并回归：绑定绕过、vanilla marker
优先级/零包回退、H1 快照/绑定的原子 staging、Electron 安装发布 staging/幂等/回滚、模板与图
exact 原始十进制入口、Electron seed 字符串与预览请求视图快照、bundle/export runtime 字段、
H1 创建世界列的 lab provider、H1 四个内建模式回归。最终离线构建
`:generatorlab-api:build :generatorlab-core:test :generatorlab-core:installDist :generatorlab-standalone:build :mod:build frameCoordinateCheck`
→ `BUILD SUCCESSFUL`（22s，frame checks PASS；log
[final-build-gl2-08.log](../build/generatorlab/v2/final-build-gl2-08.log)）；core 测试通过（含新增
raw decimal 用例），editor `npm test` 4 pass + Electron smoke 通过。

**paused（不阻塞本 Codex 正确性修复目标，写明边界/重启条件）**：
- exact 生成性能优化：**已由 GL2.09 接手并完成高度场/平面 fBm 优化**（H1 与 vanilla 均秒级，
  不再 Watchdog；raw-bit 锁定通过）；3D fBm 仍为剩余热点。
- Electron 同进程并发 IPC、原生目录对话框以及 H1 创建世界 lab provider 选择的 GUI 实点未做
  自动化/人工点击（代码路径已编译、发布 helper 单测与其它 Electron smoke 通过）；重启条件：
  交互式 GUI 会话或 Playwright Electron 实点。
- 真实启动器版本目录默认定位与 wide2560 actual Y-window（前文 GL2.07 paused）仍维持 paused，
  不属于本轮 Codex 正确性修复。

## GeneratorLab / H1（GL.00–16 v1 主交付，closed；paused 项见下）

- **closed（v1 主交付，M0–M6）**。起点 `aafef72`（G1.1 1.1.0 `main`），工作分支 `generatorlab`；
  工作目录 `C:\Project-H1`。H1 是派生出的独立项目，用户功能名 **GeneratorLab**。
  设计定稿见 [GENERATORLAB.md](GENERATORLAB.md)，本轮清单见 [TASK.md](TASK.md)。
- 完成定义：清单 GL.00–GL.16 全勾；`generatorlab-api`/`generatorlab-core` 无头构建与测试通过；
  H1 世界接入按 portable 语义产出可复现的 FULL 区块；Electron 编辑器（Tune/Template/Author）
  可编辑、预览、保存；导出独立 Fabric 模组在干净 26.3 实例通过逐块验收；证据在本账本。
- 当前边界：v1 只自定义主世界 `finalDensity`，只支持 portable 语义；H1-exact 用户生成器
  不在 v1。旧 1.1.0 发布与更早各条记录保持原状。
- **paused 附属项（不阻塞 v1 主交付）**：`terrain.cwg4` 模板（GL.09）、手写 Java 黑盒节点/
  Java→图反解析（GL.11b）、Electron 安装包打包（GL.08b）、错误 MC 版本/重复导出模组独立
  双装试次（GL.15b）。每项边界与重启条件见下方对应条与 [TASK.md](TASK.md)。

GL.00（closed）设计定稿 `08622fd`：新增 [GENERATORLAB.md](GENERATORLAB.md)，重写 [TASK.md](TASK.md)
为 GL.00–16，账本标 in progress；开工前写定范围、三层编号、API/导出/兼容性契约与完成定义。

GL.01–04（core 无头基线，完成）：新增 Gradle 子项目 `generatorlab-api`（纯 Java：`DensityGenerator`、
`SamplePoint` 绝对 BigInteger + double + seed、`GenMath`、`PerlinNoise`）与 `generatorlab-core`
（`generatorlab.document/1` 严格校验/规范化 SHA-256、`javac --release 21 -proc:none` 且 classpath
仅 API 的内存编译、加载与求值、`validate|sample|compile|selftest` CLI）。示例文档
`generatorlab-core/examples/smoke_terrain.json` 文档哈希
`4af194998bb10c51acab65a768de6873c54ea2aacbf9ced27ea1f67efb9f1e8b`；同坐标两次 CLI 采样均为
`density=52.253788`（x=4,y=10,z=7,seed=1729）。`:generatorlab-api:build :generatorlab-core:test
:generatorlab-core:generatorlabCoreCheck` 通过（11 tests：1+5+5，0 failed；`PASS generatorlab-core-v1`，
smoke sample=52.253788 deep=-137.74622）。测试覆盖非法 schema/id/路径/超限/未知字段、接口与构造器
拒绝、带行列的 javac 诊断、非 API 包不可见、BigInteger 坐标与逐位复现。证据：
[构建与测试](../build/generatorlab/m1/build.log) · [validate](../build/generatorlab/m1/cli-validate.log) ·
[sample](../build/generatorlab/m1/cli-sample.log) · [重复采样](../build/generatorlab/m1/cli-sample-repeat.log) ·
[compile](../build/generatorlab/m1/cli-compile.log) · [selftest](../build/generatorlab/m1/cli-selftest.log)。
离线构建从缓存补 `error_prone_annotations:2.48.0`（Gson 2.13.2 声明的 2.41.0 不在缓存）。

GL.05–07（H1 世界接入，完成）：`FarConfig.readNoise` 新增 `noise=generatorlab`（fold/sampling 固定
mc263，`exact_terrain=true` 与 `-Dfarlands.noise.fold/sampling=mc262` 拒绝）；世界键
`generatorlab.generator=<id>`。`GeneratorLabRuntime.activate` 读 `<world>/generatorlab/<id>/` 冻结包
（`generator.json` + `manifest.json` `generatorlab.bundle/1` + `classes/` + `classHashes`/`bundleHash`，
核心 `GeneratorBundle` 校验每个 class 哈希与文档哈希），首次成功加载写
`generatorlab/bound.json`（id、documentHash、bundleHash）；之后缺包、非法值、class/文档哈希不符、
绑定不符都在世界加载前抛 `POLICY VIOLATION`。`ChunkMapCwgNoiseMixin` 仅在主世界为 generatorlab
构造 router，只替换 `finalDensity`（`GeneratorLabDensity` 经 `FarProjection.exactSamplerX/Y/Z` 取绝对
坐标与 seed）；`NoiseGeneratorCwgDensityMixin` 的 doFill/iterateNoiseColumn 路由到它。不加插值包装，
生成器返回值就是该绝对方块位置的 finalDensity；其他 router 字段、含水层/表层/地物仍为原版 26.3。

- 正向验收：示例 `smoke_terrain`，种子 1729，新世界（farlands.properties 写入 `noise=generatorlab`、
  `generatorlab.generator=smoke_terrain`），专服 `:mod:runServer`，`testgen=3,-2`，`-Dmax.bg.threads=1
  -Dfarlands.worldgen.parallel=false`，FULL 区块 98,304 格。两次独立新世界（fresh）TSV SHA-256 均为
  `64b2a61689015219a864750d03b28d789dae06452024818214da848f18ccdb4d`（0 差异）；同世界 reload 后
  仍为 `64b2a616…`（0 差异）。non-air 33,075，最高 non-air Y=66，DataVersion 5023。日志含
  `[FarLands-G1] 1.1.0 no-epoch build`、`[FarLands] generatorlab-v1 id=smoke_terrain
  documentHash=4af194998bb10c51acab65a768de6873c54ea2aacbf9ced27ea1f67efb9f1e8b
  bundleHash=e78ae61b589aeb7a801a18c67b26dbf43497a0e219c465484ca61c067457218d`、
  `world-noise-v1 noise=generatorlab fold=mc263 sampling=mc263`、`generatorlab-noise-v1 seed=1729`、
  `exact-terrain-v1 enabled=false pre118=false cwg=false`、`gen OK region (3,-2)+1x1`（wgHash
  surf=57bf0a15f9be floor=d19bbf3d9d56）、`DONE saved`。
  证据：[fresh run4](../build/generatorlab/m2/server-run4-fresh-bg1.log) ·
  [fresh run5](../build/generatorlab/m2/server-run5-fresh-bg1-repeat.log) ·
  [reload](../build/generatorlab/m2/server-run6-reload-bg1.log) ·
  [run5 states](../build/generatorlab/m2/fresh-bg1-repeat-states/summary.json) ·
  [reload states](../build/generatorlab/m2/reload-bg1-states/summary.json)。
- 核心/世界对应：同一 bundle 在核心逐格采样 98,304 点：positive=33,065、nonPositive=65,239、NaN=0；
  存档每 Y 的 non-air 数与 positive 数在 Y≤65 完全一致；Y=66 多出的 10 格全是 `minecraft:short_grass`
  （地物），密度 non-positive。证据：[density-count.log](../build/generatorlab/m2/density-count.log)。
- 非确定性观察：`max.bg.threads` 未限制的两次新世界试次（run1/run3）岩石/矿石等特征有 229/217 格
  差异（如 diorite/andesite、coal_ore 与石头的互换），高度/群系 wgHash 一致；与账本既有
  “FULL 特征差异早已存在”一致，**不作为验收**。正式验收使用单后台线程，两个 fresh 与 reload 均
  0 差异。证据留存：[run1](../build/generatorlab/m2/server-run1.log)、
  [run3](../build/generatorlab/m2/server-run3-fresh.log)。
- 负向验收（均在加载前中止并打印 `Stopping server`）：缺包
  `POLICY VIOLATION: noise=generatorlab: generator bundle directory does not exist`；篡改 class 一字节
  `class hash mismatch for 'generatorlab.user.SmokeTerrain'`；同 id 改文档重编后装回已绑定世界
  `world is bound to a different generator build (...)`。
  [缺包](../build/generatorlab/m2/server-neg-missing.log) ·
  [篡改 class](../build/generatorlab/m2/server-neg-tamper.log) ·
  [绑定不符](../build/generatorlab/m2/server-neg-binding.log)。
- 内置四模式回归：fresh 世界、种子 1729、同一取数，对照 1.1.0 归档近域 `states.txt`
  （`C:\Project-G1.1-merge\build\exact-terrain\baseline\worlds\<mode>-near`）：pre118、post118、mc263、
  cwg 各 **0／98,304** 格差异。[builtin-regression.json](../build/generatorlab/m2/builtin-regression.json)。
- 构建：JDK25 离线 `:patcher-cli:build :mod:build frameCoordinateCheck` 首次在既有 Windows 临时
  目录删除阶段 `DirectoryNotEmptyException`（PASS frame-change-payload-v1 后），原命令重跑
  `BUILD SUCCESSFUL`，含 `PASS frame-change-payload-v1`、`PASS structure-wide-columns-v1`、
  `PASS frame-bigint-v1`。mod jar `1,230,233` 字节 SHA-256
  `f6d0dd15e1b4498d479d775f62b1631f68907431c47663012fecb56720189f40`，内含
  `META-INF/jars/generatorlab-api-1.1.0.jar` 与 `generatorlab-core-1.1.0.jar`。
  [build.log（首轮 flake）](../build/generatorlab/m2/build.log) ·
  [build-retry.log](../build/generatorlab/m2/build-retry.log) ·
  [mod-compile.log](../build/generatorlab/m2/mod-compile.log)。
- GeneratorLab bundle 测试新增 3 个（完整读取/class 篡改/文档篡改+多余 class），core 共 14 tests
  全过。

GL.08–10（模板运行时 + Electron Tune/Template 编辑器，完成）：核心新增 `generatorlab.instance/1`
模板实例（严格校验）、3 个官方模板 `heightfield.fbm` / `island.fbm3d` / `mountain.ridged`（参数
schema + 默认值/区间/说明，自动发射纯 Java 兼容层生成器）、`generatorlab.preview/1` 密度切片
（xy/xz，行=第二坐标递增）与 CLI `templates|instantiate|materialize|preview`，
`validate|sample|compile` 现同时接受实例（先物化）。`:generatorlab-core:test` 19 tests 全过
（新增 5 个模板/预览测试：目录/校验/全部模板编译/参数拒绝/预览确定性）；证据
[core-test.log](../build/generatorlab/m3/core-test.log) ·
[templates.json](../build/generatorlab/m3/templates.json) ·
[my_hills 物化 hash e74aa5be…](../build/generatorlab/m3/materialize.log) ·
[xy 预览 128×128 min=-3.6786041 max=134.97421 nonFinite=0](../build/generatorlab/m3/preview.log)。

- Electron 编辑器 `editor/`：Electron 45.8.2 + TypeScript；主进程 `CoreBridge` 以 `child_process.spawn`
  调 Java core（classpath 为 `generatorlab-core/build/install/generatorlab-core/lib/*`）；`contextIsolation:true`、
  `nodeIntegration:false`，preload 仅暴露白名单 IPC `window.glab`。Tune 预载 3 个预设文件、
  Template 列表从核心 `templates` 读取；参数表单完全由 schema 自动生成；可保存实例、编译生成器包、
  “安装到世界…”（校验 level.dat/绑定哈希，复制到 `<world>/generatorlab/<id>/`，更新
  `farlands.properties` 的 `noise=generatorlab` 与 `generatorlab.generator`；不编辑运行中的世界）。
  预览双画布：XY 竖直剖面 + XZ 水平切片，鼠标悬停读密度；密度正负配色；同一编译结果同时供
  核心/世界。`npm run build` 通过；`npm test` 3 pass；`editor-smoke` 截图与 JSON：
  [editor-smoke.png](../build/generatorlab/m3/editor-smoke.png) ·
  [editor-smoke.json](../build/generatorlab/m3/editor-smoke.json)（status=`预览就绪 · floating_isles · 70d0d63cc9fe…`，
  sidebar 3 项，params 9）。注意：本机 DSH 环境自带 `ELECTRON_RUN_AS_NODE=1`，冒烟时清除了该环境变量；
  普通桌面环境不需要。
- 模板产物进入 H1 世界验收：预设 `rolling_hills`（heightfield.fbm@1）编译为 bundle，
  documentHash `c0deba0be51ac3b71f7e14f910c8c1aa04b1cd1248d9cc11c699e4ddec4b3589`，bundleHash
  `6741cc05c7d2e8f894fd56f7c8eb718e91cc9f5fb25ad1efa00debbef0d8f365`；专服种子 1729、区块 (3,−2)、
  `-Dmax.bg.threads=1` 生成 FULL，日志 `generatorlab-noise-v1 ... id=rolling_hills`、gen OK topY=69、
  `DONE saved`；存档 98,304 格状态 SHA-256
  `063b6b5a86f105144707dc586189162b347ec8785d6469866ea1e0dad9b3ee3d`（non-air 34,329，最高
  non-air Y=71，DataVersion 5023）。[log](../build/generatorlab/m3/server-run-rolling_hills.log) ·
  [states summary](../build/generatorlab/m3/rolling_hills-states/summary.json)。
- **paused**：`terrain.cwg4` 模板没有落地。边界：把 vanilla `continents/erosion/ridges` 与
  `TerrainProvider.overworldOffset/overworldFactor` spline 完整搬到纯 Java core 才能逐位对上内建 cwg；
  当前只做 3 个不依赖 Minecraft 的模板。重启条件：决定在 core 重写这些 vanilla density 组件，并有
  固定种子/坐标的对照向量。**不声称任何模板与内建 cwg 逐位相等**。
- **paused / 留待下一里程碑**：GL.10b 升层到 Author 的快照接口（随 M4）、GL.08b Electron 安装包
  打包配置（随 M5）。编辑器目前通过 `npm run build` + 清除 `ELECTRON_RUN_AS_NODE` 后的 electron 启动。

GL.10b–12（Author：节点图 + Java 源码，完成）：核心新增 `generatorlab.graph/1` 严格解析与图物化
（17 种节点：x/y/z、const、add/sub/mul/div/min/max、abs/neg、clamp、lerp、noise.fbm/noise.ridged、
output；有向无环并拓扑排序，1..256 节点，恰好一个 output；节点 id/未知字段/参数/悬空引用/环均拒绝）。
CLI `materialize` 现接受实例或 graph，`validate|sample|compile|preview|portable-check` 都接受
instance/graph/java 文档；`portable-check` 做显式 API 黑名单静态检查（System/Runtime/IO/网络/反射/
线程/时钟/随机/ClassLoader 等，注释与字符串先剥离；**只是 lint，不是沙箱**）。core 24 tests 全过
（新增 3 个 graph 测试 + 2 个 guard 测试）：[core-test.log](../build/generatorlab/m4/core-test.log) ·
[portable-graph.log](../build/generatorlab/m4/portable-graph.log) ·
[portable-java.log](../build/generatorlab/m4/portable-java.log)。

- 图/模板等价：节点图 `author_starter.graph.json` 与 `heightfield.fbm@1`（octaves=3）在 20 个固定
  坐标逐位相同（JUnit `graphAndEquivalentTemplateCompileToTheSameSamples`）；图为 14 节点/14 条
  输入连边，materialized document hash `e87a2596be28ec2da40a479d41931d53731d3cfaa2d0e7b964ad48ca40d52b7e`，
  经 CLI compile 成功。Java 示例文档 `author_starter.generator.json` hash
  `da20bcb9f52aba6b1813b93838dc5c4832c416dcddbca846e3271ebe3b28c848`。
- Electron Author：`节点图` 子页 = 17 节点类型面板 + 14 节点/14 边的示例画布（拖动标题、右上角 ×
  删除、点击选择；右侧 inspector 用下拉选择输入来源、编辑参数、删除节点；节点改动作实时预览）；
  `Java 源码` 子页 = 源码 textarea + 编译诊断；`btn-promote` 从 Tune/Template 经 `glab:materialize`
  升层为手写归属的 Java 文档（GL.10b）；Author 也有自己的 XY/XZ 预览与鼠标密度读数。
  进入 Java 子页首次弹安全弹窗（未沙箱/同游戏进程权限/只运行可信源码；未勾选时确认按钮 disabled）。
  `npm run build` 通过。扩展 smoke 的实测 JSON：
  [editor-author-smoke.json](../build/generatorlab/m4/editor-author-smoke.json)（tune、graph：nodes=14
  edges=14 palette=17 meta=`预览就绪 · author_starter · e87a2596be28…`；warning visible=true,
  ackDisabled=true；java：sourceChars=758，diagnostics=编译成功 documentHash=da20…）。
  截图：[Author 节点图](../build/generatorlab/m4/editor-author-graph.png) ·
  [Java 安全弹窗](../build/generatorlab/m4/editor-java-warning.png) ·
  [Author Java 源码](../build/generatorlab/m4/editor-author-java.png)。
- Author Java 文档在 H1 实跑：`author_starter`（generatorlab.generated.Generator_author_starter）
  经核心编译为 bundle（documentHash da20…，bundleHash
  `7094e908cec65f1dc562513fe04ea19ee0c21bbc38ddb6f2db1910f4cef76ff0`），专服种子 1729、区块 (3,−2)、
  `-Dmax.bg.threads=1` 生成 FULL：`generatorlab-noise-v1 ... id=author_starter ...`，gen OK topY=70，
  wgHash surf=`352727653c4a` floor=`547828984591`，DONE saved；98,304 格状态 SHA-256
  `de3fe0194795f384f7426288a9cac4c67e232627622e491e43fca4bfa4d03a27`（non-air 34,492，最高
  non-air Y=71，DataVersion 5023）。[log](../build/generatorlab/m4/server-run-author-java.log) ·
  [states summary](../build/generatorlab/m4/author-java-states/summary.json)。
- **paused / 留待后续**：GL.11b 手写 Java 黑盒节点与任意 Java → 节点图反解析未落地；当前图→Java
  document 单向物化（升层）。边界：反解析只可能覆盖受限子集，完整 Java 不保证可还原为图。
  重启条件：给出受限 Java 子集语法与解析器验收用例后另开里程碑。GL.08b 安装包打包仍随 M5。

GL.13–15（独立 Fabric 模组导出，完成）：新增 `generatorlab-standalone` 子项目（Fabric Loom，
未打补丁的 MC 26.3 + Fabric Loader 0.19.5，mod id `generatorlab_export`）：读
`/generatorlab-export.json`、实例化内置生成器、`MinecraftServer.createLevels` HEAD 绑定新世界
并写 `<world>/generatorlab-export/binding.json`（id/documentHash/bundleHash）；已存在无 marker
世界跳过（不写 marker、不注入），marker 不符则抛异常中止加载。mixin 在 `ChunkMap` 构造处替换
主世界 `RandomState` 的 router，并在 `NoiseBasedChunkGenerator` 的 doFill/iterateNoiseColumn
返回 standalone 密度函数；只替换 finalDensity，未打补丁 MC 无 H1 精确路径。核心新增 CLI
`export <project> --runtime <jar> --out <jar>`：PortableGuard 检查 → 编译 → 生成
`generatorlab.export/1` metadata/哈希 → 把 `generatorlab-api`/`generatorlab-core` 的 class
**摊平进同一个 jar**（Fabric dev 环境不加载嵌套 jar；首次发现后改为自包含单 jar）并改
fabric.mod.json 的 name/version。验收时的 base runtime jar 94,995 字节 SHA-256
`596801f8b2a77f2b142b405e4ad1a25a85a363c73cc26d8fd94f482c8fbf75b2`（随后最终构建重编了
含 Exporter 等同源 core 类的 runtime jar：100,038 字节 SHA-256
`8e3cf0d4e4191bd61fd4e93e7429eecf4694d32209a1ded8720fb547a21b8043`；验收导出件保留在
`build/generatorlab/m5/export/`，未改变）；导出
`generatorlab-rolling_hills.jar` 99,692 字节 SHA-256
`04cdf74292369e2808588fa89d88f1fae784aca8ee99d9f1a1080e7dadc43f1f`。

- 干净运行验收使用 `generatorlab-clean-rig`（只把导出的生产 intermediary jar 经临时本地 Maven
  仓库交给 Loom remap；无 GeneratorLab 源类、无 H1/G1/Fabric API）。服务端日志 mods 列表：
  `fabricloader 0.19.5`、`generatorlab_export 1.1.0+c0deba0b`、`java 25`、`minecraft 26.3`、
  `mixinextras`。启动日志含 `[GeneratorLab] generatorlab-standalone-v1 loaded id=rolling_hills ...
  documentHash=c0deba0be51ac3b71f7e14f910c8c1aa04b1cd1248d9cc11c699e4ddec4b3589 bundleHash=6741cc…`、
  `active=new-world`、`router seed=1729`、`Done (3.827s)!`。RCON `forceload add 48 -32 63 -17`
  标记 chunk [3,−2]，`save-all flush`，`stop`。存档 98,304 格状态 SHA-256
  `063b6b5a86f105144707dc586189162b347ec8785d6469866ea1e0dad9b3ee3d`，与 H1 专服 rolling_hills
  **TSV 逐行相同 0/98,304**（non-air 34,329，最高 Y=71，DataVersion 5023）。
  [clean-rig-server.log](../build/generatorlab/m5/clean-rig-server.log) ·
  [rcon-run1.log](../build/generatorlab/m5/rcon-run1.log) ·
  [clean-states/summary.json](../build/generatorlab/m5/clean-states/summary.json) ·
  [export-rolling_hills.log](../build/generatorlab/m5/export-rolling_hills.log)。
- 重启：同世界不删，`active=marker`（[clean-rig-server-reload.log](../build/generatorlab/m5/clean-rig-server-reload.log)），
  RCON save/stop 后状态 SHA-256 仍为 `063b6b5a…`（
  [clean-reload-states/summary.json](../build/generatorlab/m5/clean-reload-states/summary.json)）。
- 旧世界不碰：把已生成世界的 `generatorlab-export/binding.json` 移除后重启，日志
  `skip existing world without binding`，停止后 marker 仍不存在（
  [clean-rig-existing-world.log](../build/generatorlab/m5/clean-rig-existing-world.log)）。
  绑定篡改：把 binding 的 documentHash 改为 64 个 0 再启动，
  `IllegalStateException: GeneratorLab: world is bound to a different generator build` 并生成 crash report
  （[clean-rig-bad-binding-latest.log](../build/generatorlab/m5/clean-rig-bad-binding-latest.log)）。
- **paused**：GL.08b Electron 安装包打包配置未做；当前编辑器用 `npm run build` + electron 启动。
  GL.15b 错误 MC 版本与重复导出模组的独立双装试次未做（仅由 `fabric.mod.json` 的
  `minecraft: 26.3`、固定 mod id `generatorlab_export` 与 Fabric Loader 标准校验保证，未声称已实测）。
  干净环境是 Loom dev server（未打补丁 merged 26.3 + Loader 0.19.5，仅导出 mod），不是图形客户端。
  重启条件：需要图形客户端/正式安装器分发时补装包与实机冒烟。

GL.16（文档与收尾，完成）：同步 `docs/USAGE.md` §5.1、`docs/CONFIG.md` 世界键与 `noise` 表、
`README.zh-CN.md`、`CHANGELOG.md`（H1 / GeneratorLab unreleased 段）、`AGENTS.md` Key facts、
`docs/GENERATORLAB.md` §11 实现状态；本轮改动的 6 个中文文档相对链接检查 0 断链。最终离线构建：
`:generatorlab-api:build :generatorlab-core:build :mod:build :patcher-cli:build
:generatorlab-standalone:build frameCoordinateCheck` → `BUILD SUCCESSFUL`（32 tasks；frame checks
PASS），core 24 tests / 0 fail（
[final-build.log](../build/generatorlab/m6/final-build.log)）；`editor` `npm test` 3 pass
（[editor-test.log](../build/generatorlab/m6/editor-test.log)），最后扩展 smoke 仍通过
（[editor-author-smoke.json](../build/generatorlab/m4/editor-author-smoke.json)）。
最终构件（本机 `build/libs`）：`generatorlab-api-1.1.0.jar` 6,143 字节
`6ae66605…8048f8`；`generatorlab-core-1.1.0.jar` 83,723 字节 `d5e15547…6c01bd40d7f8`；
`generatorlab-standalone-1.1.0.jar` 100,038 字节 `8e3cf0d4…21b8043`；
`farlands-g1-mod-1.1.0.jar` 1,277,741 字节 `4184039c…66c83438`；
`patcher-cli-1.1.0.jar` 345,393 字节 `3dc43244…8ba00c7`（与发布件相同）。
不提交任何 `build/` 探针/世界数据；`generatorlab-clean-rig/run/` 已加入 `.gitignore` 并从提交剔除。
v1 主交付 closed；paused 项 = GL.08b Electron 安装包打包、GL.09 `terrain.cwg4` 模板、
GL.11b 手写 Java 黑盒节点/Java→图反解析、GL.15b 错误 MC 版本/重复导出模组独立双装试次。
它们各自的边界与重启条件均已写在上文；其余任务清单（TASK.md）项已勾。

## 1.1.0 正式发布（REL.06–12）

- **closed（REL.06–12）**。起点 `d9f9171`，分支 `integration/2026-12-10`。用户确认把 1.1.0-beta.1 及其后的 CWG 高精度收尾定为正式版 1.1.0；代码自 1.1.0-beta.1 未变，仅版本字符串不同。 [清单](TASK.md) · [装机](../build/release-1.1.0/install.json) · [冒烟](../build/release-1.1.0/smoke.json)

REL.06 `VERSION` 1.1.0-beta.1 → `1.1.0`；`AGENTS.md`、`INSTALL.md`、`README(.zh-CN).md`、`USAGE(.en).md`、`PRECISION-SAMPLING.md` 去掉预发布措辞；`CHANGELOG.md` 新增 1.1.0 段（Verified / Known limitations）；README、USAGE、CHANGELOG 的 pre118 结构说明改为实际范围（已实现地牢、湖泊、矿脉、树、花草、生物与冰雪；未实现矿井、村庄、要塞、零散遗迹、海底神殿、林地府邸）。

REL.07 构建：JDK 25 离线 `:patcher-cli:build :mod:build frameCoordinateCheck` → `BUILD SUCCESSFUL`（输出含 `PASS frame-change-payload-v1`、`PASS frame-bigint-v1`）。mod `farlands-g1-mod-1.1.0.jar` SHA-256 `922982674592c22bf1c27bb59e7174fbf6e47d6fcaf97c62b31ff8b57cd7a3b4`；patcher-cli `patcher-cli-1.1.0.jar` SHA-256 `3dc43244c2d2b66b1be82191830b044df0b5e4df0db469b9ceb47b4138ba00c7`。[构建](../build/release-1.1.0/build.log)

REL.08 打包：`FarLands-G1-1.1.0.zip`（patcher-cli、mod、INSTALL、README×2、LICENSE、VERSION、CHANGELOG、docs/，不含 temp/；27 个条目）SHA-256 `61b3ca213553d9f896f5c47092799436db9a6aa81d1d26523f9c1995f6d0e015`（1,720,948 字节）；GitHub 附件 digest 核对一致。[打包清单](../build/release-1.1.0/manifest.json)

REL.09 本机装机与冒烟：旧 1.1.0-beta.1（`e4e1c6fe…`）备份为 `farlands-g1-mod-1.1.0-beta.1.jar.before-1.1.0` 并移出 `mods/`，安装 `farlands-g1-mod-1.1.0.jar`（`92298267…`）；在用 fork `116cad8d…`。用安装件启动专服，pre118／post118／mc263／cwg 四模式各把 (3,−2) 生成为 FULL，日志含 `[FarLands-G1] 1.1.0 no-epoch build`、对应 `world-noise-v1`、`testgen-grid-v4`、`Done (` 和 `Saved the game`，无异常；各 98,304 格与 `build/exact-terrain/baseline/worlds/<mode>-near/states.txt` 0 差异（`becbfc9d…`、`6b781e1a…`、`6b781e1a…`、`b3a7e052…`）。本轮未跑图形客户端与 96/96 实机回归。

REL.10–12 标签 `v1.1.0` → `4e12363`（发布提交）；`main` 合并提交 `c4edd6a`，树与本发布记录提交前的 `integration/2026-12-10` 一致；本发布记录提交后再次同步 `main`。GitHub release（非 pre-release，Latest）：
https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases/tag/v1.1.0
附件 `FarLands-G1-1.1.0.zip` SHA-256 `61b3ca21…`；集成分支、tag 与 main 已推送（代理 `127.0.0.1:17891`）。

## CWG 高精度上限与计时（CWGX.01–06）

- **closed（CWGX.01–06）**。起点 `2eb3b11`，分支 `integration/2026-12-10`。种子 1729，默认主世界、新世界，`mode=vanilla`、`noise=cwg`，结构与并行生成沿用验收 harness（`generate-structures=true`，并行生成关闭），视距和模拟距离 4。探针与临时世界位于忽略目录 `build/cwg-extreme`。本轮不改代码，只补上限验证、存读与模组内计时；CWG.04b 仍 paused。[清单](TASK.md) · [上限结果](../build/cwg-extreme/extreme-results.json) · [计时](../build/cwg-extreme/bench/results.json) · [构建](../build/cwg-extreme/build-retry.log)

CWGX.01–02 上限（绝对区块 Y=−64…319 共 98,304 格；样本均 FULL、无异常；exact on 日志均含 `[CwgExact] first exact sample`，off 均无）：

| 绝对 X | exact on 非空气（水／熔岩） | exact off 非空气 | 换帧差异（原点 +3 chunk） | on 状态 SHA-256 前缀 |
| --- | ---: | ---: | ---: | --- |
| `10^308` | 51,196（0／3） | 0 | 0／98,304 | `bb46ee5f…` |
| `⌊Double.MAX_VALUE/16⌋·16` | 50,894（2／0） | 0 | 0／98,304 | `63c4438f…` |
| `−10^308` | 51,175（1／3） | 0 | 0／98,304 | `289cea22…` |
| `−⌊Double.MAX_VALUE/16⌋·16` | 49,808（0／1） | — | — | `fcb5827e…` |
| `2^1023` | 50,117（1／1） | — | — | `236b129f…` |
| `2^1023−16` | 49,882（1／1） | — | — | `f50cca80…` |

日志含 `[FarLands-G1] 1.1.0-beta.1 no-epoch build`、`world-noise-v1 noise=cwg fold=mc263 sampling=mc263`、`cwg-double-v1 seed=1729 cell=4/8/4`、`exact-terrain-v1 enabled=true pre118=false cwg=true`。`10^308` 重复生成与换帧均 0／98,304（哈希相同）；off 组在三个坐标均为全空气且哈希相同 `c22992a1…`。`[CwgExact] first exact sample` 只出现在 exact on 且坐标过门限的样本。

CWGX.03 存读：`10^308` 与 `Double.MAX_VALUE` 两个世界 flush 停服后复制重启，`farlands-origin.txt` 仍为 `frame-v1 <chunk> 0 0`，日志含 `pathInterp=0`，读回区块与生成时 0／98,304 差异，未重新生成地形。[重载日志](../build/cwg-extreme/reload)

CWGX.04 模组内计时：每世界仅一个新区块，单生成线程（`-XX:ActiveProcessorCount=4 -Xmx2G -Dmax.bg.threads=1 -Dfarlands.worldgen.parallel=false`，`-Dfarlands.testgen.seam=0`、`-Dfarlands.testgen.seam.terrainOnly=true`），取 `[Terrain] start` 到 `[Terrain] done` 的墙钟时间；单次测量、新世界冷 JVM，未做优化。

| 样本 | 绝对 X | exact_terrain | 单区块 TERRAIN |
| --- | ---: | --- | ---: |
| near-off | 48 | false | 2,654.14 ms |
| near-on | 48 | true（未触发精确路径） | 2,703.26 ms |
| far-on | ≈10^15 | true | 3,921.49 ms |
| 1e307-on | ≈10^307 | true | 4,394.57 ms |
| 1e308-on | ≈10^308 | true | 4,396.86 ms |
| max-on | ≈1.79e308 | true | 5,168.40 ms |

CWGX.05 有符号 1024 位范围外语义：本实现精确路径不用 `Int1024`/`Binary1280`，坐标以 `BigDecimal` 任意精度参与计算；`|X| ≥ 2^1023`（上游有符号 1024 位容器之外）不拒绝，继续生成，int32 晶格饱和、哈希、八度顺序与折叠规则不变。`2^1023−16` 与 `2^1023` 两侧均生成 FULL、无异常。构建验证：JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 首轮在 `PASS frame-change-payload-v1` 后的 Windows 临时目录删除阶段中断（`DirectoryNotEmptyException`，与 ET.05 同类的瞬时问题），原命令重跑 `BUILD SUCCESSFUL`，含 `PASS frame-bigint-v1`；构建件 mod SHA-256 仍为 `e4e1c6fea93f16cd5f26b4fdbb14a40700f10d142ffd4abec3a4484b2408180c`，与已装 1.1.0-beta.1 相同，无需重装。

CWGX.06 文档同步：USAGE(.en)、CONFIG(.en)、PRECISION-SAMPLING、README 与 README.zh-CN 的已知限制已更新为本节事实。

## 1.1.0-beta.1 本机装机与冒烟

- **closed（R.01–04）**。起点 `fa768fd`，分支 `integration/2026-12-10`。本机游戏目录
  `26.3-A FarLands`，种子 1729，默认主世界、新世界，视距和模拟距离 4，样本绝对区块 (3,−2)，
  结构与并行生成设置沿用验收参照 harness（`generate-structures=true`，并行生成关闭）。
  验收探针与临时世界位于忽略目录 `build/release-install`。 [清单](TASK.md) · [装机](../build/release-install/install.json) · [冒烟](../build/release-install/smoke.json)

R.01 发布件哈希复核：zip `31e14fed…`、mod `e4e1c6fe…`、patcher-cli `b2b831bb…` 与 REL.03/REL.04 记录一致；在用版本 jar 为 wide + continuity identity fork `116cad8d…`；旧 mod `farlands-g1-mod-1.0.3.jar` 为 `2de3810a…`。

R.02 旧 mod 复制备份为 `farlands-g1-mod-1.0.3.jar.before-1.1.0-beta.1`（哈希 `2de3810a…`）并移出 `mods/`；安装 `farlands-g1-mod-1.1.0-beta.1.jar`，安装件哈希 `e4e1c6fe…`；`mods/` 中活动 `.jar` 只有该件。

R.03 用安装后的 jar 启动专服，pre118、post118、mc263、cwg 四模式各把 (3,−2) 生成为 FULL，日志含 `[FarLands-G1] 1.1.0-beta.1 no-epoch build`、对应 `world-noise-v1`、`testgen-grid-v4`、`Done (` 和 `Saved the game`，无异常；各 98,304 格状态与 `build/exact-terrain/baseline/worlds/<mode>-near/states.txt` 0 差异，SHA-256 依次为 `becbfc9d…`、`6b781e1a…`、`6b781e1a…`、`b3a7e052…`。本轮未跑图形客户端与 96/96 实机回归。

## 1.1.0-beta.1 预发布（REL.01–05）

- **closed（REL.01–05）**。分支 `integration/2026-12-10`；首次 GitHub pre-release。

REL.01 `VERSION` 1.0.3 → `1.1.0-beta.1`；`CHANGELOG.md` 新增 1.1.0-beta.1 段（Added / Fixed / Known limitations）并保留 1.0.x 历史。

REL.02 文档：重写 `README.md`、`README.zh-CN.md`，新增 `INSTALL.md`；更新 `USAGE(.en).md`、`CONFIG(.en).md`（含性能设置与解锁模式）、`WORKFLOW.md`、`GENERATOR-OPTIONS.md`、`PRECISION-SAMPLING.md`、`TASK.md`、`AGENTS.md` 的现行事实。11 个过程/历史文档移入 `temp/`：HANDOFF×3、STATUS-NOW、TRUTH-SHEET、MOVING-ORIGIN-WIRE-DESIGN、IN-GAME-TESTS、REVIEW、ROADMAP、EXPERIMENTS、FARLANDS-MECHANISM。README/USAGE/CONFIG/CHANGELOG/AGENTS/docs 链接检查 0 断链。

REL.03 构建：JDK 25 下 `.\gradlew.bat :patcher-cli:build :mod:build` → `BUILD SUCCESSFUL`。mod `farlands-g1-mod-1.1.0-beta.1.jar` SHA-256 `e4e1c6fea93f16cd5f26b4fdbb14a40700f10d142ffd4abec3a4484b2408180c`；patcher-cli `patcher-cli-1.1.0-beta.1.jar` SHA-256 `b2b831bb8aedd9f9b652e93b69992e6d4819a6bd3850b354d8fcc4e28a9a48cc`。

REL.04 打包：`FarLands-G1-1.1.0-beta.1.zip`（patcher-cli、mod、INSTALL、README×2、LICENSE、VERSION、CHANGELOG、docs/，不含 temp/）SHA-256 `31e14feddc52be0944e6c51521b4b666cb8613ab39841d3bfebf9df68ce0db2f`。

REL.05 发布：标签 `v1.1.0-beta.1`（提交 `a541e89`），GitHub pre-release，附 zip：
https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases/tag/v1.1.0-beta.1
未跑 96/96 以外的额外实机回归；既有各战线验收记录保持原状。

## 解锁模式（`-Dfarlands.unlock`）

- **closed（UN.01–03）**。起点 `52f8f2d`，分支 `integration/2026-12-10`。只认 `-Dfarlands.unlock=true` 一个旗标，缺省关闭。

UN.01 实现：客户端 `Options` 的渲染/模拟距离 `IntRange` 上限 32/16→96（`OptionsUnlockMixin`，按三参 `(IIZ)V` 构造的第 4/5 个 ordinal 3/4 定位；最初按全部 16 个构造数成 14/15，客户端崩溃后已修正）；服务端 `ChunkMap.setServerViewDistance` 的 `bipush 32`→96（`ChunkMapUnlockMixin`）；`FarConfig` 在解锁开启时把缺少该键的世界的 `fluid_tick_limit` 默认设为 0；`UnlockWarn` 改为只认 `-Dfarlands.unlock` 并注册 `MinecraftUnlockWarnMixin`（此前未注册）。原 `BufferBuilderGrowMixin` 保留。

UN.02 验收：专服 `-Dfarlands.unlock=true` 且 `view-distance=96` 启动，日志出现 `unlock-v1 fluid_tick_limit=0`、`unlock-v1 server view distance clamp 32 -> 96`；不加旗标两组日志都不出现。图形客户端（options.txt `renderDistance:96`、`simulationDistance:96`）日志出现 `[FarLands] unlock-v1 distance option max 32 -> 96`、`[FarLands] unlock-v1 loaded options renderDistance=96 simulationDistance=96`、`UNLOCK ENABLED`；不加旗标没有这些日志。自动化没有跑 96/96 实机世界（避免本机 OOM）。**用户实机 2026-12-15：96/96 可正常游玩，受区块加载速度限制，常驻约 1,000–2,000 区块，帧率 60+。** 说明 96 是上限而非瞬时满载；常驻规模由加载速率决定。

UN.03 `:mod:build` 与 `frameCoordinateCheck` 通过；安装件 SHA-256 `2de3810a0930263e671c6034be9c6cd8687026c5b1df23fc41dab39a3df471b7`（备份 `.before-unlock`）。文档见 `docs/CONFIG.md` §3 解锁模式。

## CWG 精确地形采样

- **closed（CE.01–03）**。起点 `e100a36`，分支 `integration/2026-12-10`。种子 1729，主世界 `mode=vanilla`、`noise=cwg`，生成并行关闭，新世界。验收脚本与临时世界在忽略目录 `build/cwg-exact`。

CE.01 `exact_terrain` 现对 `cwg` 生效：按四路噪声各自最高阶的缩放坐标检查三轴，任一轴绝对值严格超过 2^36 时进入精确路径（X/Z 首个触发方块坐标约 401,626,370；Y 频率减半，约 803,252,740）。阈值为构造时按实际频率预计算的 BigInteger；精确路径复用同一梯度表、哈希、八度顺序与 int32 饱和/回绕，用 BigDecimal 计算整条密度链，并按与原 double 路径相同的 `scal(…, -32)` 与幅值上限进入 float。近域与开关关闭时不进入该路径。CWG 的高精预研 8.44 s/区块是独立探针；本轮未做性能优化。

CE.02 默认关闭（与旧安装件对比）：近域 (3,−2) 与 X=1e15 各 **0／98,304**（状态哈希分别相同）；开启后近域仍 **0／98,304**；换帧（X 原点 +3）近域 **0／98,304**。X=1e15 开启/关闭本样本也相同；换帧 **0／98,304**。X=1e18 开启/关闭本样本也相同（非空气 50,232）。X=1e307 开启：**49,222／98,304** 非空气（水 1、熔岩 1）；关闭仅 **130／98,304**。开启后 X=1e307 换帧 **0／98,304**。`[CwgExact] first exact sample` 日志确认精确路径被调用。

CE.03 `:mod:build` 与 `frameCoordinateCheck` 通过；覆盖安装至 `26.3-A FarLands`。此阶段构建与安装 mod SHA-256 为 `94242133585d508a5ff679483c753c5b5e061fdef2ee1f03826b420c025f7cef`（拆分前的中间构建，最终件见 CE.04），旧件备份 `.before-cwgexact`。identity fork SHA-256 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。

CE.04 与上游精确实现交叉对照：把 infs-noise 的 `ExPrecisionCwgNoise`（`Int1024`/`Binary1280`）与我们的 `CwgExactNoise`（`BigDecimal`）在同一种子（`Random(1729)` 四次 `nextLong` 后折叠）与同一坐标（近域、X/Y 阈值两侧、1e15、1e18、1e100、±1e307）下比较四路噪声的归一化值。40/40 符号一致；double 路径在 1e100 以上已经返回 NaN。`ExPrecisionCwgSimulationNoiseSystem` 本体属于 infs-farlands 的 `int1024` 仿真层（常量 height/volatility、无样条、需其仿真 API 与 Minecraft 26.1.2 才能编译运行），本轮没有运行它；对照的是它共用的精确噪声内核，以及 `CwgNoiseSystem` 的 terrain 路径。噪声部分拆出为 `CwgExactNoise` 以便独立对照；拆分前后 X=1e307 单区块状态哈希不变（`f3b2da02…`）。新的构建与安装件 SHA-256 为 `ef67e0b111c41bfa7060652617052053832dbc1120c3dec10f0c486d3965a6fc`（备份 `.before-cwgexact-refactor`）。

CE.05 按上游提示（clone 最新 `fabric-26.1.2`，`e971590`）用 Gradle 9.5.0 + JDK 25 构建 infs-farlands 0.0.7-alpha 开发件，再以它为依赖编译 infs-noise 主源码（`Long2 0.2.2`、Minecraft 26.1.2）。`seed=1729`、默认参数下直接构造 `CwgSimulationNoiseSystem` 与 `ExPrecisionCwgSimulationNoiseSystem`，对同一批 `Int1024` 点（0、近域、X/Y 阈值两侧、1e15、1e18、1e100、±1e307）比较最终密度：有限值的 8 个点符号全部一致、相对差约 1e-16；`1e100`、`1e307`、`-1e307` 三点 double 版为 `NaN`、精确版有符号（-1）。这说明精确 simulation 系统与 double simulation 系统在 double 有定义处同号，并只在 double 失效的远处给出符号。对照脚本/构建产物位于忽略目录 `build/cwg-reference`。

## pre118 精确地形采样

- **closed（P12E.01–05）**。起点 `5d09786`，分支 `integration/2026-12-10`，工作树起初干净。种子 1729，主世界 `mode=vanilla`，生成并行关闭，各生成组使用新世界。独立密度探针位于忽略目录 `build/pre118-exact`，不随构件交付。[清单](TASK.md) · [共享状态](../build/pre118-exact/shared-state.json)

P12E.01–03 默认关闭时，绝对区块 (3,−2)、(784427,0) 与 X=1e15、Z=0 分别对比旧安装件，各 **0／98,304** 格。开启后，近域对比关闭组为 **0／98,304**。Release112 的 lower、upper、main、depth 按八度检查缩放后的 X/Z，严格超过 2^36 才启用 BigDecimal 晶格与噪声运算，保留 int32 饱和与回绕。极大密度以区块共同比例缩放后进入原 double 插值。地物回放使用同一世界开关。[逐格结果](../build/pre118-exact/verification/results.json)

| 绝对 X（Z=0） | 有限密度格点 | FULL 非空气非流体格 | 换帧差异 | 停服重启读回差异 | 串行单区块地形 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1e15 | 825／825 | 37,515 | 0／98,304 | 0／98,304 | 309.285 ms |
| 1e307 | 825／825 | 37,913 | 0／98,304 | 0／98,304 | 727.574 ms |

换帧将 X 原点向东移 3 个 section，绝对目标不变。首帧保存经 flush 并正常退出，重启使用持久化原点，目标未重新生成。计时为最终构件独立 JVM 各一次串行 `carvedChunk`，包括密度、插值、表层和雕刻。[密度与计时](../build/pre118-exact/density.json) · [1e15 读回](../build/pre118-exact/verification/far-reload/console.log) · [1e307 读回](../build/pre118-exact/verification/extreme-reload/console.log)

P12E.04–05 `exact_terrain=maybe` 在世界就绪前以 `FarConfig.ConfigException` 拒绝。JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装至 `26.3-A FarLands`。构建与安装 mod SHA-256 均为 `51486dc4ebc3c140fcbc8a84ddcb9e3fcab645e157316cd0ebb2a38ef0b8fe19`，identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。逐格生成验收件与最终件的解压内容仅有创建界面提示所在 class 的差异，非法配置、密度和读回均使用最终件。[构建](../build/pre118-exact/final-build.log) · [构件对照](../build/pre118-exact/artifact-diff.json) · [非法配置](../build/pre118-exact/verification/invalid/console.log) · [安装](../build/pre118-exact/install.json)

## 现代噪声精确采样

- **closed（ET.01–06）**。起点 `1bc1df1`，分支 `integration/2026-12-10`，工作树起初干净。种子 1729，主世界，生成并行关闭。每组用新世界，近域绝对区块 (3,−2)，现代远域绝对区块 (62,500,000,000,000,0)，pre118 用 (784,427,0)，CWG 用 (134,217,728,0)。验收读出每区块 98,304 格。验收探针和临时世界位于 `build/exact-terrain`。[清单](TASK.md) · [共享状态](../build/exact-terrain/shared-state.txt)

参考端只读。它在 `BlendedNoise` 的主噪声 8 个八度及 min/max 各 16 个八度、`DensityFunctions.Noise` 的 NormalNoise 两路 Perlin 八度接入精确坐标。先用重定位后的坐标乘取样比例，默认混合水平比例为 171.103。X/Z 严格超过 2^36 或 Y 严格超过 2^37 时，从整数方块重算位移、比例、折叠、种子偏移和 Y smear。晶格取饱和的 `(int)Math.floor`，残差减去饱和坐标，`x1` 仍用 Java int 加一。其插值回到 double。本项目三轴统一使用 2^36，默认比例下 X/Z 的首个触发整数方块坐标绝对值为 401,626,370。

ET.02 从滑动帧恢复 BigInteger 坐标，使用实际二进制比例的精确十进制展开。接入混合噪声、普通及带偏移的密度噪声点/体采样、ShiftB 和地表噪声。mc263 沿用常规有界折叠及对应的无折叠模式，post118 沿用 long 饱和折叠及过界后的 legacy 混合。有界格内用精确晶格与残差，再用 double 插值。超出 int32 晶格后，以 BigDecimal 计算外推及八度加权，进入 float 密度图时限制为 ±2^16。近处没有高精度运算，仍有开关和门限判断。pre118 使用独立地形生成器。CWG 使用独立三维梯度链，既有高精预研在 1e307 的密度采样外推是 8.44 s/区块，这两条链留待独立移植和验收。

ET.03 在 `mode=vanilla`、默认缓存键、种子 1729 的新世界中，pre118、post118、mc263、CWG 默认关闭的近域和远域八个样本与旧安装件均为 **0／98,304** 格差异。post118 与 mc263 开启时，近域均为 **0／98,304**。绝对 X=1e15 的 FULL 区块各比关闭组改变 33 格。X 原点从 section 62,500,000,000,000 改到 62,500,000,000,003 时，两模式均为 **0／98,304**。两模式保存退出后用持久化的帧重新加载，均为 **0／98,304** 且 `pathInterp=0`。[逐格及地形数据](../build/exact-terrain/acceptance.json) · [post118 读回](../build/exact-terrain/reload-install.log) · [mc263 读回](../build/exact-terrain/reload-mc263.log)

ET.04 固定正 X 和 Z=0，在同一台机器用单生成线程测量一个新 TERRAIN 区块的工作线程耗时，包含含水层和地表，排除启动、排队和持久化。每项是一次测量。近域来自验收批次，两种模式均未进入高精路径。远域用安装件串行测量。验收实例并发时 post118 极远曾测得 26.52 s。[串行计时](../build/exact-terrain/installed-perf) · [post118 极远计时](../build/exact-terrain/installed-smoke/post118-extreme-on/console.log)

| 噪声 | 近域关闭／开启 | X=1e15 开启 | X=1e307 开启 | 1e307 最终密度范围 | 1e307 非有限样本 |
| --- | ---: | ---: | ---: | ---: | ---: |
| post118 | 545／464 ms | 1,438 ms | 8,181 ms | −0.45833…0.45833 | 0／101,628 |
| mc263 | 410／404 ms | 1,670 ms | 3,111 ms | −0.45833…0.32374 | 0／101,628 |

1e15 两模式的最终密度范围均为 −0.45833…0.37921，非有限样本均为 0／103,215。1e307 的地形验收到 TERRAIN，存档与帧比较使用 1e15 的 FULL 区块。1e307 post118 的 256 柱中，112 柱最高固体 Y=223、112 柱 Y=231，沿 X 的 14/16 行各自等高。独立验收探针使用种子 1729 的置换，正饱和格点和下一格为 (2147483647,−2147483648)，负饱和为 (−2147483648,−2147483647)。在 1e307 的 post118 折叠规则下，探针的相邻 X 原始八度密度差约 −1.388×10^1549，double 缩放已经无法区分该相邻输入。独立探针保存在构建目录，现有坐标日志只在诊断开关开启时采集。[八度探针输出](../build/exact-terrain/kernel-install.log) · [post118 极远档](../build/exact-terrain/terrain-install/post118-extreme-on/console.log)

极远调试按变量编号。ET.04a 原采样覆盖范围复现 1e307 post118 的最终密度 NaN。ET.04b 统一普通噪声点和体的门限后，用单 TERRAIN 测得 81,920 个非有限最终密度，另定位到独立的地表深度采样。ET.04c 只将精确路径转换边界从 2^120 改为 2^16，非有限最终密度降为 0。ET.04d 只补地表采样入口，最终密度统计相同且同一样本的地表 Perlin NaN 日志消失。[限幅前](../build/exact-terrain/terrain-overflow-control/post118-extreme-on/console.log) · [限幅后](../build/exact-terrain/terrain-cap/post118-extreme-on/console.log)

ET.05 JDK 25 离线 `:mod:build frameCoordinateCheck` 通过。首次最终构建遇到 Windows 临时目录清理异常，原命令重跑通过后才安装。专服在世界就绪前以配置策略拒绝 `exact_terrain=maybe`。854×480 图形客户端验证默认关闭、勾选、落盘、退出与重开。实装件与无界面验收件的行为差异为 FarLands 页签布局和全局模板停止写出世界生成键。最终包复验了 1e307 post118 地形指纹及 101,628 个有限密度，并核对世界键只由世界文件保存。[构建](../build/exact-terrain/build-final-config-retry.log) · [非法配置](../build/exact-terrain/validation-install/invalid/console.log) · [界面](../build/exact-terrain/gui/instance-final-config/screenshots/2026-12-15_18.50.30.png) · [JAR 内容比较](../build/exact-terrain/artifact-final-diff.log) · [最终包极远复验](../build/exact-terrain/final-config-smoke/post118-extreme-on/console.log)

ET.06 已覆盖安装 `26.3-A FarLands`。构建件与安装件 mod SHA-256 均为 `d2ae3d089a44911b38270aed6f573dd6cb896cfcf0d53c0fc8fc693c45b6ee56`。实装与验收使用同一 wide + continuity identity fork，SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。旧 mod 已备份，后缀为 `.jar.before-exact-terrain-1bc1df1`。[安装核验](../build/exact-terrain/install.json)

## 创建世界页生成选项

- **closed（WG.01–06）**。起点 `444dcfc`，分支 `integration/2026-12-10`，原工作树干净。参考库只读，采用其原版结构起点语义。探针仅用于验收，未进入产品 JAR 或提交。 [清单](TASK.md) · [共享状态](../build/world-options/shared-state.txt)

WG.01–03 固定种子 1729、主世界、零原点、并行生成关闭。每轮新建世界并只切换一项功能；专服日志记录运行 JAR 哈希和噪声模式，存盘后读取 NBT。默认样本为绝对区块 (3,−2)，比较 Y=−64…319。水测试的 pre118 样本为 (2,−4)，其余用 (3,−2)；熔岩测试的 pre118 样本为 (3,−2)，其余用 (4,−3)。结构样本为 (0,7)，对照组的有效起点为 `minecraft:village_savanna`。自然生物测试的 pre118 样本为 (3,−1)，其他模式使用以 (0,7) 为中心的 9×9 区块，且两组都通过专服属性关闭结构。

| 模式 | 默认格差异 | 水 → 玻璃 | 熔岩 → 金块 | 有效结构起点 | 区块生成自然生物 |
| --- | ---: | ---: | ---: | ---: | ---: |
| mc263 | 0 / 98,304 | 3,673 | 78 | 1 → 0 | 8 → 0 |
| post118 | 0 / 98,304 | 3,673 | 78 | 1 → 0 | 8 → 0 |
| pre118 | 0 / 98,304 | 2,844 | 13 | 0 → 0 | 1 → 0 |
| cwg | 0 / 98,304 | 0 | 0 | 1 → 0 | 7 → 0 |

mc263 和 post118 的替换样本各有 105 格其他差异，涉及水、海草及高海草。海平面水按绝对高度从 `seaLevel - 1` 向下逐柱识别连续水方块。地底熔岩取主世界海平面以下的熔岩方块。替换在本区块地物阶段结束时、照明初始化前执行。CWG 自然样本无待替换流体。单独探针在 (56,62,−24) 放置水、在 (57,−10,−24) 放置熔岩，两个独立启用轮次分别得到玻璃和金块。pre118 原本跳过现代结构起点。对已有 FULL 区块重新加载并启用替换后，98,304 格完全相同。禁用自然生成时专服仍接受 `summon`。 [逐格及实体数据](../build/world-options/acceptance.json) · [已生成区块读回](../build/world-options/reload.log) · [命令生成](../build/world-options/summon.log)

WG.04–05 JDK 25 离线 `:mod:build frameCoordinateCheck` 通过。854×480 图形客户端验证 FarLands 页签、非法 ID 拒绝、输入和保存、退出再打开后的六项读回。专服在开关为 false 时仍拒绝无效方块 ID。最终 JAR 与启用样本的候选 JAR 解压后仅有客户端页签布局类不同，默认四模式和图形验收使用最终 JAR。 [构建](../build/world-options/build-final.log) · [JAR 内容比较](../build/world-options/artifact-diff.log) · [非法 ID](../build/world-options/invalid.log) · [客户端](../build/world-options/gui-compact.log) · [截图](../build/world-options/farlands-world-options-compact.png)

WG.06 已覆盖安装到 `26.3-A FarLands`，构建件与安装件的 mod SHA-256 均为 `110e8883b3bb11f74388988e96cddf4425e16e946a555b30de7441e4f4a5d259`。wide + continuity identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。旧 mod 备份后缀为 `.jar.before-world-options-444dcfc`。 [安装核验](../build/world-options/install.json)

## 全局性能设置

- **closed（PF.01–06）**。起点 `b1c63cb`，分支 `integration/2026-12-10`。原本地清单备份为用户目录下的 `farlands-task-b1c63cb.md`。独立验收探针与数据位于 `build/performance-settings`。 [清单](TASK.md) · [共享状态](../build/performance-settings/shared-state.txt)

PF.01–02 性能页提供七个控件、34 px 行高及保守、默认、激进预设。全局性能启动快照供客户端和专服使用，保存后重启进程。已有 JVM 别名优先，其次为 `-Dfarlands.<配置键>`、文件和默认值。生成队列沿用单次 drain 限额。飞行时可调高预取预算，走路和静止时保留速度分档。客户端探针分别验证 `ten_stack` 键和旧标记能启用六项开关，旧标记保持原有 2 ms 上传预算。 [配置入口](../build/performance-settings/ten-config.log) · [旧标记](../build/performance-settings/ten-legacy.log)

PF.03 JDK 25 离线 `:mod:build frameCoordinateCheck` 通过。4 个可见逻辑核下自动启动 `farlands-worldgen-0/1`，显式 3 启动 `farlands-worldgen-0/1/2`。专服默认与显式日志分别为 `maxPerRun=2000` 和 `125`，显式实例生成并存盘。25 次 tick 后，网格预编译计数由开启时的 20 变为关闭时的 0，JVM 覆盖为开启时恢复到 20。预取默认 96 列/12 ms、文件 53 列/7 ms、JVM 41 列/5 ms。线程数 65、任务上限 0、列数 −1、毫秒数 12.5 均触发配置策略。 [构建](../build/performance-settings/build.log) · [无界面验收](../build/performance-settings/headless.log) · [专服日志](../build/performance-settings/explicit-rate/retry/worlds/mc263/console.log)

PF.04 在 960×760 简体中文客户端从主菜单进入性能页，确认七项和红色实验标记。应用激进预设、修改、切类别、拒绝非法保存、合法保存、关闭重开，四个数值与三个开关均符合预期。 [图形日志](../build/performance-settings/gui.log) · [默认页](../build/performance-settings/performance-default.png) · [重开页](../build/performance-settings/performance-reopened.png)

PF.05 固定种子 1729，关闭结构和并行，视距和模拟距离 4，各样本使用新世界。绝对区块 (3,−2)，Y=−64…319。pre118、post118、mc263、cwg 的候选与旧安装件比较，各 **0／98,304** 格差异。候选四模式在 X 原点从 section 0 移至 3 时，各 **0／98,304** 格差异。 [逐格比较](../build/performance-settings/regression.json)

PF.06 覆盖安装到 `26.3-A FarLands`。构建、运行验收与实装 mod 的 SHA-256 为 `8f63a5e8b10c226ecbad86733077b913236727f2b7e06f3cbada50de731ab6ed`。验收和实装使用同一 wide + continuity identity fork，SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。旧 mod 备份后缀为 `.jar.before-performance-b1c63cb`。 [安装核验](../build/performance-settings/install.json)

## CWG 高精路径性能预研

- **closed（HP.01–05）**。起点 `17528b3`，初始工作树干净。独立 Java 验收探针，无共享世界状态，无 Minecraft 依赖。Core Ultra 7 155H、Temurin 21.0.13、单线程、512 MiB 堆。独立 `javac` 构建与 `PASS cwg-precision-probe-v1` 通过。[探针及复跑命令](../tools/CwgPrecisionProbe.java)

HP.01–02 使用种子 1729、固定 offset=0、factor=1、生产频率的精确 binary64 值及 8/16/16/16 八度，关闭坐标折叠。探针使用 400 位十进制 HALF_EVEN，密度系数使用公式的十进制值。先单独运行生产 `CwgNoise` double 基线；密度组合由探针按现有公式执行。±1e6 的均匀整数 XYZ 中 double 正／负为 527／497，极值约 −998734／999953；相同 XZ 范围、Y=32…96 的独立分层为 545／479，极值 −54.6769／36.3378。两组各 1,024 点全部同号，最大绝对差分别为 5.67556×10⁻¹⁰、4.11670×10⁻¹⁰；近地表样本最小 |D| 为 0.0520758，仍远离误差量级。另检查负整数与零的旧版格点选择、饱和后的 int32 回绕、折叠边界及定点舍入平局。

HP.03 用 (R,0,−R) 校验锚点，计时使用其附近的 32 个采样坐标，X/Z 步长 4、Y=64…96 步长 8。每项预热 7 批，再取 7 批耗时中位数，BigDecimal 每批 32 次、double 每批 1,024 次。密度中位数乘以 1,225 为单线程每区块采样外推，具体批次波动由探针输出。估算范围为密度采样，实际区块生成耗时未测。

| 横向 R | double normalized selector (µs) | double density (µs) | BigDecimal normalized selector / low (µs) | BigDecimal density (µs) | 每区块 double / BigDecimal |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0 | 0.157 | 0.995 | 180 / 437 | 1,234 | 1.22 ms / 1.51 s |
| 1e7 | 0.157 | 1.270 | 167 / 397 | 1,194 | 1.56 ms / 1.46 s |
| 1e15 | 0.165 | 1.353 | 224 / 601 | 1,486 | 1.66 ms / 1.82 s |
| 1e307 | 0.309 | 2.333 | 1,008 / 2,190 | 6,893 | 2.86 ms（NaN 路径计时） / 8.44 s |

在 1e307，32 个 X 映射到同一 double，锚点 selector 与 density 都为 NaN。BigDecimal 锚点密度约 −2.07698×10²¹⁶²，X+4 密度差约 −2.99294×10¹⁸⁵⁶。1e15 锚点两路径都给出约 −2.07698×10¹¹⁸。两个锚点结果只适用于本探针的关闭折叠和固定路由参数。

HP.04 的乘加对照使用 1,024 组三个绝对值在 [0.5,1) 的带符号输入，两路各测 114,688 次。BigDecimal 400 位中位数 7.3388 µs（批次 6.8369–7.6384），BigInteger Q1329 带 HALF_EVEN 规约 0.8306 µs（0.7112–1.1320），比值 **8.84×**。最大绝对差 6.74773×10⁻⁴⁰⁰。首轮校验限值 4×10⁻⁴⁰⁰ 漏计结果跨 1 后的十进制舍入，包含输入、乘积、加法与定点规约的舍入预算后，按 10⁻³⁹⁹ 验收通过。

HP.04 的符号门限可从向外舍入的区间实现。将精确绝对坐标和参数包进区间，每步用 `nextDown` / `nextUp` 包住缩放、位移、S 曲线、梯度、加权与归一化结果。缩放后坐标区间若无法证明整个区间使用同一对 int32 格点，枚举涉及的分支取并集的外包范围，或回退高精。高度分支也需同样处理。得到密度区间 [L,U] 后，直接用 L>0 或 U<0 判定符号。等价的对称保守门限为 `E = max(|D_double − L|, |U − D_double|)`（向上舍入），只在有限的 |D_double|>E 时采用该点符号。区间碰零时从原始坐标重算，可继续提高精度直到区间排除零或按明确的零值规则处理。NaN、区间无界或真值分支无法收敛时回退。高精参考本身的定精度结果也需要包络才能对真值给出保证。

固定 H 和 V 且高度分支一致时，可先传播四路噪声的误差。设选择器、低、高、深度的半径分别为 εs、εl、εh、εd，则密度误差可取 `|V| × [max(εl, εh) + |high_double − low_double| × min(1, 12.75 εs) + 0.029143 εd] + E_round`。夹取后的选择权重在 [0,1]，深度分段的最大斜率为 `1.024 × 3 / 5.6 × 0.053125 < 0.029143`。`E_round` 用区间包络其余计算的舍入及系数转换，其他输入有误差时也一并传播。插值应继续传播八角点区间与浮点转换误差，因为角点符号通过检查并不足以保证混合符号区间内的插值结果。样本最大误差只作观测值。

HP.05 推荐用 BigDecimal 做独立参考，再测按需升精的二进制有效位数加指数实现。坐标保留整数或 tile anchor 加局部偏移，区间快速判符号后才按需扩展精度。1024 位有符号整数可放下 1e307 的整数坐标；若总宽仍为 1024 位，Q64 只有 959 位正整数幅度，覆盖不了该距离，64 个小数位也达不到本轮精度。Q1329 只用于等精度乘加核测量；端到端还需承担大整数位移、权重、规约及归一化，不能将核加速比套用到整条路径。值得验证混合路径的判定覆盖率和区间开销，极远域需验证重标度或二进制指数路径，原始 double 只能在有可用包络的范围快判。

## CWG 远域分界

- **closed（PL.01–05）**。起点 `a752250`。种子 1729，新建默认主世界，关闭结构和并行生成，JDK 25，视距和模拟距离 4。运行标记为 `cwg-double-v1`，插值间距 4/8/4。采样和模拟客户端是验收探针。 [清单](TASK.md) · [共享状态](../build/cwg-plane/shared-state.txt)

PL.01 默认窗口 Y=−64…319，Z=0 起始的相邻两块绝对区块 X=134217727、134217728 均为 FULL，固体列顶 Y=310…319，各 128／256 列触顶。

PL.02 读取生产 CWG 插值采样器的缩放后密度，在 Z=0、X=2³¹ 加偏移 −256、−16、−1、0、1、16、256，逐格扫 Y=−512…8191，样本包含所有 8 格插值节点。七列各有 543 次符号翻转，逐格符号完全一致，估算零交叉最大偏差小于 0.000002 格。原上沿附近在 Y=316.0229 从固体转为空气，Y=320.3075 进固体，Y=333.1336 出固体，Y=351.1574 再进固体，Y=373.2809 再出固体。X=2³¹ 上 Y=316、317、320、321、333、334 的密度依次为 +7.42×10³⁰、−3.16×10³²、−1.29×10³³、+2.90×10³³、+8.39×10³²、−5.44×10³³。该列在默认窗口的 384 格与真实填充缓冲符号一致。首轮扩展探针误传 DensityVolume 参数顺序，作废；更正后用独立采样上下文读取生产路由。 [逐格密度](../build/cwg-plane/scan2/retry/worlds/east/scan.csv)

PL.03 只把绝对 Y 原点从 0 移至 320（section 20），窗口为 Y=256…639。两个新世界的目标区块均为 FULL，起始列的 384 格填充符号与扩展采样一致；Y=320、321、333、334 的方块依次为空气、石质方块、石头、空气。每列从 Y=310 向上遇到的首个非正密度格在西块为 Y=311…355，东块为 Y=311…356。沿 X 可辨认多张片状固气界面，沿 Z 有起伏，X=2³¹ 紧邻两侧样本无符号断面。两块最高固体格均为 Y=627…639，各 160／256 列触及新上沿，固体分别为 56,781、57,094 格。384 格足以观察原上沿附近的界面，扫描上限附近仍有交替层，覆盖整个层系所需高度未定。两世界 flush 后移除探针重启，分别在线读取八个方块，重存后各 0／98,304 格差异。 [截面](../build/cwg-plane/cross-section.svg) · [逐层统计](../build/cwg-plane/acceptance.json) · [西块重启](../build/cwg-plane/20/retry/worlds/west/console.log) · [东块重启](../build/cwg-plane/20/retry/worlds/east/console.log)

PL.05 普通传送 `tp 2147483648 320 0` 在基线发布 section (134217728,20,0)，净空升到局部 Y=320 后重复请求切帧，专服以 “A destination-frame teleport is already pending” 崩溃。候选只在净空抬到窗口上方第一格时直接完成已发布帧的落点。复测一次发布，绝对落点 (2147483648.5,640,0.5)，目标区块已发送，站立碰撞为零，模拟客户端移动 0.0625 格，flush 并正常退出。移除探针重启实传世界，读回 section (134217728,20,0)，目标区块在线读取八个方块，重存后 0／98,304 格差异。 [基线](../build/tp-cwg/plane320/console.log) · [复测](../build/tp-cwg/plane320-fixed/generation.log) · [重启](../build/tp-cwg/plane320-fixed/console.log)

PL.04 修复前后各新建世界，以 FULL 方块状态逐格比较近域 CWG、pre118、post118、mc263，四组各 0／98,304 格差异。构件解压后只变更 `TeleportCommandMixin.class`。离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过，已覆盖安装到 `26.3-A FarLands`。复测与实装 mod SHA-256 为 `78b37401d6da07e3332c9b3be7c0a3f180e5bc320f76206d75bb8af97ce8d016`，identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。 [回归](../build/cwg-plane/regression.json) · [构建](../build/cwg-plane/candidate-build.log) · [安装](../build/cwg-plane/install.json)

## TP 与鞘翅回归

- **closed（TP.01–05）**。起点 `017adb6`，分支 `integration/2026-12-10`。公共切帧等待和 CWG 埋入落点均有基线复现及修复证据，构建和安装通过。运行采集是验收探针，生产件未包含探针。 [清单](TASK.md) · [共享状态](../build/tp-cwg/shared-state.txt)
- **paused（性能与活世界余项）**。边界为 pre118 冷近传的目的列准备，以及 post118 近域实跑的装饰方块差异。重启条件是能在同一探针中采集两侧目的区块的阶段耗时及逐阶段方块状态与邻块生成顺序。隔离 FULL 逐格验收已完成。

TP.03a 在 CWG 新世界、种子 1729，普通命令 `tp 2147483648 80 0` 落入石头。绝对落点 (2147483648.5,80,0.5)，列顶阻挡方块 Y=316，站立碰撞为真。候选 A 只扩展 33f5ac9 的站立净空到 CWG 主世界的普通切帧命令，预期同列 X/Z 不变、碰撞消失、烟花可助推并正常退出滑翔。

TP.04a 实装客户端种子 12345、视距 20、模拟距离 16 的两次 TP 分别等了 28.27 秒和 46.65 秒，均在发布帧前被存档中断，等待点是 `entitySections`。种子 1729、视距和模拟距离 4 的新世界，单独加入未获票据的 (512.5,100,0.5) 测试实体后复现同一等待点，探针 120 tick 主动停止等待及 flush。候选 B 只补排旧帧残留实体区块的原版卸载，预期先保存并卸载实体，再发布帧。用同一 UUID 与位置检查旧坐标实体存档。

TP.03b 候选 A 清掉了碰撞，但只抬到 Y=89 的内部空腔，烟花未消耗。旧件的精确命令在 (9007199254740992.5,80,0.5) 经 33f5ac9 抬到 Y=92，列顶阻挡方块 Y=315，同样未能在探针中助推。候选 C 仅调整 CWG 碰撞后净空检查的起始高度，从站立包围盒覆盖各列的最高阻挡面开始检查，预期落在地表并可重新起飞。

TP.04b 活世界 flush 对比发现 post118 近域一个 24 格花岗岩／安山岩差异样本。另以新世界、同种子和坐标、隔离 FULL 生成复核其它三模式，预期固定生成顺序下逐格差异为零。保留活世界差值及坐标。

TP.02 / TP.04c 计时使用种子 1729、各自新建默认主世界、关闭结构及并行生成，JDK 25，JVM 可用处理器数 4，视距和模拟距离均为 4。专服探针模拟客户端确认和移动，从 (0.5,100,0.5) 发送近域 `tp 1024 80 0`、远域 `tp 2147483648 80 0`。近域统计目的列发送后的首次被接受移动，均无切帧。远域使用 `Tp68` 单调钟，单位秒。远域分段依次为命令至开始卸载、旧帧卸载与发布、目标 FULL（含生成、读取、光照和调度等待）、FULL 至首次有效移动。各模式、距离、构件单次取样。 [计时与逐格数据](../build/tp-cwg/report.json)

| 模式 | 近域基线 → 修复 | 远域基线 → 修复 | 修复远域分段 |
| --- | ---: | ---: | --- |
| cwg | 0.879 → 0.980 | 2.730 → 3.182 | 0.053 / 0.313 / 2.747 / 0.069 |
| mc263 | 1.597 → 1.360 | 2.477 → 2.640 | 0.046 / 0.362 / 2.185 / 0.047 |
| post118 | 2.915 → 1.315 | 2.964 → 2.421 | 0.050 / 0.362 / 1.954 / 0.056 |
| pre118 | 3.347 → 3.619 | 2.959 → 2.234 | 0.033 / 0.254 / 1.905 / 0.043 |

TP.04d CWG 与 mc263 旧件在实体区段 (32,6,0) 的单个 HIDDEN、FRESH 实体令旧帧持续等待。候选 C 记录 `tp-entity-unload-v1 queued=1`，随后两次传送恢复移动（3.660 / 2.380 秒），两个旧帧实体存档中均恰有一个原 UUID，坐标 (512.5,100,0.5)。实装的等待阶段和探针一致，实装日志未记录残留实体明细。 [实装摘录](../build/tp-cwg/installed-repro.log) · [CWG 探针](../build/tp-cwg/surface-orphan-cwg/console.log) · [mc263 探针](../build/tp-cwg/after-orphan-mc263/console.log)

TP.03c 客户端基线从滑翔姿态执行普通远传，落地 30 tick 后仍在 Y=80，站立碰撞与墙内状态均为真。消耗一枚烟花后仍留在同一列。候选 C 的同列服务端落点为 (2147483648.5,317,0.5)，站立碰撞为零。首轮图形客户端跳起、再次滑翔并将烟花 4→3，助推至局部 Y=338.13、Z=18.95。该轮探针在滑翔结束前达到 125 tick 时限，随后延长观察至 250 tick 复测。 [客户端基线](../build/tp-cwg/client-before/console.log) · [首轮候选](../build/tp-cwg/client-after/console.log)

TP.04e 对 4 处理器下超过 3 秒的 CWG 远域和 pre118 近域，补测仅把 JVM 可见处理器数调到 8。预期目的列准备有机会缩短，落点与切帧语义一致。结果为 CWG 远域 **2.477 秒**（目标 FULL 段 2.098 秒），pre118 近域 **3.921 秒**（ACK 1.725 秒，目的列发送 3.918 秒，无切帧）。原场景中的实体区段长等待已复现并修复，四模式冷传送的 3 秒目标没有全部达到。 [CWG 补测](../build/tp-cwg/cpu8-cwg-far/console.log) · [pre118 补测](../build/tp-cwg/cpu8-pre118-near/console.log)

TP.03d 图形客户端候选复测从滑翔中发令，传送后在 Y=317 无碰撞站稳。再次跳起滑翔，消耗一枚烟花，随后在局部 (0.5,320,48.95546) 以 STANDING 落地，`onGround=true`、`inWall=false`，flush 通过。该轮与隔离生成探针并行，只用于功能验收。精确路径在独立新世界保留绝对 X=9007199254740992.5，Y=80 → 316，站立碰撞为零，保存通过。 [图形客户端](../build/tp-cwg/client-confirmed/console.log) · [精确命令](../build/tp-cwg/surface-exact/console.log)

TP.04f 隔离 FULL 对照中，mc263、post118、pre118 的近远各一块共六组，每组 **0／98,304** 差异。两个 JAR 的解压内容只有四个传送相关 class 不同。实跑 post118 近域存档在两次旧件对照间差 0 格、两次候选间差 4 格，候选各与旧件相差 24／20 格，包含花岗岩、安山岩、铁矿和草。保留此活世界差异，未归因。CWG 远域实跑另有 5 格空气变流水，候选在 flush 前多跑了飞行试验的 tick。 [隔离对照](../build/tp-cwg/isolated.json) · [活世界复跑](../build/tp-cwg/baseline-repeat.json)

TP.05 JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装到 `26.3-A FarLands`，构建、图形复测、专服复测及实装 mod SHA-256 均为 `337f4792919f4e6dcc8d2d4a38ff22533a493e7b2a3ede8ecbe415f03536cc29`。旧件备份后缀为 `.jar.before-tp-cwg-017adb6`。实装 identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，与运行验证用 fork 相同。 [构建](../build/tp-cwg/surface-build.log) · [安装](../build/tp-cwg/install.json)

## CWG double 第一版

- **paused（CWG.04b 待定）**。近域、帧不变性、远域、存档、旧模式回归和安装均已验收。重启条件是明确允许调整参考密度公式的哪一项，以便绝对 Y=1000000 窗口出现地形。起点 `ab84dd0`，分支 `integration/2026-12-10`。专服与逐格比较为验收探针。 [清单](TASK.md) · [共享状态](../build/cwg/shared-state.txt)

移植 infs-noise `508c6ee` 的 FlowNoise 梯度、种子折叠、四路噪声和先钳后分的 depth。主世界的运行时 `RandomState` 替换 `NoiseRouter.finalDensity`。原版大陆度、侵蚀度及脊噪声驱动 offset/factor 样条，生成填充与基础柱查询使用该密度链，按 4/8/4 插值。含水层在负密度侧返回空气。群系、表层、雕刻和地物沿用 26.3，移开的 Y 窗口跳过地物阶段。

CWG.01–05 使用种子 1729、默认主世界，关闭结构及并行生成。每组新建专服世界，存档测试重启同一世界。运行日志记录 `cwg-double-v1`、构件哈希和 `save-all flush`。

| 验收 | 结果 |
| --- | --- |
| 近域 FULL | 绝对区块 (3,−2)，Y=−64…319。非空气、非流体 33,316／98,304；扣除短草和落叶后为 **33,308／98,304（33.88%）**。256 列固体顶高 56…74，中位数 67。水和岩浆各 0。 |
| 帧不变性 | 同一绝对区块，section 原点 (0,0,0) → (1,0,0)，方块状态 **0／98,304** 差异。 |
| 远域 | Z=0，区块起始 X 为 2147483632 和 2147483648，均 FULL、flush 后正常退出。每块 98,304 个有限密度值。顶高均 **310…319**，各 128／256 列触及窗口上沿。顶面有起伏，窗口截断了部分地形，无法判断完整穹顶。FULL 后东块有 1 格水和 2 格岩浆，西块有 1 格岩浆。地形阶段的对应格均为非流体。 |
| 高空窗口 | 绝对区块 (3,−2)，Y=999936…1000319，FULL，98,304 格全空气。按比例还原的密度范围 **−1,000,314.1875…−999,881.375**。同层密度随 X/Z 变化，绝对高度扣减使本样本仍全负。 |
| 存档 | (56,100,−24) 放置钻石块，flush 后重启，服务端读取及第二次存档核对通过。 |
| 回归 | `pre118`、`post118`、`mc263` 在 (3,−2) 与起点构件各 **0／98,304** 差异。 |

CWG.04a 首轮远域缓冲 98,304 格全为 NaN。在 (2147483648,0,0) 量得 high 八度输出约 −1.10×10⁴²，超过 float 量级。第二轮仅调整 double 到 float 的桥接，采用 2⁻³² 缩放并保留插值余量。东块缓冲密度 −9.65×10³⁴…9.39×10³⁴，西块 −8.59×10³⁴…8.36×10³⁴。近域两轮方块状态一致。 [原始八度](../build/cwg/raw-probe.log) · [逐格统计](../build/cwg/round2-acceptance.json) · [密度探针日志目录](../build/cwg/round2-density/retry/worlds) · [重启日志](../build/cwg/persist-read-round2.log)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装至 `26.3-A FarLands`，本轮前版本备份后缀为 `.jar.before-cwg-ab84dd0`。构建、专服、实装 mod SHA-256 均为 `cc0b50084f05ad11dbfbba9d57efc18b9022ad0e9165dbb503ba1e0e77c9e49b`。验收及实装 identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/cwg/round2-build.log) · [安装](../build/cwg/round2-install.json)

## pre118 1.12.2 主世界结构

- **paused（ST.01–03 完成）**。边界为官方流程、矿井参照及当前实装基线。重启条件是确定可复用的现成资源或原创布局及对应验收口径。官方世界和采集脚本是验收探针。起点 `1488a32`，实际分支 `integration/2026-12-10`。 [清单](TASK.md) · [共享状态](../build/pre118-structures/shared-state.json) · [Mojang 服务端 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar)

### 官方默认主世界顺序

`generateChunk` 在地形、表层、洞穴和峡谷后，按下表前六行登记起点。此阶段不向区块 primer 写结构方块。MapGen 从世界种子派生两个 long，再用候选区块坐标组合种子，默认扫描半径为 8 区块。未登记的候选先抽一次无界 `nextInt()`，随后筛选及建立部件。网格候选另用区域种子。

`populate` 从世界种子抽两个 long，分别向零除以 2、乘 2 加 1，再以两个源区块坐标和世界种子重播种。六类结构按同一顺序共享填充随机流。依起点表及部件迭代顺序，在偏移 (+8,+8) 的 16×16 区域内裁剪落块。有效村庄一旦令生成入口返回真，两类湖泊及其随机抽样均跳过。水湖另外排除沙漠和沙漠丘陵。后续顺序为水湖、熔岩湖、地牢、群系装饰、被动生物、逐列冰雪。海底神殿还有区块居住时间小于 3,600 tick 时可调用的补生成入口。 [入口字节码](../build/pre118-structures/official-entry.txt)

| 顺序 | 结构 | 默认候选与布局 |
| --- | --- | --- |
| 1 | 废弃矿井 | `nextDouble()<0.004` 后才抽 `nextInt(80)<max(abs(cx),abs(cz))`。Mesa 型按总包围盒与海平面调整至高位，普通型以海平面减 10 为高度调整参数。房间、走廊、楼梯和交叉口递归拼接，放置时部件边界检查液体，按条件挖空及放置支撑、轨道、刷怪笼和战利品。 |
| 2 | 村庄 | 32／8 网格，盐 10387312，X/Z 各抽一次。平原、沙漠、热带草原、针叶林四种群系，`nextInt(50)==0` 为僵尸型。道路及建筑拼接并按地面定高。 |
| 3 | 要塞 | 默认 128 个，环参数 distance=32、spread=3，世界种子流抽角度和半径扰动，再在 112 方块内搜许可群系。通道与房间加权拼接，起点重试直到有传送门房，按海平面减 10 参数调整高度。 |
| 4 | 散布遗迹 | 共用 32／8 网格，盐 14357617，X/Z 各抽一次。沙漠和沙漠丘陵为沙漠神殿，丛林和丛林丘陵为丛林神庙，沼泽为女巫小屋，冰原和冷针叶林为冰屋。前三种为程序化部件并按地面定高。冰屋旋转后抽地下室分支，命中后再抽竖井段数，使用顶部、竖井及地下室 NBT。 |
| 5 | 海底神殿 | 32／5，盐 10387313，各轴取两次抽样的整数平均。半径 16 要求深海，半径 29 接受海洋、深海、河流、冻海和冻河。结构由外壳和随机房间图组成，放置阶段写海水和结构并处理守卫者。 |
| 6 | 林地府邸 | 80／20，盐 10387319，各轴取两次抽样的整数平均。半径 32 要求黑森林或其变种。旋转后取四角地形高度的最小值，低于 60 无有效起点，否则以最小高度加 1 为基准。程序化楼层平面选择房间模板，放置后补地基。 |
| 湖泊之后 | 地牢 | 已实现。默认 8 次候选，检查地板、顶面和开口，在群系装饰前放置房间、刷怪笼和箱子。 |
| 群系后置 | 沙漠井和化石 | 已实现。沙漠先抽 1/1000 沙漠井，再抽 1/64 化石。沼泽仅抽 1/64 化石。化石用独立区块流处理旋转、埋深与骨块及煤矿模板。 |

### 官方矿井与现行回归基线

官方服务端 SHA-1 为 `886945bfb2b978778c3a0288fd7fab09d315b25f`。两份种子 1729 的默认主世界均完成启动和 flush，关闭组无矿井记录，开启组有 1 个普通矿井起点 (0,−13)。总包围盒 `[-84,19,-272,75,40,-145]`，146 个部件，房间 1、走廊 106、楼梯 13、交叉口 26。已保存部件包围盒。近域五块结构开关差异各 **0／65,536**。包围盒内补读 (0,−10)，差异 **4,363／65,536**，非空气从 16,128 格减到 15,672 格。此值包含后续填充连带差异。 [参照数据](../build/pre118-structures/official-sample.json) · [关闭日志](../build/pre118-structures/official-off/console.log) · [开启日志](../build/pre118-structures/official-on/console.log)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。重读现行实装件的既有存档，七组换帧、四组 post118／mc263 各 **0／98,304**，墙侧 256 列固体剖面差异 0。基线构建和实装 mod SHA-256 均为 `7743e999a5f0b43c353cd3bf528a872656e3a1cea9e9f47f5627da18a8c3d651`。仍待候选逐格、坐标和随机前缀对照，以及候选回归、构建验证和覆盖安装。 [构建](../build/pre118-structures/build.log) · [回归基线](../build/pre118-world-spawn/final-acceptance.json)

ST.04 参照补测使用 ST.03 的两份种子 1729、默认主世界、已 flush 的 1.12.2 存档。起点、总包围盒及 146 个部件包围盒与先前提取一致。(0,−10) 整块复算为 4,363 格差异。包围盒共 450,560 格，两组都完成填充的 33／88 个区块覆盖 168,960 格，其中 30,165 格不同。其余 55 个区块缺少成对填充数据。Y=19…40 均有差异，最多为 Y=34（1,815 格）和 Y=35（1,756 格）。普通石头变空气 2,639 格。状态转换包含结构开关对后续随机流和填充的连带变化。现有构建与安装件哈希复核一致。 [逐层、逐块及状态转换](../build/pre118-structures/st04-official-distribution.json) · [共享状态](../build/pre118-structures/st04-shared-state.json)

后续交付顺序为普通及 Mesa 矿井，沙漠神殿、女巫小屋、丛林神庙、冰屋，四群系村庄及僵尸型，要塞、海底神殿、林地府邸。每项的验收范围包括起点与部件包围盒、裁剪后逐格状态、绝对坐标、随机流及湖泊分支。

## pre118 1.12.2 被动生物与冰雪

- **closed（WS.01–05）**。起点 `93aed15`，固定种子 1729、默认主世界、新世界，关闭结构与并行生成。旧件复跑五个近域区块及墙侧，各 0／98,304 格差异，解压区块 NBT 与上一轮一致。另采集 (-150,123) 寒冷基线。官方对照与专服采集均为验收探针。 [本轮清单](TASK.md) · [共享状态](../build/pre118-world-spawn/shared-state.json) · [基线](../build/pre118-world-spawn/baseline.log)

官方 `aze.b` 在群系后置装饰后调用 `anb.a`，用独立 `World.rand` 加权选条目和初始化羊毛颜色，用填充随机流抽组数、组大小、位置扰动与朝向。原版世界随机流的初始状态随进程变化。生产回放以绝对源区块的填充种子和固定盐初始化独立流，对照时在两侧注入相同状态。随后按 (+8,+8) 偏移区的降水高度逐列先冰后雪。两项均要求温度小于 0.15、方块光照低于 10，温度自 Y>64 起按旧版噪声及高度调整。结冰接受水源，薄雪要求空气和可承托表面。冰雪消耗 0 次随机抽样。 [Mojang 1.12.2 服务端 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar) · [官方字节码](../build/pre118-world-spawn/official-bytecode.txt) · [群系名单](../build/pre118-world-spawn/biome-spawns.txt) · [方块光照夹具](../build/pre118-world-spawn/weather-light.log)

120 次官方雕刻地形源区块回放比较 `Random.next` 的位宽和返回值，并对照阶段写入的绝对坐标及旧版状态。主随机流前缀从填充播种起算。 [逐阶段对照](../build/pre118-world-spawn/oracle-real.log)

| 阶段 | 方块坐标和状态 | 主流阶段 `Random.next` | 主流累计前缀 | 累计方块重合 |
| --- | ---: | ---: | ---: | ---: |
| 被动生物 | 0／0 | 453／453 | 1,546,857／1,546,857 | 404,132／404,132 |
| 逐列结冰 | 1,077／1,077 | 0／0 | 1,546,857／1,546,857 | 405,156／405,156 |
| 落雪 | 4,255／4,255 | 0／0 | 1,546,857／1,546,857 | 409,405／409,405 |

真实地形回放中 10 个源区块生成 37 只生物，兔 14、羊 16、狼 3、鸡 4，独立世界流 43／43。隔离对照在 62 个官方群系 ID 上执行 63,488 次，涵盖出生空间受限、液面、树叶、基岩和台阶；主流 293,306／293,306，独立世界流 10,925／10,925。类型数量分别为羊 3,262、猪 2,593、鸡 2,975、牛 2,259、马 94、驴 9、羊驼 300、狼 697、兔 1,300、北极熊 16、哞菇 1,218、鹦鹉 259。两个对照中的坐标偏差分布均为全部 (0,0,0)，其余偏差 0，朝向逐项一致。隔离对照还核对羊毛颜色。 [真实地形生物坐标](../build/pre118-world-spawn/oracle-animals.csv) · [全群系对照](../build/pre118-world-spawn/spawn-catalog.log)

原版新世界与候选专服的七个固定区块中，各存有 1 只羊，绝对坐标相同，偏差 (0,0,0)。候选在 (3,−1) 的 FULL 存档和换帧存档均记录该羊，服务端位置读回误差为 0。寒冷样本 (−150,123) 的雪 170／170、冰 38／38。冻河补样 (−148,121) 的雪匹配 17 格，官方 47 格、候选 48 格，差异涉及树冠、植被和积雪高度。冰匹配 200 格，双方各 202 格，另有两对水与冰互换坐标，具体归因待逐块对齐。 [专服逐格及实体存档](../build/pre118-world-spawn/final-acceptance.json) · [冻河日志](../build/pre118-world-spawn/runtime-frozen.log)

七组换帧、四组 post118／mc263 回归各 **0／98,304**，解压区块 NBT 逐字节一致。墙侧 (784426,0) 的 256 列固体剖面逐列相同，首高列仍为 X=12,550,821，Y=68→246，中心保留 9 段固体。墙侧新增 156 格一层雪及 156 格草方块积雪状态。 [专服验收](../build/pre118-world-spawn/final-acceptance.json) · [运行日志](../build/pre118-world-spawn/runtime-final.log)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。`26.3-A FarLands` 已覆盖安装，旧 mod 备份后缀为 `.jar.before-pre118-world-spawn-93aed15`。构建、专服和实装 mod SHA-256 均为 `7743e999a5f0b43c353cd3bf528a872656e3a1cea9e9f47f5627da18a8c3d651`。在用 identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打件 SHA-256 为 `ce06d8b3ee81dbcffab1e6cc7b438c40fcc332e82d6bb34460a50c3a0df95087`，34,225 个 ZIP 项名及解压内容逐项一致。patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-world-spawn/build-final.log) · [fork 核验](../build/pre118-world-spawn/fork-verification.json) · [安装](../build/pre118-world-spawn/install.json)

## pre118 1.12.2 群系后置装饰

- **closed（PB.01–06）**。验收判据见 [本轮清单](TASK.md)，官方对照及专服采集为验收探针。

基线 `2c55a1b`，固定种子 1729、默认主世界、新世界，关闭结构与并行生成。旧安装件复跑五个近域样本和墙侧，与上轮存档的区块 NBT 逐字节一致，每块核对 98,304 格。官方参照为 1.12.2 服务端 JAR，SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`。 [共享状态](../build/pre118-post-biome/shared-state.json) · [基线](../build/pre118-post-biome/baseline.log) · [Mojang 服务端 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar)

官方群系覆盖 `anp`、`anv`、`ano` 和 `aof`。山地依次生成绿宝石与七次虫蚀石矿脉，丛林依次尝试西瓜及五十次藤蔓，沙漠先抽 1/1000 沙漠井再抽 1/64 化石，沼泽抽 1/64 化石。藤蔓以 Y=128 调用，生成器循环条件为 Y<128，因此每个丛林源区块抽五十对 X/Z，写入 0 格。化石沿用独立区块随机流及旧版整数溢出、旋转和埋深取样。16 份 26.3 自带模板与官方 1.12.2 的尺寸、坐标和状态一致，回放按旧版 Z、Y、X 次序处理。 [入口字节码](../build/pre118-post-biome/biomes.txt) · [生成器字节码](../build/pre118-post-biome/real-features.txt)

92 次源区块回放以同一份官方雕刻地形、已写入地物、光照判据及源区块顺序开始。逐阶段统计最后写入的坐标和旧版状态，累计按同一源区块合并，后写覆盖先写。主随机流前缀从 `populate` 播种开始，比较每次 `Random.next` 的位宽与返回值。 [逐阶段对照](../build/pre118-post-biome/pipeline-final.log)

| 阶段 | 写入坐标与状态 | 阶段 Random.next | 累计随机前缀 | 累计重合 |
| --- | ---: | ---: | ---: | ---: |
| 山地绿宝石 | 36／36 | 125／125 | 1,206,240／1,206,240 | 305,473／305,473，100% |
| 山地虫蚀石 | 349／349 | 1,344／1,344 | 1,207,584／1,207,584 | 305,777／305,777，100% |
| 丛林西瓜 | 3／3 | 4,257／4,257 | 1,211,841／1,211,841 | 305,779／305,779，100% |
| 丛林藤蔓 | 0／0 | 1,100／1,100 | 1,212,941／1,212,941 | 305,779／305,779，100% |
| 沙漠井 | 174／174 | 28／28 | 1,212,969／1,212,969 | 305,953／305,953，100% |
| 沙漠化石 | 191／191 | 24／24 | 1,212,993／1,212,993 | 306,144／306,144，100% |
| 沼泽化石 | 149／149 | 19／19 | 1,213,012／1,213,012 | 306,293／306,293，100% |

隔离对照补充 16 口成井，写入 1,392／1,392，抽样 48／48。化石另用 289 次区块种子覆盖 32 种旋转和模板组合，写入 18,965／18,965，独立 `Random.next` 前缀 43,335／43,335。 [隔离对照](../build/pre118-post-biome/direct-final.log)

专服存档采用指定方块类型的绝对三维坐标交集／并集。五个固定近域区块的原口径为 **24,184／24,475（98.81%）**，本轮新增结果未触及这五块。加入十个记录在验收报告中的补样，并将新增方块类型纳入基线与候选的同一口径后，整体由 **65,036／68,680（94.69%）** 升至 **65,494／68,541（95.55%）**。 [专服验收](../build/pre118-post-biome/final-acceptance.json)

专服山地虫蚀石 **21／21** 格，丛林 (−4,−81) 的西瓜 **3／3** 格。两口井各匹配 12 格半砖和 5 格水源。两块沙漠化石的骨块分别 **28／28、74／74**，三块沼泽化石分别 **24／24、58／58、43／43**，骨块方向逐格一致。丛林 (−4,−74) 仍有 6 格西瓜差异，候选在这些坐标保存了 4 格橡木叶、1 格丛林原木和 1 格高草。 [专服方块状态](../build/pre118-post-biome/live-states.log)

五组换帧及四组 post118／mc263 近远域回归，每组 **0／98,304**，解压 NBT 逐字节一致。墙侧 (784426,0) 对比旧件 **0／98,304**，Z=0 首高列为 X=12,550,821，Y=68 → 246，固定剖面保留 9 段固体。 [最终专服日志](../build/pre118-post-biome/final-runtime.log) · [补样日志](../build/pre118-post-biome/final-extra.log)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装至 `26.3-A FarLands`，旧件备份后缀为 `.jar.before-pre118-post-biome-2c55a1b`。构建、专服和实装 mod SHA-256 为 `7576cd562eb58baf60158d4db8fdb5687a3bcb8b397e6c62940a82c08e48ba91`。在用 wide + continuity identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打件为 `6c37ece743fbefe5b8d0754334e6feee7db5d6ca84d75671dea5e543eba3a991`，34,225 个 ZIP 项名及解压内容逐项一致。patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-post-biome/build-final.log) · [fork 核验](../build/pre118-post-biome/fork-verification.json) · [安装](../build/pre118-post-biome/install.json)

## pre118 1.12.2 树后装饰

- **closed（FL.01–14）**。起点 `52f8ce7`。探针逐阶段比较未修改的 1.12.2 官方服务端 `aze.b → ank` 与生产回放的写入和随机流。专服对照使用新世界、种子 1729、默认主世界，关闭结构及并行生成。基线的 (0,0)、(3,−2)、(784426,0) 各 98,304 格与树阶段验收件逐格一致。 [本轮清单](TASK.md) · [共享状态](../build/pre118-flora/shared-state.json) · [基线](../build/pre118-flora/baseline.log) · [官方 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar)

740 次独立源区块对照含 36 次官方雕刻地形和 704 次指定群系输入。双方以相同初始地形、同序源区块和相同亮度判据运行。写入以阶段末坐标和旧版方块状态的交集与并集计数，累计时同一坐标以最后一次写入为准。随机数记录 `Random.next` 的位宽和返回值，前缀从填充播种开始。每项只推进一个官方阶段边界。 [逐阶段入口对照](../build/pre118-flora/pipeline-contact.log)

| 阶段 | 写入坐标及状态 | 阶段 Random.next | 累计 Random.next 前缀 | 累计重合 |
| --- | ---: | ---: | ---: | ---: |
| 巨型蘑菇 | 1,536／1,536 | 160／160 | 4,499,544／4,499,544 | 2,526,048／2,526,048，100% |
| 花 | 1,321／1,321 | 1,177,972／1,177,972 | 5,677,516／5,677,516 | 2,527,360／2,527,360，100% |
| 高草／蕨 | 26,771／26,771 | 3,249,836／3,249,836 | 8,927,352／8,927,352 | 2,553,915／2,553,915，100% |
| 枯灌木 | 42／42 | 58,752／58,752 | 8,986,104／8,986,104 | 2,553,957／2,553,957，100% |
| 睡莲 | 152／152 | 8,064／8,064 | 8,994,168／8,994,168 | 2,554,109／2,554,109，100% |
| 小蘑菇 | 346／346 | 178,024／178,024 | 9,172,192／9,172,192 | 2,554,455／2,554,455，100% |
| 甘蔗 | 6／6 | 865,094／865,094 | 10,037,286／10,037,286 | 2,554,458／2,554,458，100% |
| 南瓜 | 4／4 | 11,193／11,193 | 10,048,479／10,048,479 | 2,554,462／2,554,462，100% |
| 仙人掌 | 27／27 | 72,132／72,132 | 10,120,611／10,120,611 | 2,554,489／2,554,489，100% |
| 水泉 | 4／4 | 148,000／148,000 | 10,268,611／10,268,611 | 2,554,493／2,554,493，100% |
| 熔岩泉 | 6／6 | 74,000／74,000 | 10,342,611／10,342,611 | 2,554,499／2,554,499，100% |

补充专服样本 (−42,42) 确认沼泽睡莲 **6** 格，(−117,−99) 确认沙漠仙人掌 **2** 格、枯灌木 **2** 格，(−3,−72) 确认丛林蕨 **31** 格，(−399,−408) 确认红色巨型蘑菇菌盖与菌柄共 **78** 格。平原和向日葵平原另取低噪声坐标共 8 次回放，花写入 36／36 格，高草 621／621 格，累计随机前缀 147,443／147,443。熔岩泉夹具以同一泉口分别对照侧面、上方、下方来水，三个用例逐格匹配。侧面或上方来水使出口变成圆石。 [平原夹具](../build/pre118-flora/plains.log) · [泉口夹具](../build/pre118-flora/spring-contact.log)

五个近域 FULL 样本沿用 (0,0)、(3,−2)、(3,−1)、(−4,−4)、(4,0)。原统计口径从 **24,099／24,698（97.57%）** 升至 **24,184／24,475（98.81%）**。加入本轮新增植物和巨型蘑菇类型后，从 **24,099／24,751（97.37%）** 升至 **24,235／24,537（98.77%）**；水、熔岩已在原口径计入。专服指标按方块类型统计，阶段探针另对比旧版元数据。 [专服验收](../build/pre118-flora/final-acceptance.json)

帧对照 (3,−2)、(4,0)、(784426,0) 各 **0／98,304**。post118 与 mc263 分别对照 (3,−2) 及 (113047773059701272477696,0)，四组各 **0／98,304**。以上七组解压 NBT 逐字节一致。墙侧 256 列顶部高度逐列一致，Z=0 的首高列仍为 X=12,550,821，Y=68 → 246，X=12,550,824 仍有 9 段固体。墙侧区块有 **3／98,304** 格新增装饰写入，(12550820,75,6) 和 (12550821,75,6) 为水泉的出口和源，(12550828,105,0) 为南瓜。 [最终专服日志](../build/pre118-flora/final-runtime.log) · [逐格对照](../build/pre118-flora/final-acceptance.json)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。覆盖安装到 `26.3-A FarLands`。构建、专服运行及安装 mod SHA-256 均为 `02e9385e863cd73775bdda6eb258ad8a06f6120804376be1e4ff715994719970`，旧件备份后缀为 `.jar.before-pre118-flora-52f8ce7`。在用 wide + continuity identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打件 SHA-256 为 `a84e0825e8c5c34c83ca2b91dfe39ab1038d3a608e803d7900cb033cd1b90e7c`，34,225 个 ZIP 项名和解压内容逐项一致。patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-flora/build-contact.log) · [fork 核验](../build/pre118-flora/fork-verification.json) · [安装](../build/pre118-flora/install.json)

本轮另建的 1.12.2 官方世界在这五个样本上的统计类型及坐标集合，与历史官方参照一致。 [官方新世界日志](../build/pre118-flora/official-near/console.log)

## pre118 1.12.2 水底斑块与树木

- **closed（GT.01–07）**。起点 `fa115c7`。官方入口逐阶段写入与底层抽样对照、帧和回归、构建与实装哈希通过。专服采集及官方字节码对照为验收探针。 [本轮清单](TASK.md) · [共享状态](../build/pre118-ground-trees/shared-state.json)

固定种子 1729，默认主世界，关闭结构和并行生成，新世界。基线安装件在 (0,0)、(3,−2)、(784426,0) 各复跑 98,304 格，逐格与上一轮验收件相同。官方参照为 SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`。入口探针以同一地形、光照判断和源区块顺序调用官方 `aze.b` 与 `ank`。580 次源区块回放含 36 次真实雕刻地形和 544 次受控群系输入，逐次比较 `Random.next` 位宽和返回值，覆盖水下、干地、积雪和前一源区块的装饰。 [基线](../build/pre118-ground-trees/baseline.log) · [Mojang 1.12.2 服务端 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar) · [入口对照](../build/pre118-ground-trees/pipeline.log) · [真实地形子集](../build/pre118-ground-trees/pipeline-carved.log)

| 阶段 | 写入坐标状态交集／并集 | 阶段 Random.next | 从填充入口累计 Random.next | 累计坐标状态交集／并集 |
| --- | ---: | ---: | ---: | ---: |
| 水底沙斑 | 9,228／9,228 | 3,396／3,396 | 3,518,303／3,518,303 | 1,852,646／1,852,646，100% |
| 水底黏土斑 | 509／509 | 1,228／1,228 | 3,519,531／3,519,531 | 1,853,155／1,853,155，100% |
| 水底砂砾斑 | 4,554／4,554 | 1,145／1,145 | 3,520,676／3,520,676 | 1,857,188／1,857,188，100% |
| 通用树阶段 | 223,223／223,223 | 128,099／128,099 | 3,648,775／3,648,775 | 2,080,166／2,080,166，100% |

坐标统计以每次源区块回放的阶段末写入状态计数，累计值合并该次回放中各阶段的写入，后写覆盖先写。随机前缀按源区块比较并计入官方播种抽样，生产回放复用两项种子盐。真实雕刻地形子集的沙／黏土／砂砾／树写入分别为 432／0／54／8,300 格，四阶段抽样逐项一致，末尾前缀为 197,526／197,526。三项斑块最初逐一加入时，同一批 117 组隔离输入的累计随机前缀依次为 792／792、1,070／1,070、1,334／1,334，累计写入依次为 10,388／10,388、10,548／10,548、12,061／12,061。 [沙斑](../build/pre118-ground-trees/sand.log) · [黏土](../build/pre118-ground-trees/clay.log) · [砂砾](../build/pre118-ground-trees/gravel.log)

树木覆盖普通及大型橡木、普通及高桦木、松形及常见云杉、巨型针叶林／巨型云杉林、丛林矮树及普通／巨型丛林树、稀树草原金合欢、黑森林深色橡木，以及沼泽橡木。黑森林冠层在矿脉之前回放，其深色橡木、树种回退和巨型蘑菇计入群系前置阶段。该阶段还包括双层植物、巨型针叶林苔石巨砾、冰刺和冰道，整体匹配 38,249／38,249 格及 564,778／564,778 次抽样。矿脉保留邻区块写入供后续地物读取，最终区块仍只接收自身坐标的写入。大型橡木的高度状态作用域为一次固定四源区块回放，完整旧版专服对照包含其自身的区块填充顺序及跨回放状态。

完整专服存档取五个独立区块，对比双方指定方块类型的绝对三维坐标交集／并集。统计集合含原有矿脉、湖泊、地牢相关方块，以及沙、黏土、六种原木及树叶。基线 **18,372／28,408（64.67%）**，候选 **24,099／24,698（97.57%）**。 [新版专服](../build/pre118-ground-trees/release-matrix.log) · [官方专服](../build/pre118-ground-trees/official-near/console.log)

| 绝对区块 | 基线交集／并集 | 候选交集／并集 |
| --- | ---: | ---: |
| (0,0) | 2,369／5,924 | 4,181／4,239 |
| (3,−2) | 3,788／6,128 | 5,166／5,488 |
| (3,−1) | 2,702／6,406 | 4,822／5,032 |
| (−4,−4) | 5,507／5,547 | 5,527／5,527 |
| (4,0) | 4,006／4,403 | 4,403／4,412 |

帧对照为 (3,−2)、(4,0) 与墙侧 (784426,0)，三个区块各 **0／98,304**。post118、mc263 分别对照 (3,−2) 与远域 (113047773059701272477696,0)，四组各 **0／98,304**，七组解压区块 NBT 逐字节相同。墙侧区块与基线逐格及解压 NBT 一致。Z=0 的首高列仍为 X=12,550,821，顶部由 Y=68 升至 246，X=12,550,824 保留 9 段固体。 [专服验收](../build/pre118-ground-trees/runtime-acceptance.json)

26.3 新世界 FULL 存档读回橡木 21、白桦 46、云杉 46、丛林木 26、金合欢 7、深色橡木 117 格原木，均有对应树叶。黑森林补样 (53,−55) 的 117 格深色橡木原木与运行前生产回放计数一致。 [补样日志](../build/pre118-ground-trees/dark-runtime.log) · [方块统计](../build/pre118-ground-trees/verify.log)

JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装至 `26.3-A FarLands`，构建、专服验收和安装件 mod SHA-256 均为 `5c01b73c1054c495ef9316298676e1a183fc357041d515fc202f4fe545afd338`。旧 mod 的备份后缀为 `.jar.before-pre118-ground-trees-fa115c7`。已装 wide + continuity identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打件为 `bc3caf3057da492c0c8a365b8babb3afd07eedc74b4063840d633d34c64f1712`，34,225 个 ZIP 项名和解压内容逐项相同。patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-ground-trees/build.log) · [fork 核验](../build/pre118-ground-trees/fork-verification.json) · [安装](../build/pre118-ground-trees/install.json)

## pre118 1.12.2 装饰链前缀

- **closed（POP.01–05，装饰链前缀）**。起点 `704734b`，种子 1729，默认主世界、新世界，关闭结构和并行生成。官方参照与专服采集均为验收探针。 [本轮清单](TASK.md) · [共享状态](../build/pre118-decoration/shared-state.json)

### 官方执行顺序

依据是 Mojang 1.12.2 server JAR，SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`。服务端字节码的 `aze.b(int,int)` 对应 `ChunkGeneratorOverworld.populate`，`ank` 对应 `BiomeDecorator`，`bae` 与 `bak` 分别对应湖泊与地牢生成器。下列条件以默认主世界设置为准。 [Mojang 服务端 JAR](https://piston-data.mojang.com/v1/objects/886945bfb2b978778c3a0288fd7fab09d315b25f/server.jar) · [填充字节码](../build/pre118-decoration/aze.txt) · [装饰器字节码](../build/pre118-decoration/ank.txt) · [湖泊字节码](../build/pre118-decoration/bae.txt) · [地牢字节码](../build/pre118-decoration/bak.txt)

| 顺序 | 阶段 | 官方入口与条件 |
| ---: | --- | --- |
| 1 | 废弃矿井 → 村庄 → 要塞 → 零散结构 → 海底神殿 → 林地府邸 | `populate`，仅在开启对应结构时。村庄结果可跳过湖泊 |
| 2 | 水湖 | `populate`，沙漠和沙漠丘陵跳过，其他满足条件时抽 1/4 |
| 3 | 熔岩湖 | `populate`，抽 1/8，海平面及以上另抽 1/10 |
| 4 | 地牢 | `populate`，默认八次 |
| 5 | 群系专属前置阶段 | 各 `Biome*.decorate`，见下表 |
| 6 | 地下泥土 → 地下砂砾 → 闪长岩 → 花岗岩 → 安山岩 → 煤 → 铁 → 金 → 红石 → 钻石 → 青金石 → 恶地额外金矿 | `BiomeDecorator.generateOres`；额外金矿由 `BiomeMesa.Decorator.generateOres` 在常规矿脉后接入 |
| 7 | 水底沙斑 | `genDecorations` |
| 8 | 水底黏土斑 | 同上 |
| 9 | 水底砂砾斑 | 同上 |
| 10 | 树木 | 同上，先抽额外树次数，成功的树接续树苗装饰 |
| 11 | 巨型蘑菇 | 同上 |
| 12 | 花 | 同上 |
| 13 | 高草或蕨 | 同上，依群系选择 |
| 14 | 枯灌木 | 同上 |
| 15 | 睡莲 | 同上 |
| 16 | 小蘑菇 | 同上，每轮先棕后红，再独立抽一轮棕和红 |
| 17 | 甘蔗 | 同上，先群系配置的批次，再固定十次 |
| 18 | 南瓜 | 同上，抽 1/32 |
| 19 | 仙人掌 | 同上 |
| 20 | 水泉 | 同上，启用泉时默认五十次 |
| 21 | 熔岩泉 | 同上，启用泉时默认二十次 |
| 22 | 群系专属后置阶段 | 各 `Biome*.decorate`，见下表 |
| 23 | 被动生物生成 | `populate` 调用 `WorldEntitySpawner.performWorldGenSpawning`，群系条目和羊毛颜色使用世界随机流，组大小、位置和朝向使用填充随机流 |
| 24 | 地表结冰 → 雪层 | `populate`，对偏移 (+8,+8) 的 16×16 列，逐列判断降水高度，先冰后雪，无随机抽样 |

| 群系 | 相对于通用装饰器的附加顺序 | 反编译依据 |
| --- | --- | --- |
| 森林、桦木林、繁花森林、黑森林及对应变种 | 前置。黑森林先遍历林冠格点并选择树或巨型蘑菇，再与其他森林一样尝试双层花 | `BiomeForest.decorate/addMushrooms/addDoublePlants`，变种继承 |
| 平原与向日葵平原 | 前置。依据噪声设花草次数，在相应分支尝试双层高草，再处理向日葵 | `BiomePlains.decorate` |
| 针叶林及其变种 | 前置。巨型针叶林及巨型云杉林先生成苔石巨砾，随后尝试大型蕨 | `BiomeTaiga.decorate` |
| 稀树草原及高原 | 前置双层高草；破碎变种直接进入通用装饰器 | `BiomeSavanna.decorate`、`BiomeSavannaMutated.decorate` |
| 冰刺平原 | 前置。三次冰刺，再两次冰道 | `BiomeSnow.decorate` 的冰刺分支 |
| 山地 | 后置。先绿宝石，再七次虫蚀石矿脉 | `BiomeHills.decorate` |
| 沙漠 | 后置。先沙漠井，再化石 | `BiomeDesert.decorate` |
| 沼泽 | 后置化石 | `BiomeSwamp.decorate` |
| 丛林 | 后置。西瓜，再五十次藤蔓 | `BiomeJungle.decorate` |

### 前缀阶段对照

生产路径在 FEATURES 阶段按西北、西、北、本区块的固定顺序重放。读取地形和同次回放的地物，写入目标区块。水湖复现空腔、表土修补与湖体局部冻结，熔岩湖加入边界铺石抽样。地牢生成圆石与苔石房间、带朝向和战利品种子的箱子、对应生物类型的刷怪笼。剩余群系装饰延续上一版矿脉实现的抽样近似。光照判断以回放地形计算阈值，近域的实际存档配对另行核对。

| 补齐阶段 | 直接调用官方地物对照，坐标及状态交集／并集 | 隔离抽样 `Random.next` | 官方主世界入口回放，写入状态和抽样 | 累计覆盖前缀参照 |
| --- | ---: | ---: | ---: | ---: |
| 水湖 | 23,057／23,057 | 7,008／7,008 | 831／831；372／372 | 831／2,550，32.59% |
| 熔岩湖 | 33,716／33,716 | 18,798／18,798 | 1,005／1,005；523／523 | 1,836／2,550，72.00% |
| 地牢 | 5,744／5,744 | 1,478／1,478 | 714／714；1,288／1,288 | 2,550／2,550，100% |

底层抽样对照逐次比较位宽和返回值，并核验下一次 `nextLong()`。直接调用测试包含 112 次水湖、112 次熔岩湖和 64 次地牢，分别成功 80、80 和 16 次。入口测试在七个中心坐标合计回放 28 次源区块，双方使用同一份官方雕刻地形与同一光照输入，探针在群系装饰首次抽样前停止。候选路径单独以实际专服的光照与存档行为复验。矿石基线的五个独立对照各 0／65,536。 [水湖](../build/pre118-decoration/water.log) · [熔岩湖](../build/pre118-decoration/lava.log) · [地牢](../build/pre118-decoration/dungeon.log) · [完整前缀](../build/pre118-decoration/prefix.log) · [矿石基线](../build/pre118-decoration/baseline-oracle.log)

### 完整装饰存档对照

两边使用新世界。按方块类型比较绝对三维坐标的交集／并集，统计矿脉涉及的十二种方块，以及水、熔岩、冰、圆石、苔石、箱子、刷怪笼。同类基础地形方块也纳入统计。三个含新地物的补充样本与两个原有近域样本合计 **54.86% → 67.10%**。 [官方服日志](../build/pre118-decoration/official-near/console.log) · [坐标集合](../build/pre118-decoration/runtime-acceptance.json)

| 绝对区块 | 基线重合率 | 候选重合率 | 地物观察 |
| --- | ---: | ---: | --- |
| (0,0) | 2,369／5,641，42.00% | 2,369／5,641，42.00% | 统计集合与基线一致 |
| (3,−2) | 3,788／5,837，64.90% | 3,788／5,837，64.90% | 统计集合与基线一致 |
| (3,−1) | 2,639／6,335，41.66% | 2,702／6,176，43.75% | 水湖水方块 65／65 |
| (−4,−4) | 3,963／6,510，60.88% | 5,131／5,151，99.61% | 熔岩 8／8，地牢圆石、苔石和刷怪笼 162／162 |
| (4,0) | 3,129／4,637，67.48% | 4,006／4,014，99.80% | 地牢圆石、苔石、箱子和刷怪笼 133／133，两个箱子种子与刷怪笼生物类型匹配 |

- **帧和回归**。pre118 近域 (3,−2) 和带地牢的 (4,0) 分别使用原点 X=0／3，墙侧 (784426,0) 使用 784426／784429。每组 **0／98,304** 格差异。post118 与 mc263 各对照近域 (3,−2) 和远域 (113047773059701272477696,0)，四组均为 **0／98,304**。七组解压区块 NBT 逐字节一致。墙侧区块与基线方块状态一致，Z=0 首高列仍为 X=12,550,821，高度由 Y=68 升至 246，X=12,550,824 保留 9 段固体。 [专服验收](../build/pre118-decoration/runtime-acceptance.json) · [墙体统计](../build/pre118-decoration/wall.json)
- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。已覆盖安装到 `26.3-A FarLands`，旧 mod 备份后缀为 `.jar.before-pre118-decoration-704734b`。构建、专服验收与安装件的 mod SHA-256 均为 `7cc1a352384339f10f1c3a75104d01978ec99cc47757f183cef4abaa2d5d303e`。wide + continuity identity fork 重打件与实装件的 34,225 个 ZIP 项名和解压内容逐项一致。已装 fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打 fork 为 `06d706d568c946e44e4e73676f4317a00d7df0c4ea9de2f6b38a4380f336d179`，patcher-cli 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-decoration/build.log) · [fork 核验](../build/pre118-decoration/fork-verification.json) · [安装](../build/pre118-decoration/install.json)

## pre118 旧版结构与完整存档逐块对齐

- **paused**。边界为关闭结构时的填充阶段回放至逐列冰雪。结构复工时以启用结构的新世界固定种子建立基线，按矿井、村庄、要塞、零散结构、海底神殿和林地府邸的官方顺序核对插入点及村庄对湖泊的影响。逐块存档对齐复工时固定邻区块填充顺序，再测量丛林 (−4,−74) 的 6 格西瓜差异和冻河 (−148,121) 的冰雪差异，并记录地形、树冠、实际光照和流体更新。

## pre118 矿石生成

- **closed（ORE.01–06）**。起点 `8b95572`，工作树起始干净。固定种子 1729，默认主世界、新世界，关闭结构和并行生成。验收条件见 [本轮清单](TASK.md)。官方参照、隔离对照及专服采集均为验收探针。 [共享状态](../build/pre118-ores/shared-state.json) · [基线](../build/pre118-ores/baseline-rerun.log)
- **实现范围**。在 FEATURES 阶段接续基础填充、表层、洞穴和峡谷。采用 1.12.2 主世界默认椭球矿脉，普通矿脉可替换石头和三种未磨制岩石。以世界种子和绝对源区块坐标播种，从西北、西、北及本区块回放，只写入目标区块。大绝对坐标超过旧单精度逐方块分辨范围时，依据源区块相对坐标计算椭球。群系按源区块起点偏移 (+16,+16) 的旧群系选择。

| 生成顺序 | size | 每源区块尝试次数 | 起点 Y（上限不含） | 群系 |
| --- | ---: | ---: | --- | --- |
| 泥土 | 33 | 10 | [0,256) | 全部 |
| 砂砾 | 33 | 8 | [0,256) | 全部 |
| 闪长岩、花岗岩、安山岩（各自） | 33 | 10 | [0,80) | 全部 |
| 煤炭 | 17 | 20 | [0,128) | 全部 |
| 铁 | 9 | 20 | [0,64) | 全部 |
| 金 | 9 | 2 | [0,32) | 全部 |
| 红石 | 8 | 8 | [0,16) | 全部 |
| 钻石 | 8 | 1 | [0,16) | 全部 |
| 青金石 | 7 | 1 | 两次 `nextInt(16)` 之和，0–30，峰值 15 | 全部 |
| 额外金矿 | 9 | 20 | [32,80) | 恶地及其变种（37–39、165–167） |
| 绿宝石 | 1 | 3–8 | [4,32) | 山地及其变种（3、20、34、131、162） |

- **隔离对照**。对同一装饰前缀随机状态运行已核验 Mojang 1.12.2 服务端矿石装饰器，固定四个源区块的回放顺序，比较整个目标区块 Y=0…255。(0,0)、(3,−2)、山地 (−12,12)、恶地 (12,−360)、远域 (784426,0) 各 **0／65,536** 格状态差。山地出现 5 格绿宝石，恶地出现 91 格 Y≥32 的金矿。 [隔离对照](../build/pre118-ores/oracle-ore.log)
- **官方完整装饰对照**。参照使用 Mojang 1.12.2 server JAR（SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`）。参照新世界的出生区块设为 (0,0)，两个指定区块均填充并保存。表中数量为官方 → 候选（差值），重合率按绝对三维坐标的交集／并集计算；两侧都为空以 `—` 表示。泥土与砂砾包含原有表层及完整装饰里的同类方块。 [官方服日志](../build/pre118-ores/official-near/console.log) · [逐坐标集合与统计](../build/pre118-ores/runtime-acceptance.json)

| 方块 | (0,0) 数量 | (0,0) 重合率 | (3,−2) 数量 | (3,−2) 重合率 |
| --- | ---: | ---: | ---: | ---: |
| 煤炭 | 255 → 177（−78） | 110/322，34.16% | 210 → 118（−92） | 100/228，43.86% |
| 铁 | 120 → 167（+47） | 61/226，26.99% | 104 → 122（+18） | 77/149，51.68% |
| 金 | 23 → 8（−15） | 1/30，3.33% | 3 → 3（0） | 3/3，100% |
| 红石 | 42 → 47（+5） | 33/56，58.93% | 13 → 15（+2） | 8/20，40.00% |
| 钻石 | 4 → 4（0） | 4/4，100% | 0 → 0（0） | — |
| 青金石 | 6 → 6（0） | 6/6，100% | 0 → 0（0） | — |
| 绿宝石 | 0 → 0（0） | — | 0 → 0（0） | — |
| 砂砾 | 475 → 253（−222） | 109/619，17.61% | 186 → 100（−86） | 100/186，53.76% |
| 泥土 | 748 → 846（+98） | 743/851，87.31% | 1158 → 1135（−23） | 1105/1188，93.01% |
| 安山岩 | 618 → 962（+344） | 418/1162，35.97% | 1055 → 1042（−13） | 721/1376，52.40% |
| 闪长岩 | 672 → 568（−104） | 381/859，44.35% | 1222 → 1077（−145） | 846/1453，58.22% |
| 花岗岩 | 766 → 847（+81） | 334/1279，26.11% | 994 → 1028（+34） | 817/1205，67.80% |

- **差异原因**。矿石阶段回放湖泊、地牢和森林装饰的固定前置随机抽样，实际成湖、成功地牢和部分生物群系的地表装饰还会按周边状态消耗随机数。旧版绿宝石在常规地表装饰之后使用同一随机流。完整装饰也会写入其他方块，且旧版跨区块写入次序取决于邻区块填充时机。本轮采用固定源顺序来保持帧与生成顺序独立。隔离对照使用相同输入并验证矿脉形状、顺序和替换规则，完整装饰表保留所有实测差异。
- **专服回归**。绝对区块 (3,−2) 以原点 X=0 和 3 生成，(784426,0) 以原点 X=784426 和 784429 生成，帧对照各 **0／98,304**。post118 与 mc263 各比较近域 (3,−2) 和远域 (113047773059701272477696,0)，四组回归各 **0／98,304**。六组解压区块 NBT 逐字节一致。正侧墙体目标与邻区块的固体掩码分别 **0／98,304**，只有石头被替换，分别 3,229 格和 2,144 格。Z=0 首高列 X=12,550,821，高度从 Y=68 升至 246，X=12,550,824 保留 9 段固体。两组墙侧各 176 列保持分层。专服另确认 5 格山地绿宝石和 91 格 Y≥32 的恶地金矿。日志通过 `pre118-ores-v1`、FULL、flush 和正常停服核验。 [专服逐块验收](../build/pre118-ores/runtime-acceptance.json)
- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build frameCoordinateCheck` 通过。mod 已覆盖到 `26.3-A FarLands`，旧件备份后缀 `.jar.before-pre118-ores-8b95572`。构建、专服和安装件 mod SHA-256 均为 `c599123ab2eb9a0f88d4f800c764de666753895228e8a4f8b431d12342b4b401`。同步重打 wide + continuity identity fork，34,225 个 ZIP 项名及解压内容与安装件逐项一致。已装 fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，重打 fork 为 `2e09c95edaf8d208814477f719e02d475d76e24484fcbc768c04fe847733cc38`，patcher-cli 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-ores/build-ore.log) · [fork 核验](../build/pre118-ores/fork-verification.json) · [安装](../build/pre118-ores/install.json)

## pre118 表层与雕刻顺序

- **closed（ORDER.01–05）**。起点 `5d4bee6`，跟踪工作树干净。采用固定种子 1729、默认主世界、新世界、关闭结构与并行生成。验收条件见 [本轮清单](TASK.md)。独立官方对照与专服取证均为验收探针。
- **基线**。复跑已核验的 Mojang 1.12.2 server JAR（SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`）。生产旧顺序下 645 列、165,120 格固体掩码一致，239 列共 300 格状态差异。按官方到基线的方向，269 格石头变砂砾、31 格石头变泥土，分布于 Y=5…58。只使用旧顺序的对照组复现相同差异。 [共享状态](../build/pre118-order/shared-state.json) · [基线](../build/pre118-order/baseline/summary.json)
- **近域**。pre118 先填充地形和铺表层，再雕刻洞穴与峡谷。独立探针用旧版方块 ID 和元数据逐格对照，645 列合计 **0／165,120** 格差异。实装专服以对应的 26.3 方块状态读取 13 个 FULL 区块的同一批列，Y=0…255 仍为 **0／165,120** 格。(0,0) 和 (3,−2) 单独生成，分别为 **0／65,536** 格。三组位置、Y、区块和状态转换的差异分布均为空。 [独立对照](../build/pre118-order/official/summary.json) · [FULL 网格日志](../build/pre118-order/candidate/retry/worlds/near-grid/console.log)
- **远域**。Z=0 的首高列保持在 X=+12,550,821，最高固体 Y 由 68 升至 246，X=+12,550,824 保留 9 段固体。目标区块 (784426,0) 与基线 **0／98,304** 格差异，墙侧 176 列均有多段固体。邻区块 (784426,−2) 的 58 格状态变化在 Y=23…76，256 列最高固体 Y 均一致，墙侧 176 列仍有多段固体。 [目标区块日志](../build/pre118-order/candidate/retry/worlds/wall-pos/console.log) · [邻区块日志](../build/pre118-order/candidate/retry/worlds/wall-active/console.log)
- **帧与回归**。(3,−2) 和 (784426,0) 分别用原点 X 为 0／3 和 784426／784429 的帧生成。候选件通过 `pre118-carvers-v2`、FULL、flush 和正常停服核验。两个帧对照均为 **0／98,304**。post118、mc263 分别比较近域 (3,−2) 和远域 (113047773059701272477696,0)，四组前后版均为 **0／98,304**。以上六组解压 NBT 逐字节一致。 [专服逐块验收](../build/pre118-order/runtime-acceptance.json)
- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build` 和 `frameCoordinateCheck` 通过。mod 已覆盖到 `26.3-A FarLands`，旧件备份后缀为 `.jar.before-pre118-order-5d4bee6`。构建、专服和安装件 SHA-256 均为 `dacd0aa1bf2468477038b43fec2529ae6452d850543a41aabbe833dc20f671a6`。同步重打的 wide + continuity identity fork 与已装件的 34,225 个 ZIP 项名和解压内容逐项相同，专服和启动器使用的已装 fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。重打 fork SHA-256 为 `10b74f47c30b523b3dff6ba66018f2ebdfab125134ce17a22a5d7827e71217f0`，patcher-cli SHA-256 为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-order/build.log) · [fork 核验](../build/pre118-order/fork-verification.json) · [安装](../build/pre118-order/install.json)

## pre118 创建界面与存档验收

- **closed（UI118.01–06）**。起点 `c449647`。创建页选择与保存、无界面及图形客户端创建与重开、两种既有噪声模式回归、cwg 拦截、构建和覆盖安装均通过。种子、坐标及预期见本轮清单。 [验收清单](TASK.md) · [共享状态](../build/pre118-ui/shared-state.json)

- `c449647` 已让创建前校验与存档加载共用的噪声解析接受 `pre118`。同哈希基线在图形客户端已通过选择、保存、进入世界和重新加载。本轮将 1.12.2 主世界基础地形与表层的说明移入噪声工具提示，红字只提示 `cwg` 无法用于创建世界。已有 `noise=pre118` 的存档可直接打开，已补入中英配置文档。 [基线客户端](../build/pre118-ui/gui/instance-base-2/console.log)

- 本地专服脚本和图形客户端 Mixin 为隔离诊断探针，位于忽略目录 `build/pre118-ui`。固定样本的 `WORLD_SURFACE` 高度按最高非空气方块 Y 统计，种子 1729，结构和并行生成关闭。专服以 `mode=vanilla` 取零帧区块 (3,−2)，图形客户端沿用 `mode=aligned`，截图记录实际出生点。

- **无界面**。用实际草稿写入路径生成 `noise=pre118`、`noise=mc263` 和 `noise=post118` 三份配置。每个模式新建和重开均出现对应 `world-noise-v1`，区块为 FULL，完成 flush 和正常停服。前后配置字节相同，各 **0/98,304** 格方块状态差异。三个新世界与基线各 **0/98,304** 格差异，首次生成区块的解压 NBT 逐字节一致，地表 Y 范围依次是 69–79、62–62、62–62。已有 `noise=pre118` 的旧试验存档副本直接打开，保留 (51,100,−27) 的钻石块，区块方块状态与原存档一致。专服仍以 `POLICY VIOLATION` 拒绝 `noise=cwg`。 [基线](../build/pre118-ui/headless-baseline.log) · [专服验收](../build/pre118-ui/headless-candidate.log) · [cwg 拒绝日志](../build/pre118-ui/headless/candidate/reject-cwg/console.log)

- **图形客户端**。26.3 Fabric 客户端探针点击创建页噪声控件，确认运行新提示。选 `cwg` 后出现拦截提示且未写入配置，返回同一草稿后可切换到 `pre118` 并创建。进入世界后调用实际 F3 键处理器，截图在 (104,76,7) 显示地形、种子 1729 和 `minecraft:full` 区块。三个模式均保存退出并从游戏加载流程重开，`noise` 与选择一致，重开前后配置字节一致。图形探针使用隔离实例和英文 UI，启动器实例的手动复核步骤见清单。 [客户端日志](../build/pre118-ui/gui/instance-candidate/console.log) · [F3 截图](../build/pre118-ui/gui/instance-candidate/screenshots/2026-12-14_12.26.07.png)

- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build` 及 `frameCoordinateCheck` 通过。重打 wide + continuity identity fork，34,225 个 ZIP 项名和解压内容与基线一致。已覆盖安装到 `26.3-A FarLands`，两件旧 JAR 备份后缀为 `.jar.before-pre118-ui-c449647`。构建、专服与客户端实测、安装件的 mod SHA-256 为 `b89a0c082fb57b5310281b0a70343817688506ef4abfd655bc21076326e80fad`，identity fork 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。patcher-cli 构建件为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/pre118-ui/build.log) · [fork 校验](../build/pre118-ui/fork-verification.log) · [安装](../build/pre118-ui/install.log)

## pre118 主世界生成接入

- **closed（P118.01–07）**。从 `df923b5` 接入已验证的 1.12.2 地形和表层。固定种子 1729，默认主世界，关闭结构与并行生成，视距和模拟距离均为 4。各生成对照使用独立新世界，核对运行 JAR、`world-noise-v1`、`testgen-grid-v4`、pre118 后端标记、FULL、flush 和正常停服。保存检验单独使用同一世界重启。本轮专服取证脚本和运行日志为本地诊断探针，位于忽略目录。 [验收清单](TASK.md) · [共享状态](../build/pre118-integration/shared-state.json) · [官方基线](../build/pre118-integration/baseline/summary.json)

- **接入路径**。1.12.2 采样器移入 `worldgen/pre118`，独立参照探针复用同一实现。游戏在 `Pre118ChunkStatusMixin` 填写主世界群系，在 `NoiseBasedChunkGeneratorWideOriginMixin` 的地形任务入口将绝对区块交给 `Pre118TerrainProvider`。旧八度插值以绝对区块采样，沿用局部段内索引写入方块。后端填写生成期高度图，原有状态任务填写存档高度图。`cwg` 仍以 `POLICY VIOLATION` 拒绝加载。 [旧版对照复跑](../build/pre118-integration/probe-rerun.log) · [cwg 专服](../build/pre118-integration/worlds/reject-cwg/console.log)

- **近域**。(0,0)、(3,−2) 各 256 列，(−1,0) 另取 133 列。最高固体 Y、固体掩码和表层使用的旧群系 ID 各 **645/645** 列一致，转换后的方块类型 **0/165,120** 格差异，最高固体 Y 为 62–79。存档的 42 个群系采样点全部与对应旧列映射一致。将现代 4 格存储单元展开至全部 645 列后，有 **627/645** 列与各自旧列映射一致。 [近域对照](../build/pre118-integration/near-acceptance.json)

- **远域**。两个目标 X 所在区块为 (784426,0) 和 (−784427,0)。表格高度均为最高固体 Y，内外按 Z=0 首高列的 X 分界，列数覆盖区块内全部 Z。正负两侧首高列分别有 9、10 段断续固体，首两段同为 Y=0–14、32–45，最高一段均为 231–246。正负区块分别有 4,605、3,324 格水及 761、748 格基岩。 [区块和逐列统计](../build/pre118-integration/wall-acceptance.json)

| 目标 X | Z=0 首高列 X | 相邻列高度 | 内侧列数、最小／中位／最大 Y | 外侧列数、最小／中位／最大 Y |
| ---: | ---: | ---: | --- | --- |
| +12,550,824 | +12,550,821 | 68 → 246（+178） | 80 列，68／68／69 | 176 列，213／255／255 |
| −12,550,824 | −12,550,825 | 70 → 246（+176） | 128 列，70／70／71 | 128 列，213／255／255 |

- **帧不变性**。绝对区块 (784426,0) 用原点 (784426,0,0) 与 (784429,0,0) 分别生成。局部区块 X 为 0 和 −3。Y=−64…319 共 **0/98,304** 格方块状态差异，存档群系及四张高度图完全一致。方块状态 SHA-256 为 `d63b3a6163ebfeaa8674e9ebf763b6588f419382818108486895f303ad83b1db`。 [完整验收](../build/pre118-integration/acceptance.json)

- **存档**。在 (51,100,−27) 放置钻石块并 flush、停服。重启同一世界，服务端命令通过 `execute if block`，持久 FULL 区块前后 **0/98,304** 格差异。 [放置日志](../build/pre118-integration/worlds/save-reload/initial.log) · [重启日志](../build/pre118-integration/worlds/save-reload/console.log) · [存档对照](../build/pre118-integration/persistence.json)

- **旧模式回归**。mc263 与 post118 分别比较零帧 (3,−2) 和以 `113047773059701272477699` 为帧原点 X 的绝对区块 (113047773059701272477696,0)。与前版相同设置的四个样本各 **0/98,304** 格差异，四份解压区块 NBT 逐字节一致。 [回归数据](../build/pre118-integration/acceptance.json)

- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build` 和 `frameCoordinateCheck` 通过。重打 wide + continuity identity fork，34,225 个 ZIP 项名及解压内容与旧安装件一致。覆盖安装至 `26.3-A FarLands` 并核对构建、专服验收和安装件。mod SHA-256 `c5bea1492c7262f322bf363e29bfd56709ba7454fb10116170f1a423249e1396`，identity fork `374a03bd5876907d07ce5ed3c9a9d17233af02b362b0b0ea174e61711cebacd5`，patcher-cli `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。两件旧 JAR 备份后缀 `.jar.before-pre118-df923b5`。 [构建](../build/pre118-integration/build.log) · [fork 校验](../build/pre118-integration/fork-verification.log) · [安装](../build/pre118-integration/install.log)

- **当前范围**。噪声型主世界新区块的 Y=0…255。旧群系中已退役的变种映射至现代群系；洞穴、峡谷、地物和结构暂缺。GenLayer 与表层沿用旧版 32 位水平坐标语义，极远处密度晶格输入限于 ±2⁴⁸（约 ±2⁵⁰ 方块）以保持外推有限。

## pre118 1.12.2 默认主世界独立探针

- **closed（R112.01–05，独立探针）**。从 `cd700e4` 上未提交的 `Release112*` 和参照适配器继续。验收条件为 JDK 21 干净构建、固定三区各 ≥571 列、原版折叠组逐列一致及独立复跑一致。种子 1729，默认主世界，各进程新建内存生成器。X 取三个中心各 ±64 格，Z=−32、0、16、64、256。对照阶段为基础填充和群系表层，Y=0…255。固体按 1.12.2 `Material.isSolid()` 判定。 [共享状态](../build/pre118-spike/release112/shared-state.txt) · [复跑入口](../tools/pre118-spike/README.md#1122-默认主世界探针)
- R112.01–02 从本地缓存读取官方 1.12.2 server JAR。SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f` 与缓存的 Mojang 版本元数据一致，SHA-256 `fe1f9274e6dad9191bf6e6e8e36ee6ebc737f373603df0946aafcded0d53167e`。MCP stable 39 本地反编译用于检查入口；参照直接调用未改字节码的 `aze`，按原版区块随机种子执行表层阶段。先运行参照，核对 `1.12.2-server-terrain-v1`、取样清单和基线统计，再运行独立 `pre118-1122-terrain-v1`。探针阶段范围止于表层，含海水和基岩。 [原版基线统计](../build/pre118-spike/release112/final-a/baseline.json)
- R112.03 保留已有密度与群系实现，按原版补齐二维深度噪声首角点的 X/Z 梯度调用。修正前后两组探针方块输出逐字节一致。新增离线验收入口，读取完整列、校验坐标与版本标记，统计列高差、掩码差异的列分布与 Y 分布、方块状态转换。补查种子 1729 的 1,000 个固定伪随机点（Python `Random(1729)`，X/Z 独立取 −50,000…50,000），覆盖 45 个表层群系 ID，两个阶段和群系 ID 全部一致。Beta 的 `classic`、`folded` 扫描与上轮历史输出逐行一致。 [补充对照](../build/pre118-spike/release112/audit) · [Beta 回归](../build/pre118-spike/release112/beta-classic.csv)

### R112.04 · 逐列验收

开启原版折叠时，每窗 **645/645** 列的最高固体 Y、完整固体掩码和群系 ID 均一致，三个窗口合计 **1,935/1,935**。基础填充及表层分别逐格比较 **495,360** 个方块状态，差异为 **0**。最终两次独立构建和运行的参照、两组探针、逐列差异文件及统计均逐字节一致。官方原始列数据 SHA-256 `7f3545e1ee081778f1154c3fb0edb6c2a522393345d5445a301436f527a8ff2a`。 [首次验收](../build/pre118-spike/release112/final-a/summary.json) · [独立复跑](../build/pre118-spike/release112/final-b/summary.json)

仅关闭八度 X/Z 折叠后，表层对照如下。ΔY 为探针减官方，区间及中位数只统计有差异的列。每窗 165,120 格。两轮的群系 ID 全部一致。

| X 中心 | 原版最高固体 Y | 高度／掩码一致列 | ΔY 负／零／正 | 正 ΔY 范围／中位数 | 固体掩码差异格 | 方块状态差异格 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| −12,550,824 | 60–82 | 325/645（50.39%） | 0／325／320 | +133…+194／+183 | 38,015 | 38,820 |
| 0 | 59–93 | 645/645（100%） | 0／645／0 | — | 0 | 0 |
| +12,550,824 | 51–79 | 305/645（47.29%） | 0／305／340 | +167…+204／+182 | 42,512 | 43,721 |

- 基础阶段标记差异的列与表层相同。负、正窗口分别有 38,199、42,967 格基础掩码差异；同阶段的方块状态差异格数与其相同。表层新增主要差异为官方空气变为草、泥土等表层方块。表层最大单列掩码差异分别为 181、176 格。
- 从近域朝外读这五条 Z 剖面，负侧每条有 64 个差异列，自 X=−12,550,825 起；正侧每条有 68 个，自 X=+12,550,821 起。Z=0 两侧首个差异列分别由 70、68 升到 246。该结果对应本轮坐标、种子和关闭折叠的诊断条件。 [逐列诊断](../build/pre118-spike/release112/final-a/unfolded-differences.csv)

### R112.05 · 与 Beta 1.7.3 的口径差异

| 项目 | Beta 1.7.3 | 1.12.2 默认主世界 |
| --- | --- | --- |
| 高度和格点 | Y=0…127，5×17×5 密度格点 | Y=0…255，5×33×5 密度格点，两版均按 4×8×4 插值 |
| 梯度与坐标 | 旧 Improved 分支梯度；经典组保留 int 窄化及负侧减一 | Improved 梯度表；原版在各八度的区块采样起点对 X/Z 整数部分作有符号模 2²⁴，再加局部步进 |
| 噪声与初始化 | 两组 16 八度限制场和 8 八度选择场，另有两组 4 八度表层场、10 八度尺度场、16 八度深度场 | 限制、选择和深度的八度数相同，使用一组 4 八度 Simplex 表层场。10 八度尺度和 8 八度森林场保留初始化顺序，基础密度未采样这两组场 |
| 垂直形态 | 温湿度与尺度噪声调节起伏，上一刀探针固定 0.8／0.4 | GenLayer 和 5×5 群系邻域加权得到高度与起伏尺度，叠加深度噪声。高于中心群系的样本权重减半 |
| 海面、表层和基岩 | 官方海平面参数 64，原版有沙／砾石表层噪声和 Y=0…4 随机基岩。上一刀只验收正密度掩码 | 海平面参数 63，基础水最高 Y=62。按 Voronoi 表层群系、Simplex 厚度和区块随机序列替换表层，并生成 Y=0…4 随机基岩 |

后续接入点是绝对区块起点的 4 格密度晶格及 16 格表层网格，写入使用局部帧。应在滑动原点两侧复验同一绝对列，并保留分阶段对照，以区分基础密度和表层偏差。本轮提交独立探针和本账本。

## pre118 经典边境之地独立探针

- **closed（PRE118.01–05，独立探针）**。起点 `97d2a6f`，开工时跟踪工作树干净。验收要求是以旧版独立参考核对噪声及地表、区分首个饱和格点与首个可见高列，复跑得到相同输出。固定种子 1729、Beta 主世界基础密度、温度 0.8、湿度 0.4，无存档，每次新建内存生成器。方块列统计最高正密度 Y，发生在表层、洞穴、结构和液体处理之前。两轮只切换 X/Z 折叠。探针属于实验工具，本轮提交范围为探针与本账本。 [运行入口](../tools/pre118-spike/README.md) · [共享状态](../build/pre118-spike/reference/shared-state.txt)

### PRE118.01 · 参考盘点

本地版本目录为 `D:\Minecraft\.minecraft\versions\`。在该目录、Launcher 库、用户默认游戏目录、工作树及检查过的历史工程里，优先使用经 Mojang 清单核验的旧客户端 JAR。Java 源码来自本轮在忽略目录内的字节码检查及反编译，已找到的 26.2 源码树不作旧版参考。

| 版本 | 路径和可用性 | 旧噪声及地形入口 |
| --- | --- | --- |
| b1.7.3 | 本地 `b1.7.3-边境之地/b1.7.3-边境之地.jar`，SHA-1 `43db9b498cb67058d2e12d394e6507722e71bb45`，原始噪声与地形均可运行 | `uf` 八度、`am` Improved、`ug/cc` 气候 Simplex、`yf` 主世界 |
| 1.12.2 | 本地 `1.12.2-Forge_14.23.5.2860/1.12.2-Forge_14.23.5.2860.jar`，SHA-1 `0f275bc1547d01fa5f56ba34bdc87d981ee12daf`，文件与官方客户端一致，基础地表可运行 | `bcp` 八度、`bco` Improved、`bcq/bct` 地表 Simplex、`aze` 主世界 |
| 1.16.5 | 本地 `1.16.5/1.16.5.jar`，SHA-1 `37fd3c903861eeff3bc24b71eed48f828b5269c8`，Fabric/Forge 版本目录下的同版基本 JAR 也与之相同。另有 MCP config 和 SRG JAR | `cub` Perlin、`ctz` Improved、`cud` Simplex、`cho` 主世界，基础地表可运行 |
| 1.17.1 | 本地旧安装中未找到。下载的官方 JAR 与映射在 `build/pre118-spike/reference/`。JAR SHA-1 `8d9b65467c7913fcf6f5b2e729d44a1e00fde150` | `ddx` Perlin、`ddu` Improved、`ddz` Simplex、`ddt` 混合、`cpu` 主世界。字节码确认 `ddt` 调用坐标折叠，未做列高对照 |

[Mojang 版本清单](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) · [1.16.5 映射](https://piston-data.mojang.com/v1/objects/374c6b789574afbdc901371207155661e0509e17/client.txt) · [1.17.1 映射](https://piston-data.mojang.com/v1/objects/e4d540e0cba05a6097e885dffdf363e621f87d3f/client.txt)

### PRE118.02–03 · 基线、起点与形态

先执行 `folded`，再执行 `classic`。种子、气候、梯度、排列、八度、4×8×4 密度插值和取样点相同。X=−64…64、步长 8 的 17 列，两组都是 Y=63–70，中位数 66。折叠组全部 575 行未出现 X 格点饱和，四条逐块剖面也没有相邻列跃升 ≥16 格或内部孔洞。经典组两套 16 八度限制噪声在正 X **12,550,824** 的 4 格晶格首次饱和。前一格点为 X=12,550,820，饱和值进入前一个插值单元，四条剖面的首个相邻跃升都在 **X=12,550,821**。这里的可见跃升是本轮固定气候与窗口内的观测。 [社区起点记录](https://minecraft.wiki/w/Far_lands) · [折叠基线](../build/pre118-spike/final/folded.csv) · [经典扫描](../build/pre118-spike/final/classic.csv)

| Z | X=12,550,820 | 首个跃升 X=12,550,821 | X=12,550,824 |
| ---: | ---: | ---: | ---: |
| 0 | 63 | 104（+41） | 104 |
| 16 | 63 | 127（+64） | 127 |
| 64 | 67 | 127（+60） | 127 |
| 256 | 69 | 112（+43） | 112 |

| 经典扫描，Z=0 | 负偏移最小／中位／最大 Y（10 列） | 从零偏移起最小／中位／最大 Y（11 列） |
| --- | ---: | ---: |
| ±1,000,000，步长 100,000 | 66 / 74 / 105 | 92 / 104 / 105 |
| ±100,000，步长 10,000 | 55 / 66 / 98 | 92 / 104 / 105 |

在中心及其以东 64 格，四条剖面共 260 列，经典组每列有内部空段，最高 Y 范围 88–127，中位数 105。Z=0 的首高列固体区间为 0–14、32–45、58–76、87–104，合计 66 个固体格及 39 个内部空格。Z=16 的首高列达到 Y=127。高差和分层空段共同显示墙面。两个离散窗口内的右侧样本也全部有内部空段。

### PRE118.04 · 同坐标参考

Beta 官方 JAR 的旧八度数组 **21,168 个 double 逐位相同**。把相同气候常量交给官方 `yf`，**571 个独立坐标的 73,088 个固体格判定全部一致**。1.12.2 的口径为默认主世界 `ChunkPrimer` 最高石头 Y。1.16.5 为默认主世界 `OCEAN_FLOOR_WG` 基础高度减一。两版保留原始生物群系参数和坐标折叠，各测 571 列。两版参考在四条墙位剖面都未出现 ≥16 格相邻跃升。探针在中心及以东 64 格比两个发行版高 12–76 格，中位差均为 +39。这个差值同时包含版本地形、群系与折叠差异，折叠的单变量证据来自 PRE118.02–03。 [Beta 验证](../build/pre118-spike/final/reference/b1.7.3.log) · [571 列对照 CSV](../build/pre118-spike/final/reference/comparison.csv)

| X，Z=0 | 经典最高 Y | 1.12.2 | 1.16.5 | 经典减两版 |
| ---: | ---: | ---: | ---: | ---: |
| 0 | 63 | 62 | 62 | +1 |
| 11,550,824 | 75 | 32 | 32 | +43 |
| 12,450,824 | 98 | 82 | 82 | +16 |
| 12,550,820 | 63 | 68 | 68 | −5 |
| 12,550,821 | 104 | 68 | 68 | +36 |
| 12,550,824 | 104 | 68 | 68 | +36 |
| 12,650,824 | 92 | 71 | 71 | +21 |
| 13,550,824 | 105 | 72 | 72 | +33 |

### PRE118.05 · 复跑与接入建议

JDK 21 干净目录 `javac -Xlint:all` 构建通过。两组扫描逐字节复现，经典 CSV SHA-256 为 `deab133342f3e92615f9798135074f7855ab4b42b334d20c8716f077bab60ec3`，对照 CSV SHA-256 为 `5d3ebe89d5be8d6963c6f708cbb2e70b20302e5b6fa3856962e90f3f187d9d7f`。参考适配器复用原 JAR 类，1.12.2 与 1.16.5 临时副本只移除两个签名条目，剩余 ZIP 项解压内容逐项相同。Long 最小 X 与最大 Z 的点查通过。 [探针复跑](../tools/pre118-spike/README.md) · [边界输入](../build/pre118-spike/final/long-edge.csv)

下一轮建议先选定 Beta 1.7.3 与 1.12/1.16 风格的支持口径。若按 Beta 接入，用探针对齐绝对 4×8×4 密度格点，再验证 X/Z 正负边、角、跨区块与跨滑动原点的同坐标列掩码。之后再增加世界生成端的表层与群系行为。

## post118 绝对坐标采样

- **closed（ABS.01–06）**。起点 `f22466a`，开工时跟踪工作树干净。种子 1729、普通主世界、关闭结构及并行生成，testgen 视距和模拟距离均为 4。各试次使用独立新世界，核对 JAR 指纹、`world-noise-v1`、testgen 的 `testgen-grid-v4` 或实机的 `tp68-v1`、落盘 FULL、flush 和正常停服。定义及完成状态见 [TASK.md](TASK.md)。[共享状态](../build/post118-absolute/shared-state.json)
- **投影与帧验收**。生成上下文用绝对区块起点及与之对应的局部起点恢复精确绝对采样坐标，再一次转换为最近的 double，中点取偶数尾位。方块沿原有局部 ChunkAccess 路径写入。Java 直接取样对照覆盖 X、Z、ShiftB 三组帧，共 1,260 次与 BigDecimal 转换逐位相同。目标区块 `(113047773059701272477696,0)` 以 X=目标起点 section 与 X=目标 section+3 生成，局部 X 分别为 0 和 −48。旧件差 49,602／98,304 格，新件差 **0／98,304**。共用方块指纹 `e66ff0778d79ad180c6e3d9eb4f7c115a86d483544eab94f21a7658d465c0f6b`。[专服逐格对照](../build/post118-absolute/dedicated-acceptance.json) · [取整位模式](../build/post118-absolute/rounding.log)
- **testgen 与实机**。26.3 图形客户端用正常精确传送命令将玩家送到 X=`1808764368955220359643184.5`、Z=0.5，落点所在 section 成为帧原点 `(113047773059701272477699,0,0)`。隔离实例的临时取证探针读取已加载 FULL，并刷新保存。同一绝对目标区块的 256 列最高非空气 Y 与原点设为目标区块起点的 testgen 全部相同。Z=0 从 M 起为 62、62、62、64，随后 12 列均 253。此跨运行路径样本另有 21 格地下方块状态不同，涉及岩石、矿石和水，列高仍逐列一致。[客户端日志](../build/post118-absolute/gui/instance-1/console.log) · [实机落盘对照](../build/post118-absolute/live-acceptance.json)
- **k0 形态与取舍**。k0 区块 256 列最高 Y 范围为 253–255，Z=0 首列 Y=253。k0−1 的 256 列均为 Y=62。墙在目标区块 16 条 Z 剖面中均从局部 X=4 进入高地，前后相邻列升高 189–192 格。Z=0 的首高列 X=`1808764368955220359643140`，比已记录的 26.2 逐块 epoch 参照 `1808764368955220359643152` 早 12 格。以两桶中点 M=`1808764368955220359643136` 为界，M 取偶数尾位的 k0−1（`0x44f7f05501b506d4`），M+4 对应最近的 k0（`0x44f7f05501b506d5`）。按统一的最近 double 投影固定墙位，以此保持帧不变性。 [墙位参照条件](#onset04--墙位与第一处分歧) · [逐列结果](../build/post118-absolute/dedicated-acceptance.json)
- **回归**。零帧 (3,-2) 的 post118 和 mc263 均与历史解压 NBT 逐字节一致，均为 30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。mc263 的近域、远域墙位区块和 k0 的前后版本对照，各为 0／98,304 格差异，三组解压 NBT 均一致。 [回归证据](../build/post118-absolute/dedicated-acceptance.json)
- **构建与覆盖安装**。JDK 25 离线 `:mod:build :patcher-cli:build` 含 `frameCoordinateCheck` 通过。重打 wide + continuity identity fork，34,225 个 ZIP 项名和解压内容与旧安装件一致。已覆盖 `26.3-A FarLands`，两件旧 JAR 备份后缀为 `.jar.before-post118-absolute-f22466a`。构建、测试和安装的 mod SHA-256 为 `252ddbee4873b011826d31fec1afa40e13cd68735ce060922484934b37e501d9`，identity fork 为 `5666162e0a133838c66dc41bee1a02603720dafcfddfb266026c6d67a25ee05a`。patcher-cli 构建件为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。[构建](../build/post118-absolute/build.log) · [fork 校验](../build/post118-absolute/fork-verification.log) · [安装](../build/post118-absolute/install.log)

## 创建世界噪声选择与 k0 墙位

- **closed（NOISE.01–04）**。起点 `987a404`。沿用 ONSET 的 26.2 参照、种子 1729、普通主世界、关闭结构及并行生成、视距和模拟距离 4。每个地形样本来自独立新世界。核对 `world-noise-v1`、`testgen-grid-v4`、`save-all flush`、正常停服和落盘 FULL。旧首高列为 `1808764368955220359643140`，比参照早 12 格。只改配置接入、保留原舍入的对照组仍早 12 格。之后只修改 mc262 投影的原点与局部偏移舍入次序。 [共享状态](../build/noise-world/shared-state.txt) · [基线](../build/noise-world/baseline.json) · [配置接入对照](../build/noise-world/config/acceptance.json)

- **创建及重载**。在 Windows 的 26.3 Fabric 图形客户端，用仅装入隔离实例的探针从创建世界屏幕驱动控件。实测 `pre118`、`cwg` 及缺少两项官方 JVM 旗标的 `mc263_debug` 均在创建前提示，返回后保留草稿。选择 `post118` 后落盘 `noise=post118`，重开同一存档仍启用双 mc262。同一 JVM 新建后续世界落盘 `noise=mc263`，恢复双 mc263。专服加官方两旗标，`mode=vanilla`、`noise=mc263_debug` 在合法区块 (1874980,0) 保存为 FULL，256 列最高非空气均为 −55。 [图形客户端日志](../build/noise-world/gui/instance-5/console.log) · [官方模式专服](../build/noise-world/final/official-debug/console.log)

- **墙位与近域**。Z=0，以目标区块起点为原点，M=`1808764368955220359643136` 的 16 列最高 Y 均为 62，M+16 为首个 Y>200 的列，坐标 **`1808764368955220359643152`**，Y=253，与 26.2 参照偏移 **0 方块**。另取 M+16 所在区块而保持 M 原点，Z=0 的 16 列仍为 Y=62。k0 桶中心最高 Y 为 253–255。按相同 double 投影输入的独立取证探针，单八度与混合密度 15/15 行逐位一致。近域 (3,-2) 的缺省 mc263 与 post118 两组均用零帧，与基线解压 NBT **30,472 字节逐字节一致**，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。 [逐列及指纹](../build/noise-world/final/acceptance.json) · [位模式探针](../build/noise-world/bits/bits.json)

- **构建和安装**。JDK 25 离线 `:mod:build :patcher-cli:build` 含 `frameCoordinateCheck` 通过。wide + continuity identity fork 与旧安装件的 34,225 个 ZIP 项名一致，解压内容仅 `GradientNoise.class` 变化。已覆盖 `26.3-A FarLands`，旧件备份后缀 `.jar.before-world-noise-987a404`。构建、实测与安装的 mod SHA-256 为 `792d596c8ad0393bd3d8a9a2e426ec02ef9ef5fb0cba4d873f04666393d1e130`，identity fork 为 `fa75ac30f07954fc5578dba69081432fd51dbe09113a0720c49465d7a00316fd`。patcher-cli 构建件为 `df01c8ba79d1ee16b616b61dcc354031855db156eb92c14637ee49f1535ed740`。 [构建](../build/noise-world/build-final.log) · [fork 校验](../build/noise-world/fork-verification.log) · [安装](../build/noise-world/install.log)

## ONSET · 26.2 边境之地起点

- **closed（ONSET.01–05）**。起点 `2d10cce`，跟踪工作树干净。固定种子 1729、普通主世界、Z=0、结构关闭、视距和模拟距离 4、串行，各坐标独立新世界。参照为命名 26.2 jar，以 G1 1.0.3 补丁器启用 wide、continuity、epoch，搭配对应 mod 的 `testgen`。本构建为 26.3 identity fork，`mode=vanilla`、`terrain.mode=vanilla`、`terrain.cacheKeys=vanilla`、`noise.sampling=mc262`、`noise.fold=mc262`。日志核对版本、原点、`testgen-grid-v4`、`blended-noise-sampling-v1`、`save-all flush` 和正常停服。回读目标 FULL，DataVersion 为 4903／5023。启动首试的 profile 库列表漏了以 Maven 坐标记录的 Fabric Loader，补齐后以新目录重跑。JDK 25 离线 `:mod:build :patcher-cli:build` 含 `frameCoordinateCheck` 通过。[共享状态与哈希](../build/onset-262/shared-state.txt) · [参照打补丁](../build/onset-262/reference-patch.log) · [构建](../build/onset-262/build.log)

### ONSET.01–03 · 基线与两条扫描曲线

各端 17 个列样本。直接解码落盘方块，沿 Y=319…−64 向下，最高非空气方块包含液体。主扫描按绝对坐标 X 取列，26.2 epoch 与现构建帧原点均取目标区块起点。跃升判据为从 Y≤200 进入 Y>200。两条曲线按相邻已测样点计算均无 ΔY>200 的正向跳变。[逐点曲线与存档指纹](../build/onset-262/curves.json) · [重跑脚本](../tools/scan-farlands-onset.py)

| X（Z=0） | 26.2 参照最高 Y | 26.3 mc262 最高 Y |
| --- | ---: | ---: |
| 0 | 62 | 62 |
| 10^18 | 62 | 63 |
| 10^19 | 62 | 136 |
| 10^20 | 62 | 62 |
| 10^21 | 62 | 62 |
| 10^22 | 62 | 55 |
| 10^23 | 62 | 62 |
| 10^24 | 62 | 55 |
| 1.3、1.5、1.7、1.805 × 10^24 | 62 | 62 |
| k0−2，1808764368955219956979456 | 62 | 62 |
| k0−1，1808764368955220225425408 | 62 | 62 |
| k0，1808764368955220493860864 | 253 | 253 |
| k0+1，1808764368955220762296320 | 253 | 253 |
| 2^81，2417851639229258349412352 | 253 | 253 |

两端首个采到的 Y>200 均为 **k0**，区间同为 **(1808764368955220225425408, 1808764368955220493860864]**。相邻桶中心差 2^28 方块，首高桶相差 **0 ULP**，各升 191 格。较早的量级采样为离散点，两点之间的其他地表峰值未穷举。

### ONSET.04 · 墙位与第一处分歧

令 M 为两桶中点 **1808764368955220359643136**。以 M 所在区块生成，现构建 Z=0 的前五列（M 至 M+4）为 62、62、62、64、253，参照整条 16 列均为 62。现构建首个高列为 **1808764368955220359643140**。以紧邻的下一节为目标并以其起点为 epoch，参照首个高列为 **1808764368955220359643152**。按逐区块设置原点的本轮条件，现构建的可见墙早 **12 方块**。只将参照 epoch 从 M 改为 M+16，局部目标从区块 0 改为 −1 以保持同一绝对列，参照该列由 62 升到 253。现构建重复对照的解压 NBT SHA-256 一致。这一列的参照读数依赖 epoch。[逐列数据与移 epoch 对照](../build/onset-262/wall-comparison.json)

主混合密度在墙位首个把 X 分到不同桶的格点为 **(M+4, −64, 0)**。G1 `FarProjection.unwrapX` 先将 epoch 转为 double 再加局部 X。M 舍入到偶数尾位的 k0−1，再加 4 仍为该桶。现构建 `FarProjection.samplerX` 先以精确坐标相加，M+4 随后舍入到 k0。按主噪声的 `minecraft:terrain` 随机源，对 26.2 原始 jar 仅注入 X/Z double 输入，对现构建调用兼容采样的 double 路径。在相同投影输入下，3 桶 × 5 个 Y 的最高频 min-limit 八度与主混合密度在缩窄前均 **15/15 逐位一致**。表中取各路径在分歧格点投影后的输入。现构建运行日志的首个兼容混合值与表一致，入缓冲时限制为 `-0x1.0p120`（float `0xfb800000`）。[双端取样与原始位](../build/onset-262/bits/bits.json) · [现构建墙位运行日志](../build/onset-262/wall/26.3/1808764368955220359643140/console.log)

| 格点 (M+4, −64, 0) | 26.2 参照，epoch=M | 26.3 mc262，帧原点=M |
| --- | --- | --- |
| 投影 X | `0x44f7f05501b506d4` | `0x44f7f05501b506d5` |
| X × 171.103 | `0x4570000000000000` | `0x4570000000000001` |
| 折叠后 X | `0x0000000000000000` | `0x4230000000000000` |
| 最高频 min-limit 八度噪声 | `0xbfb3a38bcf90003d` | `0xcd90d0047273c82c` |
| 混合密度（double） | `0xbfc7073f94a720be` | `0xcc90d0047273c82c` |

### ONSET.05 · 复跑入口

`tools/scan-farlands-onset.py` 默认跑上述 17 点，使用本地 Launcher profile JSON 及配套 fork/mod。26.2 wide、continuity、epoch fork 可用 G1 1.0.3 补丁器从命名 26.2 jar 生成。墙位试次用 `--x 1808764368955220359643140 1808764368955220359643152`，只移动参照 epoch 时用 `--reference-epoch-shift 1 --x 1808764368955220359643140`。位模式试次用 `--numeric-reference` 指向命名 26.2 原 jar，`--numeric-asm` 指向构建的 patcher-cli fat jar。Java 源为随脚本编译的取证探针。各试次使用新输出目录。

## post118 第二轮 · 26.2 噪声采样

- **closed（SAMPLE.01–05）**。起点 `533924c`，跟踪工作树干净。固定种子 1729、普通主世界、结构和并行关闭、视距和模拟距离 4、`mode=vanilla`、`terrain.mode=vanilla`。三桶固定 Z=0，桶距 2^28 方块。验收定义见 [TASK.md](TASK.md)。[共享状态](../build/post118-sampling/shared-state.txt)

### SAMPLE.01 两版采样与原始数值

下表偏移取自两版实际 jar 的 `javap -p -c -l`。类名均位于 `net.minecraft.world.level.levelgen.synth`，`Mth` 位于 `net.minecraft.util`。

| 文件及方法 | 字节码关键差异 |
| --- | --- |
| 26.2 `ImprovedNoise.java` · `noise(DDDDD)D`，43–73 行 | 25–44 依次调用 `Mth.floor(D)I`。46–68 的 `i2d/dsub` 保留三个 double 晶格余量。103–118 用 double 求 Y 偏移，112 再取 int 晶格。145 调用 `sampleAndLerp(IIIDDDD)D`，以原始 Y 余量作 fade，以修正后 Y 作点积。 |
| 26.2 `ImprovedNoise.java` · `sampleAndLerp` 和 `gradDot` | 8 个角点用 `SimplexNoise.GRADIENT[hash & 15]` 和 `dot([IDDD)D`。246／253／260 调用 `smoothstep(D)D`，287 调用 `lerp3(DDDDDDDDDDD)D`。 |
| 26.3 `SmearedPerlinNoise.java` · `get(DDD)F`、`computeFudgeY` | 1／12／23 先折叠，再加 double 偏移。36／43／50 调用 `Mth.floor(D)I`。61／78／91／109 用 `d2f` 缩窄余量，110 调用 `PerlinNoise.sampleAndLerp(IIIFFFF)F`。Y 修正仍以 double 计算，保留同一个 float ε 常量经提升得到的值。 |
| 26.3 `PerlinNoise.java` · `sampleAndLerp`；`GradientNoise.java` · `permuteToGrad`、`gradDot`；`GradientNoise$Gradient.dot(FFF)F` | 三轴 fade 位于 246／253／260，走 `smoothstep(F)F`，287 走 `lerp3(FFFFFFFFFFF)F`。梯度仍用 16 项索引，float 点积使用 `i2f/fmul/fadd`。`GradientNoise` 本身无 `sample` 方法，插值在 `PerlinNoise`。 |
| 26.3 `SmearedPerlinNoise.java` · `addToVolume`；`PerlinNoise.java` · `addToVolume` | 批量路径也按轴缓存 float fade，使用 float 梯度与插值。Smeared 的 100／172／235 为 `smoothstep(F)F`，660 为 float `lerp3`，664 写 `DensityBuffer.addTo(IF)V`。普通 Perlin 对应 100／172／231、642、646。 |
| 两版 `Mth.java` · `floor(D)I`；当前 mod `MthFloorMixin` | 两版原方法均是 `Math.floor → d2i`，超范围饱和。当前 mod 的全局覆写为 `Math.floor → d2l → l2i`，在 k0 折叠后的坐标上得到低 32 位。新采样局部复现原版 int 饱和，不改全局 floor。 |
| 26.2 `BlendedNoise.java` · `compute`；26.3 `BlendedNoise.java` · `compileSampler(RandomSource)` | 26.2 的 166／318／365 调用 double 单八度，388–409 用 double 做限幅混合与归一化。26.3 的 17–73 建三个 float 体积采样器，75–110 组装 clamp 和 lerp。只提升角点插值仍会在八度合计或缩窄时溢出。 |

26.2 参照使用安装的命名 jar，SHA-256 `40896ee9f1e2bec3c934daac7e93d41e9e3d9c2f8ae0ca366d52ffbfd1afa290`。本机具备 DFU 10.0.21、fastutil 8.5.18、Guava 33.6.0-jre。独立探针直接调用原类，单噪声使用 `LegacyRandomSource(1729)` 和地形最高频八度的输入参数。混合密度使用同种子的 `BlendedNoise` 原方法，只用探针改写入口 X/Z 两个 `i2d` 以传入超 int 坐标。这里的密度为地形混合项，含水层使用的最终密度另从区块试验记录。首试缺注册表初始化，加入原版 Bootstrap 后取值成功。

| 26.2 种子 1729，Y=64 | 折叠 X / Z | 单八度噪声 | 地形混合密度 |
| --- | --- | --- | --- |
| (k0, 0) | `0x1.0p36` / 0 | `0x1.3d4440b98a892p219` | `0x1.22a4120c69af5p203` |
| (k0, k0) | `0x1.0p36` / `0x1.0p36` | `0x1.30930fd908cdp403` | `0x1.b7ba597c59524p386` |

[26.2 单噪声](../build/post118-sampling/262-ImprovedNoise.txt) · [26.3 单噪声](../build/post118-sampling/263-SmearedPerlinNoise.txt) · [26.3 梯度](../build/post118-sampling/263-GradientNoise.txt) · [参考数值](../build/post118-sampling/reference.log)

### SAMPLE.02 实装与受控试次

`-Dfarlands.noise.sampling=mc263|mc262` 默认 `mc263`。`mc262` 配合 `-Dfarlands.noise.fold=mc262`，只在折叠值逃逸 int 晶格时启用兼容路径。普通 Perlin 及主地形八度按 26.2 的 int 饱和、double 梯度、fade 和 lerp 采样，主混合累加与分支选择保持 double。进入 26.3 float 密度图时，幅值裁到 2^120 以给后续加减保留空间。两个种子、四组 X/Z、四个 Y 共 32 点，单噪声和地形混合各 32/32 逐位匹配 26.2 的直接数值，比较在缩窄前进行。探针留在实验目录。

先只替换主混合。k0 首个格点得到 `-0x1.0d0047273c82cp202`，缩窄为有限 `-0x1.0p120`，最终含水层仍收到 NaN，水面仍为 Y=62。第二轮保留主混合，将普通 Perlin 溢出晶格切换到同一兼容路径。测得普通 Perlin 首个例子的 double 为 `0x1.4c46bb0f045f8p496`，限制后写入 `0x1.0p120`，随后 k0 地表升至 Y=253–255。

[主混合单变量试次](../build/post118-sampling/sample-smoke-k0-mc262-vanilla/console.log) · [第二轮](../build/post118-sampling/sample-trial2-k0-mc262-vanilla/console.log) · [逐位对照](../build/post118-sampling/candidate-check.log)

### SAMPLE.03 三桶与墙位

各试次使用独立新世界、单目标 FULL。日志核对种子、帧坐标、`testgen-grid-v4`、`blended-noise-sampling-v1`、远域 `save-all flush` 和正常停服，回读确认无结构、绝对地址、FULL 及 DataVersion 5023。表中取 256 列各自最高非空气 Y 和总体标准差。主矩阵使用种子 1729、`fold=mc262`、`sampling=mc262`、`cacheKeys=vanilla`。

| X 桶，Z=0 | 绝对区块 X | 最高非空气 min / max / σ | Y≥300 列数 | 非空气列数 | 最高非液体 min / max / σ |
| --- | ---: | ---: | ---: | ---: | ---: |
| k0−1 | 113047773059701264089088 | 62 / 62 / 0 | 0 | 256 | 55 / 59 / 1.041 |
| k0 | 113047773059701280866304 | 253 / 255 / 0.329 | 0 | 256 | 253 / 255 / 0.329 |
| k0+1 | 113047773059701297643520 | 253 / 255 / 0.372 | 0 | 256 | 253 / 255 / 0.372 |

- k0 桶中心恢复高地，225 列最高为 Y=254。最高 Y=255，距本轮最高可放置层 Y=319 还有 64 格。固定折叠只把采样改回 `mc263` 时，k0 重复第一轮的 Y=62 水面，256 列无非液体，方块和解压 NBT 均一致。
- G1 §8.4 记录坐标所在区块出现条板墙。绝对方块 X=1808764368955220359643139 到 1808764368955220359643140 的相邻两排，16 对列顶跃升 189–192 格。墙面在 Y=100、150、200、250 各有 16 个朝低侧的裸露非液体方块，Y=65–252 合计 2,822 个裸露面。墙位全块最高非空气 Y=62–255、σ=83.087。
- 历史同址 (k0,k0) 的种子 12345 测得 247 列 Y=252、9 列 Y=253。G1 §8.3 的同种子中心读数为 Y=252。种子 1729 对角线本轮为 Y=253–254。在这些条件下，高地和墙面均可复现，Y≥300 的列数均为零。

[逐列与基线](../build/post118-sampling/acceptance.json) · [墙面剖面](../build/post118-sampling/wall-evidence.log) · [G1 记录](../temp/EXPERIMENTS.md#83-起点机测定案2026-09-242-种子)

### SAMPLE.04 回归

- 零帧 (3,-2) 的默认模式以及 `mc262` 组合下的两种 `cacheKeys` 均与历史解压 NBT 逐字节一致，30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。
- (134217711,0) 的 `cacheKeys=vanilla` 与 `wide` 各自与前版及原点平移一节的试次均为 0/98,304 格差异，解压 NBT 一致。两模式之间仍为 3,620 格差异。k0 的 `vanilla` 缓存键组平移原点一节后也是 0/98,304 格，解压 NBT 一致。

[回归对照](../build/post118-sampling/comparison.log)

### SAMPLE.05 构建与安装

JDK 25 下 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。重打 identity fork，34,225 个 ZIP 项名及解压内容与验收件逐项一致。补丁器报告此前已有的可选 `GsuPatch` 签名缺失。已覆盖安装至 `26.3-A FarLands`，旧配套件均保留为后缀 `.jar.before-post118-sampling-533924c`。

| 验收并安装的产物 | SHA-256 |
| --- | --- |
| mod | `e2ae91c8580ba2f70129c3cfeba87a3bc02e7a29393f55f9a224d18be970b676` |
| identity fork | `0f5079ce93763d28fe4150e9a61051a0f31f8572b166de78115d2866a7995fbf` |

[构建](../build/post118-sampling/build-release.log) · [fork 逐项校验](../build/post118-sampling/fork-verification.log) · [覆盖安装](../build/post118-sampling/install.log)

## post118 第一轮 · 26.2 噪声折叠

- **closed（FOLD.01–05）**。起点 `e4085c2`。固定种子 1729、普通主世界、结构关闭、串行、视距和模拟距离 4、`terrain.mode=vanilla`。主矩阵固定 `mode=vanilla`、`terrain.cacheKeys=vanilla` 和 Z=0。每次使用独立新世界和单目标 FULL。核对 `testgen-grid-v4`、帧坐标、缓存键、落盘 FULL、远域 `save-all flush` 与正常停服。各桶以绝对方块 X=1808764368955220493860864 为 k0，相邻桶相差 2^28 方块。原本地 TASK 和修改前安装哈希已归档。[共享状态](../build/post118-fold/shared-state.txt) · [修改前基线](../build/post118-fold/baseline.json)
- FOLD.02 fork 的 `-Dfarlands.noise.fold=mc263|mc262` 默认 `mc263`。`mc262` 在官方旗标和小值路径前直接执行 26.2 的 `d - Mth.lfloor(d / 3.3554432E7 + 0.5) * 3.3554432E7`。默认 `mc263` 时世界的 `mode=native` 仍可跳过折叠。显式 `mc262` 在任何世界执行旧算式，世界模式的流体处理和旗标校验仍适用。直调探针覆盖 23 个输入、默认及两种显式配置、官方旗标开关，验过有符号零、快路径阈值、正负 long 饱和和非法模式。初次直调对照误把 26.3 阈值写成 2^24，按原版字节码校正为 `Math.nextDown(2^24)` 后通过。identity fork 重打后，32,876 个文件项只有 `GradientNoise.class` 内容改变。[fork 构建](../build/post118-fold/fork-build.log) · [直调验证](../build/post118-fold/fork-verification.log)
- FOLD.03 近域零帧 `(3,-2)` 两种显式折叠及无开关的默认世界均与历史解压 NBT 逐字节一致，30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。三桶的 `mc263` 各自与修改前逐格、逐字节一致。下表按 256 列统计最高非空气方块 Y，水面计入。σ 为总体标准差，最高非液体的“无”表示 256 列均无非液体方块。[逐列结果与比较](../build/post118-fold/acceptance.json)

| X 桶 | 折叠 | 最高非空气 min / max / σ | Y≥300 列数 | 非空气列数 | 最高非液体 min / max / σ |
|---|---|---|---:|---:|---|
| k0−1 | mc263 | 62 / 62 / 0 | 0 | 256 | 55 / 59 / 1.041 |
| k0−1 | mc262 | 62 / 62 / 0 | 0 | 256 | 无 |
| k0 | mc263 | 62 / 62 / 0 | 0 | 256 | 55 / 58 / 0.778 |
| k0 | mc262 | 62 / 62 / 0 | 0 | 256 | 无 |
| k0+1 | mc263 | 62 / 62 / 0 | 0 | 256 | 55 / 59 / 1.059 |
| k0+1 | mc262 | 62 / 62 / 0 | 0 | 256 | 无 |

- FOLD.03 的 `mc262` 在 k0 未出现近建造上限的地表或条板墙。k0 的 X、Z 各 240 对相邻顶面均无高差。补测 Z=k0 时，种子 1729 的两种折叠均为 Y=62 ×256；只把种子改为 12345 再测 `mc262`，仍为 Y=62 ×256、无非液体列。G1 §8.3 在 26.2 上以对角线测得 Y=251–252，其中种子 12345 为 Y=252。G1 §8.4 的可见墙记录位于 X=1808764368955220359643137，相邻桶试次取桶中心。[G1 §8.3–8.4](../temp/EXPERIMENTS.md#83-起点机测定案2026-09-242-种子) · [同种子对角线结果](../build/post118-fold/historical.json)
- FOLD.03 的 k0 日志记录同一折叠输入 `0x4570000000000001`。mc263 返回 0，mc262 得 68,719,476,736，随后晶格相对坐标进入 float `smoothstep` 得 `Infinity`，`DensityBuffer.addTo` 写入 `NaN`，含水层在取样点返回空气。[mc263 日志](../build/post118-fold/post118-candidate-k0-mc263-vanilla/console.log) · [mc262 日志](../build/post118-fold/post118-candidate-k0-mc262-vanilla/console.log)
- FOLD.04 在绝对区块 `(134217711,0)`，每种折叠与每种缓存键的组合均只移动一节原点，四组皆为 0/98,304 方块差异且解压 NBT 一致。两种缓存键分别与各自的修改前基线比较也均为零差异。缓存键 `vanilla` 与 `wide` 之间的 3,620 格差异和修改前相同。[回归对比](../build/post118-fold/acceptance.json)
- FOLD.05 JDK 25 离线 `:mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。已覆盖安装 `26.3-A FarLands` 配套件。构建、运行、安装各自的 SHA-256 一致，fork 为 `0f5079ce93763d28fe4150e9a61051a0f31f8572b166de78115d2866a7995fbf`，mod 为 `c292b14ef2ae8bce147378e02d65d2f77d70335ec0e1d7b02b2c851b7533d1a8`。旧配套件均备份为 `.jar.before-post118-e4085c2`。[构建](../build/post118-fold/build.log) · [安装](../build/post118-fold/install.log)
- **历史暂停边界（G1 形态兼容，现由第二轮接续）**。边界为已验证的折叠切换，兼容采样尚未开始。恢复时从种子 12345、固定格点和同一折叠输出开始，逐项对照 26.2 `ImprovedNoise` 与 26.3 `SmearedPerlinNoise` 的晶格下取整、相对坐标、梯度索引值与 fade/lerp 精度。先只把已测溢出的 float 路径改为 double 对照，记录首次密度分歧，再决定是否另测梯度表；以近域 NBT、两帧、k0 相邻桶和 G1 的墙坐标分别验收。单点直调和坐标跟踪均为探针。

## K0 ～ 26.3 绝对坐标与密度诊断

- **closed**。起点 `7a1f87b`，V5 已关闭。原本地 TASK 已逐字节归档。诊断入口为默认关闭的 `-Dfarlands.gen.coordProbe=true`，配合非零帧的单目标 `testgen.grid=1`。固定 26.3 identity fork、种子 1729、普通主世界、结构和并行关闭、视距与模拟距离 4、`terrain.mode=vanilla`、基线 `terrain.cacheKeys=vanilla`。每次新世界，目标 FULL 含所需邻块。远域试次均 flush、停服，记录标记 `testgen-grid-v4` 和 `CoordProbe k0-v1`。
- K0.01–02 请求绝对区块 `BigInteger (113047773059701280866304,0)`，绝对方块 `BigInteger (1808764368955220493860864,0)`；`withGenerationOrigin` 收到同一对绝对 BigInteger 和局部 int `(0,0)`。fork `PerlinNoise.addToVolume` 的补丁入口收局部 int `(0,0)`，投影输出 double `(1.8087643689552205E24,0.0)`，raw bits `(0x44f7f05501b506d5,0x0000000000000000)`。首个边缘采样局部 `(-16,-16)` 对应 `(k0−16,-16)`，X 按 2^28 ULP 正确舍入到同一个 double。主噪声折叠前没有绝对地址的 long/int 窄化。[vanilla 原日志](../build/k0/release-vanilla/console.log) · [aligned 原日志](../build/k0/release-aligned/console.log)
- K0.02 缩放后输入 `3.0948500982134514E26`（`0x4570000000000001`）在 fork 的 `GradientNoise.java:76` 走 26.3 double 折叠，输出 `0.0`。在 `GradientNoiseLegacyFoldMixin.java:35`，商取整 double `9223372036854777856` 转 long 饱和到 `9223372036854775807`，折叠输出 `68719476736`（`0x4230000000000000`）。这是两模式首次数值分歧。
- K0.03 `aligned` 下，fork 的 `SmearedPerlinNoise.java:92–96` 折叠后 X 加偏移为 `68719476854.0782`（`0x4230000000761405`），`MthFloorMixin.java:11` 实测 `floor(double) → long 68719476854 → int 118`。随后 `double → float` 的相对坐标为 `6.871948E10`，`Mth.smoothstep(float)` 输出 `+Infinity`，`SmearedPerlinNoise.java:156` 写入 `DensityBuffer` 的值为 `NaN`。最终 `computeSubstance` 在局部 `(0,255,0)` 收到 `double NaN`，返回空气。含水层兼容支路 `AquiferRandomFrameMixin.java:43–49,99–101` 另有 `BigInteger (1808764368955220493860853,-14) → 低位 int (1342177269,-14) → 26 位水平键解码 (-11,-14)`。只改 `terrain.cacheKeys=wide` 会改变地下方块，水面仍是 Y=62。
- K0.03 `vanilla` 和 `aligned` 在目标区块的 256 列最高非空气均为 Y=62 的水，X/Z 各 240 对相邻列的顶面高差均为 0。vanilla 最高非液体 Y=55/56/57/58 各 48/99/104/5 列，aligned 在 Y=-64..319 内没有非液体方块。单独把 Z 改为 k0 复核历史对角线时，26.3 aligned 仍为 Y=62 ×256。G1 §8.3 的 Y=251–252 来自 26.2 对角线机测，§8.4 可见墙记录在 X=1808764368955220359643137。诊断构建与对应折叠基线的方块状态一致。[地形统计](../build/k0/terrain-release.json) · [G1 记录](../temp/EXPERIMENTS.md)
- K0.04 探针关闭的近域 `(3,-2)` 解压 NBT 与 V3 基线逐字节一致（30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`）；k0 aligned 两帧原点 X 相差一节，98,304 个方块状态逐格相同。JDK 25 离线 `:mod:build :patcher-cli:build` 通过，含 `frameCoordinateCheck`。重打 fork 后 32,876 个文件项内容逐一相同。mod 已覆盖安装，构建件、运行件和安装件 SHA-256 为 `bca5514b48bcc2982a95059772b8271e30c0a4ea290f1f678864c3bc1680a069`；配套已安装 fork 为 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`。原 mod 已备份为 `.jar.before-k0-7a1f87b`。[近域](../build/k0/near-release-result.log) · [帧对比](../build/k0/frame-release.json) · [构建](../build/k0/build-release.log) · [安装](../build/k0/install.log)
- G1 形态兼容的暂停边界和恢复条件见上方 post118 第一轮。

## V5 · 远域光照与生物生成

- **closed**。2^31 邻域和极远存读的历史结果见 V5.01–06。极远陆地复测见 V5.07–10，显式 `mode=vanilla` 下天然地下及地表、火把光照均达标，被动和敌对生物均非零。此验收适用于种子 1729 和所选陆地坐标。
- V5.01 从 HEAD `0c5afff` 开始，V4 已关闭，跟踪文件仅 `docs/TASK.md` 有 V4 本机记录，原清单已归档。预期地表／地下天空光 15／0，火把／相邻方块光 14／13，正常停服重启后保持，敌对非零且同近域数量级，近域 NBT 逐字节一致。JDK 25 离线构建通过，含 `frameCoordinateCheck`。实际运行 26.3 identity fork 和 mod SHA-256 分别为 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`、`195b5d9a45d590a4e68b7a84864ee307a57135755b8df1798dd69a85c0173c9e`。运行标记 `structure-wide-midpoint-v1`、`testgen-grid-v4`、`v5-light-spawn-v1`。探针仅保存在 `build/v5`。初次探针的编译／注入失败已修正，失败试次未作为证据。[构建](../build/v5/build.log) · [汇总](../build/v5/report.json)
- V5.02–03 固定种子 1729、普通主世界、结构开启、串行生成、视距和模拟距离 4。近域零帧基线先跑，两处远域各用新世界，帧原点分别为 `(134217725,0,0)` 与 `(112500000000000000000000,0,0)`。测试玩家用服务端本地连接，固定在锚点上方 3 格，生存、普通难度。敌对窗口从 `time=18000` 起，冻结时钟，跑 200 个服务端 tick，在落盘的 `world_clocks.dat` 核对 18000。按生成时的三维半径 64 计数，火把在窗口结束后才放置。每站执行 `save-all flush` 和 `stop`，重启首次 EMPTY 读取已持久化的 FULL。

设 X 为各站绝对锚点 X。箭头为停服前到重启后。2^31 邻域取 60 tick 光队列稳定的读数，极远取抬高火把对照的 180 tick 稳定读数。

| 光照样本 | 2^31 邻域，X=2147483600 | 极远，X=1800000000000000000000000 |
| --- | --- | --- |
| 地表天空光 | `(X,70,0)` 15→15 | `(X,-54,0)` 15→15 |
| 地下天空光 | `(X,59,0)` 石头，0→0 | `(X,-64,0)` 岩浆，5→5 |
| 火把方块光 | `(X,65,4)` 14→14 | `(X,-38,4)` 14→14 |
| 相邻空气方块光 | `(X+1,65,4)` 13→13 | `(X+1,-38,4)` 13→13 |

- V5.04 两处目标列落盘前后光层字节完全相同，分别由 MCA 和 G2C1 解码，合法样点的 nibble 均与运行值一致。极远地表最高方块是 Y=-55 的岩浆，向下 10 格的 Y=-65 超出建造高度，探针返回 4→4，表内改列合法最深的 Y=-64。该点上方是连续岩浆，盘上天空光从表层的 14 逐格衰减至 5。首轮火把在 Y=-54，邻格下方原有岩浆，原试次的火把与相邻值为 14／14，重启不变。新世界复测把火把抬高 16 格，摆放前两个样点背景方块光均为 0，摆放后 14／13 且重启不变。[2^31 写入](../build/v5/round04/int31/write-console.log) · [2^31 重启](../build/v5/round04/int31/reload-console.log) · [极远原高度](../build/v5/round04/extreme/write-console.log) · [极远抬高对照](../build/v5/round07/extreme/write-console.log) · [极远对照重启](../build/v5/round07/extreme/reload-console.log)

| 站点 | 生成阶段被动生物，中心±4 区块 | 200 tick 敌对生物，半径 64 |
| --- | --- | --- |
| 近域 `(3,-2)` | 4 只羊，例如 `(97,71,28)`、`(99,71,28)` | 13，例僵尸 `(101,70,-47)`、蜘蛛 `(108,70,-50)` |
| 2^31 邻域 | 4 只猪，`(2147483630,64,-56)`、`(2147483628,64,-59)`、`(2147483628,64,-61)`、`(2147483626,64,-63)` | 15，例僵尸 `(2147483633,64,-43)`、骷髅 `(2147483629,64,-45)` |
| 极远 | 0，两次均无样本 | 0，两次均无样本 |

- V5.05 被动数取自 `CHUNK_GENERATION` 插入调用。三站各观察到 81 个生成阶段列，2^31 的 4 只猪均在邻近列。极远 81 列的生成采样点全为 `lukewarm_ocean`，各点的 `CREATURE` 列表均空。敌对首轮进入敌对类别的区块调用 16,118 次、总生成 0，复测以 81 个实体可生成列开始，调用 16,200 次、总生成 0。首轮落盘在水平半径 64 的 12,853 个方块柱里，最上非空气方块为岩浆 11,158、水 1,694、试验火把 1。三维有效距离带 `24 < d ≤ 64` 内未发现非液体刷新位置下有非空气、非液体方块的组合。线索指向该样本的生物群系与地形，尚未对水生敌对的各物种条件逐项定位。[近域夜间日志](../build/v5/round03/near/write-console.log) · [极远地形统计](../build/v5/extreme-terrain.json)
- V5.06 近域零帧关结构，沿历史有序 FEATURES→FULL 路径重生成 `(3,-2)`，与 V3 原始解压区块 NBT 逐字节一致，30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`，光层一致，历史及复跑均无该列独立实体记录。另用新世界在同列放置固定 UUID 的盔甲架 `(51.5,68,-28.5)`，重启后运行时读回同一实体，解压实体区块 NBT 逐字节一致，604 字节，SHA-256 `c54ebb8dffd46d9527dbcdd0d623cf645240371247ed75ea120320d9a35ec86d`。[历史对照](../build/v5/near.log) · [实体字节对照](../build/v5/near-fixture.json) · [实体重启日志](../build/v5/round06/near/reload-console.log)

### V5 极远陆地复测 · 2026-12-12

- V5.07 从 `e42ec59` 开始。固定绝对 X=1800000000000000000000000，种子 1729，普通主世界，结构开启，串行生成，视距与模拟距离均为 4，`terrain.mode=vanilla`、`terrain.cacheKeys=vanilla`。各试次使用独立新世界，帧原点均为 `(112500000000000000000000,0,0)`。JDK 25 离线构建通过，含 `frameCoordinateCheck`，实际运行的 26.3 identity fork 和 mod SHA-256 同 V5.01。运行命中 `structure-wide-midpoint-v1`、`testgen-grid-v4`、`v5-extreme-land-v1`，各有效试次执行 `save-all flush` 后正常停服。首个探针因缺少 Java 导入未通过编译，修正后才启动。探针与原始材料在本机 `build/v5-land`。[构建](../build/v5-land/build.log) · [陆地运行日志](../build/v5-land/land-01/server/write-console.log)
- V5.08 逐块请求 FULL，在固定 X 上记录指定 Z 区块内的每个方块柱。高度取最高非空气方块的 Y。沿用历史默认折叠键 `mode=aligned`，Z=0 复现暖水海洋与 Y=-55 岩浆面。相同区块范围的新世界仅将折叠键改为 `mode=vanilla`，Z=0 变为群系仍为暖水海洋、Y=55 的草方块。水面和岩浆面均按最高非空气方块统计；非液体列含植被与结构表面，指定陆面另计草方块、沙、石头或雪。[历史配置逐柱 0–64](../build/v5-land/survey-02.csv) · [历史配置逐柱 65–320](../build/v5-land/survey-03.csv) · [原版折叠逐柱](../build/v5-land/survey-04.csv) · [原版折叠统计](../build/v5-land/survey-summary.json)

| 折叠键 | 区块 Z | 方块 Z | 方块柱 | 水面 | 岩浆面 | 非液体面 | 指定陆面 |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| `aligned` | 0–64 | 0–1039 | 1,040 | 651 | 389 | 0 | 0 |
| `aligned` | 65–320 | 1040–5135 | 4,096 | 3,395 | 665 | 36 | 0 |
| `vanilla` | 0–64 | 0–1039 | 1,040 | 0 | 0 | 1,040 | 616 |

- V5.08 `aligned` 的 36 个非液体面为金合欢木板 24、金合欢楼梯 5、凝灰岩砖 5、矮草 2。原版折叠的地表 Y=53–135，指定陆面为草方块 577、沙 21、石头 18。选绝对 `(X,66,600)`（区块 Z=37）作为锚点，地表是稀树草原草方块，下 10 格为石头，中心区块有被动生成名单。独立新世界实测地表、地下方块与扫描一致，运行时确认 `mode=vanilla`。
- V5.09 中心 ±4 区块共 81 个生成阶段采样，53 个稀树草原、24 个热带高原有 `CREATURE` 名单，4 个河流无名单。生成插入点记录 **10 只被动生物**，包括猪 4、犰狳 4、羊 2。样本为猪 `(X-30,70,597)`、犰狳 `(X-4,69,619)`、羊 `(X-28,114,529)`。普通难度、生存玩家固定于 `(X+0.5,69,600.5)`，从 81 个可生成实体区块开始，冻结时钟 `time=18000` 并运行 200 tick，盘上 `world_clocks.dat` 核对为 18000。敌对类别区块调用 3,726 次，三维半径 64 内记录 **19 只敌对生物**，包括苦力怕 7、骷髅 6、僵尸 4、蜘蛛 2。样本为苦力怕 `(X+21,70,644)`、骷髅 `(X+35,69,623)`、僵尸 `(X-12,75,571)`。[计数、坐标及光照原始值](../build/v5-land/land-01-summary.json)
- V5.10 地表上方空气 `(X,67,600)` 天空光 **15**，天然石头 `(X,56,600)` 天空光 **0**、方块光 **0**。夜间窗口结束后才在石支撑上放火把，两点背景方块光均为 0，放置后火把 `(X,83,604)` 方块光 **14**、东邻空气 `(X+1,83,604)` **13**。放置后第 40 和 180 tick 读数一致，光照队列无待处理工作。[光照与停服日志](../build/v5-land/land-01/server/write-console.log)
- V5.10 本次非零计数确认该极远 X 的原版折叠陆地样本能运行两种生物生成。历史零值对应 `aligned` 的原锚点，生成阶段名单为空，夜间有效距离带内未测到可用落脚面。生物站点同时跨折叠配置和 Z，故上述条件是归因线索。相同 Z 的单变量对照仅验证两种折叠在该样本带的地表差异。

## V4 · 远域存档闭环

- **closed**。开工 HEAD `b1c4004`，跟踪工作树干净，无 Java 进程。V3 已关闭。JDK 25 执行 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。实际运行 mod 与配套 26.3 identity fork 的 SHA-256 分别为 `195b5d9a45d590a4e68b7a84864ee307a57135755b8df1798dd69a85c0173c9e` 和 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`。[构建日志](../build/v4/build.log)
- 运行前预期：普通主世界种子 1729，结构开启，串行，视距和模拟距离 4。在两个新世界分别让 testgen 以绝对 X/Z (2147483600,0) 和 (1800000000000000000000000,0) 所在区块为帧原点并取 FULL，记录地表。通过服务端探针放连续三金块、一个装 17 钻石的箱子和一块固定文本的告示牌。正常 flush、stop 后分别重开各自同一个存档，先请求 EMPTY 确认读回持久 FULL，要求摆放坐标、箱子完整 NBT、告示牌文本及逐格状态 SHA-256 均一致。另以 V3 的设置重跑近域 (3,-2)，原始解压 NBT 应逐字节一致。记录存档路径及任何差异，生产代码无改动。
- V4.01 两处均通过。运行标记为 `structure-wide-midpoint-v1` 和 `testgen-grid-v4`。各用 testgen 初始化帧并生成地形，独立探针通过 `ServerLevel.setBlock`、箱子和告示牌 API 摆放。种子、普通主世界和结构开关从存档校验。每次写入和重启读回都执行 `save-all flush` 与 `stop`，服务端正常退出。重启沿用原世界目录及存盘原点，首次 EMPTY 请求报告持久状态 `minecraft:full`。[明细](../build/v4/confirmed/report.json)

| 校验 | 2^31 邻域（X=2147483600） | 极远（X=1800000000000000000000000） |
| --- | --- | --- |
| 绝对区块 (X,Z) 与中心地表 Y | (134217725,0)，69 | (112500000000000000000000,0)，-55 |
| 金块与绝对坐标 | 通过，(X…X+2,65,4) | 通过，(X…X+2,-54,4) |
| 箱子坐标、完整 NBT、物品 | 通过，(X+4,65,4)，槽 0 的 17 钻石 | 通过，(X+4,-54,4)，槽 0 的 17 钻石 |
| 告示牌坐标、文本和完整 NBT | 通过，(X+1,66,4) | 通过，(X+1,-53,4) |
| 整块方块状态 | 通过，0／98,304 格差异 | 通过，0／98,304 格差异 |

- 五个目标位置放置前都是空气；告示牌立在中间金块上，正面四行是 `V4 persist`、`17 diamonds`、空、空。2^31 样本在 (2147483600,64,4) 补了一格石头，将金块线垫平。箱子及告示牌的运行时 NBT 重启前后逐字节相同，盘上记录的完整 NBT 也分别一致。MCA 的方块实体 X 为 NBT int，G2C1 的方块实体 X 为可精确解码的有符号字节数组。[2^31 写入](../build/v4/confirmed/int31/write-console.log) · [2^31 重启](../build/v4/confirmed/int31/reload-console.log) · [极远写入](../build/v4/confirmed/extreme/write-console.log) · [极远重启](../build/v4/confirmed/extreme/reload-console.log)
- V4.02 指纹覆盖 Y=-64…319、按 Y→Z→X 排列、每格一行完整状态。停服前运行时、首停落盘、重启运行时、重启再停服落盘四份的 SHA-256 在 2^31 样本均为 `2be33237f0a77d23cac05211c2ca3afe38b23d2883ac37deac781ffcc097df5e`，在极远样本均为 `2e956d12b08b7d4b1063c04f580e2314ad10bbd69dc137fdbc6e12913baf38bf`。首轮解析将省略默认属性的磁盘状态直接和完整运行时状态比较，两处分别显示 14,639 和 2,562 格文本差异，例如 `deepslate` 的 `axis=y`、`lava` 的 `level=0`。复跑仅给探针增加注册表默认状态导出，独立解码补齐默认值后四份逐格比较均为 0 差异，两个运行时指纹复现首轮。[首轮解析记录](../build/v4/report.json) · [复跑报告](../build/v4/confirmed/report.json)
- V4.03 近域沿用 V3 对照设置，关闭结构，以相同有序 FEATURES 路径生成零帧 (3,-2)。原始解压 NBT 与 V3 基线逐字节一致，均为 30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。[比较日志](../build/v4/near.log) · [近域存档](../build/v4/near/world/dimensions/minecraft/overworld/region/r.0.-1.mca)
- 最终存档：[2^31 邻域 MCA, r.4194303.0.mca](../build/v4/confirmed/int31/world/dimensions/minecraft/overworld/region/r.4194303.0.mca) · [极远 G2C1](../build/v4/confirmed/extreme/world/dimensions/minecraft/overworld/farlands_sections/3b3b93988b05f05d391fcd5e8f96e5c0170cc1479d8e3862c5d59fbdd71a9cc9.g2c)。首停快照分别在各试次目录的 `before-restart.mca` 和 `before-restart.g2c`。服务端注入与脚本是本地验收探针，保存在 `build/v4/probe`。

## 单人世界启动与加载预算

- **paused**。边界为现有启动计时和加载预算实现，恢复条件为安排下列固定种子实机采样。01 轮只加启动计时。预期每次进入单人世界输出一条 `[Boot]`，覆盖原点、实体存储、区块缓存、出生点准备和首个列请求。验收用 26.3 fork、固定种子 1729 的新世界，记录固定点 (50, -29) 的地表高度、运行标记和各段耗时。
- 02 轮在 01 样本后单独改预算。预期上一 tick 超过 25 ms 时减半，低于 15 ms 且有待提交列时增长，队列非空至少提交一列。验收包括阈值、上下限、首列进度、运行日志、构建和安装件哈希。
- 01 前 HEAD 为 `e366526`，已跟踪文件干净。26.3-A FarLands 原安装件 SHA-256 为 `C6D76C4AEA87ABD5743ABBFF3C66C0012E8E45E5CC7AEAD3C9FDA1C90E7FFB2A`。已有未跟踪提示文件和探针目录。

## testgen 生成基准 · 01

- **closed**。共享基线 HEAD `84c3abc`，受跟踪文件干净，已有未跟踪提示文档和探针目录。本轮只扩展 testgen。
- 实施前预期：种子 1729、局部区块 (80,-80)、零帧，各用新世界。先走旧单区块入口记录高度与地形指纹，再验 2×2 的四个 FULL 样本、摘要、自动停服与 keep。使用构建件和刷新的运行标记确认代码生效。近域冒烟只验证工具与配置标签。实测 raw 差异需在触发现有 raw 选路的固定远域坐标，各用全新世界，保持其余设置相同。验收要求构建成功并中文提交。
- 用法：服务端 JVM 参数 `-Dfarlands.testgen=80,-80 -Dfarlands.testgen.grid=2`。网格宽度为偶数时，额外的一行和一列放在负方向。逐个等待 FULL，摘要中总耗时及各分位用毫秒表示，吞吐用区块/秒，`origin` 为运行帧的区段原点。加 `-Dfarlands.testgen.keep=true` 可继续运行。自 06 起仅记录插值生成次数。
- 验收：JDK 25 下 `gradlew.bat --offline :mod:build` 成功。用构建 JAR 在 26.3-A fork 上依次启动三个独立的新世界，按上述种子和坐标设置。关闭网格时旧入口输出 `topY=62`、地形指纹 `surf=59b29b832774 floor=14e284509924 biome=6c0072725b7f`，并完成旧保存流程。网格运行命中 `testgen-grid-v1`，起点 (79,-81)，四个样本，`totalMs=2361.406 p50=219.244 p95=1737.841 max=1737.841 chunksPerSec=1.694`，摘要后自动保存停服。keep 运行输出一次摘要，继续运行至少两秒，收到控制台 `stop` 后保存退出。此轮未进行远域 raw 和插值性能对比。

## testgen raw 选路基准 · 02

- **closed**。06 已移除逐点选路和计数，本节保留旧版实验记录。开工前 HEAD `8d1ff55`，已跟踪文件干净。
- 实施前预期和验收：使用同一个带 `testgen-grid-v2` 标记的构建，在 26.3-A FarLands fork 运行两个种子 1729 的全新普通世界。固定零帧、主世界区块 (134217727,0)、grid=1、视距/模拟距离 4，只切换 raw 开关。minBlockX=2147483632，超过上界 2147483568。预期 true 的 pathRaw>0，false 的 pathRaw=0 且 pathInterp>0。验收包括构建成功、两次 FULL 摘要和正常保存停服。路径计数覆盖计时期间进入生成分支的区块，包括 FULL 所需邻块。

- 实测：JDK 25 离线构建成功。同一构建和 fork 在两套空目录中均确认创建新世界、零帧和 `testgen-grid-v2`。true 在基准开始后进入 raw sampler bridge，随后 `ChunkMap.applyStep` 报 `Parent chunk missing`。false 未出现 bridge 日志，两份线程转储均显示服务端线程在 `ServerChunkCache.getChunk` 内等待 FULL。两个进程均由本轮终止，未得到计数和性能摘要。日志与转储保存在临时目录 `g1-bench-paths-82b410ec`。

## testgen 基准帧原点 · 03

- **closed**。共享基线 HEAD `e7ded7a`，受跟踪文件干净，已有未跟踪提示文档和探针目录。当时 02 保持暂停，本轮只改变基准运行帧。
- 实施前预期与完成条件：沿用 02 的 26.3-A FarLands fork、种子 1729、主世界绝对区块 (134217727,0)、grid=1、raw=true、视距与模拟距离 4，使用一个全新世界。原点设为 (134217727,0,0)，目标局部区块为 (0,0)，绝对最小方块坐标为 (2147483632,0)。预期刷出新版运行标记、远域原点行及含路径计数的单样本 FULL 摘要，正常保存停服。验收记录原始日志与目标地形高度，构建成功后中文提交。
- 首次启动在创建区块之前退出：服务端创建新世界时已写出 `level.dat`，文件存在性误判。修正为在 `createLevels` 入口检查主世界初始化标记，构建后用空目录按相同参数重试。
- 用法：新世界的网格基准可加 `-Dfarlands.testgen.origin=sectionX,sectionY,sectionZ`。`farlands.testgen` 的中心此时按绝对区块坐标解释，选定维度在构造时发布帧，调度使用换算后的局部区块坐标。省略新属性时沿用原来的帧与局部坐标语义。
- 验收：JDK 25 `gradlew.bat --offline :mod:build` 成功。临时目录 `g1-bench-origin-59a2a4f0` 中的构建 JAR SHA-256 为 `C21F49470B47D6E7918F62F5372CAE69961FC04BE31F54C31C7B2CC1B4AECDB2`。服务端发布指定帧，完成 FULL 请求，三个维度保存后正常退出，日志未出现 `Parent chunk missing`。

```text
[Bench] start version=testgen-grid-v3 dimension=minecraft:overworld center=(0,0) min=(0,0) grid=1
[Bench] frame origin=(134217727,0,0) absoluteMin=(2147483632,0)
[Bench] grid=1 n=1 totalMs=9331.539 p50=9331.538 p95=9331.538 max=9331.538 chunksPerSec=0.107 raw=true origin=(134217727,0,0) seed=1729 pathRaw=25 pathInterp=0
[Bench] center topY=62
```

## testgen 断层探针 04

- **closed**。起点 `0cb897f`，受跟踪工作区干净，已有未跟踪提示稿和探针目录。当时 02 保持暂停。沿用 03 的 26.3-A FarLands fork（SHA-256 `A916F5A4AB8C42E1213251DE14CFDD522CFB366855FFD6279F9B4F803EE20270`）及中心基准（种子 1729、帧原点 `134217727,0,0`、中心局部列 `0,0` 的 WORLD_SURFACE 为 62）。
- 运行前预期与验收：新构建通过后使用两个独立新世界，固定普通主世界、种子 1729、相同原点及中心、视距和模拟距离 4、半径 2，仅切换 raw。两次均应打印版本和路径计数、5 个 FULL 区块指纹、4 条边界统计并自动退出。预期 raw=true 有 raw 采样，raw=false 只有插值；用同带另外三条边界作对照，检查 `134217727→134217728` 的高度变化是否异常，以及相邻高度矩阵是否重复或沿 X 镜像。比较两个进程的逐块指纹，不预设相等。
- 用法：`-Dfarlands.testgen=134217727,0 -Dfarlands.testgen.origin=134217727,0,0 -Dfarlands.testgen.seam=2 -Dfarlands.widegen.raw=true`。此模式是 testgen 探针。区块行的 minY/maxY 是 WORLD_SURFACE 的最小和最大值，方块指纹覆盖维度 Y 范围，每 8 格采样，X/Z 每 4 格采样。群系取中心列地表的 quart 位置。
- 验收：JDK 25 `gradlew.bat --offline :mod:build` 通过，运行标记为 `testgen-seam-v1`，两次都生成 5 个 FULL 区块、打印 4 条边界并自动退出。构建 JAR SHA-256 为 `298BDCAAD91E1DBD32604855FCFEA3C6B8C722CFB6277FE12A3E27EB5DEF7997`，日志位于临时目录 `g1-seam-a68dbe1d/{true,false}/console.log`。raw=true 的路径计数为 36 raw、5 插值，raw=false 为 0 raw、41 插值，计数包含依赖区块。
- 结果：`134217727,0→134217728,0`（方块 X `2147483647→2147483648`）两次高度差均值和最大值均为 0。同带其他边界最大值仅 raw=true 的 `134217726→134217727` 为 1（均值 0.0625）。跨缝相同及镜像标记由全 62 的平坦地表触发，两侧的方块采样指纹各自不同。两次相比，5 个区块的方块指纹全异，X=134217725、134217726 的高度指纹不同，另 3 个相同，群系全部为 `minecraft:lukewarm_ocean`。本轮结论限于地表和离散方块采样，密度连续性未测。

## testgen 起伏扫描与断层探针 05

- **closed**。起点 `1d484ee`，已跟踪工作区干净，沿用 04 的 fork、种子、原点及平坦海面基线。当时 02 保持暂停。扫描与断层均为 headless 探针。
- 05.1 预期与验收：种子 1729、原点 (134217727,0,0)、中心 (134217727,8)、raw=true，使用新世界。预期见新版启动标记、297 个 FULL 区块的地表统计、按总体标准差降序排列的前三名和自动停服。varied 取偏离众数的列数比例。前三名是否有起伏以实测为准。
- 05.2 预期与验收：固定扫描首名为中心，使用两个新世界，半径 2，仅切换 raw。期待两次均刷出探针标记、5 个 FULL 样本、4 条边界和路径计数并自动停服。用同一 Z 的邻接边界作对照；若窗口未覆盖 2^31，再在同一 Z 以边界左区块为中心补测。以完整地表矩阵判定重复及镜像，以边界的 16 对列判定高度跳变。构建成功并中文提交。

- 05.1 实测：26.3-A FarLands fork（哈希同 04），JDK 25 `gradlew.bat --offline :mod:build` 成功。构建件 SHA-256 `e235f757d7689b0c97682fa17d757738e686b332eb5ff269231d04fa4db82d1a`。运行标记 `testgen-scan-v1`，297 个唯一候选、排名及停服已核对。前三名依次为 (134217724,16) 62–113 / 10.669100 / 0.207031，(134217720,11) 71–103 / 8.537129 / 0.914063，(134217722,12) 79–111 / 8.197122 / 0.925781（高度范围 / 标准差 / varied）。
- 05.2 实测：首名为中心、半径 2，X=134217722–134217726。raw=true 路径计数 25 raw / 20 插值，raw=false 为 0 / 45。Z=16 的 134217723→134217724 相邻列高度差均值 / 最大值，true 为 29.3125 / 63，false 为 2.1250 / 15；同窗口其余边界最大值分别不超过 7 / 9。该处在 true 条件下存在明显地表跳变，两次均无完整高度矩阵重复或 X 镜像。
- 05.3 实测：按预定条件补测中心 (134217727,16)，半径 2，raw=true 路径计数 40 / 5，raw=false 为 0 / 45。跨 2^31 边界的绝对高度差均值 / 最大值分别为 0 / 0 和 0.5000 / 1。true 两侧全部为 Y=62，`sameHeights=true mirrorX=true` 由平面触发，方块采样指纹不同。false 两侧高度范围 69–80 和 63–76，`sameHeights=false mirrorX=false`，相邻边界均值为 0.5625 和 0.6875，最大值均为 1。此 Z 的跨界地表未见异常跳变或有起伏地形镜像，true 的平坦样本对镜像判别有限。首名窗口与补测窗口的重叠样本中有指纹差异（true 的 X=134217726 高度指纹，false 的 X=134217725 方块指纹），原因未测。
- 四次 `testgen-seam-v1` 均完成 5 个 FULL 区块和 4 条边界统计并正常退出。五次均使用独立新世界，日志在临时目录 `g1-scan-05/{scan,winner-true,winner-false,boundary-true,boundary-false}/console.log`。

## 仅保留插值地形生成 · 06

- **closed**。开工前 HEAD `b5515e6`，已跟踪文件干净，有未跟踪提示文档及帧检查目录。安装 mod SHA-256 为 `F510B9EFAFE5B521782AA261C4A7B9A10839C11468E5F25558552B9166A7935B`，fork 为 `A916F5A4AB8C42E1213251DE14CFDD522CFB366855FFD6279F9B4F803EE20270`。02 和 M5-lite 随逐点路径退役关闭，保留历史记录。
- 06.1 基线与预期：05 的纯插值起伏边界均值/最大值为 2.1250/15，跨 2^31 为 0.5000/1，旧网格吞吐约 5.7 区块/秒。对照使用旧构建的插值路径；候选只删除逐点路径及对应 fork 补丁。每次使用全新普通世界、种子 1729、视距和模拟距离 4。近域对照固定零帧、中心 (80,-80)、半径 2，要求地表、方块和群系指纹一致。
- 06.2 验收：JDK 25 构建通过，候选带新运行标记及配套 wide + continuity fork。帧原点 (134217727,0,0)，扫描 297 个 FULL 区块；起伏地形 seam=2 的边界均值均 <5、最大差低于 60；(134217727,16) 跨 2^31 最大差 ≤1；(134217727,0) 的 3×3 网格报告 p50/p95/吞吐及插值计数。扫描、断层和网格均为探针。核对正常保存停服、安装哈希和源码/产物废弃符号，再提交。
- 06.3 性能对照：首次候选吞吐 4.531，低于历史 5.740。既有结果跨时段，追加同机相邻时段的旧插值与候选对照，各独立新世界，参数与 06.2 网格相同。预期两组均为 9 个 FULL、49 次插值、中心 Y=62，报告所有实测值。
- 06.4 历史异常边界复验：沿用 05.2 中心 (134217724,16)、半径 2，使用新世界。预期 134217723→134217724 与 05.2 的纯插值对照一致（均值 2.1250、最大 15），用于和同一位置的历史混合路径 29.3125/63 比较。
- 06.5 近域追加对照：首组 5 个 FULL 样本中 4 个完全一致，(78,-80) 的保存数据有 93 个方块状态差异（如岩石变体和树叶），5 块群系和结构数据一致。复跑旧构建的同参数 FULL，另用内置关闭随机刻的 `wgHash` 对照 5 块生成高度及群系。预期生成高度和群系一致，通过旧构建重复运行检验 FULL 特征差异是否早已存在。

- 06.2 实测：JDK 25 `gradlew.bat :mod:build` 成功。修订 19 的 wide + continuity fork 与原安装 fork 仅 4 个噪声类字节码有差异。`testgen-scan-v2` 扫描 297 块，首名 (134217725,15) 地表 71–114、标准差 11.566762。半径 2 的四条边界均值/最大值为 2.1250/7、1.8750/3、1.6875/4、0.5000/1，插值计数 45。中心 (134217727,16) 的跨界边为 0.5000/1（方块 X=2147483647→2147483648），插值计数 45。
- 06.3 实测：`testgen-grid-v4` 首次 p50/p95 为 105.131/948.476 ms、4.531 区块/秒，复跑为 127.129/933.612 ms、4.501 区块/秒。同一时段旧插值为 146.599/1075.067 ms、3.641 区块/秒；历史为 89.412/733.313 ms、5.740 区块/秒。本轮三次均为 9 个 FULL、49 次插值、中心 Y=62。
- 06.4 实测：历史异常边界为 2.1250/15，整个窗口边界均值均低于 5，插值计数 45。
- 06.5 实测：旧构建两次 FULL 保存相差 6 个方块状态。关闭随机刻的成对运行中，5 块的生成高度/群系指纹一致，保存群系、Heightmaps 与结构数据一致。FULL 存档仍有离散方块状态差异。逐点关闭时的插值调用和含水层连续性桥保持同一语义。`EndIslandMath` 余下代码用于既有 `:mod:endIslandProbe` 数值探针。
- 产物与安装：探针正常保存停服，日志位于临时目录 `g1-interpolation-06`。源码及 mod、补丁器和 fork 已核对项目逐点符号，候选日志只保留 `pathInterp`。已覆盖安装 mod 和配套 fork，SHA-256 分别为 `06BF716CB6EAE5EC200E0CA0C5338CFFC807B2BC10882B5020EA58FFEE3D8173`、`EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。旧安装件在临时目录的 `pre-install`。

## 结构生成坐标 · 07

- **closed**（生成坐标审计、入口守卫和目标帧验收）。起点 `1bc4a8d`，已跟踪文件干净，已有未跟踪 `frame-check-9TupJL/`。原安装 mod 与 fork 哈希同 06。
- 07.1 基线预期：用安装件和全新主世界，固定种子 1729、普通生成、结构开启、视距和模拟距离 4。远域固定原点 (134217727,0,0)、绝对中心 (134217727,0)、seam=2，记录运行标记及结构高度调用是否复现异常。零帧固定中心 (80,-80)、seam=2，记录地形指纹。
- 07.2 验收：同条件分别用独立新世界对照，仅更换 mod。远域完成 5 个 FULL 样本和 4 条边界且正常停服，检查结构生成是否实际调用高度查询。零帧的采样指纹应一致。核对构建、运行及安装标记和哈希，中文提交。
- 07.1 实测：安装件在指定远帧已完成 5 块和 4 条边界（地表均为 62），零帧也完成 5 块。客户端崩溃发生在原点 (6,0,7)，传送的局部 X 为 2147483504.5，崩溃列为 (134217727,1)。补充旧帧对照，固定其他参数，只把原点换成 (6,0,7)。旧版预期在体积或调度层失败，新版预期在生成入口给出越界坐标。远跳需要在请求区块前切至目的帧，先在命令入口拒绝越界目标。本轮范围是生成坐标审计、越界保护与已建立目标帧的生成。
- 07.3 补测预期：在远帧只更改测试数据包的废弃传送门分布，使每个区块尝试生成，JFR 应记录传送门调用高度查询且 FULL 正常完成。零帧关闭随机刻后重复旧版，以判断高度指纹差异能否在同一构建复现。控制台用已加载的实体检查越界传送被拒绝、帧内传送成功。
- 字节码审计使用安装 fork。结构起点阶段由 `ChunkGenerator.createStructures` 读取 `ChunkAccess.getPos()`，`tryGenerateStructure` 原样交给 `Structure.generate` 和 `GenerationContext`。`findValidGenerationPoint` 调用各结构的生成点实现，生成点返回的 `BlockPos` 也用于群系校验。废弃传送门从上下文的 chunk 最小方块位置构造模板与包围盒，用包围盒中心 X/Z 查询 `getBaseHeight`。高度查询原样传给 `iterateNoiseColumn`，列体积由 `NoiseChunk` 交给 `Aquifer.Config.create`。Aquifer 从同一体积算最小和最大网格索引，最大网格边缘回算为 int 方块坐标时回绕，随后减去最小 quart 索引得出负宽度。绝对结构键独立于这条几何路径。切帧事务已按区块差平移 piece，替换 start 的本地 chunk 并清掉缓存包围盒。模板 piece 的 move 同时更新模板位置。区块读入时根据保存的本地 chunk 与当前 owner 的差平移后重建 start。
- 07.2 实测：JDK 25 离线构建通过。指定远帧的候选运行输出 `testgen-seam-v3`，完成 5 个 FULL 区块、41 次插值、4 条边界（地表均为 62，边界最大差均为 0），保存三维度后停服。JFR 复测记录 182 次结构阶段的高度查询。旧帧候选在废弃传送门的高度入口报告局部方块 (2147483604,-291) 越界。将旧帧测试中心改为绝对区块 (134217733,8) 后，旧版阻塞在等 FULL，新版在传送门高度入口报告 (2147483625,89) 越界。三个等候中的进程在采样后终止。客户端崩溃日志保留原始负宽度证据。
- 零帧控制：关闭随机刻的 A/B 样本中，5 块的群系指纹一致，4 块的地表/海床生成指纹同时一致。(78,-80) 地表/海床指纹有差异。旧版重复运行自身也在 (78,-80) 波动，海床指纹与候选相同，另在 (81,-80) 出现地表波动。FULL 采样也有差异，整块逐位一致未建立。在安全域内，新增入口只检查输入并原样执行现有生成流程。
- 07.3 实测：同种子和原点，临时探针数据包只改废弃传送门结构集的 spacing/separation 为 1/0。JFR 捕获 2876 次来自 `RuinedPortalStructure.findGenerationPoint` 的 `getBaseHeight` 调用，5 块 FULL 完成，四条边界最大差均为 0，正常保存退出。控制台在全新零帧世界拒绝猪向 X=2147483600.5 的传送，随后成功把它传到 X=16.5。探针数据包、JFR 和日志位于临时目录 `g1-structure-07`。
- 产物：候选 mod SHA-256 `DD3598080788974E86BB50229D6479F0A3752A8E6E356C61F9099334CD7C39A2`，安装到 26.3-A FarLands，沿用 06 的 fork。无包或存档格式变更。

## 大跨度传送时切换目的帧

- **paused**（08）。共享基线 `9d65715`，受跟踪文件干净，保留未跟踪 `frame-check-9TupJL/`；安装件沿用 07。其余战线维持原有关闭或暂停边界。

- **paused**（08）。历史共享基线 `9d65715`，当时的安装件沿用 07。边界为预切换目标帧实现；恢复条件为有带运行标记的新世界，并按 08.2 固定种子和坐标重新验收。
- 08.1 完成定义与运行前预期：命令目标先解析为绝对位置，近域执行原路径；远域在目标区块请求前完成目的帧事务，非阻塞且有界重试，超时只拒绝本次传送。成功落点绝对误差每轴小于 `1e-6`，输出 `tp-far` 的起终点、原点、staged 和耗时。不得改包及存档格式。
- 08.2 验收预期：JDK 25 构建成功；26.3-A 配套 fork、种子 1729、全新世界，控制台验证帧内、`2^31`、相对/局部坐标和失败恢复；固定远帧重跑 `testgen=134217727,0` / `seam=2`，应完成 5 个 FULL、4 条边界，且无 `Size must be positive`。核对版本、安装哈希，中文提交根因与实测数据。测试工具均为仓库外探针。

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **closed（≤67,108,863 方块）** | 超出该范围需 W 系列（宽键/长坐标载荷） | **真实客户端 60M 实测通过**：地形渲染、拆/放方块、门两半联动、红石、生物攻击、掉落物物理与拾取全部正常。关键修复：`SectionPosPatch` 误注释、删除越权 `LevelSetBlockMixin`、禁用会破坏渲染的 `BoundingBoxPatch`、远域方块更新直发、实体攻击/拾取回退、世界边界在远域视为界内。默认指纹 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526` 未变 |
| **W：ChunkPos 2048b / SectionPos 2560b** | **paused** | 边界：停止全局 long 化；重启条件：用户重新立项 | 身份层已有；运行时键仍 64-bit（ChunkPos referrers 260、SectionPos 172、BlockPos 1646）。W0 结论：真正的天花板是 BlockPos 打包 long，不是 ChunkPos.pack（后者本就 32+32） |
| **F3/UI（26.4 风格调试屏 + 配置/设置页）** | **closed** | 只修回归 | 双栏分组架构、中文化、侧车/书签/F3+C/生成器栏、分组开关、缩放/分行/CPU-GPU；设置分常规/调试屏幕；字体计划已移除（用户自备资源包） |\n| **Y-C2（远 Y 生成）** | **paused** | 边界：CWG 前 Y 保持 320；重启条件：CWG 立项 | Y-C1 存储/band 已验 |
| **CWG 噪声** | **paused**（用户明确后置） | 重启条件：用户下令 | 无 |
| **pre118 噪声** | **paused** | 等待立项 | 无 |
| **post118 噪声** | **paused** | FOLD.01–05 已关闭；按本页 post118 第一轮的采样对照条件恢复 G1 形态兼容 | 两种折叠、零帧 NBT、三桶地形和远域帧／缓存键回归 |
| **UI（G2 移植）** | **paused** | 边界：仅编译验证；客户端可启动但未逐屏点验 | `TitleScreenMixin` 等 |
| **滑动原点 int 移植** | **paused** | 边界：房主 tick、列票据与存档地址适配已接入；重启条件：本机 JDK 25 运行 `:mod:compileJava` 并取得结果 | 两个独立 JDK 测试通过；已核对 26.3 缓存 JAR 的相关 int ABI 和 mixin 注册 |
| **B1：帧传输** | **paused** | 边界：仅 FrameChange / FrameAck 和日志。重启条件：用户运行 `:mod:compileJava` 并安排游戏内收发验收 | 26.3 缓存 JAR 的 codec 与处理入口已用 javap 核对，变更 Java 源文件通过 JDK 25 javac 编译。实机预期：同 section 无发送；首次建立帧及 X/Y/Z 原点变化每次各广播一次；客户端逐包记录并回 ACK；错序只告警，写包失败只记录 |
| **B3a：服务端切帧** | **paused** | 边界：BE、POI、计划 tick 的事务与非超平坦入口已实现并离线验证。重启条件：用户运行 Gradle，再在带版本标记的固定种子新世界验证带状态切帧与复读。 | 干净区域实机通过（tag `moving-origin-clean-area-ok`）。两份 26.3 Loom JAR 的 JDK 25 独立编译与状态迁移回滚夹具通过，见 B3a · 11。 |
| **B3b · 02：切帧光照** | **paused** | 服务端光照迁移与同 tick 重发已通过离线验证。重启条件：安排带运行版本标记的固定种子新世界验收。 | 两份 26.3 Loom JAR 上 JDK 25 编译及光照读值、包数据、重叠键和回滚夹具通过。 |
| **B3b · 03：窗口半径、切帧滞回与重发预算** | **paused** | 边界：代码和离线验证已完成；重启条件：用户运行 Gradle，并用带版本标记的固定种子新世界核对视野、切帧频率与补发日志 | 两份 26.3 Loom JAR 上 JDK 25 编译及现有窗口测试通过 |
| **B3b：客户端应用帧** | **paused** | 边界：单机干净超平坦的原地重键、追踪中心、补发和渲染平移已实现。重启条件：用户运行 Gradle，再安排有版本标记的固定种子新世界，检查静止切帧及高速飞行。 | 门槛①、②通过两份 26.3 Loom JAR 的 JDK 25 独立编译。门槛②通过环形槽位及八叉树离线检查，待实机验收。 |
| **B3a：存档地址边界** | **paused** | 边界：区块存档与持久票据地址已接入。重启条件：用户运行 `:mod:compileJava` 并安排游戏内存盘和重载验收 | JDK 25 独立编译、离线 Mixin 变换和存储探针通过。见 B3a · 05。 |
| **B3a：X/Z 地址适配** | **paused** | 边界：从服务端运行时帧取得 X/Z 偏移，当前使用零偏移帧；Y 偏移固定为 0。重启条件：用户运行 `:mod:compileJava` 并安排实机注入验收。 | 26.3 JAR ABI 与 JDK 25 独立编译通过。独立验证了正负偏移、int/long 越界、G2S2 键、worker 上下文和自检开关。 |
| **滑动原点坐标框架** | **closed** | 独立坐标转换已验收；玩家位置接入另轮立项 | JDK 21 编译并运行 `LocalFrameTest` 通过，覆盖 10,027 组方块坐标、负坐标对齐、int/long 越界及原点切换；`MovingOriginTest` 通过 |
| **Y 轴窗口（三轴无限）** | **paused** | 当前 Y 偏移固定 0；在 2^31 存档与切帧验收后启动 | 用户 2026-12-02 决定保留三轴无限目标 |
| **M5-lite：远域生成采样** | **closed** | 逐点实现退役，保留插值、坐标传播与 P2 可选桥。 | 06 的构建、服务端探针及安装哈希。 |
| **结构键帧换算** | **closed** | 结构起点、引用与存在性缓存的跨帧查找 | 旧包离线复现，26.3 fork 与两份 Loom JAR 各 25 项断言通过，Gradle 构建及安装验收通过 |
| **实体存档坐标** | **closed** | 存档边界与启动帧 | 见实体存档坐标 01 |

## 加载前瞻 01

- **closed**（构建、覆盖安装、提交）。起点 HEAD `14b552b`，已跟踪文件无改动，保留已有未跟踪文件。实例原安装件 SHA-256 为 `DAD8B292C5876E97D3156E6C9788B4467F8AE841DBFA147C94B56BE68EDABBA8`。
- 实施前预期：连续运动形成前瞻，传送和换维清空速度历史，玩家与加载中心保留两格 section 安全边界。加载票据预算按速度分档并服从上限，每 100 tick 输出队列与客户端收发指标。构建成功后覆盖安装并核对哈希，以中文提交。
- 默认单人 clean-switch 路径增加水平加载窗口，避免原窗口加载器被该路径绕过。前瞻距离使用 `clamp(speed × 40, 0, radius / 2.0)` 个 section。速度是最近 20 tick 的水平位移向量均值的模，沿方向投影后对各分量向零取整，欧氏距离超过 `radius - 2` 时回退到玩家列。运行帧迁移同步平移票据索引和采样基准。
- 每 tick 新增票据上限按慢速、中速、高速分别为 3ms/32 列、6ms/48 列、12ms/96 列。阈值为低于 0.1、高于 0.5 格/tick；飞行直接走高速档。默认配置上限为 12ms/96 列，显式属性独立限幅。窗口外释放票据，原版跟踪视野内由原版补货。
- `[Load]` 默认开启，`farlands.load.log=false` 关闭。字段为水平速度、窗口半径、窗口内缺失的 FULL 列数、dispatcher 忙标志加并行池未完成批数、上一 tick 发出的列包数、最近采样的客户端已加载列数（缺样为 -1）、限幅后的票据入队时间预算。
- 临时探针核对了速度分档边界、飞行、上限和多方向的前瞻约束。26.3 fork 上，基线和候选构建各用一个新世界，种子 1729，固定点 (50, -29) 的 motion-blocking 高度均为 63。候选日志有 `a2-v1` 和 `load=lookahead-v1`。两次均 flush 后停服并核对 region 文件。
- JDK 25 下 `gradlew.bat --offline :mod:build` 成功。覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，构建件、冒烟件与安装件 SHA-256 同为 `BFD65A295CA452300565C70529B76D8EB00F9229F34AA90951A24F3006D99B94`。
- 图形客户端疾跑效果验证 **paused**。独立服冒烟覆盖启动和保存。恢复条件为在固定种子的新单人世界中沿固定路线实测，比较基线与候选的可见区块缺口、`[Load]` 和 tick 耗时，并核对传送与换维首帧的速度。

## 并行 worldgen · 01

- **closed**（调度移植、验证与安装）。开工基线为 HEAD `12b5662`，已跟踪文件干净，保留已有未跟踪文件。原安装包 SHA-256 为 `00BFB058325054D7CA9470BB74615A171F6B1A3943590CDA7ECDA02CFC0130FA`。
- 完成条件为 26.3 仅 worldgen dispatcher 默认进入全局池，关闭开关和光照均走原版。预期相交的 ±2 区域互斥，远隔批次可同时运行，异常记录一次并重新抛出，切帧门在调度器交接和工作池排队或执行期间保持关闭。验收依据为 26.3 字节码、构建、运行标记、调度断言及安装哈希。固定种子 1729 新世界先用串行基线记录固定点地形，再只改变并行开关重复。

- 26.3 `ChunkMap.<init>` 在 @315 和 @335 分别传入 `worldgen` 和 `light`。`scheduleForExecution` @1 读取 `TasksForChunk.tasks`，@33 执行 `allOf`，@42 登记补货。生成批次改为入全局池后立即补货。每个 dispatcher 独立持有坐标锁表，锁按 x、z 顺序获取，最后一个使用者释放后回收。
- `FrameSwitchGate` 沿用生成队列、holder 与保存检查。并行开启时也检查调度执行器是否静止，覆盖 `lambda$pollTask$0` 从 @1 取批到 @19 调用注入方法的交接。批次在提交前计入 `hasWork()`，释放坐标锁后才减计数。
- 仓库外 Fabric 夹具在 26.3 安装目录的 fork 上验证：中心相距 5 列时两批可重叠执行，相距 4 列时互斥，光照与关闭开关时保持串行。工作线程名称和优先级符合预期，调度器排空后仍能看到执行中的池批次。注入失败后日志仅一条，工作线程抛出原异常，同一区域随后能继续调度。
- 两个独立的新普通世界均使用种子 1729、零帧、4 个可用处理器，先串行后默认并行。运行标记分别为 `a2-v1 parallel=false workers=0` 和 `a2-v1 parallel=true workers=2`。主世界方块列 (50, -29) 的 motion-blocking 高度均为 63。两次均执行 `save-all flush` 并正常停服，磁盘 region 的 (3, -2) 槽均有数据。图形客户端疾跑飞行和加载吞吐未测。
- `gradlew.bat :mod:build` 成功。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装件与构建件 SHA-256 同为 `DAD8B292C5876E97D3156E6C9788B4467F8AE841DBFA147C94B56BE68EDABBA8`。

## 切帧按需补发 01

- **paused**。代码、离线验收和覆盖安装完成。剩余边界为图形客户端往返飞行与画面光照，重启条件为在固定种子新世界取得基线与往返切帧日志。开工时 HEAD 为 `066f38e`，已跟踪文件干净，原安装包 SHA-256 为 `B259459307C75D39950F67B7FEE6112A73A62CA8F349BEF497622860EBA100C0`。
- 完成条件：默认只由客户端重键丢列触发补发，保留上一帧尚未完成且仍被追踪的请求；开关恢复遍历全部追踪列；每次客户端成功应用帧打印实际保留和丢弃数。预期无丢列的默认切帧补发队列为空；光照夹具在不收补发包时保留天空光和方块光；构建成功后覆盖安装并核对哈希。往返飞行的图形验收需在种子 1729 的新世界先记录固定点地形、版本标记和光照读值。
- 旧路径每次切帧把全部追踪列加入整包补发。默认关闭这次遍历，沿用客户端以绝对列回报丢列、服务端按当前帧排队的路径。`-Dfarlands.frame.bulkResend=true` 恢复旧行为。`[Frame] resend-plan` 记录开关、保留数、丢弃数及 epoch，服务端同一 epoch 的切帧与补发日志用于核对队列。
- 仓库外队列探针覆盖默认无请求不发送、已有请求跨帧、丢列请求恢复发送、过期清理、发送上限及开关恢复整批入队。26.3 fork 上，Fabric 加载原安装包和新构建包，光照探针在固定点 `(133,10,-71)` 按列差 `(7,-3)` 平移后再移回，两次运行的方块光和天空光均为 `9 → 9 → 9`，全程无补发包。该结果验证现有重键能独立迁移保留列的采样值，光照补发策略本轮维持原样。
- `gradlew.bat :mod:build` 成功。覆盖安装至 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，构建件与安装件 SHA-256 同为 `778A342FA296A2A721E98242867F5935B8F7683ED49DB56CFA4478730242DF21`，安装件字节码含新开关和日志。

## 重进世界诊断开销 01

- **closed**（诊断热路径、构建与安装）。共享状态为 HEAD `f775233`，已跟踪文件干净，原安装包 SHA-256 为 `8FFCA8536A20BD6DA9BCC7676291C5C8720B7119868187E2E90977EADA96DC25`。用户日志显示坐标检查计数随 tick 持续增长，写盘期间连续报告回读。
- 开工前的完成条件：默认无两类检查的计数、回读及日志；统一开关下每 1000 次坐标转换和每 256 次区块写入抽查一次，回读仅在 IOWorker 上进行；两次切帧门检查至少相隔 10 tick。以采样边界、零帧逐位一致、Gradle 构建、安装哈希及版本标记作为验收依据。
- 无界面存读盘验收预期：使用种子 1729 新建普通世界，记录绝对列 (3, -2) 内固定点 (50, -29) 的地表高度及启动标记。用同一 JAR 保存、退出并重开，预期高度相同，两次启动均有 `perf=frame-diagnostics-v1`，默认两类计数日志均为零。
- 默认跳过两类诊断的计数。统一开关 `farlands.frame.diagnostics` 启用两者，两个独立开关仍各自可用。存储日志的 `written` 是抽样位置对应的累计写入序号，`n`、`region`、`sidecar` 统计通过的回读样本。读盘位置校验保留。
- 切帧需求仍由滞回边界判断。越界后每个维度的切帧门扫描至少间隔 10 tick，实际切帧依据同 tick 的门结果。补发有 3 ms 循环预算、每 tick 最多发送 8 列，空队列直接返回。
- 仓库外 Fabric 夹具使用 26.3 安装目录的 fork。默认模式计数为 0，主线程直接写 256 次也不触发回读。开启后坐标日志位于 1000、2000，区块日志位于 256、512，分别在 I/O worker 成功验证 region 和 sidecar。零帧整数边界、偏移帧换算、保存并 flush 后重读的 NBT 均通过断言。安装包字节码确认 10 tick 限流位于切帧门调用之前。
- `gradlew.bat :mod:build` 成功。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装件与构建件 SHA-256 均为 `B259459307C75D39950F67B7FEE6112A73A62CA8F349BEF497622860EBA100C0`。用安装件副本无界面启动、flush、停服并重开，运行标记与预期一致，地表高度两次均为 63，两类计数日志均为 0。图形客户端重进的帧时间与 tick 时间未测。

## 实体存档坐标 01

- 共享状态始于 HEAD `a80ba8f`，已跟踪文件干净。游戏原 JAR SHA-256 为 `3367F17828FF59FB3DB8456D8DB621D32C28371F80D54082ADA458886FE790EA`。保留已有未跟踪夹具和提示文件。
- 开工前的验收定义为磁盘 Pos 与实体列使用绝对坐标，重进先建立运行帧再一次性解码。玩家与一个生物的绝对位置误差各小于 1e-6，零帧原值逐位保留，缺原点每维度一条 warn。验收依据为 26.3 javap、Gradle 构建、安装哈希和运行断言。使用固定种子 1729 的新世界，先记录固定点地形统计和版本标记。
- `PlayerDataStorage.save` @26 调用 `Entity.saveWithoutId`，后者 @38/@56 写载具或实体的运行时 Pos，@92 单独写 Rotation。现于玩家 NBT 写盘边界转换 Pos。`PrepareSpawnTask.start` @115 解码位置以申请局部票据，`Ready.spawn` @112 加载玩家，@135 按准备阶段的位置与角度落位。两个阶段各自读取原始绝对 Pos 的副本，落位后断言。
- `EntityStorage.storeEntities` @116/@127 原来将局部列写入 Position 与 region 槽，`loadEntities` @29 也按局部列读，反序列化 @205 加载实体。现将磁盘槽、Position 和空列缓存改用绝对列，解码 Pos 后将局部列交给只索引内存 section 的 `EntitySectionStorage` 所在管理链路。`SerializableChunkData` 的 legacy/proto 小写 entities 原未被 `FramePositionTags` 遍历，现与 Passengers 一并转换。
- `ServerLevel.<init>` 原在返回时读取追踪位置，运行帧仍从零开始。现于 @184 取 DataFixer 时建立运行帧，早于 @239 构造 EntityStorage 和 @313 构造 ServerChunkCache。原点文件用 `frame-v1` 区分运行帧与旧三字段追踪位置。缺文件时每维度记录一条 warn，随后用零帧。旧版偏移帧中写出的局部记录缺少来源帧，无法可靠还原。集成服务器的客户端直接继承帧元数据。
- 仓库外探针在种子 1729 的新世界中，固定绝对点 (50.25, -28.75) 在零帧与偏移帧 (3, 0, -2) 下的 motion-blocking 地表高度均为 63。版本标记为 `entity-save-v1`。冻结的猪写到绝对列 (3, -2)，磁盘 Pos 为 (50.25, 65.5, -28.75)，独立进程重开后局部 Pos 为 (2.25, 65.5, 3.25)，绝对误差为 0.0。玩家经实际 PlayerDataStorage 写出绝对 Pos (50.25, 69.5, -28.75)，Rotation 为 (27.25, -12.5)。
- `gradlew.bat :mod:build` 输出 `BUILD SUCCESSFUL in 7s`，有既有 Unsafe 和重映射告警。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装文件与构建件 SHA-256 同为 `8FFCA8536A20BD6DA9BCC7676291C5C8720B7119868187E2E90977EADA96DC25`。
- 玩家读档使用带 raw sampler bridge 的 26.3 Loom JAR。仓库外探针运行真实 `PrepareSpawnTask.start` 与 `Ready.spawn`，跳过图形连接及等区块环节。恢复局部 Pos (2.25, 69.5, 3.25)，绝对位置断言误差 0.0，Rotation 两个 float 的原始位均一致。图形操作已停止，完整客户端重进仍未验证。图形复验恢复条件为在隔离世界中完成进服、保存退出和重进，核对客户端画面与服务端断言。

## 结构键帧换算 · 01

- 共享状态基于 HEAD `9847fa3`。跟踪文件干净，已有未跟踪提示文档与离线夹具。服务端在生成任务空闲后执行重键事务。生成 region 使用局部列键。每列的结构引用与每维度的存在性缓存分别保存。
- 完成条件为零帧保留原版键和查找次序，正负 X/Z 位移后起点绝对列不变，FEATURES 与 Beardifier 均请求当前 region 内的局部列。验收涵盖读写、缓存、切帧抽查与回滚、移除 EMPTY 回退、Gradle 构建及安装哈希和时间。
- 26.3 中 `ChunkAccess.structureStarts` 以结构类型为每列的内部键，`StructureManager.setStartForStructure` 在 @3 委托给该列。`ChunkGenerator.createReferences` 在 @82 打包局部列并在 @176 写入引用。`StructureManager.fillStartsForStructure` 在 @35 解包、@59 按当前 region 取列，`applyBiomeDecoration` 在 @143 直接调用它，Beardifier 经谓词版 `startsForStructure` 调用它。旧引用键在切帧后仍按局部列解包，因此会越过 region 的依赖半径。
- 写入和载入起点时绑定绝对列，结构引用写入绝对列，遍历时从绝对列还原局部列。`StructureCheck.checkStart`、`tryLoadFromStorage`、`onStructureLoad`、`incrementReference` 的打包点依次为 @1、@218、@1、@1。缓存和 @77 的按盘查询走绝对列。非零帧重新计算依赖局部坐标的推断，零帧沿用原版推断缓存。
- `SerializableChunkData.read` 在 @627 安装起点、@642 读取并按距离筛选引用。按绝对列筛选，起点几何按现有 `ChunkX/ChunkZ` 所表达的保存帧恢复。切帧在原有区块迁移阶段平移结构几何与 Jigsaw 连接点，保留事务阶段顺序。现有检查阶段抽查一个有效起点及其归属列，失败回滚。有样本时记录 `[Frame] structure column ok`，成功切帧标记为 `repair=structure-keys-v1`。
- 离线夹具加载实际构建产物，由 Fabric Loader 0.19.5 应用 Mixin，未启动游戏。种子 1729，固定中心列 `(102,-87)`、起点 `(103,-87)`。旧安装包在首轮位移后复现 FEATURES 的 `Requested chunk unavailable during world generation`。新包分别在游戏目录的 26.3 fork 和两份 Loom JAR 上通过 25 项断言。帧差依次为 `(100,-90)` 和 `(-173,209)`，Beardifier 样本位型保持 `bec45f75`。断言涵盖实际 region 查找、缓存和区域扫描、NBT 读回、Jigsaw、结构抽查与故障回滚。夹具仅在仓库外用作验收探针。
- `gradlew.bat :mod:build` 输出 `BUILD SUCCESSFUL in 7s`，`compileJava` 和 `remapJar` 均成功，7 项任务中 3 项执行、4 项已最新。仍有既有的 Unsafe 和重映射告警。`26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar` 已覆盖，修改时间由 2026-12-02 14:35:50.986 更新为 2026-12-02 14:56:07.441（UTC+8），SHA-256 与构建产物一致，为 `99270915b99b89a76472d424f2f9b9ef1828cf6eeb44969988db60f97d09bf1f`。
- 实机续验以种子 1729 的全新普通地形世界为准，固定绝对列记录零帧版本标记、结构起点及整列地形指纹，再核对连续切帧与 FEATURES 推进。早期已在非零帧写盘的引用可能混用旧帧坐标，现有记录无法可靠推断每条引用的来源帧。`ChunkPos.pack(int,int)` @2–15 的现有 64 位布局限定每轴有符号 32 位。

## B3a · final 字段写入

- 完成条件：核对 26.3 字段修饰符，离线编译，验证 final 写入和反向恢复，并检查写入失败时的去重、阈值及发布闸门。
- 共享状态（HEAD 382d572）：服务端先准备写入与断言，再应用、检查和发布。BE、POI、实体及列索引共用一次事务。客户端复用 BE 迁移，失败列可走卸载及补发。
- 本轮状态：**paused**。边界：已修复字段写入和可恢复失败路径，待用户运行 Gradle；实机重启条件为使用带版本标记的固定种子新世界，复核带幽匿监听器的切帧。
- 验收：两份本地 26.3 Loom JAR 均通过 JDK 25 独立编译，各有 5 条 `Unsafe` 内部 API 告警。离线夹具验证引用、int、long、double 和普通字段写入，实际 `BlockPositionSource.pos` 的 record 写入限制，Δ=(-6,0,-1) 的位置源替换及原引用恢复，以及失败对象按身份去重、第 10 个仍处理后续写入、第 11 个中止和逆序恢复。JDK 25 也会输出 `Unsafe.objectFieldOffset` 运行时弃用告警。
- 服务端完成写入扫描后若有必需字段失败，保留旧帧并回滚，避免发布混用两帧的坐标索引。第 11 个失败对象提前结束扫描。客户端列事务失败后用旧坐标卸载并请求补发，遮挡图字段失败时重建渲染状态。

## B3a · 11：带状态切帧

- 完成条件：提交新帧前抽查 BE、POI、计划 tick 坐标按 Δ×16 平移，保留记录数、调度时间和优先级，失败逆序回滚。验收依据为 26.3 javap、JDK 25 编译及用户后续实机日志。
- 共享状态（HEAD 60b061a）：干净区域已经实机验收。服务端在 tick 入口暂缓切帧直到 holder、任务、光照和实体门通过。POI 读写已有绝对地址转换，脏回调按当前帧重算。

- 事务写入顺序：房主和实体段 → 区块身份 → 票据 → BE 与方块事件 → POI → 方块及流体 tick → 光照与追踪。发布前执行坐标自检。失败按逆序恢复，日志含 `ok=false`、epoch、Δ 和各阶段耗时。成功用 `repair=state-v1` 标记。
- BE：`LevelChunk.getBlockEntity` 在 1/19 读取 live/pending 表，`updateBlockEntityTicker` 在 34 读 ticker 表。 `BlockEntity.getBlockPos` 在 1 读 `worldPosition`，`BoundTickingBlockEntity.getPos` 在 4 读取 BE 位置。特殊引用包括折跃门 `exit_portal`（`saveAdditional` 18/24，`loadAdditional` 20/45）、蜂巢 `flower_pos` 与蜂实体 `bees[].entity_data.flower_pos/hive_pos`、测试方块 `errors[].pos`、幽匿催发体 `cursors[].pos`、幽匿感测体及尖啸体的监听器位置和当前/候选振动位置、潮涌核心 `effectBlocks`、嘎枝之心 `emitterTarget`。结构方块 `structurePos` 和渲染盒 `localPos` 是相对量，UUID 引用和用户自定义载荷保留原语义。
- POI：`SectionStorage.unpackPendingLoads` 在 44 调用 `getNow`，在 61/71 读取并解包列键，在 83 消费 packed payload。已完成的请求重键并复制平移 payload。仍在读盘/解码的 future 会推迟切帧，持 `loadLock` 复查后执行事务。`setDirty` 在 46/50/53 把 section 键转换为列键。`PoiRecord.pack` 在 5 读取位置，`hashCode` 在 1/4 读取并哈希位置，因此也重建 `byType`。`SectionStorageFrameMixin` 已覆盖 `getOrCreate` 54 和 `lambda$unpackChunk$1` 12 的脏回调，按当前帧恢复新 section 键。region 读写仍由同一 mixin 转为绝对列。
- Tick：`LevelChunkTicks.schedule` 在 1 读取去重表，`scheduleUnchecked` 在 1 读队列，`unpack` 在 1 读取 pending 表并在 71 置空。`LevelTicks.addContainer` 在 6/29 读取两套列索引，`updateContainerScheduling` 在 5/8 从 tick 位置生成列键。保持类型、延迟、触发时刻、优先级和子顺序。 `LevelTicks.tick` 在 67 清理临时队列，切帧发生在 `ServerLevel.tick` 入口。
- 入口：服务端和客户端共用切帧开关，普通地形也进入现有帧协议。客户端保留列复用 BE 位置迁移，避免仅因含 BE 将列送往重载。保留单机未公开、房主唯一实体、等待传送 ACK、区块任务/写盘、票据、光照等闸门。
- 离线验收：两份 26.3 Loom JAR 上 JDK 25 编译通过。夹具按 Δ=(7,0,-3) 验证 BE、POI 哈希索引、已完成 POI 读请求、pending/queued/proto tick、下一次触发索引、逆序恢复及 BE 标签双向转换。没有运行 Gradle、客户端或服务端。

## B3b · 门槛②：渲染切帧

- 完成条件：纯 X/Z 切帧保留重叠 RenderSection、网格、dispatcher 与遮挡图，平移渲染原点和坐标索引。预期稳定窗口内无待重编译段时 rebuilt=0，关闭 renderShift 恢复原重载。验收证据为 26.3 javap、JDK 25 编译和用户安排的实机画面及日志。
- 共享状态（HEAD 62f08c8）：客户端在包队列帧边界重键区块与光照。渲染环形索引以坐标取模，遮挡图有异步全量任务；dispatcher 编译任务持旧帧区域，提取器另有脏段环。
- 实现：`ClientRenderShift` 将 X/Z 局部坐标减去帧差，平移渲染环、脏段环、遮挡等待键及八叉树分支边界。保留 RenderSection.index 与遮挡图数组下标。相机排序基准和捕获视锥同步平移。默认开启 `farlands.frame.renderShift`，关闭则走原重载。
- 26.3 字节码：`RenderSection.setSectionNode` 在 1 调用 reset，在 6 写 sectionNode，在 44 写 renderOrigin，在 81 写 bb。`RotatingSectionStorage.getValue(III)` 在 25/36 对 X/Z 取模，`getSectionIndex` 在 14 完成线性下标；迭代器 hasNext 在 11–14 用 length-1，平移用完整 forEach。`SectionToNodeMap.get` 在 1 读 index，`Octree.Branch.visitNodes` 在 9–12 读取绝对包围盒。
- 工作队列：`runTask` 在 67 调用 doTask、76 标记完成，两处提交入口都受 worker 门控制。`CompileTask.doTask` 在 18 读 sectionNode，85 读创建时捕获的 region，100 编译；旧帧待执行任务改按新坐标标脏。原网格继续绘制。仅丢失列的 section 重置；丢列导致遮挡拓扑变化时请求原版异步图更新，旧图继续使用至发布。
- 验收：JDK 25 对两份 26.3 Loom JAR 独立编译通过，离线验证半径 0/2/7、负坐标、跨环宽、零差值及连续平移的槽位身份，并验证八叉树根和分支包围盒原地平移。探针已移除。Gradle 由用户运行，实机画面与日志待验收。

## M5-lite · 02：切帧后的结构地形适配

本节记录历史回退。结构键帧换算已撤除该回退。

- 本轮状态：**paused**。边界：离线验收完成。重启条件：用户运行 Gradle，再按下述固定种子条件做实机验收。共享状态（HEAD 506359c）：TERRAIN 使用原版 region，直接依赖包含半径 8 的 STRUCTURE_STARTS。切帧会迁移区块位置，结构引用仍使用生成时缓存的列键。
- 完成条件：缺失起点时仅 raw Beardifier 回退为空；可用起点及无 raw 路径调用原版。诊断默认关闭。验收为 26.3 javap、JDK 25 离线编译及后续用户实机验证。实机预期：种子 1729 固定列的全新世界，先记录零帧版本标记和地形指纹，切帧后失配列记录 center/radius/missing 并完成 TERRAIN，零帧同列指纹与基线逐位一致。
- 离线验收：两份 26.3 Loom JAR 上 JDK 25 独立编译通过。离线夹具验证无 raw 路径及 raw 可用路径返回原版实例，缺失起点返回 EMPTY，其他异常原样传播，作用域在返回和抛出时清除。诊断开关两档符合预期，开启时记录 center=(2, -3)、radius=8、missing=(34, -3)。静态核对确认无 raw 时仍以相同实参调用同一原版方法。实机整列指纹待验。

## M5-lite · 01：26.3 远域密度与表层

本节为历史逐点实现记录，已由 06 的纯插值路径取代。

- 完成条件与预期：固定种子、固定 X/Z 的新世界中，近域开关两档的区块指纹逐位相同，关闭后近远域均与旧路径相同。打开时，远域按绝对 X/Z 逐点采样 finalDensity，表层和含水层的噪声得到同一绝对坐标。以运行 JAR 版本、补丁标记、坐标与密度/高度/流体及表层指纹记录验收。本轮不跑游戏，Gradle 由用户运行。
- 共享状态：在 HEAD d8c92ef，运行时帧仍为零，B3a 切帧保持暂停。26.3 Loom JAR（hash.452767092-v2）由生成 worker 创建同一 NoiseChunk，随后运行填充、表层和 carving；三个阶段共享其采样器。已有 P2 坐标上下文为线程局部，旧路由须保留。

- 26.3 远域条件：运行时 X/Z 帧任一原点非零，或任一绝对区块起点落在闭区间 `[-2,147,483,584, 2,147,483,568]` 外。区间按 16 个区块内方块与两端 64 格采样余量计算。Aquifer 最远的表面探测为中心再向外 3 个区块，中心可位于本区块前一列。零帧读取宽 ChunkPos 的真实值。采样边界保持 long，传给噪声时转 double。Y 仍以本分支现有高度域为准。
- 密度依据：`NoiseBasedChunkGenerator.buildTerrain → supplyAsync` 发布坐标，`doFill(NoiseChunk, ChunkAccess)` 读取 `NoiseRouter.finalDensity()` 后调用 `DensitySampler.Bound.sampleVolume(DensityVolume)`。`Bound` 的两个体积入口改用原版 `sampleVolumeNaive`，`InterpolatedFunction$Sampler.sampleValue(SamplerContext, int, int, int)` 直接调用 `input.sampleValue`。`WideSamplerPatch` 接入普通、XZ/XYZ shifted 和 ShiftB 的 X/Z 转 double 位置。旧 P2 体积路径及其原有 point X 行为在关闭 raw 时保留。补丁修订为 18。
- 表层依据：`lambda$applyCarvingMask$0` 调用 `MaterialSystem.topMaterial(..., DensitySamplerSet, BlockPos, boolean): Optional`，由调用点用 `try/finally` 发布该列。正常地表构建沿用同一 worker 范围。`MaterialRuleContext$1/$2.getAsDouble()` 和 `MaterialSystem` 的九个 `Noise.get(DDD)F` 调用在远域取绝对 X/Z。
- 含水层依据：26.3 的构造器收 `DensityVolume`，`computeSubstance(IIID)` 以 int 网格计算，并以 `BlockPos.asLong(III)` 暂存中心。旧 `AquiferLatticePatch` 的构造描述符已失配，旧 `AquiferContextPatch` 在此类只命中随机工厂桥。远域通过 `NoiseChunk` 的 `Aquifer.Config.create` 接入 64 格对齐的相对网格，继续用原版含水层；采样还原真实方块坐标或 16/64 格粗坐标。不同 int 坐标视图共用同一个 NoiseChunk 时关闭采样器的 int 键缓存。
- 末地依据：26.3 内置 `end/islands` 将主岛径向密度交给 `DistanceToPointFunction$Sampler.sampleValue`，外岛交给 `EndIslandFunction$Sampler.sampleValue`。外岛按绝对 X/Z 除 8 计算，以 26.3 内核从 -100 起算；离线与原版私有 `getHeightValue(SimplexNoise, int, int)` 对过四组位型。内置路由的 gradient 与显式 slice 都只用 Y，自定义数据包的横轴 gradient 和 slice 本轮未迁移。
- 改动文件：
  - 坐标与 worker：`FarProjection.java`、`FrameCoordinates.java`、`WideIdentity.java`、`NoiseBasedChunkGeneratorWideOriginMixin.java`。
  - 密度：`NoiseChunkWideMixin.java`、`DensitySamplerBoundWideMixin.java`、`InterpolatedDensitySamplerWideMixin.java`、`WideSamplerPatch.java`、`FarLandsPatcher.java`。
  - 表层：`SurfaceWide.java`、`MaterialSystemRealCoordsMixin.java`、`MaterialRuleContextNoise2dMixin.java`、`MaterialRuleContextNoise3dMixin.java`。
  - 含水层与末地：`FarAquiferHelper.java`、`AquiferWideSamplerMixin.java`、`EndIslandMath.java`、`EndIslandFunctionSamplerMixin.java`、`DistanceToPointSamplerWideMixin.java`。新增 Mixin 注册在 `farlands-world.mixins.json`。
- 离线验收：JDK 25 `javac --release 21 -proc:none` 编译 206 个 Java 源文件；本机 26.3 上 10 个 Mixin 目标变换，通过 4 种噪声叶子双轴 ASM 调用检查。近域对原版、开和关均得 `0x41600000`；非零帧合成缓冲按预期为 `5/8/11/14`，恰好调用 4 次点采样。表层验证放缩与异常退出后的父作用域恢复；Aquifer 验证 16/64 格采样及正负接缝的 3×3 X/Z 网格。探针仅离线运行并清理，没有启动游戏。

## B3a · 01：切帧前结构审计（`ac94ab6`）

- 完成条件：同段无切帧，三轴跨段时所有服务端坐标索引在同一 tick 切换。抽 3 个已加载列，以新原点逆算，须等于旧帧换算的绝对键。日志覆盖键迁移、实体平移、光照/POI/计划 tick 清理和自检，另记录 POI 与计划 tick 的清理数量。验收证据为 Gradle 编译和固定种子新世界的版本标记、切帧日志及服务端继续运行记录。本轮仅做静态审计。
- 共享状态：`javap -p -c` 核对本 worktree 的 Loom 26.3 JAR（`hash.452767092-v2`）。三张 ChunkMap 表是 `Long2ObjectLinkedOpenHashMap`，可按原迭代顺序重建。另有 `toDrop`、`chunkTypeCache`、`nextChunkSaveTime`、`chunksToEagerlySave`。Holder 的 `pos` 实际声明在 `GenerationChunkHolder`，且为 final。已完成的 chunk 另有独立的 `ChunkAccess.chunkPos`。
- 暂停依据：`ChunkMap.scheduleUnload` 在 `thenRunAsync` 前将旧键捕获进 Runnable，`lambda$scheduleUnload$0` 用旧键重排卸载或执行 `pendingUnloads.remove(long, Object)`。迁移 map 后回调会跳过原计划的卸载清理。生成任务也持有 final `pos` 和 `StaticCache2D`，调度队列持有按 long 键索引的 Runnable。
- 迁移方案的前置条件：先明确异步任务与其坐标域，再按 `localNew = localOld - delta` 同步重建列键与票据派生索引。票据的 active/deactivated 表、强制加载集合、距离传播状态以及玩家票据队列必须一致。`TicketStorage.packTickets()` 还需要在现有保存边界使用绝对键。实体需同步更新空间索引与追踪状态，方块坐标按 `-delta * 16` 移动。列键只含 X/Z，Y 轴还依赖 `LevelHeightAccessor.getSectionIndexFromSectionY` 的垂直索引语义。
- 目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L ok=true/false`。本轮无切帧耗时数据。

## B3a · 02：卸载回调与切帧边界（`ac94ab6`，2026-12-01）

- 本轮定义与预期：以同一个 `ChunkHolder` 对象为删除条件。旧键仍匹配时移除该对象；旧键被另一对象占用且原对象已换键时只移除原对象；原对象已离表时返回 `false`。重排卸载仍经原保存 future。验收证据为 26.3 JAR 的调用点及描述符、JDK 25 编译、上述分支的独立检查。完整 B3a 仍按 01 的三轴与实机验收条件。
- 共享状态与注入点：`javap -p -c ChunkMap` 中 `pendingUnloads` 共五处引用。构造器初始化，`updateChunkScheduling` 按 long 键取回，`processUnloads` 按 long 键入表，`hasWork` 判空，`lambda$scheduleUnload$0(ChunkHolder, CompletableFuture, long)` 条件删除。只替换最后一处的 `Long2ObjectLinkedOpenHashMap.remove(JLjava/lang/Object;)Z`。回调重排仅把捕获的 long 传给下一次回调；回调后续的光照清理和保存冷却键从 `ChunkAccess.getPos()` 取得。
- 静止门待接入 `ServerLevel.tick(BooleanSupplier)` 开头：`pendingUnloads`、`unloadQueue`、`pendingGenerationTasks`、`activeChunkWrites`，以及生成调度器、holder 生成引用和保存 future 都需排空。任一在途则本 tick 保持旧帧、推迟数加一，下 tick 重算。原版 `ChunkMap.hasWork()` 也检查已加载的 `updatingChunkMap`，不能直接用作静止门。
- 列键与 holder：三表按迭代顺序以 `oldKey - (dx,dz)` 重建，并同步处理 `toDrop`、保存索引与 `ServerChunkCache` 快取。选用 `@Shadow @Final @Mutable` 更新 `GenerationChunkHolder.pos`，保留 holder 对象及其 future、监听器引用。阻塞在独立的 `ChunkAccess.chunkPos`：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取 region 写键，`SerializableChunkData.copyOf` 从同一 getter 取快照列，`write` 写为 `xPos/zPos`；读取也以传入坐标选 region。只重键会分离查找键与 chunk 身份，一起改 getter 会把局部地址传给写盘。
- 距离与票据：`DistanceManager` 的 `playersPerChunk`、`ticketsToRelease`，以及加载/模拟/自然生成传播与 `PlayerTicketTracker.queueLevels` 要同帧迁移。票据需要重键 active/deactivated 与强制列集合；`TicketStorage.packTickets` 经 `forEachTicket` 直接将两张 live 表的键 `ChunkPos.unpack` 后交给 CODEC。持久票据要有独立的绝对坐标读写边界。
- 实体与垂直索引：`Entity.setPosRaw` 同步更新三份位置并调用 `EntityInLevelCallback.onMove`，`setPos` 另重算包围盒；批处理需要让 `PersistentEntitySectionManager` 的空间段、`chunkVisibility` 和 `chunkLoadStatuses` 同步，再平移 `TrackedEntity.lastSectionPos`。Y 向还需局部高度视图，因 `LevelChunk.getBlockState` 调用 `getSectionIndex`，`LevelHeightAccessor.getSectionIndexFromSectionY` 用 `sectionY - getMinSectionY()` 取数组下标。
- 清理与自检待接入：先排空 `ThreadedLevelLightEngine` 的 `lightTasks` 和调度器，再清光照并按段计数。POI 清理需处理 `SectionStorage.pendingLoads` 与脏列；计划 tick 清内容并计数，按新列重新注册 `LevelTicks` 容器。切帧后抽最多 3 个已加载列，检查新旧帧还原后的绝对键，失败携带 epoch、origin、玩家局部坐标和采样键。目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L deferred=K ok=true/false`，另记 POI 和计划 tick 清理数。
- 最小替代方案：运行时索引走局部坐标，保留现有格式，以显式边界转换将读写、票据快照及生成输入继续映射到绝对坐标，并为 Y 提供局部高度视图。生成输入同样共享 chunk 身份，`NoiseBasedChunkGenerator.buildSurface` 直接调用 `ChunkAccess.getPos()`。在允许这些坐标适配前，切帧保持暂停。
- 本轮结果：JDK 25 以 `--release 21 -proc:none` 对新增 mixin 独立编译通过。临时检查用 fastutil 实表验证三种对象身份分支，通过后移除；`javap` 核对目标唯一、注入描述符与注册项吻合。未运行 Gradle 或启动游戏。

## B3a · 03：X/Z 地址适配（2026-12-01）

- 共享状态：`MovingOriginTickMixin` 当前更新的是窗口跟踪原点，供列票据、`farlands-origin.txt` 与 B1 广播使用；现有列键仍是全局 int。旧 G2 写盘先减后加窗口原点，磁盘永久键等于快照列。运行时坐标帧从零开始，本轮保持零偏移。
- 预期：`copyOf` 的 G2 侧车使用绝对键，快照仍供原版写盘；生成 worker 捕获绝对输入并在原局部 chunk 写回；独立检查覆盖非零偏移和越界，不启动游戏。
- 26.3 Loom JAR（`hash.452767092-v2`）的 `javap -p -s -c` 签名为 `static SerializableChunkData copyOf(ServerLevel, ChunkAccess)` 和 `ChunkGenerationTask scheduleGenerationTask(ChunkStatus, ChunkPos)`。前者唯一调用 `ChunkAccess.getPos()` 取得快照列，RETURN 将单独换算的绝对键交给 G2 侧车。后者将局部位置传给 `ChunkGenerationTask.create` 构造局部 holder 缓存。生成适配点选在 `NoiseBasedChunkGenerator.buildTerrain` 唯一的 `CompletableFuture.supplyAsync(Supplier, Executor)` 调用，worker 执行时使用捕获的地址和原 `ChunkAccess`。
- 验收：JDK 25 `javac --release 21 -proc:none` 独立编译 163 个 Java 源文件。临时探针验证含负数的两轴往返和越界，确认默认和显式 `true` 各输出 `[Frame] adapter ok n=1000`、`n=2000`，`false` 跳过往返，越界仍抛带数值异常。合成快照列 `(-7,9)` 在零偏移帧写入同名永久列，在原点 `(5000000000,-4000000000)` 写入 `(4999999993,-3999999991)`，读回 Y 仍为 `-3`。worker 上下文检查、`LocalFrameTest`、`MovingOriginTest` 和 `StoreRoundtripTest` 通过。Gradle 与游戏内注入验收待跑。
- 切帧前剩余边界：侧车读回/原版 region 策略及持久票据；静止门和同 tick 的运行时帧、chunk/holder 身份与列票据索引迁移；地表、carver、结构与特征等生成输入各自的绝对坐标接入。非零帧的实际地形采样还须确认运行 JAR 启用了 `WideSamplerPatch`（`-Dfarlands.sample_wide=true`），并核对其覆盖范围。B4 处理局部 Y 高度视图。

## B3a · 04：X/Z 真切帧的范围审计（2026-12-01）

- 定义与验收证据：单人、和平、该 level 只有房主一个实体，Y 偏移为 0。有非玩家实体或有效的旧帧任务时，保留旧帧、累计推迟次数，下一 tick 重试，连续第 101 次推迟告警一次。满足静止门时，在同一 tick 完成迁移并发布新帧；抽 3 个已加载列，逐轴验证新键加 delta 等于旧键。验收需 Gradle 编译和固定种子新世界中的版本标记、推迟日志、切帧日志及继续运行记录。本轮核对 26.3 Loom JAR（`hash.452767092-v2`），只取得静态证据。
- 静止门依据：在 `ServerLevel.tick` 开头按 level 全域保守检查 `ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 均为空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。再检查 holder 的 `task`、`generationRefCount`、`generationSaveSyncFuture` 和 `getSaveSyncFuture()`，覆盖已出队、仍等 future 的工作。另需检查光照队列、POI 读写及实体加载；`getAllEntities()` 经 `LevelEntityGetterAdapter` 只读可见实体，房主唯一性须查实体管理器的 `sectionStorage`，并核对 `chunkLoadStatuses` 的 `PENDING` 状态与 `loadingInbox`。
- 同 tick 顺序：以旧帧换算房主的绝对位置，算出候选 origin 与 X/Z delta。静止门通过后，依次平移房主的三份位置和包围盒、更新空间段与追踪基准；重键 `updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 及 holder/chunk 身份，并更新列缓存和保存索引；重键 `playersPerChunk`、距离传播、`ticketsToRelease`、`tickets`、`deactivatedTickets` 与强制加载派生集合；清理并计数光照、POI 和方块/流体计划 tick，重新注册 tick 容器。前三个位置字段可从 `Entity.setPosRaw` 核对，该方法还会立即调用 `levelCallback.onMove`。计划中的 final 实例字段替换使用 `@Shadow @Final @Mutable`，包括 `GenerationChunkHolder.pos` 和 `ChunkAccess.chunkPos`。本轮无 final 字段修改。
- 暂停依据：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取写入键，`SerializableChunkData.copyOf` 从同一 getter 取快照坐标并经 `write` 写为 `xPos/zPos`。`ChunkMap.scheduleChunkLoad → readChunk` 直接把请求键交给 region，`RegionFileStorage` 用该键定位文件和槽。例：原点 X 增加 1 后，绝对列 `(10,4)` 的局部键为 `(9,4)`。现有读写会访问原先绝对列 `(9,4)` 的槽。只在写端保留绝对键也无法让读端命中。B3a · 03 的侧车写入仅转换了侧车键。`TicketStorage.packTickets` 同样直接序列化两张票据表中持久票据的键，`fromPacked` 原样打包。
- 其他待闭合边界：`MaterialSystem.buildSurface` 从 `ChunkAccess.getPos()` 取区块起始 X/Z 供生物群系和材料规则使用，当前绝对坐标适配位于 `buildTerrain` 的 worker。`ThreadedLevelLightEngine.updateChunkStatus` 经 dispatcher 入队，须明确光照清理与重建的同步边界。POI 须处理 `SectionStorage.pendingLoads`、`dirtyChunks` 及写盘坐标。`LevelChunkTicks.removeIf` 只遍历运行队列，清理计数还须包含 `pendingTicks`。
- 目标日志 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`。计时覆盖静止门、迁移和三列自检；失败异常需包含 epoch、delta、新旧键及逆算值。
- B3b 接续条件：B3a 补齐服务端坐标边界后，客户端在 epoch 边界应用原点与房主位置，再切换 chunk 缓存和渲染状态，完成后回 ACK。用一次 X 或 Z 跨段验收，并核对旧帧移动包与待发 chunk 的处理。

## B3a · 05：存档地址边界（2026-12-01）

- 完成条件：两轴按绝对列决定后端，包含 ±2^27；原版文件名和槽均使用绝对列。超界完整 NBT 只写侧车，缺文件走空块路径。持久票据按帧往返，live 表保持局部。自检以落盘字节为准，每 100 次成功写入打印累计计数。
- 预期证据：26.3 Loom JAR（hash.452767092-v2）的 javap 调用点与签名，JDK 25 独立编译，临时数据验证非零帧的近域、边界外侧车、缺文件和字节不一致。Gradle 由用户运行，本轮不启动游戏。
- 共享状态：原版 IOWorker 按 region 键合并排队写入，读入口可从待写缓存返回。自检必须在实际写入后直接读槽；旧 G2S2 只有 section，独立的 G1S1 侧车供远 Y 窗口使用。运行时帧为零，跟踪窗口原点不用于这里换算。
- 字节码入口：`ChunkMap.scheduleChunkLoad(ChunkPos): CompletableFuture<ChunkAccess>` 在偏移 2 调用 `readChunk(ChunkPos): CompletableFuture<Optional<CompoundTag>>`；`isExistingChunkFull` 也在偏移 31 调用该入口。`ChunkMap.save(ChunkAccess): boolean` 在偏移 149 调用 `write(ChunkPos, Supplier): CompletableFuture<Void>`。文件名取自 `ChunkPos.getRegionX/Z`（右移 5），`RegionFile.getOffsetIndex` 用两个 `getRegionLocalX/Z`（低 5 位）计算槽号。
- 票据：`ServerChunkCache.<init>` 在偏移 144 绑定本维度的 `TicketStorage` 保存类型。编码先用 `packTickets(): List` 获取快照，再转换绝对列；读取先换算回局部列，再调用 `fromPacked(List): TicketStorage`。int 域保留原版 `chunk_pos` int 数组，超出 int 时以 `{x: long, z: long}` 表示。普通保存与 flush 都在调用线程编码快照，普通保存的文件写入异步，原版调用没有静止门。
- 结果：JDK 25 独立编译 171 个 Java 源文件；八个目标类的离线 Mixin 变换和 `fromPacked` 静态桥验证通过。临时数据从局部 `(9,4)` 命中绝对 `(32,-1)` 对应的 `r.1.-1.mca` 槽 992；远域 `(5000000009,-3999999996)` 反复替换一个 `.g2c` 文件，缺失返回空，全部 NBT 元数据和 Y 往返正确。验证了两轴阈值、字节不匹配报错、旧 G2S1/G2S2 section 容器测试和 int/long 持久票据往返。默认自检实测 `[Frame] storage ok n=100 written=100 region=50 sidecar=50`，显式 `false` 无该日志。
- 范围与后续：普通列的 G2 双写已移除。G1S1 仍负责既有远 Y 窗口。完整区块读取使用 `.g2c`，既有 `.g2s` 缺少恢复完整区块所需的状态和元数据，未作迁移。只转换区块列键和 NBT 顶层 `xPos/zPos`，块实体、计划 tick、结构等嵌套坐标的跨帧重定位留在切帧前置工作中。Gradle 和游戏内验收待跑。

## B3a · 06：X/Z 同 tick 切帧的启用边界（`d8c92ef`，2026-12-01）

- 完成条件与预期：单人集成服务端、和平难度，该 level 只有房主一个实体，Y 偏移固定为 0。另有实体或旧帧工作时保持旧帧、累计 `deferred`、下一 tick 重试，连续第 101 次告警一次。静止时同 tick 依次迁移房主位置、包围盒和插值历史，三张 ChunkMap 表和 holder/chunk 身份，距离与票据索引，最后清理并计数光照、POI、方块与流体计划 tick。验收须包含 Gradle 编译和固定种子新世界的版本标记、推迟与切帧日志、三列键断言及保存重进。用户已确认 X/Z 地址适配实机累计 4000 次换算。本轮只查源码与本工作树的 26.3 Loom JAR（`hash.452767092-v2`）。
- 静止门字节码：`ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 判空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。`ChunkTaskDispatcher.hasWork()` 只检查调度器和优先队列，另查 `GenerationChunkHolder.task`、`futures`、`generationRefCount`、`generationSaveSyncFuture` 以及 `ChunkHolder.getSaveSyncFuture()`。`ServerLevel.getAllEntities()` 最终读 `LevelEntityGetterAdapter.visibleEntities`，还需查实体段及待回收/待加载状态，光照和 POI 也各有独立队列。
- 迁移字节码：`updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 均为 `Long2ObjectLinkedOpenHashMap`。两个身份字段为 `GenerationChunkHolder.pos` 与 `ChunkAccess.chunkPos`，均是 `protected final ChunkPos`，计划以 `@Shadow @Final @Mutable` 写入。`Entity.setPosRaw` 写 `position`、`blockPosition`、`chunkPosition` 后立即调用 `levelCallback.onMove()`，`Entity.setPos` 另重算包围盒。`DistanceManager.runAllUpdates` 还消费距离传播、holder future 更新及票据释放状态。`TicketStorage` 的两张表为 `tickets` 与 `deactivatedTickets`。迁移需同时维护相应派生索引。
- 运行时反例：`LevelChunk.getBlockEntity(BlockPos, EntityCreationType)` 直接查 `blockEntities` 与 `pendingBlockEntities`。`LevelChunk$BoundTickingBlockEntity.tick` 继续从块实体取 `getBlockPos()` 查询状态。例：绝对 X=160 的箱子在 X 原点加一段后应由局部 X=144 查询，单改 chunk/holder 身份会留下 X=160 的箱子键。箱子不参与 `getAllEntities()`，即使房主唯一且队列全部排空也会触发。B3a · 05 的顶层 NBT 转换也无法补齐这些键、块实体位置与结构数据。
- I/O 与后续生成反例：`SectionStorage.tryRead` 和 `writeChunk` 分别在偏移 18 和 51 将输入列直接交给 POI 的 `SimpleRegionStorage`。`EntityStorage.loadEntities` 在偏移 29 同样按输入列读实体文件。清缓存后仍会访问旧帧下的另一绝对列。`MaterialSystem.buildSurface` 在偏移 11、18、25 用 `ChunkAccess.getPos()` 的局部列取区块起点，现有绝对坐标适配作用于 `buildTerrain` worker。静止门只约束切换时已有的工作，后续 POI/实体加载及地表生成仍会使用错位的输入。存档重进也需明确房主位置的边界，`Entity.saveWithoutId` 写当前 `position()`，`MovingOriginStorage` 当前只持久化跟踪原点。
- 失败处理：选同 tick 回滚。进入写阶段前准备可恢复的旧状态，全部步骤和抽样通过后再发布运行时帧与 epoch。失败恢复旧状态后抛错。若恢复无法完成，需要明确禁止保存受影响的玩家与维度后才能启用。`MinecraftServer.runServer` 在崩溃后仍调用 `stopServer`，后者调用 `PlayerList.saveAll` 及 `saveAllChunks`，仅抛错会让半迁移状态进入保存路径。本轮未接入迁移或回滚。
- 自检与日志口径：在实际重键结果中抽最多 3 个 chunk，逐轴断言 `新局部键 + delta == 旧局部键`，失败异常带 epoch、delta 和新旧键。成功或失败均使用 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`。
- B3b：现有 `ClientPacketListenerFrameMixin` 记录后立即回 ACK，原版 `ServerGamePacketListenerImpl.handleMovePlayer` 继续读取包中的 X/Z。服务端按新帧发 chunk 后，客户端须在同一帧边界同步应用玩家位置、chunk 缓存及渲染，再回 ACK。用单轴跨段验证旧帧移动包与待发区块的处理。服务端坐标边界和失败恢复验证是启用条件。
- 结果：运行时帧保持零偏移，未接入切帧代码。未运行 Gradle 或启动游戏。

## B3a · 07：全量重标记的阻塞审计（`d8c92ef`，2026-12-01）

- 完成条件与预期证据：单人集成服、和平、实体段内只有房主。旧帧工作在途或任一数据预检未通过时，旧帧继续运行且 `deferred++`。全部可迁移时在同一 tick 完成 X/Z 重标记。验收需要 Gradle 编译，以及固定种子新世界的版本标记、推迟与切帧日志、三列与一个块实体的键断言、同列保存重进和故障注入回滚。共享状态核对使用本工作树的 26.3 Loom JAR（`hash.452767092-v2`）及 JDK 25 `javap -p -s -c`。
- 生成阻塞：`NoiseBasedChunkGenerator.lambda$buildTerrain$0` 在偏移 286 调用 `buildSurface`，因此地表已在捕获绝对原点的 worker 上。现有 `FarProjection` 上下文只是提供绝对值，`NoiseBasedChunkGenerator.chunkVolume` 仍用 `getMinBlockX/Z(): int` 构造 `DensityVolume(IIIIII)`。末地的 `EndIslandFunction$Sampler.sampleVolume` 从该 volume 读 int X/Z，`sampleValue` 于偏移 7、12 做整数除法，再把两个 int 交给 `getHeightValue`。该 sampler 不在可选 `WideSamplerPatch` 的目标中。绝对列 X=134217728 与 X=-134217728 的方块起点分别为 2147483648 与 -2147483648，转换到 int 均为 -2147483648。B3a · 05 的存档地址能区分二者，这条生成路径不能。在现有适配和密度栈约束下，按原定范围启用会把不同绝对列交给同一个末地采样输入。
- 地表调用：`MaterialSystem.buildSurface` 在偏移 11、18、25 读 chunk 列和两个 int 方块起点，随后把坐标交给 `BiomeManager.getBiome`（279）和 `MaterialRuleContext.updateXZ`（359）。其内部 `BlockColumn` 仍用位置读写原 chunk。现有 `MaterialSystemRealCoordsMixin` 依赖已退役的 `isEpochActive()`，因此 worker 携带绝对原点并未覆盖这些调用。生成恢复时需验证采样用的绝对输入和区块查询使用的局部坐标。
- 块实体与区块存档：`LevelChunk.getBlockEntity(BlockPos, EntityCreationType)` 在偏移 5、23 分别用 `BlockPos` 查 `blockEntities` 和取出 `pendingBlockEntities`，`tickersInLevel` 也用 `BlockPos` 作键，`BoundTickingBlockEntity.tick` 从 `BlockEntity.worldPosition` 经 getter 取位置查状态。按 `-delta * 16` 平移的还有子类型引用，例如 `TheEndGatewayBlockEntity.saveAdditional/loadAdditional` 序列化并读回 `exit_portal`。区块 NBT 还带结构起点、边界框与引用。B3a · 05 只转换顶层 `xPos/zPos`，需明确嵌套持久坐标及读回规则。
- POI 与实体：`SectionStorage` 有 `storage`、`loadedChunks`、`dirtyChunks`、`pendingLoads`，创建与解包时把 section 键捕获到脏回调。`PoiRecord.pack` 保存内部 `BlockPos` 和剩余票数。`tryRead/writeChunk` 分别在偏移 18、51 将列原样传给 region I/O。`EntitySectionStorage` 有 `sections` 和 `sectionIds`，`PersistentEntitySectionManager$Callback` 保存 `currentSectionKey`，`ChunkMap$TrackedEntity` 保存独立的 `lastSectionPos`。`EntityStorage.loadEntities/storeEntities` 需要绝对槽位并处理内部 `Position` 与实体坐标。房主的 `Pos` 另经 `PlayerDataStorage.save → saveWithoutId` 保存，现有原点文件只存跟踪原点。清理这些容器会丢掉未落盘内容，旧磁盘副本无法恢复最新状态。
- 计划 tick：`LevelChunk.getTicksForSerialization` 在偏移 9、17 对方块、流体两类容器调用 `LevelChunkTicks.pack(long)`，该方法同时取 `pendingTicks` 和 `tickQueue`。`SerializableChunkData.copyOf` 在偏移 467 打包并写入 `block_ticks` / `fluid_ticks`。两类都不能整表清空，磁盘可能缺最新条目，也可能还有已执行的历史条目。可丢的是一次执行机会。应保留条目、触发时间、优先级和顺序，平移条目位置并重键 `LevelTicks.allContainers`、`nextTickForContainer`，同时验证本 tick 的临时执行队列为空。
- 静止门依据：`ChunkMap.pendingUnloads/unloadQueue/pendingGenerationTasks` 为空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。`GenerationChunkHolder.task` 为空、`futures` 中非空项已完成、`generationRefCount == 0`、`generationSaveSyncFuture` 与 `ChunkHolder.getSaveSyncFuture()` 已完成。还需确认光照与 POI I/O 没有旧帧工作，实体管理器无待卸载、`PENDING` 加载及 `loadingInbox`，并遍历实体段核对唯一对象为房主。
- 回滚、自检和同步：预检与旧状态快照先于写阶段，回滚恢复旧状态后才抛错。`MinecraftServer.runServer` 的异常路径调用 `stopServer`，后者在偏移 68、231 调用 `PlayerList.saveAll` 和 `saveAllChunks`。成功发布新帧前，从实际新索引抽样，逐轴检查三列 `新键 + delta == 旧键`，块实体按方块坐标检查 `新键 + 16 * delta == 旧键`。现有 Frame ACK 只确认收包，`ClientboundLevelChunkWithLightPacket` 用当前 chunk 键编码，`handlePlayerAction` 直接消费客户端包里的旧 `BlockPos`。服务端直接发布新帧缺少同步边界。目标日志为 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C be=B poi=P entities=E ticks=X deferred=D ok=true/false`。
- 结果：全量重标记暂停。本轮仅记录字节码证据，未接入静止门、迁移、回滚、自检或日志。未修改运行时代码、未清理数据、未运行 Gradle 或游戏。

## B3a · 08：按实施规格复核（`66a749d`，2026-12-01）

- 完成条件与预期：同 tick 完成 §2–§5 后发布 X/Z 新帧，失败时逆序恢复；成功后保存重进仍保留方块实体、POI 和计划 tick。共享状态：运行时帧固定为零，区块适配只换算顶层 `xPos/zPos`，帧 ACK 表示收包。静态核对使用本工作区的 26.3 Loom JAR（`hash.452767092-v2`）和 JDK 25 `javap -p -c`。
- 第 7 步保存边界：`SerializableChunkData.parse` 在偏移 193、217 调用 `SavedTick.filterTickListForChunk`。后者按 tick 的 `BlockPos` 打包列键并与读档区块键比较。例：绝对列 X=10，帧原点 X=1，方块 X=160 的 tick 迁移到局部 X=144。当前写入路径恢复顶层 X=10，嵌套 tick 仍以 X=144 保存。重进时运行时帧为零，解析按列 X=10 过滤并丢弃列 X=9 的 tick。停服保存和普通保存都可能走这条路径。
- 第 3、6 步关联边界：`ClientboundLevelChunkWithLightPacket(LevelChunk,...)` 在偏移 1–14 直接读取迁移后的区块键，`ServerGamePacketListenerImpl.handlePlayerAction` 在偏移 21 读取客户端位置，在 299 将其传入方块操作。现有客户端处理器只记录帧并回 ACK。`SectionStorage.tryRead/writeChunk` 仍用局部列请求 POI region，`lambda$unpackChunk$1` 绑定创建时的 section 键供脏回调使用。
- 最小解阻：在现有区块 I/O 边界随快照捕获帧，对嵌套持久坐标做双向转换，读档过滤前还原到读取帧。为 POI 提供独立 I/O 换算并重绑脏回调。发布前还需要一个让客户端区块缓存和入站坐标同时换帧的同步边界。验收用不同帧下的同一列往返，并注入迁移失败核对停服保存路径。
- 结果：保持暂停。本轮只更新本台账，未接入迁移、回滚、自检或切帧日志，未运行 Gradle 或游戏。

## B3a · 10：干净超平坦区域切帧

- 完成条件与预期：单人房主、超平坦、静止门通过后，同 tick 完成四步迁移。发布前对实际索引检查三列、一段、一票据的逐轴逆算；失败逆序恢复并抛错，旧帧与 epoch 保持原值。验收证据为 JDK 25 独立编译、Gradle 编译和用户后续实机日志。
- 共享状态：HEAD `66a749d`，既有未提交的存档适配与静止门继续保留。当前运行时帧为零，B1 客户端记录与 ACK 已接入。

- 实现：现有门控检查已加载区块的实时及待解包方块实体、POI 记录和脏列及待加载项，以及两类计划 tick 容器。房主跨列时，不满足门控或缺少自检样本则累计推迟。通过后先准备迁移和恢复数据，依次迁移房主、实体段、区块身份、票据。三列、一段、一票据的实际索引逆算通过后发布 X/Z 和 epoch。异常逐项逆序回滚后抛出，记录 `[Frame] switch` 结果。
- 26.3 字节码：`PersistentEntitySectionManager$Callback.onMove` 在偏移 17、66、90 使用缓存段键，130 更新它。`ChunkMap.move` 在 65 读取房主的 `lastSectionPos`。这两份同域字段与实体段一起换帧。剩余边界包括 `ServerChunkCache.getChunk` 在 69 读取旧键快取、`DistanceManager.inBlockTickingRange` 在 1 读取模拟传播索引，以及 `LevelTicks.schedule` 在 9 读取旧列注册。B3b 的 `ServerGamePacketListenerImpl.handlePlayerAction` 在 21 和 299 读取并使用客户端旧帧位置。
- 验证：JDK 25 编译器对三处变更源码和 `FrameCoordinates.java` 独立编译通过。临时离线夹具通过有符号 X/Z 偏移、负 Y 段键、列映射顺序和故障注入后的逆序恢复。Gradle 与游戏内验收待跑。实验路径默认关闭。

## 探针/调试件清单（非交付物）

| 件 | 开关 | 状态 |
|---|---|---|
| `WideChunkProbeMixin`（widechunk 生成/重载） | `-Dfarlands.testgen.widechunk` | 测试用 |
| `WideChunkDebugRenderer`（盒/点云/面） | `-Dfarlands.testgen.widegizmo/wideblocks/widefaces` | 测试用 |
| `ClientDemoMixin`（相机远视） | `-Dfarlands.testgen.clientdemo` | 测试用（C-debug 验收入口） |
| `ClientScreenshotProbeMixin` | `-Dfarlands.testgen.screenshot` | 测试用（本机环境不可用） |
| 各类 testgen 探针 | `-Dfarlands.testgen.*` | 测试用 |

## 不允许的事

- 在 C-real/W 决策未定时开新战线；
- 把调试渲染说成"可玩"；
- 以"代码存在/大概能跑"关闭战线。

## B3a · 09（HEAD `66a749d`）

- 本轮完成条件：门控放行后，同 tick 迁移并在发布前自检。失败按逆序恢复；区块与 POI 写盘用绝对坐标，读档先还原到读取帧。预期固定 Y，保留计划 tick、方块实体及 POI 脏记录。
- 共享状态：运行时帧为零，现有区块地址适配与 B1 通道已接入。保留工作树原有的台账改动；不启动游戏、不运行 Gradle、不提交。

- 结果：存档转换和静止门检查已实现。JDK 25 对全部改动 Java 文件以 `--release 21 -proc:none` 编译通过。离线夹具用两个非零 X/Z 帧覆盖超出 int 的绝对方块坐标，经原版 SavedTick codec 和列过滤保留两类 tick，POI 位置经 BlockPos codec 恢复。夹具已清理。
- 26.3 javap：`SerializableChunkData.copyOf` 在 25 读取区块位置，在 310 读取方块实体 NBT，在 593 返回；`parse` 在 193、217 过滤 tick。`SectionStorage.tryRead` 在 18 调 region read，`writeChunk(ChunkPos)` 在 51 调 write；`getOrCreate` 49/54 和 `lambda$unpackChunk$1` 7/12 捕获段键并传给回调工厂。
- 暂停边界：九步迁移、逆序回滚、自检、切帧日志未接入。客户端区块缓存和服务端交互坐标仍需同步。区块包构造器在 1/9/14 直接取服务端区块 X/Z；`ServerGamePacketListenerImpl.handlePlayerAction` 在 21 取客户端 BlockPos，在 299 直接用于破坏方块。

## B3b · 01：客户端应用帧

- 实施前共享状态（HEAD `b5826e4`）：FrameChange 由服务端作为独立包发送，FrameAck 只记日志；客户端无已应用帧，旧区块仍用旧键。仓库有用户的未跟踪提示文档。
- 预期：之前的包及其延迟光照仅在旧帧执行，之后的包保留在同一 FIFO；缓存按 X/Z 平移，已有可见区块保留，旧网格任务隔离；应用失败时记录并抛错，不发送 ACK。
- 26.3 ABI：`Minecraft.runTick(Z)V` 在偏移 124 清理客户端包队列，先于偏移 258 的客户端 tick。`PacketProcessor.processQueuedPackets()V` 在 23/31 依次取包/处理。`ClientLevel.entitiesForRendering()` 走实体 getter 的 `getAll()`；`unload(LevelChunk)` 与 `onChunkLoaded(ChunkPos)` 重建列的实体 tick 状态。`ClientChunkCache` 使用 `updateViewCenter(II)V`、`Storage.getIndex(II)I` 和 `Storage.replace(ILnet/minecraft/world/level/chunk/LevelChunk;)V`。
- 渲染：`resetLevelRenderData()` 依次调用 `ViewArea.releaseAllBuffers()`、dispatcher `dispose()` 和 graph `waitAndReset(null)`。新 dispatcher 注册带代数检查的网格回调，旧 worker 的迟到回调不进入新图。`LevelExtractor.allChanged()` 重置提取器，正常渲染路径构建 `ViewArea` 并以 `repositionCamera(SectionPos)` 对齐；网格编译随后异步完成。
- 离线验收：两份本机 26.3 Loom JAR（hash.452767092-v2）的七个变更类均通过 JDK 25 `javac --release 21 -proc:none`。临时槽位探针使用真实 `Storage.inRange/getIndex`，分别检查 ±X、±Z 及两轴组合，共 1125 列/份，槽位唯一、绝对列往返一致且 Y 不变。探针移除。Gradle、运行时 Mixin 注入、光照与 GPU 重建仍需验收。
- 余项：ACK 在服务端仅记日志。客户端 FIFO 以服务端发送的独立 FrameChange 为界，标记后误发的旧域服务端数据没有 epoch 可辨认，切帧通知前已发出的客户端移动包也无法撤回。含块实体的有效缓存列会在发布客户端帧前失败退出。

## B3b · 02：切帧光照与可见列重发

- 完成条件与预期：固定种子新超平坦世界，记录运行版本标记及固定绝对坐标的切帧前后光照。服务端同一绝对列的光照保持一致，帧标记后同 tick 发出已发送且仍可发送的可见列完整区块包。两个现有开关都开启时生效。离线验收为 26.3 javap 与编译，实机验收为日志顺序、暗区与日光燃烧行为。
- 共享状态（HEAD 2291458）：holder 和列坐标已迁移，服务端光照段和天光列索引仍在旧帧。客户端重建缓存时逐段复制已有光照。26.3 以追踪视图和待发集合推导已发送状态，普通追踪差分只处理进出视图的列。
- 实现：在光照执行器空闲时，将服务端两层光照索引和天光列元数据纳入原有切帧事务，同时平移玩家追踪视图和待发键。帧标记之后同 tick 对已发送且可发送的可见列发完整 chunk+light 包，原版继续处理待发列。
- 离线证据：两份 26.3 Loom JAR 上三份变更 Java 源文件通过 JDK 25 编译。离线夹具以 (dx,dz)=(1,-1) 迁移两个共享新旧键的列，天光/方块光分别为 7/1 与 8/2，迁移前后服务端查询与 26.3 光照包字节一致，回滚恢复。夹具仅供验证，已清理。
- 实机验收仍待进行：确认同一 epoch 的 `[Frame] send` 和 `[Frame] resend epoch=N chunks=C` 顺序、客户端应用及日光行为。

## B3b · 03：窗口半径、切帧滞回与重发预算

- 完成条件与预期：视距 12 时半径为 16，视距变化后下一 tick 重建窗口。任一适用轴偏离原点超过 2 段才切帧，原点一次对齐玩家当前段。每 tick 最多重发 8 列，日志可追踪待发数量。验收证据为 26.3 ABI、编译和实机日志。Gradle 与实机由用户验收。
- 修改前共享状态：HEAD `322bed6`，受跟踪文件无本地改动。普通路径的窗口为半径 8 的 section 球；超平坦运行时帧按 X/Z 切换，无独立列票据窗口。切换后同 tick 重发所有已发送可见列。
- 实现：每 tick 根据服务端视距取 `max(8, viewDistance + 4)`；半径变化时释放旧窗口列票据并重建窗口。窗口跟踪按 X/Y/Z、超平坦运行时帧按 X/Z 应用两段滞回。选用 8 列/tick 的补发预算，续切时平移、筛选并优先保留旧队列，发送时重新核对追踪与区块可用性。
- 字节码：26.3 的 `PlayerList.getViewDistance()I` 提供服务端视距。`ChunkMap.isChunkTracked` 在偏移 6 检查追踪视图，在偏移 26 排除原版待发列。`getChunkToSend(J)` 提供可发区块。两份 26.3 Loom JAR 上改动类均通过 JDK 25 `javac --release 21 -proc:none`，现有 `MovingOriginTest` 通过。
- 实机验收：先核对运行版本；视距 12 时日志预期 `radius=16`，同轴偏离 2 段不切、达到 3 段后静止门放行即切。每条补发日志的 `chunks` 不超过 8，队列无新增时 `resendRemaining` 降至 0。高速飞行体感和视野边角覆盖待实机检查。

## B3b · 04：高速飞行切帧连续性

- 共享状态：HEAD `f18a3cd`，已有客户端替换缓存路径、服务端平移视图和每 tick 八列补发；工作区有既存未跟踪提示文档。
- 完成条件与预期：现有缓存、槽位数组与可迁移区块保持身份，客户端与服务端追踪中心使用同一坐标帧；切帧把全部已追踪列入队，跨 tick 按时间预算消化。验收证据为 26.3 字节码、离线编译，以及用户在版本标记确认后进行的高速飞行日志与已加载列数记录。本轮无游戏运行。
- 26.3 证据：`ClientChunkCache$Storage.getIndex(II)` @0–22 以 floorMod 计算环槽。`Storage.replace` @13–40 会卸载旧对象，切帧改为直接写槽。`ChunkMap.move` @91–119 比较 section/ignore 状态后可跳过 @191–193 的更新。`updateChunkTracking` @54–61 调用 `applyChunkTrackingView`，其中 @89–109 对同帧视图取差集并保存。
- 离线结果：两份 26.3 Loom JAR 上五个变更类通过 JDK 25 独立编译。环槽公式检查 16788 个目标槽，覆盖正负 X/Z 和跨环位移。Gradle 和实机待验。服务器补发日志的 `clientChunks` 是同服同维度最近一次客户端采样，尚无样本时为 -1。
- 预期实机证据：正常迁移 `discarded=0`，重叠列保留。若没有下一次切帧且仍追踪的列变为可发送，`remaining` 降至 0。另记录持续飞行时 `clientChunks` 是否稳定。

## 门槛① · 客户端重键与切帧计时

- 完成条件：客户端先快照、再清空全部槽位、最后按新键回填；同一引用只保留一次，未迁移列需登记补发。静止切帧应记录客户端 `dropped=0` 和服务端四段耗时之和，补发单独计时。验收证据为编译及固定种子新世界中的版本标记和两条切帧日志。
- 共享状态（HEAD `1135443`）：客户端在 FrameChange 包边界重键，服务端按 epoch 管理跟踪列补发，每 tick 按预算排队发送。工作区已有未跟踪的提示文档。
- 状态：**paused**。三个变更类在两份 26.3 Loom JAR 上通过 JDK 25 独立编译。重启条件：用户运行 Gradle，并在固定种子新世界静止触发切帧，按同一 epoch 核对耗时与 `dropped=0`。

## 门槛② · 补发收敛与传送切帧

- 状态：**paused**。边界为补发实现、传送确认屏障与两端 Y 断言。重启条件为用户运行 Gradle，并提交固定种子超平坦新世界的完整传送命令和前后 Y 值。门槛①保持暂停。本轮从 HEAD `91a692a` 开始，工作树仅有既存未跟踪提示文档。共享状态：补发队列由服务端线程独占，旧帧待确认传送坐标保存在房主连接中。
- 完成条件：停止新增后，失踪列立即丢弃，仍追踪但无法发送的列第三次尝试后退出，日志按数量变化输出；积压满 10 秒仅告警一次。传送确认先于切帧，服务端发布帧前和客户端应用帧后逐次断言房主 Y 值不变。
- 验收证据：离线检查 26.3 传送调用及编译；用户运行 Gradle，并在固定种子超平坦新世界记录运行版本、完整 /tp 命令、玩家 Y、同 epoch 切帧和补发归零日志。

- 离线结果：两份 26.3 Loom JAR 上三处 Java 改动通过 JDK 25 `javac --release 21 -proc:none`。临时夹具检查补发成功、失踪丢弃、第三次失败丢弃、跨帧保留次数、无变化静默、10 秒单次告警和归零，均通过。
- 传送路径：26.3 `TeleportCommand.performTeleport` @187 调用带维度参数的重载。Y 在相对传送时使用原版减法，运行时切帧的 Y 原点为 0。原版 `handleAcceptTeleportPacket` @106 会重新应用切帧前缓存的目标，已通过等待确认消除该交错。实机报告的固定 Y 偏移仍需依据完整命令和实际 Y 值定位。

## 传送 · 01：命令目标坐标边界

- 状态：**paused**。边界为命令目标转换和服务端断言。重启条件为用户运行 Gradle，并用运行 JAR 版本标记、完整命令、目标日志和 F3 三轴值核对。共享状态为 HEAD `294f9f7`，受跟踪文件无改动。运行时切帧原点仅有 X/Z，Y 固定为 0。连接保存局部待确认位置，确认屏障先于切帧。
- 完成条件：数字目标使用目标维度的运行时帧，实体目标保留已有局部坐标。预期 `/tp 110 8 0` 解析为绝对 `(110.5,8,0.5)`，每个成功传送的玩家输出一条日志，三轴绝对误差均小于 `1e-6`。验收证据为 26.3 字节码、独立编译及用户的 Gradle 和实机日志。本轮不启动游戏。
- 离线结果：两份 26.3 Loom JAR 上 JDK 25 `javac --release 21 -proc:none` 均通过。`javap` 核对了位置分支的两个调用点、实体分支的一个调用点，以及 `performTeleport` @187 的维度重载。连接层沿用原版局部位置写入与发包，客户端切帧以旧帧到新帧的差量平移。
- 范围：覆盖 `/tp` / `/teleport` 的位置、实体及坐标朝向分支，和 `/execute … run tp` 的相同入口。相对坐标基于命令源位置，`execute positioned` 自身的坐标解析不在此边界。旁观者传送包只含实体标识，末地和重生是独立路径，出生点设置不移动当前玩家。
- 当前源码可解释未减目标帧的 X/Z 原点，Y 原点固定为 0，尚无证据将实机 Y=8000 归因于二次原点换算。

## B3b · 05：切帧重发失败与距离传播

- 状态：**paused**。边界为距离状态迁移、失败诊断与滞回；重启条件为用户运行 Gradle，并在带 `repair=distance-v1` 标记的固定种子新超平坦世界复测飞行。共享状态为 HEAD `b27cb08`，受跟踪文件无改动，保留既有未跟踪文件。切帧事务重键 holder、票据和玩家列，但距离图仍持旧键。重发在服务端线程执行。
- 完成条件与预期：距离缓存、待传播层级与队列按同一列差迁移，原优先级、队内顺序和回滚状态保持一致。固定种子新超平坦世界中，切帧前可发的在追踪列在迁移后仍可发。同一列偶发失败时，按 epoch 比较切前、切后、重发字段，每帧最多五个失败列。独立验证 Java 编译、距离队列迁移及回滚、±4 不切且 ±5 越过阈值；Gradle 和带版本标记的实机飞行由用户验收。
- 26.3 字节码：`ChunkMap.getChunkToSend` 从 `visibleChunkMap` 查 holder，经 `sendSync.isDone()` 后读取 `tickingChunkFuture.getNow(UNLOADED_LEVEL_CHUNK)`。票据级别经 `ChunkHolder.updateFutures` 的 `BLOCK_TICKING` 门槛间接决定 ticking future，`wasAccessibleSinceLastSave` 是保存使用的历史标志。加载图从 updating holder 取级别并检查 `toDrop`，传播提交后通过 `chunksToUpdateFutures` 刷新 future。既有汇总日志只能确认 null，具体失败分支待实机采样。
- 实现：同一事务迁移玩家列、加载/模拟/自然生成/玩家票据图的 `computedLevels` 和优先级队列、距离缓存、玩家票据队列级别和待处理键，以及加载图依赖的 `toDrop`。已有 holder 和对象引用队列保留身份。静止门等待旧键票据回调排空。失败日志以新帧键关联切帧前后快照，每 epoch 仅输出前五个不同失败列。滞回为大于 4 段，保留 `delta`。
- 离线验收：本地 26.3 Loom JAR 上三处源码通过 JDK 25 `javac --release 21 -proc:none`。临时夹具使用原版传播图核对跨零位移、重叠键、优先级、同级 FIFO 和回滚，覆盖三轴 ±4／±5 边界。夹具已清理。Gradle、实机掉列及门控推迟量待验收。

## B3a · 12：全实体切帧

- 状态：**paused**。边界为服务端已加载实体事务及推迟日志。重启条件：用户运行 Gradle，并在带 `repair=entities-v1` 标记的固定种子新世界复核切帧。。共享状态为 HEAD `8557f70`，受跟踪文件无本地改动。已有未跟踪提示文档和离线夹具。实体段、追踪索引及切帧事务由服务端线程管理。用户报告正常地形行进 500 格期间切帧 0 次。
- 完成条件与预期：遍历全部已加载实体段，按同一 X/Z 差值迁移实体、索引和插值，保留乘骑引用。发布前抽查房主及一个非房主（若存在），失败逆序恢复。门控每 100 个服务端 tick 汇总推迟原因。验收证据为本地 26.3 ABI 和独立编译，以及后续用户在固定种子新世界记录版本、固定绝对坐标、地形基线和切帧日志。
- 实现：遍历实体段，包括未 tick 和不可见实体。平移位置、碰撞盒、插值目标与历史、段键、回调键和实体追踪基准。按实体 ID 索引的映射保留原条目。既有事务在位置、段键或乘骑关系断言失败时逐项逆序回滚。
- 门控：拆分区块卸载、生成、写入等原因。传送待确认、跨维度玩家及旧帧实体加载待处理时推迟。每 100 个服务端 tick 输出各原因的区间计数和本维度累计总数。
- 离线结果：三个变更类在两份本机 26.3 Loom JAR 上通过 JDK 25 `javac --release 21 -proc:none`；核对实体段回调、追踪和插值反射字段。Gradle、游戏内断言、连续切帧及实体存档重载仍待验收。本轮限于已加载实体及其运行时索引。

## 切帧性能与列吞吐 · 01

- **paused**。边界：实现、构建、覆盖安装和离线验收已完成。重启条件：使用 `perf=frame-budget-v1` 启动种子 1729 的全新普通地形世界，固定飞行路线、视距与速度，先记录零帧地形指纹，再采集首帧及稳态分段计时、加载前沿、列补发积压和 defer 原因。完成条件为首帧 <40 ms，后续 <20 ms，全速飞行进入的列在客户端已经加载。
- 共享基线 HEAD `9c9ab92`，2601 列。旧包首帧 274.31 ms、后续样本 88.46 ms，累计 `droppedUnsendable=34`。日志样本在切帧前后可发送，补发时仍在追踪视野内，但票据等级从 31 降到 33–37，`sendSync:done,ticking:unloaded`。原版发送要求 ticking chunk，追踪谓词只检查视野及原版 pending 标记。移除三次失败后丢弃，等待就绪并保留轮转，移出视野或进入原版发送队列时从补发队列移除。
- POI 保留记录身份，切帧更新记录坐标、列键和距离图状态。类型哈希索引延迟到查询或修改时重建。待读 future 保持身份，解包时按读取帧和当前帧换算。距离图在 tick、加载和脏写时都会消耗有效状态，保留其已传播距离和待处理优先级，只迁移键。光照用原生键表重键，保留 `DataLayer` 与底层数组身份，迁移 section 状态和天空光顶部索引。实体段遍历同时迁移发送跟踪状态并校验覆盖。
- 窗口票据新增请求从 8 列变为 3 ms 或 32 列，补发从已有的 2 ms 调整为 3 ms 或 32 次发送。时间在操作之间检查。普通切帧分支由原版玩家区块调度加载，窗口票据预算只影响显式窗口加载分支。旧实机日志中 `ticketDispatcher` 多次主导 defer，实机需要复核生成与发送吞吐。
- 验收探针位于仓库外。26.3 fork 上 Fabric 加载构建 JAR，POI、待读换算、回滚与两个光照层键及数据身份共 17 项断言通过。补发逻辑夹具 5 项断言通过，覆盖持续等待、跨帧保留、恢复发送、过期和 32 列上限。结构夹具 25 项断言通过，Beardifier 指纹 `bec45f75`。独立光照夹具以 2601 列、每列 26 段、4 张数据表计，首轮 269.29 → 51.76 ms，后 19 轮中位数 98.08 → 18.99 ms。该结果只反映合成表重键。
- `gradlew.bat :mod:build` 成功。新版 JAR 已覆盖目标游戏目录，构建和安装的 SHA-256 均为 `3367f17828ff59fb3db8456d8db621d32c28371f80d54082ada458886fe790ea`。端到端时延、满速飞行和近域整列指纹待实机验收。

## 零帧存档与加载界面 01

- 起点 HEAD 777f738，安装件 SHA-256 50232B3DC974061A751D02310B4F4C439765F008F712CD86E9DBFD675B676FE4，已有未跟踪文件保留。
- 验收预期：零帧 region 读写在坐标适配及 NBT 重写之前走原版路径，非零帧保留换算。固定种子 1729 各开新世界、零帧、(50, -29) 高度 63，从关服首条 Saving chunks 到全部维度保存完成，目标 1 秒内。加载界面存在 ClientLevel 时也跳过渲染平移。构建成功、核对安装件及运行标记、中文提交。
- 01A **closed**（实现与轻载无界面验收）。同一 26.3 fork、种子 1729、视距与模拟距离 4、零帧、串行生成，分别新建世界。固定点 (50, -29) 高度均 63，关服产出 region 文件。首条关服 Saving chunks 到 RCON 监听退出的轮询计时为基线 0.603 秒、候选 0.651 秒，均低于 1 秒，未复现重载实机耗时。候选运行标记 `save=zero-frame-v1`，JAR SHA-256 `f9593f0935b914673647d260fdcf54fd0097f36cfcf81b3eb1ee919a4059f195`。超远列沿用现有 sidecar 路由和格式，零帧不做坐标换算。
- 01B **paused**（实现、构建和安装完成，图形验收待做）。预期在 ClientLevel 为空或进入加载、创建、进度界面时跳过平移。检查 26.3 当前界面和加载覆盖层的类名，检查构建产物；画面验收为新建和重进世界时进度界面显示正常。
- 01B 类名探针已用最终 JAR 核对 10 个 fork 界面/覆盖层类，覆盖加载、进度、创建、连接和普通界面。同时验证 XYZ 零帧、零帧 NBT 对象不复制、非零帧坐标往返。客户端以 `minecraft.gui.screen()` 和 `minecraft.gui.overlay()` 读取当前界面，按类名及父类名拦截平移。暂停边界是图形显示，恢复条件是在此安装件上实测新建与重进世界的进度画面。
- JDK 25 `gradlew.bat --offline :mod:build` 成功。覆盖安装到 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，与构建件同为 SHA-256 `C6D76C4AEA87ABD5743ABBFF3C66C0012E8E45E5CC7AEAD3C9FDA1C90E7FFB2A`。安装件副本按 01A 相同参数新建零帧世界，运行标记命中、固定点高度 63、关服写出 region，耗时 0.587 秒。

## 远帧生成并发探针 · 09

- **paused**。测试分支从 c311692 创建，开工时工作树干净。边界为仅在 testgen 显式开启的并发探针。恢复条件为先确定同一生成阶段的可重复指纹，再验证实机疾跑的帧时间、前方余量和切帧推迟。08 在测试分支保持暂停，边界为既有远跳实现及交接文档，恢复条件为安排目标帧交接专项测试。
- 09.1 定义与运行前预期：同一构建、26.3-A 配套 fork、JDK 25、种子 1729、视距/模拟距离 4、主世界绝对区块 (134217727,0)、帧原点 (134217727,0,0)、raw=false。每次全新世界，固定 7×7 FULL，只改变在途请求上限 1、2、4、8。预期运行标记 testgen-inflight-v1、49 个 FULL、中心地表 Y=62、目标网格生成高度/群系指纹一致，正常保存停服。首块及中心完成时间从批次起点计，p95 从单请求提交计。预期并发可能提高吞吐，首块无需同步改善。若指纹变化，单独记录，不能据此验收。仅作为探针，无普通游玩入口变化。
\n- 09.6 补测预期：沿用 09.1 条件、同一 JAR，新世界复跑并发 8。若首轮吞吐收益可重复，两次并发 8 都应明显高于两次串行；分别核对中心和网格指纹。若串行复测自身存在指纹差异，本探针不能单靠指纹归因于并发。

- 09 实测：JDK 25 离线构建通过。六次用构建件 SHA-256 2087EAFFAB2B0CE41A5D3C817309AFE91B2FBF6A13A2B7C527631F50E137F4E9 和 fork SHA-256 EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371，均命中标记、49 FULL、111 次插值、中心 Y=62，保存三维度后停服。下表按执行顺序。并发请求分批提交，批次全部完成后推进到下一批。

| 上限 | 总秒数 | 块/秒 | 首块 ms | 中心 ms | p95 ms | 网格指纹 |
|---:|---:|---:|---:|---:|---:|---|
| 1 | 6.504 | 7.534 | 1249 | 4449 | 192 | 0b5fbd02 |
| 2 | 4.774 | 10.265 | 1222 | 3526 | 384 | 8be46b37 |
| 4 | 4.718 | 10.385 | 1967 | 3702 | 1951 | 8be46b37 |
| 8 | 1.965 | 24.940 | 999 | 1632 | 1056 | 4f6944b2 |
| 1 | 6.668 | 7.348 | 1307 | 4629 | 205 | 8be46b37 |
| 8 | 4.017 | 12.197 | 2050 | 3206 | 2152 | 4f6944b2 |

- 09 判断：并发 8 两次吞吐均高于串行，首块没有稳定变快，p95 上升。六次中心指纹均为 surf=b9216bad2029 floor=7cb4c8e189e1 biome=cd36ea6d0198，串行复测的网格指纹也变了。只读存档比较在 35 对双方都持久化为 FULL 的区块中，串行复测有 13 对 NBT 不同、并发 8 复测有 26 对不同、串行复测与并发 8 复测有 24 对不同。NBT 比较包含区段调色板和索引表示，不能将差异数解释为方块几何差异数。全网格指纹一致性未通过预期，尚未把差异归因于并发，也未用该探针验收疾跑、传送或切帧。日志和存档核对报告位于测试工作树的 build/inflight-experiment。

## 实时预加载背压 · 10

- **paused**。边界为预加载上限实现、离线构建与服务端冒烟已完成。恢复条件为安排固定疾跑路线的图形客户端 A/B，验证上限 0 与 8。基线为干净的测试分支 7fdf33f。09 保持暂停。本轮只引入 Paper 式的在途上限，用 JVM 属性 farlands.load.maxPending 选择。默认 0 保持原有调度。
- 10.1 验收预期：JDK 25 离线构建成功。开启上限后，只约束本模组未达到 FULL 的预加载票据，已达到 FULL 或已随窗口移除的票据不计入。设为 8 时预加载未完成数到 8 后停止投递，完成后可继续投递。实机在固定种子和疾跑路线记录 [Load]、前方可玩余量、切帧推迟和客户端帧时间，再决定默认值。服务端固定远帧 testgen 仅作启动及地形基线检查。

- 10.1 实测：JDK 25 离线构建通过。构建件 SHA-256 2BCF2E49B780463603DA96752211D087070F10F7E1F9FA70FAEEC7F23B4B5477。固定远帧冒烟命中 testgen-inflight-v1，3×3 完成 9 FULL、49 次插值，中心 Y=62，正常保存停服。该模式没有单人房主，未触发预加载上限，不能据此判定疾跑收益。日志在 build/inflight-experiment/10.1-server-smoke。

## 地表密度 getter 复用 · 11

- **paused**。边界为可选缓存实现与四次远帧跑测。恢复条件为采集同一计时窗口内命中率及地表采样成本，验证稳定收益和可重复地形指纹后再考虑默认开启。基线为干净的测试分支 e63ad3d，09/10 保持暂停。只在相同 MaterialRuleContext 内复用已完整计算的 eager 结果，开关 farlands.gen.surfaceDensityCache 默认关闭。
- 11.1 预期：JDK 25 构建通过，同一候选 JAR、种子 1729、新世界、视距/模拟距离 4、远帧 (134217727,0,0)、主世界绝对列 (134217727,0)，grid=7、在途上限 1，只切换缓存开关。均应完成 49 FULL、111 次插值、中心 Y=62，中心指纹一致，正常停服。开启时日志至少证明 eager 入口和首次命中是否实际发生。09 已发现网格指纹基线不稳定，网格差异如实记录。

- 11.2 复测预期：同一构建和条件，反转开关顺序为先开后关，均用新世界。若效果稳定，开启组应再次降低总耗时，中心指纹不变。

- 11 实测：JDK 25 离线构建通过，候选 SHA-256 80CF21145786B353BB2B16CB6F5783BC9FD6905709240611278EB58FAA4F42F6。当前 fork 方法名为 getDensitiesInChunk，返回 DensityGetter。四次 49 FULL、111 次插值，中心 Y=62、中心指纹一致，正常保存停服。开启组均在启动阶段记录 eager computed 和 eager hit，计时窗口内命中率未统计。第一组关 3008.394 ms、开 2816.292 ms，第二组开 3090.593 ms、关 3145.859 ms。关组网格指纹分别为 8be46b37 和 0b5fbd02，开组均为 0b5fbd02。两组总耗时都略降，但两组差幅不同，尚不能确认稳定收益。日志位于 build/inflight-experiment/11.*。无客户端 FPS 或传送测试。

- 11.3 默认开关验收预期：使用已构建 e63ad3d 后的 956b88d 候选，种子 1729、全新世界、固定两个中心 (80,-80) 与 (134217727,0)，分别显式关、显式开。固定半径 2 的 seam 探针严格比较全部五个区块的地表高度、抽样方块、群系与四条接缝。任一预先选定对照不一致，保留默认关闭并分析差异。若都一致，构建默认开启版本，再验证缺省参数与显式 false。

- 11.3/11.4 实测：同一候选共六套新世界，全部完成五个 FULL、四条接缝并正常停服。远帧开关对照地表高度、群系、接缝一致，(134217726,0) 和 (134217728,0) 的方块抽样指纹不同。近帧开关对照在 (78,-80) 有高度及方块指纹差异，与 (79,-80) 的接缝最大高度差由 0 到 3。仅复跑关组，远帧 (134217728,0) 的方块指纹、近帧 (78,-80) 的高度指纹和接缝也发生同样变化。其余差异无法从本轮归因。按预定验收保持默认关闭，保留 true/false 调试开关；恢复条件是在 TERRAIN 完成、FEATURES 之前比较固定坐标的方块和群系，再复核后续阶段。对照文件在 build/inflight-experiment/surface-fingerprint-comparison.txt。

- 11.5 预期：从标签 surface-density-fingerprint-checkpoint 开始，固定 11.3 的两组坐标和种子，分别开关缓存，在全新世界只请求 TERRAIN。逐列记录全部方块状态、群系及生成高度图指纹，任何区块已进入其他阶段则该组无效。需要全部十列对照一致；原 FULL 差异仍单独记录。

- 11.5 实测：标签 surface-density-fingerprint-checkpoint 指向 10be2f6。JDK 25 离线构建通过，同一候选 SHA-256 50658B42BECB2D1F9A67C51DC96176E4EC3B41D4D2D7C42228A0E5397A71A3E9。四个新世界均命中 testgen-terrain-fingerprint-v1、完成五列且落在 TERRAIN 阶段，每次五次插值。近帧 5/5、远帧 5/5 完全匹配，指纹覆盖全部方块状态、全部群系采样格和两种生成高度图。开启组记录缓存命中。对照见 build/inflight-experiment/terrain-fingerprint-comparison.txt。FULL 方块指纹的剩余差异仍待复核，默认关闭，保留调试开关。恢复条件更新为在 FEATURES 后逐方块对照 11.3 的剩余差异。

- 11.6 运行前预期：从干净的 3b50646 开始，同 11.5 固定坐标、种子及冷世界，仅将请求阶段改为 FEATURES。分别开关缓存，要求十列精确指纹一致，再决定是否过默认开启验收。任一组不一致时，同条件复跑关组以测基线稳定性。

- 11.6 实测：同一构建的四次新世界均命中 FEATURES 状态及五列完成标记，每次 21 次插值，近帧和远帧开关对照各 5/5 完全匹配，覆盖先前差异坐标。对照见 build/inflight-experiment/features-fingerprint-comparison.txt。
- 11.7 验收预期：按 11.5/11.6 地形和特征阶段的精确对照，在测试分支修改默认值。用同一新构建、固定远帧和种子、全新世界，只比较省略属性与显式 false。缺省组应报告缓存命中，false 组没有缓存命中。FEATURES 阶段五列全匹配。11.3 的 FULL 差异继续留档，不据此宣称全部最终世界内容一致。

- 11.7 实测：离线构建通过，默认组有缓存命中，显式 false 组无命中；FEATURES 五列指纹逐列一致，均 21 次插值、正常保存停服。默认值在测试分支开启，保留 farlands.gen.surfaceDensityCache=false。地形及特征阶段的默认开关验收关闭；FULL 剩余差异单独暂停，恢复条件是对同一坐标比对 FEATURES 至 FULL 的变化。

## 切帧补发近处优先 · 12

- **paused**。边界为可选队列排序、离线构建与排序夹具已通过。恢复条件为固定种子新世界的图形客户端切帧对照，记录首批补发、队列归零和画面帧时间。基线为干净的 6b6b84e。11 默认开关验收已关闭，FULL 剩余差异单独暂停；09/10 保持暂停。
- 12.1 预期：只改切帧补发队列优先级。开启 farlands.frame.resendNearFirst 后，新积压在发送前按与玩家的区块距离排序，等距保留原顺序。未就绪区块仍回队尾，现有每 tick 的预算照常计。JDK 25 构建通过；固定离线排序夹具验证近处优先、等距稳定、重复请求集合语义和远坐标。真实客户端首批补发与切帧卡顿另测。

- 12.1 实测：JDK 25 离线构建通过。用打包候选里的排序实现验证了近处优先、等距稳定、去重、保留原输入和 int 两端坐标。夹具为 build/inflight-experiment/ResendOrderCheck.java。补发排序开关默认关闭，尚未进行图形客户端验收。

## 并行生成派发背压 · 13

- **paused**。边界为可选并行派发限额、构建和服务端三组对照。恢复条件为出现可复现的并发队列争用或安排实机多轮帧时间对照。基线为干净的 d5b7421，配套安装件已核对。用户报告 12 视距及模拟距离下可跟上疾跑；日志确认运行时 worldgen parallel=false。尚无受控帧时间及补发开关对照，12 保持暂停。
- 13.1 预期：仅在已有 farlands.worldgen.parallel=true 路径限制派发在途数。队列满时保留原队列优先级，腾出一个名额后恢复派发。JDK 25 构建通过；同一 JAR、固定种子 1729、远帧 (134217727,0,0)、全新世界、7×7 FULL、每批八请求，仅比较 farlands.worldgen.maxBatches 取 1 和 4。预期两个设置都到达上限、出现恢复标记、完成 49 FULL 正常停服。性能和指纹只按本轮配置报告。实验默认关闭现有并行派发总开关。

- 13.2 对照预期：沿用同一构建、种子、坐标、全新世界及一批八请求，仅将已有并行派发总开关设为 false。应无饱和或恢复标记，仍完成 49 FULL，记录首块与批量耗时。

- 13.1/13.2 实测：JDK 25 离线构建通过，三个新世界均命中 a2-v2，完成 49 FULL、111 次插值、中心 Y=62、中心指纹一致并正常保存退出。关并行 2405.082 ms／20.374 块每秒，首块 1107.289 ms；并行上限 1 为 2721.349 ms／18.006 块每秒，首块 1367.972 ms；上限 4 为 3211.796 ms／15.256 块每秒，首块 1483.170 ms。两组启用时均记录饱和及恢复；默认组无该标记。三组网格指纹不同，09 已记录串行基线波动。此次未观察到并行派发收益，继续默认关闭，并保留用户已测试的安装件。客户端 options.txt 核对为渲染及模拟距离均 12，启动日志 parallel=false；疾跑表现来源为用户报告。日志位于 build/inflight-experiment/13.*。

## 实例并行设置 · 14

- **paused**。边界为实例配置和 JVM 覆盖通过服务端验收；恢复条件为确认 16/12 客户端日志实际显示 parallel=true，并复跑同路线。基线为干净的 1d5bc6a。客户端 16/12 的日志显示 parallel=false，用户报告可疾跑但余量很小。13 保持暂停。
- 14.1 验收预期：只增加实例全局配置入口，保留 JVM 参数优先。相同 26.3-A fork，新种子 1729 世界、远帧 (134217727,0,0)、固定 3×3 FULL。仅以实例文件开启并行、上限 2，应输出 a2-v2 parallel=true maxBatches=2、完成 9 FULL、正常停服。相同配置下显式 JVM false 应覆盖实例设置。

- 14.1 实测：JDK 25 离线构建通过。全局配置单独开启时日志显示 parallel=true maxBatches=2；相同文件配合 JVM 显式 false 显示 parallel=false。两次 9 FULL、49 次插值、中心 Y=62、网格和中心指纹一致，正常停服。日志在 build/inflight-experiment/14.3-*。

## 恢复移动原点与方向预加载 tick · 15

- **paused**。边界为恢复 tick 入口、验证实际注入与服务端冒烟。恢复条件为固定种子 24/20 图形客户端持续飞行，核对房主 [Load] driver=tick-v2、采样、切帧与前方余量。干净基线 bd77a71。用户反馈 16/12 毫无压力，24/20 可玩、加载稍慢，持续飞行可追上边缘。客户端日志核实同一次会话先后采用 16/12 与 24/20，并行开启且在途上限 2。会话缺少 [Load] 记录，源码及 3705c49 差异确认 tick 注解从移动原点入口移到了健康度采样，原方法无调用者。14 配置入口验收关闭；24/20 持续飞行仍待测。
- 15.1 预期：恢复原移动原点入口，在健康度采样之后调用一次，保留原单人房主/非公开判断。添加 loadDriver=tick-v2 运行标记和房主实际进入预加载路径的一次性日志。离线构建后用独立的固定种子新世界核对注入、标记、远帧生成与正常保存。服务端冒烟不能验收单人切帧。

- 15.1 实测：JDK 25 离线构建通过。运行导出的 ServerLevel 字节码显示 tick 调用采样注入，采样尾部调用移动原点入口一次。独立新世界三维度均命中 loadDriver=tick-v2，远帧 9 FULL、49 次插值，中心 Y=62，保存停服。服务端无单人房主，未实测方向预加载或切帧。日志见 build/inflight-experiment/15.1-restored-tick。

- 15.2 客户端回退：日志确认主世界执行 [Load] driver=tick-v2，并行上限 2。用户报告进入与保存显著变慢，进入后仅零星区块出现。日志显示退出时完成保存并停止，尚无分段证据可归因。恢复安装模组 bd77a71，SHA-256 AB18472E518E7C9379ACC9B61DA73EE90EA168C395C61315A8A7859D5F547561，保留 24/20 和并行上限 2。测试分支撤回运行入口修改，15 保持暂停，恢复条件为在单人隔离新世界测量投递、首次可玩区块及保存队列后再分别启用入口组成部分。日志在 build/inflight-experiment/15.2-client-regression-20261203-163821.log。

## 登录后再放行方向预加载 · 16

- **paused**。边界为登录门槛实现、离线构建和服务端冒烟。恢复条件为其他优化叠完后重新立项，再在固定路线的新世界验证。基线 d32bb73，15 复现与回退保持暂停。24/20、并行上限 2 的新世界实机中，预加载开启组登录约 20 秒仍 25 块，强制关闭组约 15 秒 499 块。世界与起点未完全配对，结论限于本次对照。
- 16.1 预期：重用 9de70c1 的运行入口，只加登录门槛。等待期间不投递外围预加载，要求原版追踪的近处区块可发送，并有足够的本地客户端收块样本；放行一次后恢复原预加载策略。独立服务端冒烟应仍为固定远帧 9 FULL。客户端 24/20 固定种子 12345 新世界验收：先捕获等待、后捕获放行，登录后首批补块不出现此前的 25 块长平台，再测飞行。

- 16.1 实测：JDK 25 离线构建通过，远帧冒烟命中 prefetchLoginGate=v1，完成 9 FULL、49 次插值、中心 Y=62，指纹与先前 3×3 基线相同，正常保存停服。门槛运行仅适用单人房主，服务端冒烟未执行此路径。

- 16.2 客户端门槛于 01:22:17 放行，tracked=49、sendable=49、clientChunks=49。用户报告效果依然极差，决定暂停方向预加载，后续优化完成后再评估。预期本轮在代码内固定停用预加载，保留切帧及并行设置。服务端使用旧 JVM true 参数仍应显示 loadColumns=false，正常生成及退出。实机日志位于 build/inflight-experiment/16.2-client-gate-regression.log。

- 16.3 实测：JDK 25 离线构建通过，带旧 JVM true 参数仍记录 loadColumns=false，远帧 9 FULL、49 次插值、中心 Y=62、指纹与前一轮一致，正常停服。方向预加载保留实现并暂停，切帧入口保留。

## 客户端区块慢帧采样 · 17

- **paused**。边界为计时版构建、服务端冒烟与客户端部署。恢复条件为开始区块交付分段测量。干净基线 dc17a97，16 暂停。只测量，保留发送、生成及上传调度。每两秒汇总客户端已加载、区块包应用耗时、网格编译队列、上传方法的 CPU 耗时和最慢帧内的对应耗时。客户端候选默认采样，可用 farlands.client.chunkTiming=false 关闭。
- 17.1 预期：JDK 25 离线构建通过。固定种子和远帧的独立服务端冒烟仍完成 9 FULL 并关闭预加载。图形客户端 24/20 固定路线应能输出 chunk-timing-v1 及慢帧数据，之后才能判断上传预算是否值得做。

- 17.1 实测：离线构建通过。沙箱阻止 Netty 回环，服务端未生成。
- 17.2 实测：允许回环后，种子 1729，远帧 [134217727,0,0]，3×3 完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，loadColumns=false，正常停服。计时版已部署，SHA256=758F8B75F71BBBCD669106159D231BAEB5124AC2B95A7E487C56D0F1048CA9A9。待客户端验证注入和采样。

## 远 TP 切帧等待 · 18

- **closed**。TP 等待计数已通过实机验收。基线 957749e，17 保持暂停。在 24/20 实机日志中命中 chunk-timing-v1，TP 入队 9.27 秒后被暂停存档取消，staged=false。常规切帧记录包含 genTasks、writes 和 ticketDispatcher。
- 18.1 预期：只加 TP 请求自身的首个阻塞条件计数。固定种子 12345 新世界，24/20，固定路线飞行后向固定远坐标 TP。预期在等待期间和结束等待时记录 tp-gate-v1，保持切帧、存档及取消行为。验收需构建通过及实机取得等待和结尾记录。

- 18.1 实测：离线构建通过。种子 1729，远帧 [134217727,0,0]，3×3 完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，loadColumns=false，正常停服。26.3 A 已部署并校验构建件。服务端冒烟未触发 TP。

- 18.2 实测：26.3 A，24/20 飞行后远 TP 到 (1200000000.5,100,0.5)，命中 tp-gate-v1。入队后 20.42 秒开始准备，约 23 秒完成传送。首阻塞条件累计 genTasks=156、writes=150、ticketDispatcher=102，计数仅包含每 tick 首项。02:42:40 客户端已加载 224 块。

## 远 TP 改在 tick 尾检查 · 19

- **paused**。边界为构建、冒烟与 26.3 A 测试部署。恢复条件为确认两组路线和世界状态可比后重跑，或回到原检查时机开展写入路径分析。基线 33af58c，18 已验收。只改变远 TP 推进相位。预期当前 tick 的原版工作处理完成后再检查，能更早遇到安全切帧窗口。保持安全条件和保存取消路径。以 24/20、种子 12345 新世界、固定路线飞行后远 TP 到 (1200000000.5,100,0.5) 对照，只切换 farlands.tp.tickTail。验收要求正常到达、入队到准备耗时下降、原位置存档和目标加载正常。固定远帧冒烟指纹应保持 baedd782。

- 19.1 实测：JDK 25 离线构建通过。种子 1729，固定远帧，9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，loadColumns=false，正常停服。候选已部署并校验 SHA-256，服务端冒烟未触发 TP。

- 19.2 实测：远 TP 到 (1200000000.5,100,0.5)，21.69 秒开始准备，约 26 秒到达。首阻塞条件 writes=346、genTasks=62、ticketDispatcher=25。上一轮准备前为 20.42 秒，首项计数分别为 150、156、102。本次未观察到改善，单次对照不用于估计稳定差异。到达后约 2 秒客户端已加载 28 块，约 8 秒 283 块。

## 远 TP 区块写入采样 · 20

- **closed**。写入采样通过实机验收。基线 7aee08f，19 暂停，实验恢复 tick 开头。唯一待测变更为写入采样。固定 24/20、种子 12345、新世界、同路线到 (1200000000.5,100,0.5)。预期 TP 等待日志记录此请求期间提交、完成、未完成和最老未完成写入的年龄。回归验收为构建通过、远帧 3×3 指纹 baedd782 和正常停服。实机采样用于区分持续补入和个别长尾。

- 20.1 实测：JDK 25 离线构建通过。种子 1729、远帧 (134217727,0,0)、3×3，9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，正常保存停服。26.3 A 已部署且校验 SHA-256。独立冒烟未触发 TP。

- 20.2 实测：命中 tp-writes-v1，远 TP 到 (1200000000.5,100,0.5)，26.14 秒开始准备，约 29 秒服务端到达。准备前累计提交与完成均为 3662。每两秒采样中 11 次无待完成写入，另两次最老待完成写入为 26、27 ms。首阻塞条件 genTasks=202、writes=190、ticketDispatcher=129、entityLoads=1。采样支持持续提交写入，可见样本无秒级长尾。

## 远 TP 主动保存短暂让行 · 21

- **paused**。边界为离线构建、固定远帧回归与部署。用户确认同一存档重进正常。下一步先完成其他性能优化，再恢复远 TP 调优。恢复时以命令入队到客户端确认到达为口径，目标 5 秒内，争取 3 秒内。基线 882bd83，20 已验收。只在单人房主同维度远 TP 等待准备的前 5 秒延后 ChunkMap 的主动保存批次，保留待保存集合、卸载、显式存档及全部切帧检查。开关 farlands.tp.deferEagerSaves。预期同样的 24/20、种子 12345 新世界飞行后远 TP 中，前 5 秒写入提交量和入队到准备耗时下降。验收含 tp-eager-save-yield-v1、正常到达、保存重进正常，以及固定远帧 3×3 指纹 baedd782。

- 21.1 实测：首次构建缺少接口实现，补齐后 JDK 25 构建通过。种子 1729、固定远帧 (134217727,0,0)、3×3，9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，保存停服正常。26.3 A 已部署并校验 SHA-256。冒烟未进入单人 TP 让行路径。

- 21.2 实测：命中 tp-eager-save-yield-v1。约 4 秒累计提交 0 笔，对照 463 笔。5 秒窗口结束后出现补写，约 8 秒尚有 54 笔，最老 192 ms。16.53 秒开始准备，对照 26.14 秒，单次减少 9.61 秒。约 21 秒服务端完成 TP，客户端确认到达 (1200000000.5,100,0.5)，随后正常保存退出。所读日志未见退出后的重进。

## 飞行区块发送采样 · 22

- **closed**。修复候选的首批发包及飞行采样已在实机验证。基线 a806d1b，21 暂停。只添加服务端发送采样。以 24/20、种子 12345、新世界的同路线直线飞行 30 秒验收，预期每约 40 tick 输出 chunk-delivery-v1，覆盖标记待发送次数、发包数、队列峰值、ACK/配额限制及无候选次数。与客户端 chunk-timing-v1 结合识别发送受限还是上游供给不足。远帧冒烟应保持 baedd782。

- 22.1 实测：JDK 25 离线构建通过。种子 1729，固定远帧 (134217727,0,0)，3×3 完成 9 FULL、49 次插值、中心 Y=62、gridHash=baedd782，正常保存停服。26.3 A 已安装并校验候选。独立服务端未连接玩家，发送探针待实机验证。

- 22.2 实测：41d1294 在首次发送区块时因 farlands_sendTicks 数组为 null 导致 NPE。回滚客户端到 9663969 并核验 JAR 哈希。修复候选把计数改为标量，不依赖数组构造注入，JDK 25 离线构建通过，待玩家连接验证。

- 22.3 实测：修复版在种子 1729、固定远帧 (134217727,0,0) 的 3×3 冒烟中完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，正常停服。26.3 A 部署 JAR SHA-256=9A5D0D47BBE9B4349AA149B14551BDEA2CE97263BB12E36DD37D38539E9E89FD，与回归件相同。备份 9663969。冒烟未有玩家连接。

- 22.4 实测：修复版正常发送首批区块，命中 chunk-delivery-v1 与 chunk-timing-v1。15 个完整窗口累计 marked=1475、sent=1475，ACK、配额与无候选限制均为 0。后段每约 2 秒发送 91–139 块，40 次轮询中 14–22 次队列为空。证据指向进入发送队列前的供给阶段，尚未区分生成、光照和可发送状态。

## 飞行区块就绪分段采样 · 23

- **closed**。区块就绪分段采样已获实机日志验收。基线 e540417，22 已验收。只加生命周期采样。预期在 24/20、种子 12345 新世界按原路线飞行时得到 chunk-ready-v1，分别覆盖请求到 FULL 邻域回调、主线程后处理，以及发送同步等待。验收为离线构建、固定远帧指纹 baedd782、实机首批区块和飞行日志正常。FULL 邻域阶段包含生成、光照和主线程排队。

- 23.1 实测：离线构建通过。种子 1729、远帧 (134217727,0,0)，3×3 完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，正常保存停服。已部署，JAR 哈希与回归件一致。实机分段采样待验收。

- 23.2 实测：chunk-ready-v1 输出 18 组，每组 64 个样本。首组 FULL 邻域回调前均值 1802 ms，最大 3431 ms。后段 15:48:30–42 各组均值约 125–187 ms，后处理均值 0.10–0.20 ms，发送同步均值低于 0.002 ms。后段发送队列每 40 次检查有 16–25 次为空，ACK 和配额阻塞均为 0。下一轮应拆分 FULL 邻域依赖完成前与主线程回调排队。

## 生成并行上限对照 · 24

- **paused**。边界为四次 225 FULL 对照，保留现有并行上限。恢复条件为逐块定位重复基线指纹差异，再验证候选。基线 fe0acbf。种子 1729，远帧及中心 (134217727,0)，各用全新世界，15×15，testgen inflight=24，raw=false。唯一变量为生成批次上限，依次 2、4、8、2。预期能筛出提高持续 FULL 吞吐的档位。要求四次 225 FULL、相同指纹、正常保存停服。只有相对两次基线都有提升的档位进入 24/20 实机评估；客户端尚未验证前只做试验配置。

- 24.1–24.4 实测：a2-v2，11 workers，各完成 225 FULL，pathInterp=336，中心 Y=62，中心指纹一致，正常保存停服。2/4/8/2 批次分别为 54.002/43.695/47.607/42.697 FULL/s，gridHash=ec44d82b/6099b1b9/0ddbe918/71a0c678。同一 2 批次的整网格采样也不同。此项无法归因到提高并行上限，两个候选均未超过两次基线，未部署。

## 重复基线逐块指纹 · 25

- **closed**。逐块指纹探针已验证，仅 JVM 开关启用。基线 fdf6577，24 暂停。只增加探针输出，预期两个独立新世界分别输出 225 个定位指纹。种子 1729，中心及远帧 (134217727,0)，grid=15，inflight=24，批次上限 2，raw=false。逐坐标比较地表、海床和群系，确认指纹是否再次分叉。两次均应正常保存停服。

- 25.1–25.2 实测：离线构建通过；两次各 225 个唯一匹配坐标，正常保存停服。gridHash=da8b93f2/c5d3c16c，中心一致。24 块地表高度指纹不同，其中 20 块海床高度也不同；225 块群系指纹相同。23 个差异位于局部 x=4–7，另一个在 (0,6)。这是高度图指纹差异，未比较实际方块。下一步在这些坐标分别校验高度图与方块扫描结果，再用串行对照判断并行是否相关。

## 方块与高度图重复对照 · 26

- **closed**。四轮离线对照验收完成，探针仅显式启用。基线 c5c59d9，25 已验收。固定种子 1729、远帧及中心 (134217727,0)、15×15、inflight=24、raw=false、上限 2。四个全新世界按并行、串行、串行、并行运行，唯一变量为并行开关。预期每次 225 FULL，记录实际方块状态 SHA-256、按原版谓词重算的逐列高度指纹及现有高度图。记录组内差异与正常停服。

- 26.1–26.4 实测：离线构建通过。确认 a2-v2 开关依次 true/false/false/true，各 225 FULL、225 个唯一区块指纹、正常停服。并行组内 107 块方块指纹不同，地表和海床重算分别 37、32 块不同；关闭模组并行组内分别为 124、41、36。两组都无只变高度图而方块不变的坐标，重算与原高度图差异数量一致，原有群系指纹均一致。吞吐依次为 39.320/39.352/43.083/39.596 FULL/s。关闭模组并行仍复现，不能把该差异归因于并行开关。未部署。后续可定位差异最早出现的状态。

## 生成阶段首次分叉 · 27

- **closed**。三个指定坐标的阶段取样已验收，探针仅显式启用。基线 4883faf。固定种子 1729、远帧及中心 (134217727,0)、15×15、inflight=24、raw=false、模组并行关闭。两个新世界，唯一新增为指定局部坐标的阶段完成指纹。预期各完成 225 FULL 并正常保存停服。按坐标和状态比较，以最早出现差异的可配对状态为结果。

- 27.1–27.2 实测：离线构建通过；各 225 FULL、30 条阶段指纹、正常保存停服。三个坐标直到 TERRAIN 均相同。(5,1) 首异于 FEATURES，(6,0) 和 (7,-2) 首异于 INITIALIZE_LIGHT。阶段回调记录区块当时内容，邻区 FEATURES 可影响目标，不能把 INITIALIZE_LIGHT 的差异直接归因于光照。下一步可追踪目标区块及邻区的 FEATURES 写入。未部署。

## 地物跨区块写入对照 · 28

- **closed**。跨区块写入探针及重复基线已验收，仅显式启用。基线 31d68f5。固定种子 1729、远帧及中心 (134217727,0)、15×15、inflight=24、raw=false、模组并行关闭。两个新世界，阶段采样照旧，仅加局部 (5,1) 的 FEATURES 成功写入记录。预期各 225 FULL 并正常保存，按落点比较来源区块、地物标记和写入状态。通过条件为得到可配对记录并量化差异，不预设根因。

- 28.1–28.2 实测：构建通过，各 225 FULL、正常保存。局部目标 (5,1) TERRAIN 一致，FEATURES 与 FULL 各自不同。两轮成功写入 950/844 条，对照多出的 106 条全部来自 (6,1) 的 trees_birch_and_oak_leaf_litter，含 99 条 oak_leaves 和 7 条 leaf_litter。按落点比较日志中的最后一笔成功写入，有 28 处不同；这不等同于 FULL 方块逐坐标对照。后续可追踪该地物的候选树位置、初始 RNG 与放置时的邻区方块。未部署。

## 树木候选与放置对照 · 29

- **closed**。树木候选探针通过四轮验收，仅显式启用。基线 03b775d。固定种子 1729、远帧及中心 (134217727,0)、15×15、inflight=24、raw=false、模组并行关闭。两个新世界，只新增来源区块 (6,1) 的 TreeFeature 位置、入口方块与放置结果采样。保留阶段、写入记录。预期各 225 FULL、正常停服，能判定是否已有候选或放置差异。

- 29.1–29.4 实测：离线构建成功，各 225 FULL、正常保存停服。29.1/29.2/29.4 各 4 个相同 TreeFeature 候选且均成功，目标 (5,1) 各 844 次成功写入，FULL=522fc700621aac62。29.3 四次相同，另出现 (98,71,20) 候选，入口状态 0、下方 9、放置成功；目标 523 次成功写入，FULL=06f7c7965be90142。此样本最迟在进入 TreeFeature 时已分叉，尚未确定哪一层 placement modifier 或可读状态导致差异，也未读取 RNG。未部署。

## 树木位置修饰器对照 · 30

- **closed**。位置修饰器探针获四轮回归验收，仅显式启用。基线 a921134。沿用 29 的种子 1729、远帧 (134217727,0)、15×15、inflight=24、raw=false、模组并行关闭。四个新世界，只新增来源 (6,1) 的位置修饰器输入、输出和丢弃记录。预期各 225 FULL 并正常停止；若复现树候选差异，比较同一候选经过的首个分叉修饰器。

- 30.1–30.4 实测：离线构建通过，各 225 FULL、正常停服。trees_birch_and_oak_leaf_litter 四次 CountPlacement 都产生 10 次尝试，前六个 InSquarePlacement 坐标完全相同。第三棵树 (108,72,30) 四次均成功；紧接的第七次 InSquarePlacement，30.1 输出 (103,-64,27)，其余三次 (109,-64,28)。该次横向选点已经分叉，在本次尝试的水深、高度与群系修饰器之前。尚未采集第三棵树内部 RNG 消耗和邻区读写，不能归因到具体装饰器。未部署。

## 地面装饰判断分叉 · 32

- **closed**。读写顺序与随机调用的因果路径已通过离线对照定位。31 已验收。相同 15×15、1729、远帧、inflight=24、raw=false、关闭模组并行。唯一新增为观察地面装饰上方状态、地面状态和高度检查，并按随机调用计数对齐。预期捕获一组不同返回结果并保存停服。

- 32.1–32.3：均完成 225 FULL 并保存。31 的观察下钻到第三棵树的首个 PlaceOnGroundDecorator：入口 7243，出口 7538/7545；首个方块读取差异在 rng=7252 的 (111,74,34)，叶/空气。rng=7382 时 (109,72,32) 为落叶堆/空气，导致一方拒绝、另一方通过地面及高度检查并多消耗一次随机调用。32.4 起仅新增两个邻区坐标的写入观测，预期辨认来源和读写顺序。

- 32.4–32.7：各 225 FULL、正常保存停服。32.4–32.6 在 rng=7382 读到空气并由 (6,1) 写入落叶堆。32.7 邻区 (6,2) 在读取前已通过同名树木地物写入橡树叶 (111,74,34) 及落叶堆 (109,72,32)；后者导致 (6,1) 的 PlaceOnGroundDecorator 跳过方块状态提供器。第三棵树出口计数 8009/7996，下一横向候选 (109,28)/(103,27)。可见该差异由跨区块地物读取可变邻区状态引出。结论限此路径及测试条件；未对其他地物做全网格因果验证，未部署。

## 树木内部随机消耗 · 31

- **closed**。生成阶段内的随机调用差异已定位并通过离线验收。基线 a6a4b68。重复 30 的远帧、种子 1729、15×15、inflight=24、raw=false、模组并行关闭。新增第三棵树范围的随机调用计数和树木装饰器输入摘要，预期各次 225 FULL 正常停服，至少捕获一组候选分叉并定位首个随机计数差异。计数只读，无额外随机调用。

- 31.1–31.4：均 225 FULL，正常保存。31.1 与 31.4 在第三棵树后均为 8009。第四棵树 (102,72,25) 的首个 PlaceOnGroundDecorator 输入摘要及 RNG=8038 相同，出口分别 8335/8332，随后 31.4 多一个树候选 (98,71,20)。

## C2ME 式 tick 内区块任务推进 · 33

- **closed**。已做离线兼容性及 24/20 实机开关对照。候选保留为默认关闭的实验开关。按用户决定，26.3 A 测试实例重新开启，作为下一轮叠加基线。上一轮地物诊断已结束。借鉴本机 C2ME mid_tick_chunk_tasks，在 26.3 区块遍历完成后增加一次原版 pollTask，默认关闭，开关 farlands.worldgen.endTickPoll。预期不增加并行度，能让已排队的主线程工作更早获得执行机会。固定远帧 3×3、种子 1729，开关分别使用新世界，预期 9 FULL、指纹 baedd782、正常保存停服。24/20 飞行主线程排队及慢帧需另外验收。

- 33.1 实测：离线构建通过。开关各 9 FULL、49 次插值、中心 Y=62、gridHash=baedd782，正常保存停服。开启组 end-tick-poll-v1 在 testgen 吞吐摘要之后才出现，耗时不用于估计收益。候选默认关。33.2 已部署同一回归 JAR，26.3 A 实例显式设置 farlands.worldgen.endTickPoll=true；原 JAR 和启动 JSON 均备份。等待实机运行标记和 24/20 开启组数据。

- 33.3 实测：24/20，开启日志命中 end-tick-poll-v1。末 8 个发送窗口合计 973 块，约 62.2 块/秒；23.2 末 8 个窗口合计 746 块，约 47.8 块/秒。开启组对应客户端窗口的最慢帧 20.35–27.30 ms。历史基线与本轮无路线时间戳对齐，结果只作趋势。恢复条件更新为同一 JAR、同路线关闭开关重跑。

- 33.4：启动 JSON 已核实为 endTickPoll=false，13:08:42 实机仍出现 end-tick-poll-v1，按开启运行处理，不能用作关闭组。恢复条件为核实新进程的实际启动参数或更换开关入口后完成同 JAR 对照。

- 33.5：同一 JAR，24/20 新世界，日志无开启标记，发送正常。关闭组末 8 窗口 921 块 / 15.571 秒 = 59.15 块/秒，开启组约 62.2 块/秒，相差约 5.2%。对应最慢帧范围关 20.05–33.54 ms，开 20.35–27.30 ms。单次对照未证实收益稳定或前缘改善，因此通用默认仍关闭。

## C2ME 式光照通知合批 · 34

- **closed**。同 JAR 开关对照已完成，光照合批保持关闭，区块任务轮询保持开启。基线 70631fa，33 已验收，客户端轮询开启。唯一实验变量为将异步 onLightUpdate 投递合成至多 64 条原版通知一批，保持调用原版处理函数，等待中的批次进入切帧光照检查。farlands.worldgen.batchLightUpdates 默认关闭。预期减少任务投递，验收为开关各 9 FULL、固定远帧指纹一致、正常保存，开启组出现合批标记。24/20 光照一致性及吞吐单独实机验收。

- 34.1 实测：消除重复变量声明后构建通过。轮询均开，合批关/开各 9 FULL，gridHash=baedd782，正常停服。开组记录 light-notify-batch-v1 size=64。该指纹验证地形，未比较光照数据。单次小网格关闭 1.079 秒，开启 1.223 秒，不据此判断实机收益。已部署 26.3 A 测试实例，轮询与合批均开，旧 JAR 与启动配置已备份。

- 34.2：实机命中轮询和合批 size=64，正常停服。末 8 个发送窗口 1013 块/15.589 秒，约 65.0 块/秒；上一轮仅轮询组约 62.2 块/秒。客户端末 8 窗口各自最慢帧从上一轮 20.4–27.3 ms 变为 72.1–146.0 ms，单次跨构建对照不能归因。实例合批已关闭，保留轮询与同一 JAR。光照外观未确认。

- 34.3：同 JAR 关闭组正常停服，轮询标记出现，合批标记未出现。末 8 个发送窗口 716 块/15.596 秒，45.9 块/秒；开启组 65.0 块/秒。客户端对应窗口最慢帧关闭组 21.1–30.5 ms，开启组 72.1–146.0 ms。单对样本，未验证稳定增益；按流畅度优先保留关闭。

## C2ME 式矿脉临时位图复用 · 35

- **closed**。同次位图读取等价及分配采样已验收，吞吐无稳定增益，候选保留默认关闭。验证代码是显式 opt-in 的 testgen 探针。基线 879f8c6。借鉴本机 C2ME opts-allocs，复用原版矿脉去重位图，按线程隔离，普通尺寸复用，超大输入走原分配。轮询开启，光照合批关闭，唯一变量 farlands.worldgen.reuseOreBits。种子 1729、固定远帧 (134217727,0,0)，两个新世界各 3×3。预期 9 FULL，地形指纹和逐块方块指纹一致，正常保存，开启时记录命中。小网格不用于证明飞行提速。

- 35.1–35.2 实测：构建通过，关闭/开启/关闭三次各 9 FULL、gridHash=baedd782、正常停服；开启组命中 ore-bitset-reuse-v1。首次开关对照 3 块实际方块指纹不同，两个关闭基线之间 7 块不同。三轮用时 1.625/1.596/1.554 秒，开启未超过两次基线；尚未验证差异的方块类别或分配收益。未部署，开关保持默认关闭。

- 35.3 预期：固定种子、远帧、15×15、inflight=24、轮询开、光照合批关，先关再开，各新世界录制 JFR。预期开启组矿脉去重位图的分配采样下降。只比较 OreFeature.doPlace 栈及 BitSet 分配，采样不足则记录证据限制。

- 35.3 实测：两轮各 225 FULL、正常保存停服，开启标记命中。JFR 关闭组 OreFeature.doPlace 栈 78 个分配样本，其中位图或其 long[] 4 个；开启组 72 个，其中位图 0 个。样本支持目标分配减少，不能视为精确字节或零分配。吞吐 34.97/41.14 FULL/s，各仅一次且整网格指纹不同，未验证稳定增益或矿石等价。客户端未部署。

- 35.4 预期：只加离线逐块矿石坐标和方块状态指纹。种子 1729、远帧 (134217727,0,0)、15×15、inflight=24、轮询开、合批关，关闭/开启/关闭，各独立新世界。预期各 225 FULL，比较同坐标矿石指纹及计数，基线也不同则不据此判定复用改变放置。

- 35.4–35.6 实测：构建通过，三轮各 225 FULL、225 个配对坐标、正常保存停服，开启组命中 ore-bitset-reuse-v1。仅扫描注册名后缀 _ore 及 ancient_debris，按坐标和状态计算指纹。矿石方块总数关/开/关 72663/72775/72707。两次跨开关分别有 31、30 块矿石指纹不同，两次关闭间有 41 块不同。吞吐 52.98/41.41/39.55 FULL/s。独立世界的矿石基线也不稳定，未确认复用等价或稳定吞吐增益，实例未部署。

- 35.7 预期：单独启用同次矿脉位图验证。种子 1729、远帧 (134217727,0,0)、15×15、inflight=24，轮询和位图复用开启，光照合批关。每个复用位图使用原版新建 BitSet 镜像 get/set，任一不一致立即报错，至少经过十万次读取，并完成 225 FULL 和正常保存停服。此探针不用于性能计时。

- 35.7 实测：离线构建通过，命中 ore-bitset-reuse-v1，至少 720 万次实际读取与新建 BitSet 一致，无 mismatch，完成 225 FULL 并正常保存停服。验证覆盖实际 doPlace 的 get/set，不将探针运行耗时用于比较。结合 35.3 的分配样本和 35.4–35.6 吞吐，候选默认关闭且不部署。

## C2ME 式组合地物谓词去迭代器 · 36

- **closed**。候选仅用于离线回归，完成后移除。基线 12972f1，35 已关闭。借鉴 C2ME opts-allocs，对 26.3 的 allOf/anyOf 常用随机访问列表使用下标循环，保留原短路和顺序，其他列表保持原行为。轮询开，合批与矿脉复用关。唯一变量 farlands.worldgen.indexedBlockPredicates。种子 1729、固定远帧 (134217727,0,0)，两个新世界各 3×3。验收 9 FULL、固定场景高度群系指纹一致、开启组命中标记并正常保存。

- 36.1 实测：构建通过；开关各 9 FULL，49 次插值，中心 Y=62、gridHash=baedd782，正常停服。开启组命中 indexed-block-predicates-v1，关闭/开启用时 1.187/1.442 秒。单次小网格不足以估计稳定收益，且可取消注入本身会引入 CallbackInfo 分配路径，抵消去掉迭代器的目的。试验实现已移除，未部署。

## BlockPos 打包坐标解码 · 37

- **closed**。离线兼容性、JFR 热路径以及 24/20 测试实例运行已验收。保留新版作为测试基线，实机稳定增益未证实。基线 c2ff92c。JFR 生成样本命中重复坐标解码回调。唯一变更为合并两层解码：合成远键、旧句柄、原版有符号位段依次处理。保持编码及其他入口。预期离线构建、固定种子 1729 远帧 3×3 具备 9 FULL、gridHash=baedd782、正常保存停服；需覆盖正负坐标以及两种句柄后再考虑部署。

- 37.3 预期：固定相同 15×15、inflight=24、轮询开并录制 JFR。预期新采样没有原两层 getX/getY/getZ Mixin handler；与历史 JFR 只比热点结构，不以单次吞吐判定客户端收益。

- 37.1–37.3 实测：离线构建通过，两个固定 3×3 各 9 FULL、gridHash=baedd782，正常保存。显式 testgen 解码探针验证六组坐标，包括两类句柄及打包正负边界。225 FULL 的新 JFR 中旧解码 handler 栈帧由历史 97 降到 0；本轮 40.04 FULL/s，单次历史对照不判定飞行收益，整网格指纹不同。未部署。

- 37.4–37.6 预期：同一台主机顺序运行旧/新/旧 JAR。种子 1729、远帧及中心 (134217727,0)、15×15、inflight=24、轮询开、光照合批与矿脉复用关。各新世界和 JFR，验收各 225 FULL、保存停服、中心指纹一致；比较吞吐与尾延迟，不将整网格指纹波动直接归因于解码。

- 37.4–37.6 实测：旧/新/旧各 225 FULL、中心指纹一致、正常保存停服，吞吐 44.29/50.14/38.50 FULL/s，p95=2228.7/2048.1/2445.9 ms；旧回调在 JFR 中出现 75/0/107 个栈帧。新 JAR 仅一个对照样本，三轮整网格指纹各不相同。部署了 37.5 的同一 JAR 并校验哈希，保留轮询开、光照合批关，上一版已备份。

- 37.7：19:39 实机日志，部署 JAR 哈希匹配，轮询标记出现、无合批标记，正常停服。末 8 个发送窗口 795 块/15.630 秒 = 50.86 块/秒，客户端各窗口最慢帧 16.3–32.5 ms。最近已确认仅轮询基线 34.3 为 45.9 块/秒、21.1–30.5 ms；其他仅轮询历史样本约 62.2 块/秒。保留该测试 JAR，缺块前缘未量化，不把单次差值认作稳定实机收益。

## 飞行优化全开组合试验 · 38

- **paused**。边界为同 JAR 组合回归和测试配置部署。恢复条件为十仓候选通过离线回归，统一做 24/20 实机组合。临时分支 codex/perf-full-stack-trial，基线 bef0250，原性能分支保留。启用光照通知合批和矿脉位图复用，保留区块轮询、并行上限 2、BlockPos 优化。组合开关视为单一试验变量。本轮维持方向预加载和远 TP 调优的暂停边界；已移除的候选不复活。预期同一已构建 JAR、种子 1729、固定远帧 (134217727,0,0)、各独立新世界、3×3，均 9 FULL、gridHash=baedd782、正常保存停服。组合组须命中两个新增运行标记。通过后仅在测试实例部署，并备份基线启动配置。实机验收为 24/20 新世界的飞行交付、加载边缘与慢帧。

- 38.1：同 JAR SHA-256 C24826D9852E1B595D27B0E811C5EFF8F8E1EB8DA78ABB17495EB8A378642F68。基线/组合各 9 FULL、49 次插值、gridHash=baedd782，正常保存停服，组合命中两个新增标记。用时 1.435/1.459 秒，只作兼容性。客户端沿用同 JAR，已备份启动配置并启用组合，核对并行上限 2、24/20。

## 十仓集成 · 39

- **paused**。边界为十仓范围、Lithium 首项实现与离线执行验证。恢复条件为继续选取可组合候选；整包尚未验收。仅临时分支。首件适配 Lithium 的已完成区块 future 快路径。只对 ServerChunkCache.getChunk 同步入口跳过已完成 future 的 managedBlock，保留待完成分支及加载结果，farlands.worldgen.skipCompletedChunkWait 默认关闭。预期固定种子 1729、远帧 3×3 的两组各 9 FULL、gridHash=baedd782、正常停服；需要实际命中标记。此轮不部署。
- 本机源码版本：C2ME 82d99eb、Lithium 91b3403、Paper d03ab77、Folia 4e39ccd、FlowSched 6be06c4、Starlight cca03d6、ScalableLux 066a8cb、Sodium 4ee27b1、Voxy a82a0eb、Chunky 3d3336a。三个目录别名中的 proxy 表示本机目录名；FlowSched、ScalableLux、Chunky 的 Git origin 均确认是对应上游。
- 共享路径候选：C2ME/FlowSched/Paper/Folia 评估任务推进与依赖调度；C2ME/Starlight/ScalableLux 对照光照生命周期；Lithium 做不冲突的 CPU 热点；Sodium/Voxy 评估客户端渲染和远景；Chunky 走独立预生成路径。三类独立验收分别是地形保存、光照和前方到块时间，不以一次短跑认定赢家。此表为候选范围。

- 39.1：开关均构建成功，各 9 FULL、gridHash=baedd782，正常保存。testgen 的异步入口绕过同步读取，开启未命中标记。39.2 预期在原计时结束后同步读一个已完成区块并与原对象比较，以单独命中快路径。

- 39.2：同步读取探针命中 completed-chunk-wait-v1，返回同一个 FULL 区块对象，9 FULL、gridHash=baedd782，正常保存停服。探针只由显式 testgen 属性启用，运行样本不估计收益。Lithium 候选未部署。

## Paper 实体追踪观察者集合 · 40

- **paused**。边界为真实构造和固定远帧组合回归，恢复条件为统一实机追踪验收。临时分支基线 c321c6e；39 暂停于首项验收。适配 Paper ChunkMap.TrackedEntity 的引用哈希集合，保留原版对象身份语义。单人候选初始容量 2，仍可扩容。唯一变量 farlands.perf.paperTrackerSet，默认关闭。固定种子 1729、远帧 3×3，保留 38 的组合开关及已验收的 Lithium 候选，预期开关各 9 FULL、gridHash=baedd782、正常保存，开启组须命中集合构造标记。玩家订阅和跟踪尚需实机验收。

- 40.1：构建通过，同组开关各 9 FULL、gridHash=baedd782、正常停服；无玩家的 testgen 未创建观察者追踪器。40.2 预期在同一服务端实例构造真实 TrackedEntity，验证候选集合类型、身份语义及扩容后移除。

- 40.2：夹具改用 26.3 实体注册表后构建通过。两个真实追踪器构造分别命中原版和 Paper 路径，均通过 16 个值相等但引用不同的元素及扩容后移除。各 9 FULL、gridHash=baedd782、正常保存停服。没有连接玩家，不据此判断可见性或性能，候选保留到组合包，未部署。

## 区域互斥调度适配 · 41

- **paused**。边界为区域预留实现、并发夹具及固定远帧回归。恢复条件为负载对照与组合实机验收。基线 ead4114，40 暂停等待组合实机验收。借鉴 FlowSched 的整组冲突判断和 Folia 的区域隔离，在现有每维度生成批次上一次预留半径 2 的区域。保留批次上限 2，旧逐格锁可回退。唯一变量 farlands.worldgen.regionReservations，默认关闭。预期相交矩形串行、互不相交可重叠、失败不残留。固定种子 1729、远帧 3×3，开关各 9 FULL、gridHash=baedd782、正常停服，开启组打印运行标记。不是整套区域 tick 线程模型。

- 41.1 实测：构建通过，开关各 9 FULL、49 次插值、gridHash=baedd782，正常停服。开启组命中 region-reservations-v1。离线夹具覆盖相交等待、非相交并行、异常释放、int 边缘和同线程嵌套。两轮用时 0.984/0.988 秒，未显示小网格吞吐收益。候选默认关闭，未部署。

## 光照引擎候选兼容性基线 · 42

- **closed**。光照包探针及重复基线已验收，仅显式 testgen 启用。基线 fb0300f，41 暂停。Starlight 与 ScalableLux 共享原生光照替换及光照列存储接口，不能在相同路径叠开。先建立实际光照数据包的可复现基线。只加 testgen 探针，种子 1729、远帧 (134217727,0,0)、3×3，两个新世界，轮询开启，光照合批与区域预留关闭。预期各 9 FULL、9 个逐列包 SHA-256、一致的光照掩码与正常保存，若基线本身不同先分查包内容。不预设引擎赢家。

- 42.3 预期：沿用 42.1–42.2 的种子和网格，仅开启现有 C2ME 式光照通知合批。9 个光照包应逐字节一致，命中合批标记并正常停服。

- 42.1–42.3 实测：构建通过，三次各 9 FULL、gridHash=baedd782、正常保存停服。每次 9 个光照数据包，长度 4111–10263 字节；逐坐标长度和 SHA-256 全一致。42.3 命中 light-notify-batch-v1 size=64。仅覆盖固定远帧的首次 FULL，尚未测跨帧、光源变更及重载，也未移植引擎或部署。

## 光照传播队列初始容量 · 43

- **paused**。边界为构建、开关运行及首次 FULL 光照包一致性。恢复条件为压力、光源变化和跨帧回归，随组合实机验收。基线 eb08975，42 已验收。借鉴 Starlight/ScalableLux 的传播队列预分配，在 26.3 原版的两个原始类型 FIFO 上预留 4096 个 long。只改初始容量，灯光引擎、通知、持久化、切帧继续沿用原路径。唯一变量 farlands.perf.preallocateLightQueues，默认关。种子 1729、固定远帧、两个新世界各 3×3，轮询开、通知合批关。预期各 9 FULL、逐坐标光照包指纹相同、正常保存，开启标记命中。

- 43.1 实测：离线构建通过，各 9 FULL、gridHash=baedd782、正常保存停服。开启命中 light-queue-capacity-v1 capacity=4096。9 个光照包的逐列字节长度和 SHA-256 全一致。关/开 1.106/0.920 秒，单轮不判定收益。保留默认关闭，未部署。

## Sodium 式客户端地形上传预算 · 44

- **paused**。边界为实现、字节码顺序核对与服务端组合回归。恢复条件为图形客户端上传预算及切帧实测。基线 3646b73，43 暂停。借鉴 Sodium 的上传耗时预算，在 26.3 原版顶点与索引缓冲组的边界增加软上限。每次至少处理一组，保留原有提前退出和 uploader close。默认关闭，farlands.perf.terrainUploadBudgetMs=2 可试。预期离线构建通过、服务端 9 FULL 与基线一致，字节码确认索引上传仍在退出前。实机验收为能命中预算标记、记录排队和帧耗时，检查近区渲染以及切帧。小网格服务端不覆盖客户端。

- 44.1–44.2：构建通过。核对原版字节码为顶点上传、索引上传、检查停止位、关闭 uploader。预算触发后下一次恢复原版整轮，避免持续截断。最终 JAR 服务端开启区域预留、光照队列预分配、Paper 集合和 Lithium 快路径，四项运行均获验证，9 FULL、gridHash=baedd782，9 个光照包与原基线一致，正常保存停服。上传预算是客户端路径，未部署也未启动图形客户端。

## Chunky 式限量离线预生成 · 45

- **closed**。专用预生成模式通过零帧生成、保存与重启验收。基线 e3a01c0，44 暂停。新增专用服务端启动模式 farlands.pregen=本地列X,本地列Z,半径，使用原版 FULL 异步入口，限制每 tick 补投和在途任务，完成走正常停服保存，改变帧或玩家加入时停止投递并由服务端保存。只测试种子 1729、零帧局部中心 (8,0)、半径 1、上限 4；期望 9 FULL、无超量在途、成功保存，重复启动同一世界应正常读回。预生成收益独立于实机即时生成。

- 45.1–45.2：首次跨 tick FULL 请求失败；修正为每个在途列持有非持久加载票据，完成或中止释放。重建通过，在零帧固定区域完成 9 FULL 并正常保存停服。使用同一独立测试存档重启再次完成 9 FULL，读取 26.3 维度目录的 .mca 确认 9 个目标列 NBT Status=minecraft:full。每 tick 最多补投 2，默认在途 4。测试覆盖无玩家专用服，未测负载下主动取消和远帧，未部署客户端。

## Voxy 式卸载区块低细节远景 · 46

- **paused**。边界为最小远景实现、构建与服务端组合回归。恢复条件为验证回望远景、坐标切帧和客户端耗时。基线 e1d6978，45 已验收。借鉴 Voxy 从真实加载数据提取降采样远景，在客户端丢弃区块前保存 2×2 地表样本，按绝对区块地址索引。每个 ClientChunkCache 最多 512 份，绘制每帧至多 96 份，仅显示已见过、当前未加载且位于视距外的列。默认关闭 farlands.perf.retainedTerrainLod。预期构建及服务端出块回归，图形验收需看到回望时的远景，验证切帧、重新加载、退出和帧耗。此项是最小地表远景，不覆盖完整体素、从未加载地形或持久化。

- 46.1：离线构建通过。最终 JAR 同开轮询、Lithium、Paper、区域预留、光照队列、合批和矿脉位图复用，9 FULL、gridHash=baedd782，逐坐标 9 个光照包 SHA-256 与原基线一致，正常保存停服。客户端 LOD 使用正常地形渲染中的 gizmo 收集入口作最小可见候选，图形显示、帧开销和切帧未实测，未部署。

## 十仓候选组合负载对照 · 47

- **paused**。边界为全开和拆分负载对照、选定组合并部署。恢复条件为修复 JAR 上的 24/20 组合验收。基线 dd888e9；46 暂停等待统一实机验收。同 JAR、种子 1729、远帧 (134217727,0,0)、15×15、inflight=24，三个新世界按基线、组合、基线。共同开启轮询及并行上限 2；组合唯一变量为同时开启矿脉复用、光照合批、光照队列预分配、区域预留、Paper 集合和 Lithium 快路径。预期每次 225 FULL、正常保存、中心指纹一致，记录逐区块光照包、吞吐和 p95。基线已有跨区块地物波动，先比较重复基线再诊断组合差异。Voxy/Sodium 及预生成不计入新世界服务端吞吐。

- 47.1–47.3：各 225 FULL、中心地形及光照包一致、正常保存停服。基线/组合/基线 56.164/43.707/52.279 FULL/s，p95 1730/2443/1963 ms。225 列光照包差异相对组合为 27 和 39，两基线之间 40。47.4、47.5 从同一全开组合分别单独去掉光照合批、区域预留。预期辨认候选回退方向；仅当生成指标恢复才进入进一步组合验证。

- 47.4–47.5：各 225 FULL、中心指纹相同、正常停服。关合批 51.781 FULL/s、p95=1906 ms；关区域预留 46.052 FULL/s、p95=2019 ms。两次各一次，尚不能归因。已部署 47.4 同一 JAR，关闭合批，启动配置含 Sodium 式 2 ms 上传预算和 Voxy 式远景，Chunky 独立启动模式未开。保留 24/20、并行上限 2；JAR 和启动配置均已备份。当前没有新版客户端日志。

- 47.6：12-07 图形客户端崩溃，SectionRenderDispatcher 网格线程的 farlands_frameGate 未初始化。已核对哈希并回退至 37.5，轮询开、光照合批和矿脉复用关。修复预期为读取和写入共享一个延迟初始化的公平锁；服务端可验证构建，必须实机验证网格线程后才确认修复。

- 47.7：公平锁改成由共享 accessor 延迟初始化，JDK 25 离线构建通过。修复候选未部署，当前实例是哈希已核对的 37.5 基线。

- 47.8：固定远帧各 9 FULL，gridHash=baedd782，正常停服。已安装同一修复 JAR，SHA-256 B7B9306D17CF3F7275372FB35BF9C4A753183E3D1A0180A3978C9D9EF9D298C3，启动参数维持轮询开、组合关闭。服务端回归没有运行网格线程，待实机。

- 47.9：修复版单独实机短测进世界，读到 644 块并正常停服，未出现旧 frameGate 空指针。已在相同 JAR 恢复 47.4 部署后的组合启动参数，保留合批关闭及短测配置备份。组合路径待验收。

- 47.10：14:48 新实机正常停服，末 8 窗口 836 块/15.624 秒，最慢帧 22.4–33.8 ms。仅见区块轮询标记，缺区域预留、追踪集合及队列预分配等启动标记，不计为组合验收。已备份 PCL Setup.ini 并补充实例 JVM 参数；JAR 未更换。待先核对实际启动标记。

- 47.11：重开后 14:51 仍只有轮询标记，组合未验收。新增客户端实例标记文件 config/farlands-ten-stack.enabled，直接在 Fabric gameDir 中读取；显式 JVM 参数仍优先。预期无文件时保持基线，有文件时启用选定组合并打印运行状态。JDK 25 离线构建通过。专用服务端冒烟测试记录 enabled=false、9 个 FULL 区块、gridHash=baedd782，并正常停服。已部署同一 JAR（SHA-256 前缀 2B43BD0BD4C18A06），并保留部署前备份。14:56 客户端旧世界短测记录 enabled=true，命中队列容量 4096、区域预留、Paper 追踪集合、已完成区块等待快路径及矿脉位图复用。短测通过，待 24/20 固定种子新世界按相同路线做同 JAR 开关对照。采集发送区块数、慢帧及加载前缘，预期前缘改善且慢帧不回退。

- 47.12：同 JAR，26.3 A、24/20、种子 1729 新世界、用户向西飞行。客户端分别记录 enabled=true/false。末 8 个发送窗口开启 1145 块 / 15.587 s（73.46 块/s），关闭 1142 块 / 15.629 s（73.07 块/s），差约 0.5%。最慢帧分别为 185.2 和 197.3 ms；8 个窗口最慢帧的中位数分别为 116.8 和 101.8 ms。用户报告关闭组未飞出加载边缘，开启组前缘观感未记录，路线起止时刻也未单独标记。单次对照未验证组合收益，实例保留关闭。若复测，记录两组起止坐标及时间并重复配对。

- 47.13（JFR 探针，in progress）：沿用 47.12 关闭组作为基线，同一 JAR、种子 1729 新世界、24/20，出生点稳定后同高度同速度向西飞约 30 秒。唯一变化为开启 JDK 25 JFR profile；当前客户端未启动，已核对磁盘视距和组合标记。预期录制覆盖静止和飞行，完整保留 chunk-timing-v1 窗口，能在慢帧窗口对照渲染线程、区块网格和世界生成采样、线程等待及 GC 停顿。验收为可读 JFR、起止时刻、enabled=false 运行标记及有证据的候选瓶颈；未复现则仅记录样本局限。

- 47.13 实测（closed）：JFR 15:09:31–15:10:49，组合关闭。持续移动窗口 15:10:00–15:10:29 的渲染线程有 512 个 JNA 原生入口样本，调用栈落在 FarDebugScreen264.system 的 OSHI/WMI CPU 查询。该窗口 GC 停顿最高 26.8 ms。另见一次服务端切帧 373.95 ms、客户端应用 163 ms，与 1878 个到达区块及 578.9 ms 慢帧处于同一波，需单独定位。缓存录制位于 build/farlands-jfr/47.13-west.jfr。

- 47.14（closed）：基线 31cf9a5，客户端在运行，保持旧 JAR 至保存退出。唯一变化为 F3 CPU 型号改由后台查询一次并缓存。预期其余 F3 字段正常，首次显示查询状态，随后显示 CPU 名称或 unknown；同设置同路线带 F3 的新世界 JFR 不再出现渲染线程 WMI 栈。离线构建成功后才能部署，预期移动阶段长帧减少，切帧单独记录。 JDK 25 离线构建通过，存在既有 mixin remap 警告。已部署并核对 SHA-256 前缀 0E5E877260424D72。24/20、种子 1729、开 F3 向西复测，组合保持关闭。修复版 JFR 在渲染线程未采到自定义 F3 WMI 栈，退出时另采到原版两条。连续移动各 15 个采样窗口，窗口最慢帧中位数 114.48→66.05 ms，最慢帧过 100 ms 的窗口 13→2。起飞附近仍有服务端切帧 331 ms、客户端应用 141 ms，邻近窗口最慢帧 528 ms，分开记录。录制起止为 15:18:01–15:19:30，文件 build/farlands-jfr/47.14-west-f3-fixed.jfr。

## 单人区块发送突发 · 48

- **closed**。同 JAR 开关对照完成，试验实例下次启动恢复开启，项目默认关闭。切帧事务另行定位。基线 9cea5ea，24/20、固定种子 1729，组合关闭。47.14 的 1961 个到达包有 169.6 ms 包处理，同窗最慢帧 340 ms；后窗网格队列峰值 347、最慢帧 528 ms。26.3 PlayerChunkSender 对内存连接跳过发送配额筛选。唯一候选为积压时让内存连接复用原版配额路径，默认关闭。预期同 JAR 开关对照削弱突发，保留待发送键、排序和 ACK，持续飞行吞吐及加载边缘无明显回退。通过构建和图形客户端对照验收。

- 48.1：JDK 25 离线构建通过，已备份并部署 SHA-256 前缀 6D8AC89112695C99，启动 JSON 增加 paceLocalChunks=true。待核对启动 JVM 属性并实测。

- 48.2：运行 JVM 确认 paceLocalChunks=true。起飞附近客户端约两秒窗口的区块包峰值 1212（历史关闭 1961），最慢帧 417.8 ms（历史关闭 527.7 ms）；切帧服务端 337 ms、客户端 160 ms，历史关闭 331/141 ms。开启组积压 412 块在下一发送窗口发出。持续阶段最后八窗 1132 块 / 15.575 秒，约 72.7 块/s。两轮切帧坐标不同，初步信号不算同 JAR 对照验收。

- 48.3：开启组用户反馈起飞顿一下，持续向西未飞出加载边缘。已准备下次启动的同 JAR 关闭组，仅更改 paceLocalChunks=false；重启后核对 JVM 属性。预期关闭时起飞区块包更集中。

- 48.4：同 JAR 关闭组 JVM 确认 false；用户反馈起飞顿一下、持续飞行未飞出加载边缘，两组一致。开启/关闭区块包峰值 1212/1887、慢帧峰值 418/561 ms、切帧服务端 337/400 ms、客户端 160/187 ms。末八发送窗 72.7/69.9 块/s。两组切帧点不同，峰值差不能全部归因于节流。保留实验实例开启以继续定位切帧，未更换 JAR。

## 远坐标持续飞行对照 · 49

- **paused**。近远稳态已有对照，远处连续切帧尚未验收；恢复条件为重进同一远坐标世界、同高度同速度飞行并在同一会话内捕获至少两次切帧与后续恢复窗口。基线 13fa5b8，工作树启动前干净。实例磁盘配置 24/20、区块发送节流开启，待核对 JVM 生效。固定种子 1729、当前 JAR、两个独立新世界、创造飞行、同高度同速度朝西。近点 (0,320,0)，远点 (2147480000,320,0)，绝对 X 为唯一对照变量；先跑近点。记录起止坐标、时间、版本和起点列地形统计；每组等待画面稳定后飞 60 秒，继续跨至少两次切帧，传送单列计时。预期远组持续交付速度至少为近组 90%，无飞出加载边缘，切帧后吞吐回到切帧前水平且无累积下降。验收依据为 chunk-delivery、chunk-timing、切帧耗时、加载边缘体感和保存日志。若触发不足，延长飞行直到达成或记录限制。

- 49.1：近组 24/20，JVM 验证节流与轮询开启、十仓组合关闭，传送实际 (0.5,320,0.5)。用户向西飞约 990 格，报告五次明显停顿、画面像全量重加载，未飞出边缘。日志确认三次切帧，服务端 446.88/200.52/163.40 ms，客户端应用 155/60/70 ms，均 dropped=0、rebuilt=0；切帧附近仍出现 1195/819/769 个到达包的窗口。首切前八个连续发送窗口 1103 块 / 15.597 秒，约 70.7 块/s。首切后很快重新达到正常发送量，第三次切帧后即停，恢复证据不足。日志备份 build/farlands-jfr/49-near-client.log。起点列地形统计未取得。

- 49.2：第一次远 TP 被保存取消（1.42 s、staged=false）；第二次 11.72 s 后进入卸载，约 120 s 超时，未提交目标帧。等待日志持续 1 个票据键、529 个可见区块、0 个待卸载。失败日志保存于 build/farlands-jfr/49-far-tp-failed.log。

## 远传送旧帧票据定位 · 50

- **paused**。提前输出探针已验证，成功传送没有剩余票据样本；再现旧帧停滞后恢复，先完成远组飞行。基线 13fa5b8。定义及验收：保持存档与传送逻辑，只增加超时快照，输出旧帧剩余票据的区块键、类型和等级；用新世界、同种子同目标验证可识别拦截票据。

- 50.1：JDK 25 离线构建通过，产物 SHA-256 E7206C5DA7BAAFB35C3659EEB3CD1F9A6A9DA0472F0364D86F27605A86F04B32。客户端仍运行，待退出后部署。

- 50.2：确认客户端退出后备份旧包并部署 50.1，安装哈希一致，下一次新世界远 TP 验证诊断日志。

- 50.3：诊断版 21.42 秒后进入旧帧卸载，持续 1 个票据键、529 可见区块和 0 待卸载。ESC 触发存档，在 104.27 秒主动取消 pending TP，未触发仅超时时输出的票据快照。日志存于 build/farlands-jfr/50-esc-cancel.log。把票据详情加到已有每 100 tick 的等待日志，预期首条 tp-wait 即可识别类型，保持回滚和传送逻辑。

- 50.4：离线构建通过，产物 SHA-256 4DF45BDE1A44F1FE4BF58A55DF3F72CA654F338155AF6CED18C7753B8DEFFD5F。客户端仍运行，待退出后部署。

- 50.5：确认客户端退出后备份旧包并部署 50.4，安装哈希核对一致。

- 50.6 / 49.3：远组成功落于 (2147480000.5,320,0.5)，目标帧原点 (134217500,0,0)。TP 35.70 s，其中前置门 29.80 s。两条卸载日志票据均为零，pendingUnloads 从 2000 降到零；到达后可见区块计数稳定。成功样本无法确定先前残留票据类型。TP 计时与后续飞行分开。

- 49.4：远组第一段，15:02:59–15:03:13 八个发送窗 1145 块 / 15.642 秒，约 73.2 块/s（近组 70.7）。15:03:15 仅一次飞行切帧，服务端 326 ms，客户端 139 ms、丢弃 0；切帧附近窗口最慢帧 368 ms，之后 15:03:21–15:03:35 八窗 1250 块 / 15.581 秒，约 80.2 块/s。需要同方向续飞验证多次切帧，用户体感及结束坐标待收集。日志存于 build/farlands-jfr/49-far-client.log。

- 49.5：18:05 重进，主世界恢复原点 (134217476,0,1)，最后八窗 1248 块 / 15.622 秒，约 79.9 块/s。当前会话无切帧提交，defer 日志记录生成、写入和票据派发，不能结论为连续切帧恢复。重进登录日志 Y 约 216，与计划 Y=320 不同，单列观察。正常保存退出，体感及结束坐标未收到。日志存于 build/farlands-jfr/49-far-continuation.log。

- 49.6：长航段用户报告结束 X=2147474990，无明显卡顿。18:08–18:11 会话末八发送窗 1167 块 / 15.625 秒，即 74.69 块/s。未提交切帧，deferredTotal 达 280，记录生成任务、写入与票据派发，随后正常保存。未把零次切帧计为连续切帧通过。恢复时先做飞行后不暂停的静止观察，验证积压减轻时是否可提交，再复测两次切帧后的短窗口交付。归档 build/farlands-jfr/49-far-long-flight.log.gz。

- 49.7：重进远组后静止，18:14:17 登录，18:14:28 服务端提交 delta=(-290,0,-5)，282.61 ms；18:14:39 客户端接收并应用 135 ms，保留 2181 列、丢弃 0。send 与 recv 日志相差约 11 s；相邻 40 次发送轮询跨度 13.457 s，延迟未拆分。客户端窗口最慢帧 235.5 ms。确认静止可提交，连续飞行切帧仍未验收。归档 build/farlands-jfr/49-far-idle.log。

## 切帧消息延迟定位 · 51

- **closed**。已用实机日志定位到发送调用与写入完成之间；flush 和同 tick 剩余工作仍待验证。诊断日志保留为切帧阶段遥测。基线 94bc8b9，49 保持暂停。共享状态：服务端线程提交帧并调用连接发送，连接回调确认写入，客户端包处理先经过连接线程，再由渲染线程接手。唯一变量为诊断日志，无协议变更。预期在当前远坐标存档重进并触发切帧后，按 epoch 对齐发送、写入回调、包分发和客户端应用时间；若 11 秒间隔未复现，只确认诊断覆盖。

- 51.1：离线构建通过，SHA-256 A05A7C2D7C6222453CB3A49821212047D3A245AE3E8CCA85F1970C442624D378。客户端仍运行，待退出后部署。

- 51.2：确认客户端退出后备份旧包并部署，安装哈希与 51.1 一致。

- 51.3：远坐标同存档 24/20。18:21:38 提交切帧 252.86 ms 并调用发送；18:21:41 同一秒记录 Netty 写入完成、连接线程分发、渲染线程分发及 ACK，应用 146 ms、保留 2181、丢弃 0。同秒服务器报告落后 2754 ms。此前约 11 s 未重现，本次约 3 s 落在发送到写入完成之间。26.3 字节码确认服务端挂起 flush 时 send 使用 flush=false，resumeFlushing 才 flush；本次未采到实际 suspend 状态，不能确定是延迟 flush 还是其他写入前阻塞。日志归档 build/farlands-jfr/51-frame-message.log。

## 切帧连接刷新诊断 · 52

- **closed**。实机确认发送时 suspended=true，至 resume 2573.7 ms，至写完 2574.6 ms；延迟优化另立项。基线 fc297ee，51 已结。共享状态：服务端监听器持有刷新挂起标志，恢复时刷新连接；切帧消息写回调在连接线程运行。只加日志，不改变刷新或包顺序。预期按 epoch 对齐 send 时刷新状态、resume 等待与 write 耗时；若同类延迟未复现，只验收探针覆盖。

- 52.1：JDK 25 离线构建通过，SHA-256 4C24DAD95087944A7065489E515A47CC71276449AA215429CB54DF3ED0C8ED27。已备份并部署，哈希校验一致。

## 极远坐标地形断层报告 · 53

- **paused**。用户以随机种子及相同种子各重建世界，均未见断层；暂归于原存档异常，未验证具体损坏。保留原存档，若新世界复现或取得原存档接缝两侧方块证据再恢复。用户报告 X=2147483712 处可见地形断层。该点比 2^31 大 64 格，位于区块 X=134217732 边界。Z、维度、种子与现象范围待确认；现阶段保留用户观察。恢复条件：取得定位并结束或暂停 52，再在相同种子的全新世界比较区块 134217731/134217732 接缝及相邻边界，记录版本、地表与方块状态。

- 53.1：截图确认种子 1729、主世界，玩家绝对约 (2147483711.813,78.592,8.672)，面朝南，接缝候选区块 (134217731,0)/(134217732,0)。截图同时显示局部 X≈-0.187，需对照帧变化前后的生成坐标，不能从画面判定接缝存在于存档方块。G2 文档的坐标窄化与同种子接缝探针可借鉴；整套宽类型移植及相邻高度零差不作为验收要求。

- 53.2 预期：使用当前已部署诊断 JAR 与同一 fork，种子 1729 主世界，绝对中心区块 (134217731,0)，半径 2，各新建世界。首先原点 (134217732,0,1)（截图 X/Z 局部差对应）；期待 5 FULL、四条接缝数据及停止。目标接缝高度差若显著超过两侧邻接边则支持地表复现。第二组仅将原点换为 (134217731,0,1)，保持绝对中心不变，比较接缝和指纹。

- 53.3 预期：重复 A 原点 (134217732,0,1)，使用新世界。预期五列指纹与第一轮 A 重合；若重复 A 稳定，再将 B 的相邻一列匹配作为帧依赖的证据。

- 53.4：首次尝试因沙箱禁止回环而未生成数据；获准回环后完成 A/B/A 三个新世界，各 5 FULL 并正常停服。中心 (134217731,0)，原点 X 分别 134217732/134217731/134217732，余量一致。所有区块 WORLD_SURFACE 均 Y=62，中心群系样本为暖水海洋，目标及相邻接缝高度差均为零。两次 A 同绝对坐标 4/5 稀疏方块指纹一致，最西一列不同；B 的前四列恰与 A 的后四列逐一相同（两次 A 均成立）。先验证存档接缝两侧实际方块、再用分阶段指纹定位坐标依赖；当前样本未复现截图中的地表断层。

## F3 区块同步查询卡死 · 54

- **paused**。两份转储位于 build/farlands-jfr/hang-20261208-185624。渲染线程同步等服务端区块，服务端同时在 ChunkMap.isExistingChunkFull 等保存前查询。唯一修复为移除 F3 服务端同步状态查询，保留客户端状态。恢复条件为同路线开 F3 跨帧并取得对应线程采样，核对客户端 F3 栈及服务端保存等待。
- 切帧拖延和停顿继续保留；用户另报告切帧后出现约一块宽的外扩暗圈，0 光照尚无数值证据。待 54 结束后用录像对齐 epoch，并在暗圈前后读天空光和方块光、对照客户端光照重键和随后到达的区块包。

- 54.1：离线构建通过，产物 SHA-256 2EADE4D1676DBD30D49D0A6D716FA8F54B2F4257A6E5F71E1578406409CABA63。已备份并部署，哈希一致。

- 54.2：用户报告鞘翅能追上加载前缘，并提供暗圈录屏。19:10:04–18 末八发送窗口共 583 块，约 37.3 块/s，ACK/配额阻塞为零。19:10:20 epoch 11 服务端 277.49 ms（POI 225.95 ms），等 flush 1163 ms，客户端应用 47 ms、保留 2181、丢弃 0；紧接发送 2181 块，客户端网格队列峰值 1543。19:11:01–15 日志窗无新切帧及区块包，视频文件系统时间不能精确对齐内容。该次正常保存退出，未再抓到 F3 阻塞；暗圈尚未确认是光照值或网格着色现象。归档 build/farlands-jfr/54-elytra-light-ring.log。

- 54.3：用户补充鞘翅约 2 分半追上加载线，接受当前持续飞行表现，暂缓吞吐优化。切帧顿感继续优先。静态核对：切帧先迁移旧追踪视图及 pendingChunks，发送帧消息后调用原版 updateChunkTracking；相同中心及视距会早退。因此 2181 个发包与切帧相邻，但尚未证实是该方法重新入队；下一步应按调用来源采样 markChunkPendingToSend。

### 切帧来源采样 · 55

- 55.1（接续 54.3，诊断探针）：基线为 011185d，部署前实例 JAR 的 SHA-256 为 `2EADE4D1676DBD30D49D0A6D716FA8F54B2F4257A6E5F71E1578406409CABA63`。复测沿用 24/20、区块轮询与本地发送节流开启、光照通知合批与方向预加载关闭的条件，固定种子、起点、朝向和首个切帧点。本批验收为静态调用链、JDK 25 构建、安装件字节码标记及哈希一致。
- 55.2 预期：默认无新增日志及采样工作。启用 `-Dfarlands.perf.senderSample=true` 后，先确认 `sender-sample-v1` 标记。若主要为旧包积压，事务前后待发数应接近且切帧 tick 新增较少；若有重新入队，切帧 tick 或随后的 tick 应出现新增与对应来源样本。两种机制可同时存在。
- 55.3 口径：每个发送器累计每 64 次标记采样一次，`added=false` 表示插入时集合已含该列。切帧汇总的 `before/after` 紧贴服务端提交，`added` 是从提交前快照到该服务端 tick 结束的成功插入数，`kept/dropped` 出自同一次客户端重键。按服务端实例、维度、epoch 配对，最多保留 32 条未配对记录。逐 tick 快照沿用房主维度 tick 入口，比较连续快照的待发数，`enqueued/sent` 取上一服务端 tick。发送器统计不含直接连接补发。
- 55.4（本批实现与部署已验收）：JDK 25 执行 `gradlew.bat :mod:build` 成功；覆盖安装到 `26.3-A FarLands/mods`，构建件和安装件 SHA-256 均为 `8FD92F4D4A8C90EB93EF943388FC52AAC86F7416F9A6C343FD9572660BF4CB70`，安装件含 `sender-sample-v1` 标记。旧件保留为 `farlands-g1-mod-1.0.3.jar.before-55`。隔离 Fabric 新世界离线冒烟固定种子 1729、帧原点 (134217727,0,0)，开关两组均正常保存停服。临时探针对实际 Mixin 改写后的发送器调用 128 次，关闭组零 `SwitchCorr`，开启组两条来源样本并命中合成的切帧汇总和逐 tick 行。证据在 `build/inflight-experiment/55-sender-sample-fixture`。
- 55.5（实机取证暂停）：本批结束于构建、安装和离线验证，静态调用链见 `docs/TASK.md`。重启条件为安排下一次固定路线的单人实机复测并确认运行标记，届时按 epoch 对齐服务端、客户端、flush 与发包窗口，再依据数据决定是否修改重复入队路径及如何验证暗圈。

- 55 的待发队列来源采样 **closed**。该轮切帧前后 `pendingChunks` 均为 0，新增入队平滑，来源为 `ChunkMap.markChunkPendingToSend:859`。切帧顿感的下一次实机对照以同路线跨帧、取得对应客户端线程及服务端等待数据为起点。

## 光照前沿探针 · 56

- 56.1 **closed**（探针实现、隔离验证和部署）。起点 `96f844c`，原安装 JAR SHA-256 `E4DBBA4038FE6430A0FA934A5E6FDACD5086DDA561596DA675FC992159E4FD2F`。共享状态由客户端线程处理区块包、应用帧和读取客户端区块缓存，切帧事务重键光照的可见及待处理数据。本轮唯一探针对照变量为 `farlands.perf.lightRing`，只加观测。
- 验收预期：关闭时没有新增日志、缓存扫描或包编码；开启时收包按秒汇总，非零平移保留列及现有可见光照段可核对，每 20 个客户端 tick 至多读取 16 个已加载列的天空光。以开关对照日志、运行标记、成功构建和安装件哈希作为探针证据。暗圈归因需实际飞行同步采样。
- 56.2 客户端冒烟预期：使用同一 26.3 fork 及候选 JAR，分别以种子 1729 新建隔离单人世界，视距 6、模拟距离 5。进入世界后沿 X 正方向两次移动 88 格至 Y=120，预期跨帧、保留列数和已迁移光照段为正，`missing=0`，稳定后前沿采样达 16 列。关闭组也应提交切帧并正常保存，且没有 `LightRing` 行。隔离启动早期遇到 JVM 原生崩溃，正式对照两组统一使用 JDK 25 `-XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=6`，仅切换探针开关。
- 56.3 口径：`-Dfarlands.perf.lightRing=true` 开启。`recv` 在客户端包处理线程入口统计，`noSky/noBlock` 统计对应数据掩码为空，`noSkyUpdate/noBlockUpdate` 同时要求显式空段掩码为空。字节数按原版 codec 测未压缩包体，含区块与光照数据，不含包 ID、压缩与传输头。每秒至多一行，只保留窗口最后一列的坐标。`switch` 比较平移前后客户端可见光照缓存中的同一数据段实例，天空光和方块光分开计段，包含边缘缓存。`front` 按到玩家所在列的水平距离取最远的已加载列，在列中心的玩家整数 Y 读取天空光。无样本时最小和最大值均为 `-1`。
- 56.4 验收：两组进入新世界的位置由游戏选定，关闭组 `(86.5,69,8.5)`，开启组 `(106.5,72,19.5)`，只对照探针输出，不比较性能。两组正常切帧、保存并退出。关闭组零条 `LightRing`；开启组命中 `light-ring-v1`，16 个收包窗共 356 包，`noSky=0`、`bytesUnknown=0`，32 次前沿采样每次 16 列，epoch 1/2 各保留 241 列，迁移光照段 6532/6602，均 `missing=0`。证据在 `build/inflight-experiment/56-light-ring-smoke/off4/console.log` 和 `on4/console.log`。JDK 25 `gradlew.bat :mod:build` 成功并覆盖安装，构建件与安装件 SHA-256 均为 `D4C9C980D8B2E28AAA54A360D4675C14B7394DCD20CBD029B6ED446D2460A1FB`。旧件备份为 `farlands-g1-mod-1.0.3.jar.before-56`。
- 暗圈归因 **closed**。用户确认暗圈出现时 F3+A 立即消圈，同轮记录 `noSky=0`、`missing=0`、前沿 `skyMin=15`。网格旧光的修复接续 57。

## 当前未完成项（2026-12-08，本分支视角）

| 项 | 状态 | 下一步 |
|---|---|---|
| 暗圈（前沿一格宽暗环） | paused | 边界为现有探针记录（`noSky=0`、`missing=0`、前沿 `skyMin=15`）。在有 `[LightRing]` 探针的构建中复现暗圈后，验证 `F3+A` 是否消除；若消除，再验证切帧/光照后标记重键区块 dirty |
| Y 轴窗口 | 未开始 | 用户 2026-12-02 决定保留，排在 X/Z 之后 |
| 2^53 精度 | 未开始 | 需高精度采样与窄化点审计 |
| 多人 / 其他维度 | 未验证 | 仅单机主世界 |
| 结构/地物在 2^31 完整性 | 部分 | 键与几何已修，落块完整性未验收 |
| 并行 worldgen | 默认关闭 | 曾出现生成停滞 |
| 切帧耗时 | 未达标 | 20–90ms，目标 <25ms |

## 暗圈 stale mesh · 57

- **paused**。代码、隔离验证及部署已完成，剩余边界为同路线的用户图形验收。恢复条件为启动目标实例并沿原路线飞行跨帧，记录画面、时间和同 epoch 日志。起点 `633c180`，`docs/TASK.md` 已有用户交接改动。原安装 JAR SHA-256 `3281615D69C9963CD1902A22D1B43AA1BC9972A1A9F83608FF260295B35A256E`。共享状态由客户端控制线程处理包、发布可见光照和标脏，切帧时现有写锁阻止编译工作线程访问旧坐标。用户已确认 F3+A 当场消圈，56 的已知指标为 `noSky=0`、`missing=0`、`skyMin=15`。
- 实施前预期与验收：仅恢复排队光层实际替换后的区段标脏。等价重键零新增，重复和邻域重叠去重；小批一次提交，超过 256 段按最多 64 段/渲染帧，连续切帧保留正确坐标且每次一条摘要。原版消费脏状态。构建及安装哈希一致，隔离客户端验证运行标记、切帧和预算，再中文提交。暗圈消失由用户沿原路线作一次图形验收。

- 57.1 静态核对：独立光照包标目标段及邻段，合包预先标列及邻列。实际安装排队光层时，`LayerLightSectionStorage.markNewInconsistencies:183–189` 只登记 `changedSections`，随后发布快照的 `swapSectionMap:285–297` 只通知 `sectionsAffectedByLightUpdates`。走 B，追踪实际变化，在可见光照发布后只补标有关地形。常规重键迁移待处理键，旧坐标编译仍由原有切帧路径重排。日志字段与调用链见 `docs/TASK.md`。
- 57.2 验收：两次隔离图形运行各两次成功跨帧，均正常保存退出。四次切帧均命中 `light-mesh-dirty-v1`，渲染区段数 4056→4056，补标与原有重排均为 0。受控客户端探针验证实际变更发布、等值数据忽略、重复去重、待标记键平移、256 当帧消费及 257 按 64/64/64/64/1 消费。使用种子 1729、视距 6、模拟距离 5 的独立新世界，日志在 `build/inflight-experiment/57-stale-mesh/{default,checked}/console.log`。
- 57.3 部署：JDK 25 `gradlew.bat :mod:build` 成功。26.3-A FarLands 实例退出并保存后覆盖安装，构建、隔离运行与安装件 SHA-256 均为 `03B8553E2D5126D5078B04C126EB38DAB876774C0337C501EA9467492CEFDB1F`，旧件备份为 `farlands-g1-mod-1.0.3.jar.before-57`。

## 暗圈第二次定位 · 58

- **paused**。计数探针、切帧对照、构建部署已验收。暂停边界为原暗圈画面与日志的同次对照。恢复条件是在原路线再次出现可由 F3+A 消除的暗圈时，取得同时间的画面、F3+A 前后日志及 epoch。起点 `7478cd5`，仅 `docs/TASK.md` 有用户改动。57 的实机反馈为暗圈仍在且 F3+A 能立即清除。初始共享状态为客户端发布光照表、编译线程和客户端切帧及标脏队列。原安装 mod SHA-256 为 `03B8553E2D5126D5078B04C126EB38DAB876774C0337C501EA9467492CEFDB1F`，26.3-A FarLands fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。原实例客户端已退出，初查只见 HMCL。
- 58.1 实施前预期与验收。先只加默认开启的计数探针。使用同一 fork、固定种子 1729 的隔离新世界、视距 6 / 模拟 5，客户端从固定起点进入稳定期后移动并核对切帧。预期每秒最多一条 MeshProbe，稳定期和切帧窗口可从 epoch 区分，运行标记和 LightRing dirty 新字段可查。出现 `beforeSky > 0` 时才加入发布后补标，并单独验收补标计数。交付需 JDK 25 构建成功、备份及安装哈希一致、中文提交。
- 58.2 静态核对与口径。26.3 fork 的实际调用为 `SectionRenderDispatcher.RenderSection.CompileTask` → `SectionCompiler.compile`。通过编译使用的 `RenderSectionRegion` 读取客户端世界的发布表。`beforeSky/beforeBlock` 统计启用的光照层缺失，`emptySky/emptyBlock` 单计已发布且 `DataLayer.isEmpty()` 的表示。原版天光存在缺层回退，已存在的层也可能包含旧数据。探针默认开启，每客户端世界每秒最多一行，`-Dfarlands.perf.meshProbe=false` 可关闭。切帧行的 `meshCompiled` 为上个统计边界以来的编译次数。`epochFrom` 与 `epoch` 可标识跨帧时间窗口。
- 58.3 运行验收。seed 1729 的隔离新世界日志含 `mesh-light-ready-v1`。6/5 切帧样本 31 个窗口、269 次编译，epoch 0→1 的 `[LightRing] dirty` 为 `meshCompiled=246 redirty=0`。同设置稳态样本从 (80.5,150,0.5) 沿 +X 以 1.4 方块/tick 飞行，31 个窗口、610 次编译、epoch 0。24/20 样本从 (100.5,150,0.5) 沿 +Z 以 1.4 方块/tick 飞行至 Z=1288.5 后停留，111 个窗口、5,885 次编译、epoch 0，其中空天光层 2,409 次、空方块光层 2,530 次。三组 `beforeSky=0 beforeBlock=0 compiledBeforeLight=0`，补标条件未触发。截图未确证用户实机所见暗圈，当前无法判定暗圈是否只在切帧后出现。日志和截图见 `build/inflight-experiment/58-mesh-readiness/{flight,airborne,profile-24-20}`，其中 `flight` 用于切帧字段核对。
- 58.4 JDK 25 下 `gradlew.bat :mod:build` 成功。构建、隔离运行和覆盖安装的 mod SHA-256 均为 `C25858D6D88BA158ADA04B5F05E217AE75B636B5D41D75369E739A21C890426E`。覆盖路径为 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，备份尾缀 `.before-58`，已校验原安装哈希。

## 暗圈现场快照 · 59

- **closed**（只读快照探针、隔离验收和部署）。起点 `294d080`，仅 `docs/TASK.md` 有用户交接改动。原安装 mod SHA-256 为 `C25858D6D88BA158ADA04B5F05E217AE75B636B5D41D75369E739A21C890426E`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。目标客户端未运行。共享状态为客户端帧、已加载区块、可见光照、渲染段网格及待编状态。本轮只加只读按键探针。
- 59.1 实施前预期与验收。按住 F9 只打印一份，松开再按打印下一份。空闲时不扫描，快照至多读取 32 个段中心，按水平距离降序，计数与条件直方图可从逐段日志复算。沿用 26.3 fork、种子 1729、视距 6 / 模拟距离 5 的隔离新世界验证运行标记和按键，构建成功后备份并覆盖，核对哈希后中文提交。原路线的暗圈诊断延续 58 的暂停边界。
- 59.2 隔离验证预期。固定玩家起点 (80.5,150,0.5)，先等待区块加载，再走原版键盘入口送入按下、重复、松开及再次按下，预期只有两次真实采样。第三次通过隔离夹具向探针提供已编译网格状态和确定的光值，预期得到一条 16 桶直方图，各桶与逐段行一致。夹具数据只验证诊断分支。
- 59.3 口径。F9 按下事件调用 `InputConstants.isKeyDown`，不注册键位，也没有逐帧轮询。扫描渲染窗口内已加载区块，按列中心到玩家的水平距离降序取最多 32 段。同一列内优先取中心高度最接近玩家的段。位置字段为绝对区段坐标，原点以区段计。脏状态包含原版标脏和未结束的编译任务。已编译空网格计入 `hasMesh=true`，缺网格或空网格哨兵没有编译时间戳，显示 `compiledAgoMs=-1`。有时间戳时该字段以当前网格对应的原版编译任务创建时间为起点。所有光值均为段中心的当前原始光值。
- 59.4 隔离验收。首轮夹具的辅助类处于 Mixin 保留包，加载失败。修正夹具包后用全新世界重试。固定起点的两次原始采样分别命中 epoch 0 和 1，原点由 (0,0,0) 变为 (5,0,0)，绝对位置一致。三次重复事件和松开均无快照。两份原始快照各 32 段，均为 `dark=8 skyZero=8 noMesh=32`，无直方图。夹具第三次得到 `dark=2 skyZero=2 noMesh=0`，16 桶和逐段光值吻合。已核对唯一坐标、距离排序和汇总，并确认保存退出。证据为 `build/inflight-experiment/59-ring-dump/checked/console.log`。原路线暗圈未采到，归因仍按 58 的暂停边界处理。
- 59.5 部署。JDK 25 `gradlew.bat :mod:build` 成功。构建、隔离运行和 26.3-A FarLands 覆盖安装的 mod SHA-256 均为 `360298ED7BA774934148EEBA84038CC03D81A9F141FC4009BC2DC769E2C1A879`。原安装件已备份为 `farlands-g1-mod-1.0.3.jar.before-59`，旧件及配套 fork 哈希与基线一致。

## 暗圈地表快照 · 60

- **closed**（只读探针、隔离验收和部署）。起点 `7dd26ec`，仅 `docs/TASK.md` 有用户交接改动。目标客户端未运行。原安装 mod SHA-256 为 `360298ED7BA774934148EEBA84038CC03D81A9F141FC4009BC2DC769E2C1A879`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态为客户端帧、已加载区块及其高度图、发布光照和渲染段编译状态。本轮只改变 F9 只读探针的采样口径。
- 60.1 实施前预期与完成条件。沿用第 59 轮同一 fork、种子 1729、起点 (80.5,150,0.5)、视距 6、模拟距离 5 的隔离新世界。每次 F9 按下应命中 `ring-dump-v2`，最多输出 24 个唯一列及一条整圈汇总，重复与松开事件零输出。核对地表段与高度、横向距离排序、整圈阈值及网格分类，并确认正常保存退出。JDK 25 构建通过后备份并覆盖安装，校验构建、运行和安装件哈希，再中文提交。原路线暗圈归因延续 58 的暂停边界。
- 60.2 口径。渲染窗口内已加载且有现成 `WORLD_SURFACE` 的区块列按列中心至玩家的水平欧氏距离排序。每列取局部 (8,8) 的最高非空气方块定段，读取其上方一格的发布光照。跳过没有地表的列。距离至少为视距减 2 个区块的地表段全部进入汇总。已编译且只有方块光的样本只计入 `surface`。按下时扫描一次，明细外的未编译段跳过光值查询。
- 60.3 隔离验收。两次真实按下均在 epoch 1、原点 (5,0,0)，各 24 个唯一列，地表 Y 分别为 62–77 和 62–75。按 `surface/noMesh/darkMesh/okMesh` 依次得到 73/22/0/51 和 117/65/0/52。三次重复与三次松开事件均无快照。受控夹具得到 117/27/25/38，另有 27 段只有方块光。逐列核对高度、排序、光值和网格状态，独立复算整圈汇总，并确认三个维度保存、客户端退出码 0。证据在 `build/inflight-experiment/60-surface-ring/checked/console.log`。此次为探针验收，原路线暗圈画面仍待与日志对齐。
- 60.4 部署。JDK 25 `gradlew.bat :mod:build` 成功。构建、隔离运行及 26.3-A FarLands 实例覆盖安装件 SHA-256 均为 `F9D76CC6A61AA156AE61A89708E402939B2596AAEE2AFF2B6A9A83F8B5FD0020`。旧件备份为 `farlands-g1-mod-1.0.3.jar.before-60`，旧件及 fork 哈希与基线一致。

## 编译积压时间序列 · 61

- **closed**（只读探针的实现、隔离验收和部署）。基线 `7daceaf`，仅 `docs/TASK.md` 有用户交接改动。目标客户端未运行。原安装 mod SHA-256 为 `F9D76CC6A61AA156AE61A89708E402939B2596AAEE2AFF2B6A9A83F8B5FD0020`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态为客户端位置和帧、已加载区块高度图、渲染段网格及调度器待调度队列。唯一改动为加入时间序列探针。
- 61.1 实施前预期与完成条件。用配套 fork、种子 1729、起点 (80.5,150,0.5) 和视距 6 / 模拟距离 5 的隔离新世界，观察静止、匀速移动、跨帧和停飞。预期移动或切帧后 10 秒内每 100 客户端 tick 至多一条汇总，静止且超出窗口时静默。用同一时点 F9 核对地表计数，为每个应用成功的切帧核对一条标记和重标数，并验证正常保存退出。JDK 25 构建成功后覆盖安装，核对哈希并中文提交。只有原路线取得切帧前后及稳态飞行样本，才判定实际暗圈属于哪种时间形态。
- 61.2 口径。每 100 客户端 tick 检查位置是否较上一 tick 改变，或是否处于切帧后 10 秒窗口。只有命中才扫描已加载外圈地表，不排序、不输出逐列明细。时间戳 `t` 为 Unix 毫秒。配套 fork 的 `getCompileQueueSize()` 由 `javap` 确认为读取 `SectionTaskDynamicQueue.size()`，包含待调度的编译和透明面重排任务，取不到时记 `-1`。标记字段沿用渲染切帧已有计数。重键路径记录区段数及补标数，整池重置时 `sections=0`，`reDirtied` 为重置前的区段数。
- 61.3 隔离验收。种子 1729、视距 6 / 模拟距离 5。到达固定起点后先沿 +Z 以 0.24 方块/tick 移动，再沿 +X 以 0.55 方块/tick 移至下一次切帧附近。7 条汇总都落在 100 tick 边界，与同一时点 F9 计数及队列复读吻合。epoch 1/2 各一条标记，均为 `sections=4056 reDirtied=0`。第二次切帧停飞后约 1.1、6.1 秒各有一条，继续静止至约 20 秒退出，后续无汇总。三维度保存，客户端退出码 0。该路线移动样本中 `noMesh/surface=64/119、64/119、55/120`，第二次切帧后为 `28/122、28/122`。各采样时点 `darkMesh=0 compileQueue=0`。该次未采到切帧尖峰，且目前间隔无法排除短于采样周期的尖峰。日志位于 `build/inflight-experiment/61-ring-auto/checked/console.log`。
- 61.4 部署。JDK 25 `gradlew.bat :mod:build --offline` 成功。构建、隔离运行及 26.3-A FarLands 实例安装件的 SHA-256 均为 `036F7DE16F97934D06E431FFC2FD31BB6A26B1BDEC42A49F6AADD3847B4DFEF7`。原安装件已备份为 `farlands-g1-mod-1.0.3.jar.before-61`，旧件及 fork 哈希复核一致。
- 61.5 原路线归因沿用 58 的暂停边界。恢复条件为同一路线取得画面及连续 `RingAuto` 切帧前后和稳态日志。若峰值与切帧重标、队列增长同步并回落，拆开统计挂起编译与落列导致的重标，再做单变量切帧路径对照。若离开切帧窗口仍长期缺网格，队列持续偏高时测入队率、编译完成率和上传率，队列偏低时看可见性与入队条件。

## 切帧网格保留 · 62

- **paused**。代码、隔离验收和部署完成，暂停边界为 24/20 原路线的用户实机验收。恢复条件为用本版安装件重走同种子、同起点和同方向路线，同次对齐切帧行、切帧前后 5 秒内的地表样本和画面。
- 起点 `ebad275`，`docs/TASK.md` 有用户交接改动。目标实例未运行，只见 HMCL 启动器。原安装 mod SHA-256 `036F7DE16F97934D06E431FFC2FD31BB6A26B1BDEC42A49F6AADD3847B4DFEF7`，fork SHA-256 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态为区块缓存、渲染池、脏状态环、遮挡图和编译队列。事务由客户端线程持帧写锁执行，并等待遮挡后台任务。
- 实施前预期与完成条件。固定同一 fork、种子 1729、视距 6、模拟 5、从 (80.5,150,0.5) 开始的隔离新世界。按绝对段键核对事务前、重键后及首个相机重定位后的段对象、网格引用和槽位。同窗预期 kept 等于段数且 recreated/dropped 为 0。验收还包括新日志、JDK 25 构建、备份、安装哈希和中文提交。原路线切帧后 5 秒须同时达到 noMesh 少于 60、占比低于 15% 且暗圈消失。
- 遮挡图回退夹具预期。沿用候选版隔离路线和配置，每次切帧注入一次遮挡图字段写入失败。预期出现故障注入标记，遮挡图使用现有 ViewArea 重新建立，段对象和网格引用保留，切帧仍成功并正常保存退出。
- 隔离结果。旧版首次启动遇到原生异常，复跑沿用 61 的客户端选项。旧版对照两次各检查 3887 段，原有网格引用分别为 1898/2012，均保留。候选夹具补齐最高一层，正常及强制遮挡图回退各两次切帧，四次均为 `sections=4056 kept=4056 recreated=0 dropped=0 reDirtied=0`。正常两次分别保留 1916/2031 个网格引用和 168/269 个完成任务引用。强制回退两次分别保留 1909/2017 个网格引用和 164/262 个完成任务引用。事务后和首次重定位均无错误键，三组正常保存退出。夹具只作探针，证据在 `build/audit62/{baseline2,candidate,graph-fallback}/console.log`。
- JDK 25 `gradlew.bat :mod:build --offline` 成功。构建、隔离运行和 26.3-A FarLands 覆盖安装的 mod SHA-256 均为 `A9EE8D9935263A86E5D5E8953B2C6E79A840C2CE608FC0771C4520F488F3DCC5`。旧件备份为 `farlands-g1-mod-1.0.3.jar.before-62`，备份和配套 fork 哈希与基线一致。

## 切帧重发归因 · 63

- **closed**（整片重发已复现、归因、修复并通过受控和自然飞行复测）。基线 `09a2219`，仅 `docs/TASK.md` 有用户交接改动。目标实例未运行，只有 HMCL 启动器。原安装 mod SHA-256 为 `A9EE8D9935263A86E5D5E8953B2C6E79A840C2CE608FC0771C4520F488F3DCC5`，fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态由服务端线程持有玩家追踪视图、待发列和发送状态，客户端线程持有保留列集合，用世界和 epoch 对齐。62 的实机日志已确认 epoch 1 客户端保留 2181 列、丢弃 0，切帧所在 tick 无新增待发。
- 63.1 实施前预期与验收。先只加计数探针。使用配套 fork、种子 1729 的隔离新世界、视距 24 / 模拟距离 20，等待起点区块稳定后飞行跨帧并完成 100 个服务端 tick。输出调用数、新增入队数、原版发送数、实际保留列数和发送比值，并检查实际发送中保留列的唯一交集以及单独的补发通道。若整片重发假设成立，交集占保留列数应接近 1。若交集接近 0，按任务验收分支记录并检查网格缺失。归因后若需修复，沿用同一夹具复测。最终需构建成功、覆盖安装哈希一致、中文提交。
- 63.2 首次隔离飞行到 X≈−2080，但观察上限内因写入和票据派发等原因未切帧，未取到比值。复核原实例后补上并行世界生成和 2 并行批次，沿用原 JVM 的 endTickPoll / paceLocalChunks 开关。两次客户端启动在资源重载时因原生访问异常退出。成功运行采用可用处理器数 6、3 个生成线程，原实例为 11 个生成线程。只读夹具比对重键前后的追踪视图、逐列 `isChunkTracked` 和预计差集，同时记录原版后续真实差集及 holder 状态变化。
- 63.3 受控延迟夹具使用同种子独立新世界，6/5，从 (80.5,118,97.5) 向西飞至 X≈−320。夹具延后首次切帧，直到位移大于视距直径，再沿用原静止门。收到首个切帧标记后、应用新帧前，夹具送一个旧帧位置包并延后 200 ms 应用。预期若旧帧输入是重发触发点，追踪中心会先跳回旧帧数值，再回到新帧，旧保留列随之再次入队。夹具只用于因果对照。
- 63.4 基线实测：epoch 1、tick 1001 开始的 100 tick 窗口内，`marks=215 enqueued=215 sent=213 kept=213 ratio=1.0000 direct=0 keptResent=213 keptRatio=1.0000`。事务把追踪中心从 (−21,6) 平移到 (0,0)，viewDistance 保持 6，引用已替换，213 个新旧键的 `isChunkTracked` 一致，初次差集为 0/0。随后收到旧帧位置，两个方向的完整差集各进入及退出 213 列。证据见 `build/audit63/lag-quick-before2/console.log`。
- 63.5 修复前预期：仅更改正常切帧后的移动包接收边界。保留新帧追踪中心，直至服务端线程按连接顺序处理对应 epoch 的客户端 ACK。沿用 63.3 的同一夹具在另一个新世界复测，预期旧帧位置包命中等待区间，追踪中心没有回跳，`ratio` 和 `keptRatio` 均接近 0。ACK 后继续向同方向移动，确认正常移动和新进入列的发送恢复。
- 63.6 24/20 自然飞行基线：从 (80.5,118,97.5) 向西飞到 X≈−2072.5，切帧时旧中心 (−130,6) 正确重键为 (0,0)，viewDistance=24、已替换对象，2181 个追踪键无不一致，初次差集 0/0。随后的实际差集在 tick 4551、4552 两次各进入及退出 2181 列。100 tick 内 `marks=2440 enqueued=1767 sent=761 kept=2181 ratio=0.3489 direct=0 keptResent=761 keptRatio=0.3489`。两次差集反映整片重新判为新进入，发送比值反映前 100 tick 的发包进度。至少 832 次 `prepareTickingChunk` 命中切帧前已可发送的同一 holder，832 次中无 holder 替换。证据见 `build/audit63/matched4/console.log`。
- 63.7 调用链与修复点。项目 `FrameSwitch.java:466` 平移追踪视图和待发键，`FrameSwitch.java:231` 调用原版中心更新。fork 字节码行号显示 `ChunkMap.java:241` 通过玩家当前视图和待发集判断追踪，`ChunkMap.java:1131` 从玩家当前位置取得中心，`ChunkMap.java:1150` 计算差集。旧坐标在 `ServerGamePacketListenerImpl.java:1186` 进入位置更新，随后经 `ChunkMap.move` 两次重定中心。票据恢复导致 `ChunkMap.java:728` 再对就绪列入队。修复从 `MovingOriginTickMixin.java:357` 在发送切帧标记前设定等待状态，重置原版玩家移动基准，通过 `ServerGamePacketListenerImplMixin.java:60` 在服务端包队列按序确认 epoch，期间拦住旧帧玩家位置包和载具移动包。
- 63.8 6/5 受控复测：同位移 (−21,6)，保留 213 列，键不一致和初次差集均为 0。实际命中 `move-gate-v1 droppedPlayer=10 droppedVehicle=0`，确认前后未回跳，100 tick 内 `marks=0 enqueued=0 sent=0 kept=213 ratio=0.0000 direct=0 keptResent=0 keptRatio=0.0000`。窗口结束再向西移动，从本地 X=15.5 到 −30.5，追踪中心按正常顺序经过 (−1,0)、(−2,0)，各新增 15 列，确认新视野仍发送并正常保存退出。证据见 `build/audit63/lag-quick-after/console.log`。
- 63.9 JDK 25 `gradlew.bat :mod:build` 成功。构建、隔离运行和 26.3-A FarLands 覆盖安装的 mod SHA-256 均为 `D5FC38D0DB588C09EAD3A0311A9C9DA54DC6A0D427A986EB38E4CDAD79406442`。备份 `farlands-g1-mod-1.0.3.jar.before-63`，备份和配套 fork 哈希与基线一致。生产路径沿用 `farlands.perf.senderSample` 开关记录 `[Resend]`，窗口从事务提交后开始，至提交 tick 加 100 为止。ratio 取原版发送笔数除以客户端保留列数，keptRatio 则以服务端发送与客户端保留列按绝对坐标去重求交。隔离夹具为未提交的探针。
- 63.10 24/20 自然飞行复测：仍为同种子、起点、路线和位移 (−130,6)，保留 2181 列。epoch 1 等待 ACK 期间拦住 3 个自然到达的旧帧玩家位置包，追踪中心无回跳。100 tick 内 `marks=0 enqueued=0 sent=0 kept=2181 ratio=0.0000 direct=0 keptResent=0 keptRatio=0.0000`。窗口后继续飞行，三个正常差集各有 51 列进入。证据见 `build/audit63/matched-after/console.log`。应用约 6 秒时仍有 `noMesh=435/591 darkMesh=0 compileQueue=0`。重发归因验收通过，缺网格现象沿用 62 的暂停边界。

## 网格自愈扫描 · 64

- **paused**。扫描、安全阀、构建与部署完成，原路线缺网格阈值未通过。恢复条件为同路线对缺网格段逐项比对脏位、编译任务、可见列表和邻列就绪状态。起点 `5da9cde`，仅 `docs/TASK.md` 有用户交接改动。目标实例未运行。原安装 mod SHA-256 为 `D5FC38D0DB588C09EAD3A0311A9C9DA54DC6A0D427A986EB38E4CDAD79406442`，配套 fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态为客户端帧、渲染窗口、已加载列、段网格、脏状态及编译任务。本轮只增加客户端补标。
- 64.1 实施前预期与验收。沿用 63.10 的配套 fork、新世界种子 1729、视距 24 / 模拟距离 20、起点 (80.5,118,97.5) 和向西飞行路线。预期新版扫描每 10 tick 最多补标 64 段，静止且无命中时静默，连续三次单轮补标超过 32 时在同一窗口输出一次含前五段状态的日志。先核对运行件及日志标记，再观察切帧后 10 秒内 `noMesh` 回落到低于 15%、暗圈消失以及 `marked` 收敛到 0。验收还要求 JDK 25 构建成功、覆盖安装哈希一致并中文提交。
- 64.2 扫描由客户端 tick 尾部触发。按游标检查当前 ViewArea 的已加载列，只对非空、网格为 `UNCOMPILED`、无编译任务且脏位为假的段调用原版 `setSectionDirty`。50 tick 汇总取期间最近一次命中的扫描，若始终无命中则取最后一次扫描，其中 scanned 为检查过的已加载段数，queue 为日志时刻的调度队列大小。安全阀按 ViewArea 实例及 epoch 限制一次，样本记录第三次高命中扫描前五段的本地段坐标和补标前状态。
- 64.3 原路线实测。同种子、起点、向西路线和 24/20 配置，切至 epoch 1 时保留 2181 列，窗口内重发为 0。静止约 0、3、6 秒均为 `noMesh=425/591`（71.9%），这三个时点最远的 24 个无网格明细均为 `dirty=true`（地表探针合并了脏位和待编任务）。前 6 秒静止期间 `MeshAudit` 静默。恢复向西飞行后，约 9.4 秒时 `noMesh=436/573`（76.1%）；epoch 1 的两条移动汇总分别为 `marked=18 queue=65` 和 `marked=11 queue=0`。未达到 <15% 的实机阈值，两帧截图未确认黑圈消失。三个维度正常保存，客户端退出码 0。证据在 `build/audit64/matched-after/console.log` 和同目录 `screenshots/`。
- 64.4 受控验收。首轮夹具参数类型不匹配，编译失败且未启动；修正夹具后用种子 1729、6/5 的隔离新世界，构造 1528 个合格段。逐次核对标记累计值，严格每 10 tick 补标 64 段，最后一轮 56 段。第三轮触发一次 leak，五个样本与预先取得的段坐标及状态一致，后续连续高命中未重复报警，全部补标后的额外 60 tick 静默。客户端正常退出。夹具仅供验收，证据在 `build/audit64/controlled/quick/console.log`。
- 64.5 JDK 25 `gradlew.bat :mod:build` 成功。构建件、两次隔离实测及 26.3-A FarLands 实例覆盖安装件的 mod SHA-256 均为 `6A169AD56015C9D8BEF83D20054854286AB8ABD8B220B90E953CC184BBBB81F4`。备份 `farlands-g1-mod-1.0.3.jar.before-64`，备份及配套 fork 哈希复核与基线一致。

## 黑圈三分计数 · 65

- **closed**。已完成只读计数、切帧复测和部署。起点 `a1f9b46`，仅 `docs/TASK.md` 有用户交接改动。目标客户端未运行，HMCL 启动器在运行。原安装 mod SHA-256 为 `6A169AD56015C9D8BEF83D20054854286AB8ABD8B220B90E953CC184BBBB81F4`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共享状态为客户端帧、服务端发布的视距和缓存中心、区块缓存、渲染窗口、已编译网格、光照和编译队列。本轮只扩展只读 `RingAuto` 探针。
- 65.1 实施前预期与完成条件。沿用 64.3 的配套 fork、种子 1729、24/20 视距与模拟距离、起点 (80.5,118,97.5) 和向西飞行路线，使用隔离新世界。飞行中及切帧后 10 秒内每 50 客户端 tick 预期同时看到新字段及 verdict，静止超窗后静默。按客户端缓存和服务端发布的显示范围逐列核对缺数据计数，其余列按地表样本核对网格和光照。若无数据是主要原因，切帧样本应以 `chunk-load` 为主。验收要求新版日志标记、计数与规则核对、正常退出、JDK 25 构建成功、覆盖安装件哈希一致和中文提交。
- 65.2 统计口径。`RingAuto` 对渲染窗口与服务端发布的显示范围取交集，按原版显示距离判定边界。`noChunk` 统计客户端缓存查不到的列。有缓存且有现成地表样本的列进入 `surface`，按地表段网格与其顶面光照计 `noMesh`、`darkMesh` 或 `okMesh`。仅有方块光的样本仍只计入 `surface`。`clientChunks` 为整个客户端缓存的已加载列数。自动采样按同一窗口比较三个异常计数，手动 F9 仍汇总外圈。三项皆为零时输出 `none`。有非零项时取最大项，并列顺序为 `chunk-load`、`mesh`、`light`。JAR 内判定方法的 216 组合检查已通过。
- 65.3 24/20 路线实测。飞往目标时 epoch 0 的 26 个样本均为 `chunk-load`。切至 epoch 1 时保留 2181 列，100 tick 内重发为零。停飞后的前三次自动采样均为 `surface=1981 noChunk=0 noMesh=1167 darkMesh=0 okMesh=814 clientChunks=2181 compileQueue=0 main=mesh`。同一停飞段的三次 F9 外圈样本均为 `425/591`。恢复向西飞行后三次自动样本出现 12–15 个 `noChunk`，`noMesh` 为 1035–1135，判定仍为 `mesh`。32 个样本的分支均与日志中的计数一致。三个维度正常保存，客户端退出码 0。证据在 `build/audit65/matched-after/console.log`。
- 65.4 6/5 独立复核。同种子、同起点，沿同方向飞至约 X=−320.5 切帧后静止。验收探针枚举客户端缓存槽位，按坐标及显示范围独立复算六个列计数，8 个样本均一致。切帧后有四条 `main=mesh`，相邻采样间隔约 2.5 秒，静止到第 205 tick 后无自动采样，三个维度正常保存，客户端退出码 0。证据在 `build/audit65/quick-check/console.log`。验收探针留在忽略的构建目录，部署件仅含项目代码。
- 65.5 JDK 25 `gradlew.bat :mod:build` 成功。构建、两次隔离运行及 26.3-A FarLands 覆盖安装的 mod SHA-256 均为 `0EABE725704124278867CA1C4980EEBD6CCEA5868EF501396932ABD57EE04726`。原安装件备份为 `farlands-g1-mod-1.0.3.jar.before-65`，备份和配套 fork 哈希复核与基线一致。

## ViewArea 一致性 · 66

- **closed**（槽一致性与缺网格入队条件已实测，日志修正及部署完成）。起点 `6fae2a9`，仅 `docs/TASK.md` 有用户交接改动。原安装 mod SHA-256 为 `0EABE725704124278867CA1C4980EEBD6CCEA5868EF501396932ABD57EE04726`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。目标客户端未运行。共享状态包括 ViewArea 槽、窗口中心、渲染段键与原点、已加载列、脏位及编译队列。
- 66.1 预期与验收。先仅加只读探针，沿用 65.3 的新世界种子 1729、24/20、起点 (80.5,118,97.5) 向西飞行，另做 6/5 快速复核。预期每次完成网格保留切帧后输出全部槽审计，且每份自动样本满足 `inView+notInView=noMesh`。若键错位假设成立，预期 `mismatched>0` 或 `notInView>0`。若均为零且仍大量缺网格，转查标脏至入队路径。最终核对构建、覆盖安装哈希及中文提交。
- 66.2 只读基线 6/5，epoch 1，`sections=4056 mismatched=0 outside=0 nullSlots=0`。停飞后的四份自动采样均为 `inView=56 notInView=0`。故转查标脏、可见列表与邻列就绪。预期每个缺网格地表段能依据原版提取路径定位至可见列表缺席、脏位缺席或邻列不就绪，另核对可见、脏位和邻列均满足的段是否入队。
- 66.3 日志口径变更的复测预期。旧 `kept` 由槽数减去重建数得到，可能包含尚未编译的槽。保留该字段并拆出 `keptCompiled`、`keptUncompiled`。预期两者之和等于 `kept`，其中已确认空网格的段归入已编译。沿用 24/20 路线和 6/5 可见性夹具，检查计数不变量、切帧后的槽审计及编译门槛。
- 66.4 6/5 编译门槛夹具，epoch 1。静止的五个时点均为 81 个缺网格地表段，81 个已标脏且邻列就绪，0 个进入相机视锥或 `visibleSections`。保持位置不变，仅转向 180°，50 tick 后降为 3，85 tick 后仍为 3。依据配套 fork 的 `LevelExtractor`，候选先从 `visibleSections` 枚举，再检查脏位及邻列。证据在 `build/audit66/quick-gates-turn/console.log`。此夹具是只读诊断加相机输入，位于忽略的构建目录。
- 66.5 24/20 只读基线，epoch 1，`sections=57624 mismatched=0 outside=0 nullSlots=0`。停飞前三次均为 `surface=1981 noChunk=0 noMesh=1286 darkMesh=0 compileQueue=0`、`inView=1286 notInView=0`。恢复飞行后三次 `inView` 为 1265、1222、1178，`notInView` 仍为 0。32 份自动样本均满足汇总恒等式。三个维度正常保存，客户端退出码 0。证据在 `build/audit66/matched-baseline-after/console.log`。
- 66.6 最终 24/20 复验。epoch 1 的 57,624 个槽全部保留，其中 `keptCompiled=33578 keptUncompiled=24046`，重建、丢弃和补标均为 0。槽审计三项异常均为 0。停飞四份自动采样均为 `surface=1981 noChunk=0 noMesh=1255 darkMesh=0 compileQueue=0 inView=1255 notInView=0`。五份同期夹具样本中，1255 个段均已标脏且邻列就绪，0 个在视锥或可见列表中。原地只改朝向 180°，50 tick 后为 497，其中 144 个已进入可见列表，85 tick 后为 271。匹配路线在切帧前已观察到同类可见性限制。槽位错位和标脏丢失均未在停飞条件下复现，保留计数矛盾来自原字段合计已编译与未编译两类。平移和调度路径无需更改。三维度保存，客户端退出码 0。证据在 `build/audit66/matched-final-turn/console.log`。
- 66.7 JDK 25 `gradlew.bat :mod:build --offline` 成功。构建件、隔离复验和 26.3-A FarLands 覆盖安装件 SHA-256 均为 `244D407D2FB34FCB4947C94C3434A8E7C9E8B4F3CC244225186F404E881B2FB1`。旧件备份 `farlands-g1-mod-1.0.3.jar.before-66` 及配套 fork 哈希复核与开工基线一致。

## 视锥外预编译 · 67

- **paused**。实现、构建、覆盖安装及限额实测完成。暂停边界为黑圈画面关联与录屏对照。恢复条件是在用户原场景复现黑圈，按时间对齐视锥内缺网格、区块数据及画面。起点 `a18bed3`，仅 `docs/TASK.md` 有用户交接改动。原安装 mod SHA-256 `244D407D2FB34FCB4947C94C3434A8E7C9E8B4F3CC244225186F404E881B2FB1`，配套 fork SHA-256 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`，目标客户端未运行。共享状态包括客户端区块数据、ViewArea 槽、相机视锥、标脏状态、编译队列及渲染提取列表。
- 67.1 预期与完成条件。继承 66 的固定种子 1729、起点 (80.5,118,97.5)、向西飞行路线，独立新世界先测只读基线。预期飞行时出现视锥内有非空数据但无网格的段，并对照同期画面。候选只改变预编译，每 20 客户端 tick 至多标记 32 段。预期使用原版编译链且预编译段不进入可见列表，可见缺网格峰值明显下降，目标低于 10，正常帧率下画面不出现黑圈。核对运行标记、计数、构建和安装哈希，中文提交。
- 67.2 只读基线。JDK 25 构建后在隔离 26.3 客户端确认 `section-precompile-v1` 标记。未录屏，种子 1729、24/20、起点 (80.5,118,97.5) 朝西。起飞到首次抵达终点区块 (-130,6) 的 289 个完整 20 帧窗口，`visibleMeshlessMax` 峰值 970、中位 17，窗口帧均值的平均为 55.99，96 窗峰值低于 10。到终点等待切帧期间峰值 4045，切帧后停飞峰值 3975，恢复飞行至结束（含 180° 转向）峰值 6125。计数包含几何视锥内被遮挡的段。两张切帧后截图无法把计数和用户所述黑圈逐帧对应。三维度正常保存。日志见 `build/audit67/off-matched-turn-after/console.log`。
- 67.3 候选预期。沿用同路线与测量口径。客户端 tick 间隔满 20 后在首帧扫描，预算为 32 减去扫描前队列数，下限 0。用每轴扩 48 格的段包围盒判断近视锥边界，限制玩家水平视距，优先地表。通过原版 `setSectionDirty` 和地形更新提取排队。验收探针应看到每批至多 32 段、非零批次至少间隔 20 tick、选中段数据就绪且实际在视锥外得到编译结果。初次开启组在进世界前以 Windows `0xC0000005` 退出，未采样。用相同参数和新的隔离目录复跑。
- 67.4 帧率复核预期。首对照直飞中段的 2 秒窗口出现不同帧数，原选项均为 `inactivityFpsLimit=afk`。fork 在无输入 60 秒后进入短时 AFK 限帧。追加同一最终 JAR 的关闭/开启对照，两组隔离选项统一为 `minimized`，保留 120 FPS 上限和垂直同步。起点与种子不变，飞至 X < −1780 后保存退出。唯一变量为 `farlands.perf.sectionPrecompile`。以中心区块 X ∈ [−110, −20] 的帧窗和 2 秒帧率遥测复核中段结果，在固定位置截图。若帧率仍不匹配，只报告各组结果。
- 67.5 24/20 完整路线开启组复跑命中 `section-precompile-v1 enabled=true`。231 次调度标记 4814 段，单次最多 32。167 个非零批次均至少间隔 20 客户端 tick。验收探针逐段核对范围、视锥边界和原版编译就绪状态，观察到 4775 个段在视锥外完成编译。直飞至终点峰值 887，等切帧峰值 4002，切帧后停飞峰值 3933，恢复飞行至结束（含转向）峰值 5586。中段两组帧率不同，另见 67.4。切帧后截图均未捕获用户报告的黑圈。三维度正常保存。日志见 `build/audit67/on-matched-turn-after-retry/console.log`。验收夹具是忽略的构建目录内的探针。
- 67.6 JDK 25 `gradlew.bat :mod:build` 成功。覆盖安装至 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`。构建、开启组运行及安装件 SHA-256 均为 `0F48F6D17F5271CDE289212014D5F891DCFCD691DE6BF934FB244642322D82C0`。旧件备份为 `farlands-g1-mod-1.0.3.jar.before-67`，其 SHA-256 及配套 fork SHA-256 与开工时一致。
- 67.7 同 JAR 帧率复核。种子 1729、24/20、未录屏，两组同点起飞，均在 X=−1780.70 保存退出。关闭 → 开启，整段 319 个窗口的峰值 904 → 854。中段中心区块 X ∈ [−110, −20] 的峰值 37 → 33，中位 5 → 3，窗口帧均值的平均 5.10 → 3.18，峰值低于 10 的窗为 184/254 → 206/253。该中段的 22 个约 2 秒窗口中，帧数中位为 232.5 → 230.0，约 116 → 115 FPS。同期两组都存在大量缺列（`noChunk` 为 1641–1810 和 1653–1831），固定位置截图朝前缺少地形，因此这组结果只能评价有数据的段。峰值目标 <10 未达成。证据见 `build/audit67/off-cruise-only/console.log` 与 `build/audit67/on-cruise-only/console.log`。
- 67.8 日志。每 20 个地形提取帧输出 `[Precompile] frames=N visibleMeshlessMax=… avg=…`。预编译调度输出 `[Precompile] marked=… skipped=… queue=…`，`queue` 是扫描前的待编队列大小，`skipped` 是扫描中落在边界带却未被标记的候选数。队列用尽本轮额度时不枚举边界带。若仍有空窗，按进视锥、原版提取、编译完成和上传分段计时；若延迟集中在入队前，保持 20 tick 与 32 段上限，按飞行与转向预测的入视顺序调整优先级。

## 暗圈悬案 · 68（paused）

- **paused**。边界：不再追加探针。已排除“缺块 / 缺光 / 视野内缺网格”三类，实测稳态 `darkMesh=0`、`noChunk=0`、可见缺网格中位数 3–5；唯一稳定线索是“一开始录屏就消失”（观测扰动）。
- 已落地的相关修复：切帧保留渲染网格（`kept=sections`、`recreated=0`）、切帧确认前不再触发旧坐标重发、视锥边缘限额预编译（峰值 37→33）、网格自愈扫描、切帧整批重发默认关闭。用户判断可能已顺手修好。
- 2026-12-10 起临时开启的探针恢复默认关闭：`farlands.perf.lightRing=false`、`farlands.perf.senderSample=false`；修复项 `farlands.perf.sectionPrecompile=true` 与自愈扫描保留。
- 重启条件：能提供**不降低帧率的现场证据**（手机拍屏或外部采集），或用户再次稳定复现。复现时先取 `[RingDump]`/`[RingAuto]`，再按 F3+A 判断是否仍为 stale mesh。
- 产物：安装件 SHA-256 `E1A6F9B5ACCBA61D815F97544092D61DB298FE067D1944FAF62BE3489C9E1644`。

## 绝对坐标 BigInteger 迁移 · 01

- **closed**。基线为 `migration/moving-origin-int` 的 `7f8732c`，工作树干净。原安装 mod SHA-256 为 `E1A6F9B5ACCBA61D815F97544092D61DB298FE067D1944FAF62BE3489C9E1644`，fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- 验收预期：固定原点区段 X/Z = ±2^80，局部列 (3, -4)、局部方块 (53, -61) 可精确往返；零帧与旧 long NBT 仍可读；region 在 ±2^27 边界两侧正确选路；相差 2^64 的两个远端列各自写入并在重开后读回。此轮使用坐标与存储夹具，不启动地形生成。构建通过后核对安装哈希。
- 结构列键已在「结构绝对列宽键 · 01」验收。网络区块包继续使用局部 int，帧消息的原点差进入客户端 int 区块迁移前有带原值的护栏。网络协议的恢复条件为独立立项并覆盖两端互通的验收。
- 现有其他边界：实体/POI 的 region 地址仍走 int，实体、传送和振动等小数坐标仍走 double。整数 NBT 继续读取 int/long；超过 long 的标量用有符号字节数组，位置向量用包含 X/Y/Z 的复合标签。票据保留原有数组和 long 字段格式，超过 long 的字段写十进制字符串。区块 sidecar 使用 scalarwide 的有符号 1024 位列键。
- 验收：JDK 25 `gradlew.bat :mod:compileJava` 与 `gradlew.bat :mod:build` 成功。`LocalFrameTest` 通过 10,027 组方块测试；安装 JAR 搭配目标 fork 运行 `:mod:frameCoordinateCheck`，输出 `PASS frame-bigint-v1`。方块 X/Z 为 `19342813113834066795298869` / `-19342813113834066795298877`，区块 X/Z 为 `1208925819614629174706179` / `-1208925819614629174706180`。区块边界、越界原值、相差 2^64 的 sidecar 列及旧 long NBT 均通过。此证据覆盖坐标和存储组件，未启动游戏世界。
- 构建和安装的 `farlands-g1-mod-1.0.3.jar` SHA-256 均为 `3E9C9A5B55BE10A0FA15624EEECA7CEBEEAA960FC023B991E7B6A327B8C4FCC5`。旧 mod 含有当前分支构建中没有的类（如 `LightRingProbe`），以 `farlands-g1-mod-1.0.3.jar.before-bigint-7f8732c` 保留在原目录，哈希与基线一致。

## 结构绝对列宽键 · 01

- **closed**。基线为 `945dbd4`，工作树干净。26.3-A FarLands 原安装 mod SHA-256 为 `3E9C9A5B55BE10A0FA15624EEECA7CEBEEAA960FC023B991E7B6A327B8C4FCC5`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- 完成定义：使用真实 26.3 类和 Mixin 在离线夹具验证绝对列 (7,-4) 与 (4294967303,-4)，预期截断打包相同、候选各自命中正确起点。验证缓存读写与引用增量、NBT 回读和零帧结构数据对照。仅变更结构列键路径，不运行地形生成实验。构建通过后覆盖安装并核对哈希，中文提交。
- 安装 fork 的 `javap -p -c` 审计：`StructureManager` 持有一个 `StructureCheck`，没有 `structureStarts` / `structureChecks` 列表。起点的 `Map<Structure, StructureStart>` 在各 `ChunkAccess`，由 `get/setStartForStructure` 读取与写入，由 `getAllStarts/setAllStarts` 参与保存、加载和区块升级。 `StructureStart.chunkPos` 是局部 `ChunkPos`；构造器及 `loadStaticStart` 置值，`getChunkPos` 取值，`createTag` 使用传入的局部 owner 写 `ChunkX/ChunkZ`。项目切帧和读档迁移局部几何，另存精确绝对列。
- `StructureCheck.loadedChunks` 为 `Long2ObjectMap<Object2IntMap<Structure>>`，`checkStart` 读，`tryLoadFromStorage/onStructureLoad → storeFullResults` 写，`incrementReference` 更新。`featureChecks` 为 `Map<Structure, Long2BooleanMap>`，`checkStart` 查询与计算，`storeFullResults` 清除对应项。`chunksWithoutStartsInStorage` 为 `LongSet`，`checkStart` 查缺、添加和容量清理，`storeFullResults/incrementReference` 删除。`tryLoadFromStorage` 经 `scanChunk` 扫描。
- `ChunkAccess.structureReferences` 为 `Map<Structure, LongSet>`，`addReferenceForStructure` 写，`startsForStructure/getAllStructuresAt → fillStartsForStructure` 解键后查局部区块；`SerializableChunkData.packStructureData/unpackStructureReferences` 存取 NBT。`ChunkGenerator` 的生成引用、装饰与刷怪查询经这些入口。
- 选择 A。窄列继续使用原容器和编码。越界列的缓存跟随每个 `StructureCheck`，引用跟随所属区块并用独立 NBT 字段保存。非零帧继续按局部坐标即时预测。
- 01.1 基线探针 `PASS structure-baseline-945dbd4`。直接截断再打包时，两列均得到 `fffffffc00000007`。实际旧安装件触发守卫 `structure chunk X: absolute=4294967303 is outside int range`。
- 01.2 候选探针 `PASS structure-wide-v1`。种子 1729，用真实 26.3 类和已应用的 Mixin 构造两个有不同几何的起点。两列均命中正确起点；远列引用计数从 0 增到 1，近列仍为 0。宽引用经 NBT 写入、回读、换帧后重新解析；真实 I/O worker 扫描 sidecar 后正确报告存在及已引用。零帧基线和候选的结构 NBT SHA-256 均为 `0c7a3b68c0fb057f5a219c57884fbb7d60c648e70d1625abc88b01d27e718e47`。共 15 项断言通过，探针位于临时目录 `g1-structure-wide`。本轮证据覆盖结构路径，未启动游戏世界。
- 构建验收 `PASS structure-wide-columns-v1`，覆盖两个相差 2^32 的远键、int 边界混合引用、±2^80 引用 NBT 和带原值的局部换算护栏。JDK 25 下 `gradlew.bat :mod:build` 成功。构建件、已测件与覆盖安装件 SHA-256 均为 `CC487D5E3830603517AD1AFB932527316AAE43DF9D5E40203F195B396F05F1E0`。已验证旧 mod 备份 `farlands-g1-mod-1.0.3.jar.before-structure-wide-945dbd4`，配套 fork 哈希同基线。
- 局部起点 `ChunkPos`、几何及 `ChunkX/ChunkZ` 仍为 int。局部换算越界报告绝对列和原点，几何平移越界报告两个局部列和位移。vanilla `LongSet` 只表示能打包的子集，当前 26.3 引用查询和保存入口还读取宽键子集。绝对宽引用保存在 `structures.farlands:wide_references`，起点绝对身份由所属区块的绝对列恢复。

## 结构起点宽坐标存档 · 02

- **closed**。起点为 `73fc88c`，已跟踪工作树干净。完成定义及验收预期见 `docs/TASK.md`。本轮只改变结构起点存档编码，离线验证结构 NBT，未启动游戏世界。
- 02.1 审计安装 fork 的类常量池及 `javap -p -c`。`StructureStart.createTag` 以 int 写出 `ChunkX`、`ChunkZ`。`StructureStart.loadStaticStart` 读取两值构造局部 `ChunkPos`，海底神殿重建也使用该列。唯一外部调用者为 `SerializableChunkData.unpackStructureStart`。另一处读取为 `LegacyStructureFileFix.extractLegacyStructureData`，将旧世界独立结构文件的数据按 int 打包后迁入区块，当前区块 sidecar 不经过该入口。`StructureCheck` 的存在性扫描读取结构 ID 和引用计数。
- 02.2 仓库的字段读写集中在 `StructureStartTags`。`SerializableChunkData.copyOf` 在快照中增加 `FarlandsChunkX`、`FarlandsChunkZ`，编码为 `BigInteger.toByteArray()` 的大端有符号二进制补码。`ChunkX`、`ChunkZ` 每轴写 int 域内的真实绝对值，越界钳制到对应端点。额外的 `FarlandsLocalChunk` 是两项 int 数组，保存结构部件所在的局部列。`SerializableChunkData.read` 先比对宽列与所属绝对列，错误报告结构 ID 和两列。验证后在交给 vanilla 的临时标签中恢复局部列，再用现有逻辑迁移几何和绑定起点。旧标签直接走 vanilla 的窄字段路径，残缺的新格式会报错。旧 mod 或 vanilla 直接读取新格式会将绝对值或端点当作几何列，非零帧存档应使用支持三个新增标签的版本读取。
- 02.3 26.3-A fork 与实际应用 Mixin 的离线探针输出 `PASS structure-start-nbt-baseline-73fc88c` 及 `PASS structure-start-nbt-v1 assertions=17 seed=1729`。远列 `(1208925819614629174706183,-1208925819614629174706180)` 经 sidecar 写盘、重开并换帧后保持精确，局部列从 `(7,-4)` 恢复到 `(4,-2)`，部件同步平移。改写一个窄字段并移除另一个仍可回读。篡改宽 X 后，异常同时报告保存 X `1208925819614629174706184` 和所属 X `1208925819614629174706183`，两列 Z 均为 `-1208925819614629174706180`。仅有旧窄字段的样本通过换帧恢复。零帧 `(7,-4)` 移除新增字段后结构 NBT 与基线 SHA-256 一致，均为 `0c7a3b68c0fb057f5a219c57884fbb7d60c648e70d1625abc88b01d27e718e47`。非零帧 int 域样本的部件标签照旧，两个窄字段从旧局部列 `(7,-4)` 改为真实绝对列 `(107,-54)`。探针和控制台日志保存在临时目录 `g1-structure-start-nbt-02`。
- 02.4 JDK 25 `gradlew.bat --offline :mod:build` 通过，包含现有 `frameCoordinateCheck`。构建、夹具与覆盖安装的 mod SHA-256 均为 `E1BC6D6A1D9F167BC649D8FC914444C42FF04277D1654A922317D43C3CDBF7CD`。已验证旧 mod 备份 `farlands-g1-mod-1.0.3.jar.before-structure-start-nbt-73fc88c` 的 SHA-256 为 `CC487D5E3830603517AD1AFB932527316AAE43DF9D5E40203F195B396F05F1E0`。配套 fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 坐标宽化 · 67（closed）

- **closed**。绝对区块、绝对方块、绝对区段坐标全链路 `BigInteger`；运行期局部坐标保持 `int`。region 与 sidecar 按 `BigInteger` 选路，sidecar 用 `scalarwide` 的 `WideChunkPos`；越界结构列走 `BigInteger` 宽键旁路；结构起点存档新增 `FarlandsChunkX/Z`（大端补码字节数组）与 `FarlandsLocalChunk`，旧存档回退窄字段。
- 验收：超 2^63 正负坐标精确往返；低 64 位相同的两个远列独立写读；结构存档 17 项夹具断言；零帧存档移除新增标签后与基线逐字节一致。
- 已知边界：非零帧下 `ChunkX/Z` 写绝对列（旧版写局部列），旧版读取这类存档会串位；由支持新增标签的版本读取。
- 下一步：`docs/PRECISION-SAMPLING.md`（格点哈希 + BigInteger 采样）。

## 精度采样独立探针 · 01

- **closed**。基线 `b8e044f`，工作树干净。范围为 `docs/PRECISION-SAMPLING.md` 第 4 节的离线验收。保留 `tools/precision-spike/` 作为独立命令行探针。JDK 21.0.13 的 `javac -Xlint:all` 构建通过，运行标记 `precision-spike-v1`。固定种子 1729，先跑 X=0 对照，只改变 X 复跑远域组。Z 从 -21 到 -14，Y 从 -64 到 320，均含端点。格宽为 32 和 16，密度为 `96 - y` 加两个经三次平滑插值的八度。地表取密度非负的最高 Y。
- 01.1 地形与计时实测如下。每组两次启动 JVM，均用 `-Xmx256m`。每次预热同组 8 列后计时，列均值和单点均值为两次运行各自结果的范围，排除格式化和输出。区块耗时为 256 列串行外推，反映此探针逐点重算格点的开销。

| X | 8 列地表 Y（按 Z 递增） | 相邻 Z 最大差 | 平均毫秒/列 | 平均毫秒/点 | 估算毫秒/16×16 区块 |
| --- | --- | ---: | ---: | ---: | ---: |
| 0 | 94, 94, 94, 94, 94, 94, 94, 94 | 0 | 17.261–18.282 | 0.044834–0.047487 | 4419–4680 |
| 10^307 | 92, 92, 92, 92, 92, 92, 93, 93 | 1 | 45.775–47.963 | 0.118897–0.124580 | 11718–12279 |
| 10^307 + 16 | 93, 93, 93, 93, 93, 93, 93, 94 | 1 | 45.968–49.898 | 0.119398–0.129606 | 11768–12774 |

- 01.2 三组高度序列两两不同，两个远域组的相邻 Z 最大差均为 1，低于 8 格上限。X=0 的密度随 Z 变化，但 Y=94 的 8 个密度均为正（约 0.092–0.272），Y=95 均为负（约 -0.946 至 -0.769），因此 8 列取同一整数高度。
- 01.3 每组各有 3,080 个有限密度样本和 8 个地表高度。对同一 X 逐字节比较两次运行的标准输出完全一致。核验标记为 `PASS precision-spike-v1`，原始标准输出与计时日志位于临时目录 `g1-precision-spike-01-btl01cr1`。本轮结论限于上述样本与探针算法。

## 远距传送 · 68

- **closed**。本轮按 `docs/TASK.md` 验收空帧路径，五项均通过。开工时工作树只有用户预置的清单及本段基线改动。共享状态为目标维度的票据、区块与实体索引、POI、光照和 I/O worker。现装 mod 和实际 fork 与下列基线哈希一致。
- 基线 `45ee46f`，26.3-A，固定种子 1729，全新世界，串行地形生成，视距和模拟距离均为 4。`baseline-06` 确认 `tp-far-v1` 和 `a2-v1 parallel=false`，从零帧出生区执行控制台命令。入队 `0.052 s`，旧帧卸载开始 `0.714 s`，服务端落点 `1.827 s`，传送确认 `2.536 s`，目的列下发 `2.548 s`，首次有效移动 `2.550 s`。绝对目标为原版居中后的 `(2147483600.5,70,0.5)`，落点三轴误差均为 0。同世界回零帧后可移动，回程约 `5.028 s`。先等生成、票据调度和写入静止约 `2.809 s`，再经过旧帧卸载到落点 `2.154 s`，落点至可移动 `0.065 s`。该数据采用内存连接和真实服务端移动处理，未包含实际客户端应用帧及渲染。
- `audit-03` 直接调用现有切帧事务，`delta=(134217725,0,0)`。`ent=25.82 ms`，`maps=8.58 ms`，`FrameStructureGeometry` 的接合点 int 加法溢出后在 `34.40 ms` 报 `ok=false`，原点和玩家位置校验保持原值，发布回调未调用。实测 `SectionPos` 横轴 28 位，旧区段 `-4` 移到 `-134217729` 后会解成 `134217727`。`BlockPos` 会话键能往返较远 int 坐标，仍受 int 坐标域约束。样本两端无法同时位于 ±30,000,000 方块的运行域。
- `seam-01` 使用任务指定参数，输出 `testgen-seam-v3` 和 `done chunks=5 pathInterp=41`，五列地表均为 Y=62，退出码 0。JDK 25 `gradlew.bat --offline :mod:build` 成功。基线构建件与现装 mod 的 SHA-256 同为 `E1BC6D6A1D9F167BC649D8FC914444C42FF04277D1654A922317D43C3CDBF7CD`，测试和现装 fork 同为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- `baseline-06` 和 `audit-03` 的 `FrameProbe` 为临时探针，源码、JAR 和日志保存在 `%TEMP%/g1-fartp-68`。`seam-01` 使用现有接缝探针。测试目录存档已刷新。两套探针保留在临时目录。
- 68.1 仅加测量，去程外部 2.530 秒，进程内 2.475 秒，回程 6.407 秒。两个方向卸载分别提交 1085 / 1076 列，跳过 140 / 149 列，保存提交耗时 60.7 / 47.8 ms。运行标记为 `tp68-v1`，两程落点和移动通过并刷新停服。
- 68.2 唯一变量为远距空帧门控不再等待已提交的区块写回，预期落点提前。去程外部 2.043 秒（进程内 1.970），回程 4.753 秒（进程内 4.750）。去程进程内落点 0.964 秒，余下 1.004 秒主要为目的列下发。
- 68.3 唯一变量为绝对地址目的区预取，预期回程命中已有存档且缩短落点至下发；当目的列从未生成时只预取出空结果。去程外部 2.165 秒（进程内 2.122），回程约 3.141 秒（进程内 3.138）；回程落点至下发降至 40 ms。两程坐标准确，源区出生位置由 vanilla 选择，零帧固定地表为 Y=63。
- 68.4 运行前预期：唯一变量为把旧帧撤票起点移到玩家与脚下区块可用时，仍等待旧帧的生成、卸载、POI 与光照全部收敛才发布。预期缩短入队到卸载，保留原版异步卸载和保存。
- 68.4 首次早撤票在 35 秒内未发布，主区块表、票据、卸载表和实体表均已空，探针最后以存档命令取消请求，仍在原帧并正常停服。该次不计为通过。
- 68.5 唯一变量为拆开门控日志，预期确定 68.4 的具体卡点。两次复测分别为去程 1.480 / 1.461 秒，并观察到两程成功；第一次回程 1.607 秒。构建曾在 Windows 临时目录清理报 `DirectoryNotEmptyException`，原样重试通过，失败件未用于运行。
- 68.6 运行前预期：唯一变量为在新帧建立短时目标票据，让目标 3×3 列先达到 FULL 再加入玩家；预计首列只依赖中心附近的生成，日志新增 ready。原版区块循环仍负责目标 I/O 与生成。
- 68.6 目标 3×3 就绪后再落点实测去程 1.195 秒、回程 1.335 秒，去程进程内 ready 1.080 秒、落点 1.090 秒、下发 1.125 秒。
- 68.7 由原版玩家票据跟踪器撤除 PLAYER_LOADING，并围绕发布清理旧局部缓存和预取生命周期。在 68.4 中途发给已摘除玩家的临时近传送也暴露了竞态，现拒绝此类二次请求。首测两程 1.092 / 1.188 秒，重复跑图约 1.000 / 1.470 秒。首次补充脏列验证在绝对列 (0,0) 与 (134217725,0) 写不同标记，回程读回金块，flush 后核对两个不同 region 文件的原始 NBT 均含对应标记。
- 68.10 最终候选增加保存待完成计数及摘除期间的玩家保存坐标保护。固定种子和目标沿用基线，vanilla 出生散布使初始玩家位置在各次全新世界间变化。下列部署证据采用普通性能跑图，写标记和回滚另测。
- 68.10 无界面性能验收：控制台输入至首次有效移动去程 **1.042 s**（基线 2.550 s），回程 **1.186 s**（基线 5.028 s）。去程外部累计入队/卸载/发布/落点/下发分别为 0.064 / 0.083 / 0.399 / 1.011 / 1.039 s。两程均使用真实服务端移动处理并通过绝对坐标三轴零误差校验。去程发布至目的区 FULL 约 0.606 s，落点到下发约 0.028 s。无图形渲染。
- 68.10 进程内原始证据（毫秒）：
  - 去程 `[Tp68] enqueue=1.4349 unloadStart=20.541 frameReady=336.6182 ready=942.8756 landed=948.8449 sent=977.177 firstMove=978.97 total=979.1318 ok=true`
  - 回程 `[Tp68] enqueue=0.0677 unloadStart=1.0407 frameReady=188.9509 ready=1151.4264 landed=1154.656 sent=1182.4751 firstMove=1183.3813 total=1183.7191 ok=true`
  - 去程 `[Tp68] save dirty=1141 skipped=84 ms=83.7344 pending=1115`。回程 `[Tp68] save dirty=722 skipped=89 ms=15.8025 pending=707`。计时从命令在服务端执行开始。pending 是发布前仍未完成的区块写入数。
- 68.11 最终候选新世界加写标记后，去程 0.977 s、回程 1.233 s。零帧回程读回金块，flush 停服后绝对列 (0,0) 与 (134217725,0) 对应的磁盘 NBT 分别含金块与钻石块。两列的 NBT SHA-256 为 `5e6e8ca07fd1a40009cd3bd398afd758dcfe55e7a9cd4042d8ebc2ebf3bb32f2` 和 `2ef47d567ce3648a37ee61f13020c1140aa7ad67fbc7e540a4eee9bf1c154241`。
- 68.12 旧帧卸载中主动 flush，探针输出 `ROLLBACK origin=zero positionUnchanged=true playerRegistered=true`。随后刷新和停服成功。
- 68.13 JDK 25 `gradlew.bat --offline :mod:build` 成功，`frameCoordinateCheck` 通过。覆盖安装 26.3-A FarLands，构建件、性能测试件和安装件 SHA-256 均为 `97CCAFBA85108655F849B1BAA08FD271394F57A48BBCA80E2AAB2AD2933AAC00`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。旧 mod 原地备份为 `farlands-g1-mod-1.0.3.jar.before-tp68-45ee46f`。用安装件跑 `testgen-seam-v3`，5 个 FULL 列、41 次插值、四条边界最大差为 0，正常停服。无界面探针、运行日志、构建与安装记录保存在 `%TEMP%/g1-fartp-68`。

## 精度采样性能探针 · 02

- **closed**。从 `ecc7a60` 的干净工作树起步。保留 `tools/precision-spike/` 命令行探针。固定种子 1729，X 从 10^307 到 10^307+15，Z 从 -32 到 -17，Y 从 -64 到 320，均含端点。JDK 21.0.13 以 `javac -Xlint:all -Werror` 构建。各步在两个独立 `-Xmx256m` JVM 内确认并刷新版本标记，先预热同一坐标区块，再用全新采样状态生成并计时。时间含准备、密度与地表计算，排除输出。原始输出和计时日志在 `%TEMP%/g1-precision-performance-02`。

| 步骤 | 平均 ms/列，两次 | 16×16 实测 ms，两次 | 两次标准输出逐字节一致 |
| --- | ---: | ---: | --- |
| 02.0 原采样器 | 50.738 / 52.499 | 12988.963 / 13439.754 | 是 |
| 02.1 每轴一次分解，Y 递增 | 50.196 / 48.135 | 12850.139 / 12322.655 | 是 |
| 02.2 复测已有的双精度小数与插值 | 45.880 / 47.395 | 11745.302 / 12133.186 | 是 |
| 02.3 4×8×4 角点采样 | 0.617 / 0.645 | 158.051 / 165.010 | 是 |
| 02.4 区块内共享格点哈希 | 0.063475 / 0.047270 | 16.250 / 12.101 | 是 |

- 列均由实测区块除以 256，乘回 256 的外推与区块实测相同（取整前）。02.1 的预跑按八度各做一次分解，耗时 46.826 / 46.788 ms/列，区块 11987.531 / 11977.658 ms，两次输出一致。表中 02.1 改为每轴只做一次 32 格分解，从它推导 16 格结果，连同 Y 游标一起移出逐点分解。02.0–02.2 的地形数据逐字节一致，02.2 与 02.1 使用同一代码。
- 02.3 每 section 有 5×3×5 个角点，共用边界采样面。区块内 784 个可直接对照的角点密度与 02.0 一致。02.4 按八度隔离缓存，先按绝对格点 X/Z 绑定竖列，再按 Y 缓存哈希映射的双精度值。每次区块生成单独持有缓存。抽查该坐标的 19,600 次查询含 290 个格点值（粗、细八度分别为 56 和 234），命中 19,310 次。02.3 与 02.4 的地形数据逐字节一致。
- 最终标记 `precision-spike-v2.4`，两次完整标准输出均为 3,477,509 字节，SHA-256 为 `b21ba658b41e2feffa7e2d421f315151905669033ab1d22960a116c038311d46`。每次 98,560 个有限密度样本，地表 Y=91..93，同一 Y 的密度随坐标变化。区块内 X/Z 各 240 对邻列及 X+16 区块接缝的最大高度差均为 1。另以 ±10^307 和各自向负 X 偏移 1 的起点验证全局对齐，两组各 240 个重叠列的密度和高度逐字节一致。两次主样本均达到 400 ms 目标。结论仅覆盖该离线探针及上述条件。

## 远域区块提供者 · 01

- **closed**。起点 `66d57a0`。完成定义见 `docs/TASK.md`。本轮验收实际 `buildTerrain` 入口的采样、区块方块、确定性、近域对照和耗时。测试使用 26.3-A fork、JDK 25、种子 1729、独立全新普通世界、关闭结构生成及并行调度。
- 01.1 近域基线在零帧局部区块 (50,-29) 跑原版 `doFill`。01.2 在地形 worker 提交处按绝对方块范围决定远域采样。输入为 section 单位的精确绝对 X/Z，任一轴有方块超出 ±2^53 即走远域。采样复用探针的两八度格点缓存和 4×8×4 插值，只求密度可能过零的 Y 切片。远域写入目标区块内的 section 并初始化地形高度图。边界检查与探针 256 列地表高度对照通过，范围 Y=91..93。
- 01.3 `gradlew.bat :mod:build` 成功。候选第一次完整构建在原有 `frameCoordinateCheck` 的 Windows 临时目录清理处失败（`DirectoryNotEmptyException`），原样重试通过，失败构建未用于运行或安装。
- 01.4 远帧原点 section 为 (10^307/16,0,-2)，目标局部区块 (0,0)，首格绝对方块 X/Z 为 (10^307,-32)。原样启动在 `SectionStorageFrameMixin.farlands$readPoi` 通过 `LocalFrame.absoluteIntNarrow` 将 POI 区块 X 转为 int 时阻塞。临时隔离 POI 读取后，启动时的保存又在 `EntityStorageFrameMixin` 的空区块键处遇到同一窄化限制。验收用临时探针只对远帧提供空 POI 和实体读取并跳过实体写出，随后用原 `testgen-grid-v4` 请求一个 FULL 区块。生产安装件不含探针。存储缺口的恢复条件是分别验证 POI 与实体区块存储可接受精确绝对列。本轮结构、地物、含水层、生物群系和光照的正确性不在验收范围。
- 01.4 两次独立计时的运行均输出 `terrain-probe-v1`、`vanilla=false`、`pathInterp=0` 并正常停服。提供者耗时分别为 54.623、100.481 ms，地形任务完成耗时 55.401、101.187 ms。单次 FULL 请求含依赖区块，耗时 1612.386、1411.127 ms。两次 98,304 个方块状态逐字节一致，SHA-256 为 `21ee3cb784f71b1fd93175f8dc837180697e3876e9b59f5577660b034cf63be0`。局部 (0,0) 竖列为 -64..-63 基岩、-62..86 石头、87..90 泥土、91 草方块、92..319 空气、320 越界返回 void_air。近域候选仍执行原版 `doFill`，地形方块状态和 FULL 存档 NBT 分别与基线逐字节一致，SHA-256 为 `2e690b14ccf9297dd7b464888fcf55b3316c82d6b38c871b81008c4d74cabe36`、`e10d677ee7a13a97e1a302c0af411685c6f4d66c4395400201bbcdd063302c13`。探针、385 行竖列和运行日志保存在 `%TEMP%/g1-far-terrain-01`。
- 01.5 覆盖安装到 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`。构建件与安装件 SHA-256 同为 `B9DC750C21004F6B864F179204486145977F1E84B8CCCEFAC8C50B42DE9F1D73`。原安装件备份后缀为 `.before-far-terrain-66d57a0`，SHA-256 `97CCAFBA85108655F849B1BAA08FD271394F57A48BBCA80E2AAB2AD2933AAC00`。fork SHA-256 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 集成合并 · 2026-12-10

- **paused**。合并、构建、隔离复验和覆盖安装已完成。暂停边界为无夹具的 10^307 世界启动。恢复条件为 POI 和实体区块存储可按精确绝对列读写，经全新世界复跑并刷新停服。
- 1. 父提交 `f6b44a6` 和 `e7a0eb2`，开工时六处未合并。原安装件 SHA-256 为 `B9DC750C21004F6B864F179204486145977F1E84B8CCCEFAC8C50B42DE9F1D73`，配套 fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。共有历史保留原序，分支新增记录按首次入账时间排列。共享状态与运行前预期见本轮清单。
- 2. JDK 25 执行 `gradlew.bat :mod:build`，`frameCoordinateCheck` 与构建通过。坐标、结构宽键与存档检查通过，远域提供者的类和调用入口齐全。客户端保留常规切帧网格迁移及 `kept/recreated/dropped`、自愈扫描、视锥边缘预编译、帧确认后的重发修复。整批重发、`lightRing` 和 `senderSample` 默认关闭。客户端项目本轮按源码及产物复核。
- 3. 26.3-A 配套 fork、种子 1729、独立新世界、关闭结构和并行生成。原样近域在零帧 (50,-29) 生成 `grid=1 n=1`、`pathInterp=25`，耗时 736.392 ms。运行标记 `tp68-v1` 与 `testgen-grid-v4`，三维度保存与退出码 0。原样远域首格 (10^307,-32) 在 `SectionStorageFrameMixin.farlands$readPoi` 报 `POI region chunk X … is outside int range`。复用历史探针隔离 POI 与实体存储后，局部 (0,0) 命中 `terrain-probe-v1`，`grid=1 n=1 pathInterp=0`、`vanilla=false`，中心 Y=91，提供者 84.538 ms，FULL 请求 2261.120 ms，三维度保存与退出码 0。98,304 个方块状态和竖列与 `e7a0eb2` 逐字节一致，方块状态 SHA-256 `21ee3cb784f71b1fd93175f8dc837180697e3876e9b59f5577660b034cf63be0`。探针只在测试目录注入。
- 4. 沿用 68.10 的内存连接、新世界、种子 1729 与去回程目标。预期坐标断言通过并在 2 秒内恢复移动。实测至首次有效移动去程 0.994 s、回程 1.239 s，进程内 `[Tp68]` 为 933.111 / 1236.622 ms，坐标断言成功且刷新停服。脏列 1090 / 723、跳过 135 / 88、发布前待写 1043 / 716。生成和传送日志分别在 `build/integration-2026-12-10` 和 `%TEMP%/g1-fartp-68/integration-2026-12-10-01/console.log`。
- 5. 覆盖 26.3-A FarLands 的 `mods/farlands-g1-mod-1.0.3.jar`，构建件和安装件 SHA-256 均为 `7D8B7F86FE7844EE98B5E90FD3C496A33BE9FB922CC0F02F733758C884C5CDCB`。原件备份后缀 `.before-integration-2026-12-10`，备份及配套 fork 哈希与开工基线相符。

## 10^307 实机验收

- **paused**。第三堵墙 03 已通过无界面验收。剩余边界为图形客户端连续运行 100 tick 与重启后远域落点和存档复验，恢复条件为用本轮安装件开启独立客户端和存档复验。开工时构建件和安装件同为 `7D8B7F86FE7844EE98B5E90FD3C496A33BE9FB922CC0F02F733758C884C5CDCB`，配套 fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- 01 POI 寻址。基线命中 `tp68-v1`，在 `SectionStorage.prefetch → tryRead → farlands$readPoi → LocalFrame.absoluteIntNarrow` 报绝对列 X=`10^307/16+5` 超出 int。完整数值和全栈见 `build/integration-2026-12-10/307-00-far/console.log`。本轮预期仅让 POI 路径跨过该故障，int 范围内沿用原 region，超出时 POI 标签以精确绝对列保存和查找，I/O 顺序沿用 vanilla worker。候选应推进至下一处故障或 FULL，且通过零帧与 2^31 复测。
- 01 实测：JDK 25 构建成功。候选到达远帧 `Done (3.166s)`，启动保存时推进至实体存储异常。零帧基线和候选均 `n=1 pathInterp=25`，候选走原地形入口，其 98,304 方块状态指纹与历史基线一致（SHA-256 `2e690b14ccf9297dd7b464888fcf55b3316c82d6b38c871b81008c4d74cabe36`）。内存连接 2^31 去回程报告 `ok=true`，基线首个有效移动 1029 / 1485 ms，候选 1379 / 2232 ms。单次计时受目的地加载段影响，后续继续对照。证据目录 `build/integration-2026-12-10/307-01-*` 及 `%TEMP%/g1-fartp-68/307-01-tp-reg`。本轮代码与台账同提交。
- 02 实体列存储。启动保存经 `PersistentEntitySectionManager.saveAll → EntityStorage.loadEntities → farlands$absoluteEmptyKey` 抛出绝对列 X=`10^307/16+6` 的 int 溢出，完整堆栈见 `307-01-far/console.log`。预期只修实体存储路径，精确绝对列用于 sidecar 与空列缓存，读回以原局部列交给 vanilla。远域非空实体坐标应保留方块内偏移。复验远域 FULL、停止刷新、零帧和 2^31 去回程。
- 02 实测：JDK 25 构建成功。无存储夹具的 `307-02-far` 启动用时 1.990 s，`testgen-grid-v4 grid=1 n=1 pathInterp=0` 目标 FULL 用时 286.754 ms，中心地表 Y=91。日志记录实体羊回读坐标误差 0.0，正常停止，写出 684 个地形 sidecar 和 1 个实体 sidecar。零帧 `n=1 pathInterp=25`，方块指纹与 01 一致。2^31 首个有效移动去程 981 ms、回程 1019 ms，两次 `ok=true` 并刷新。
- 03 游戏客户端传送基线。预期从零帧的真实客户端，用控制台传送到 `(10^307+0.5,94,-31.5)`，日志应能核对精确目标、局部 `(0.5,94,0.5)` 和发布到客户端的远帧。着地后 Y 预期为 92，前后两次状态相同且游戏时间增加至少 100 tick。图形客户端截图只由隔离探针触发，服务器运行生产 mod。
- 03 首个故障复现：内存连接重放同一条控制台原始命令，基线日志实际目标 `(1.0E307,94,-31.5)`、局部 `(0.0,94,0.5)`，X 少 0.5 格，命令仍报告成功。此处未抛出异常。原命令和完整日志见 `%TEMP%/g1-fartp-68/307-03-precision/console.log`。候选只修传送投影及其验证，预期原始参数至投影保持十进制精确，目的帧发布后按局部位置断言。
- 03 第三堵墙 **closed**。26.3-A fork、JDK 25、种子 1729、独立新世界、关闭结构及并行生成，视距和模拟距离 4。零帧 (50,-29) 的 MOTION_BLOCKING 高度均为 63。安装件以 `tp68-v1` 切帧并输出 `tp-exact`。内存连接玩家执行 `tp 1e307 94 -31.5` 后，从实际帧原点和玩家局部坐标重建的绝对落点与字面量逐位一致，局部为 (0,94,0.5)，WORLD_SURFACE 高度为 92。命令至探针确认落点分别为 966.191 / 983.070 ms（候选、安装件），安装件 `tp-exact` 为 948.628 ms。显式 `teleport @s` 用完整十进制 X 保留 +0.5，带符号和指数写法通过，非授权玩家位置不变。基线与候选的普通近距和相对落点分别同为 (100.5,70,0.5) 与 (100.5,80,0.5)，`tp 2147483600 70 0` 均落到 (2147483600.5,70,0.5)，耗时 1099.023 / 897.993 ms，三条普通命令均无 `tp-exact` 日志。解析探针通过严格阈值、负小数向下取整和其他命令形式放行检查。JDK 25 离线构建首轮遇到现有 Windows 自检目录清理的 `DirectoryNotEmptyException`，原样重试通过。安装件完成刷新停服，构建件、测试件和安装件 SHA-256 同为 `700923350F97D01EFFADCB38475995748E77551616BF02BA3539C50D05D57D6C`，旧安装件备份后缀为 `.before-tp-exact-1d23c7a`。临时探针、运行及安装日志在 `%TEMP%/g1-tp-exact-03`。
## 客户端远帧应用 · 04

- **paused**。客户端水平远距判定已在 `91dbfbd` 提交。剩余验收边界为隐藏窗口的客户端坐标核对与两条近距命令对照。在独立隐藏窗口测试中核对 `10^307` 客户端落点和 `2^31`、近距传送后恢复验收。原清单保留在 `9f2c60c:docs/TASK.md`。

## 极远主世界地形验收 · 01

- **closed**。种子 1729、26.3-A identity fork、独立新世界分别验收一个目标 FULL 区块。工作流和开工共享状态见 `docs/TASK.md`。证据在 `build/far-terrain-verify/terrain-dumps.zip`，含两阶段的 385 行竖列、16×16 高度矩阵、直方图、版本标记和日志。临时夹具为探针，构建件内无探针。
- 01.1 基线的三个 TERRAIN 样本均命中绝对采样。正负 `1.8e24` 地表分别为 Y=92–94、95–98，标准差 0.485618、0.439293，草层以上均为空气。历史 `(10^307,-32)` 地表为 Y=91–93，标准差 0.653967，中心 Y=91。FULL 比地形阶段分别多 11、16、10 个高于草层的方块。首轮探针的帮助类误放在 Mixin 包中，移出后用新世界重测。
- 01.2 生产变量仅为增加与绝对区块格对齐的水平梯度起伏。预期正负样本标准差均超过 1，草层以上仍全为空气。格点上梯度位移为零，历史中心的 385 行竖列应保持一致，整块其余列可随统一采样规则变化。预期负坐标通过精确区块格点及非负格内偏移得到连续采样。FULL 地物行为另行测量。
- 01.3 单独更改 FEATURES 写入边界。01.2 已使正负样本 TERRAIN 标准差分别达到 2.637514 和 1.950170。FULL 两个样本仍各有 6 个方块高于草层。预期候选的 TERRAIN 方块数据与 01.2 完全一致，FULL 的草层上方均空气、仍有地下地物。沿用固定正负坐标、历史坐标和实机精确落点的独立新世界。
- 实测低起伏的原因是远域提供者将间距 32 和 16 方块的平滑格点噪声限制在 ±7 的总位移，再按 4×8×4 采样插值。两个目标区块的大多数柱只差一格。原 TERRAIN 的每个草层以上均为空气。FULL 的少量非空气来自地物步骤，天花板在所有样本中均为空。生产修复使用精确区块 X/Z 哈希共享边上的梯度，格内小数参与插值，地形截取范围随位移上界扩展。原格点按 floor 分解，新增梯度以精确区块坐标为格点，负轴也用 0–15 局部偏移。FEATURES 按目标区块的地面高度拒绝高于地面的非空气写入，保留实测的地下地物。
- 实机日志另记录 `tp 1808764368955220359643137 200 0`。只读核对该坐标的已保存 FULL 区块，地表 Y=92–96、标准差 0.869604，草层上方共 10 个短草，取样列 Y=94–319 为空气。采用该精确坐标另建新世界，沿用种子 1729，结构及并行生成开启。复现低起伏，未复现实心到顶。图形表现未复验。
- 最终的四组中 256 列均有草层，草层以上所有有效 Y 都是空气。高度图与逐块扫描一致。01.3 地形阶段的方块数据与 01.2 完全一致。正负字面样本竖列草层分别为 Y=94、96，向下四格泥土，再向下是石头及基岩，向上到 Y=319 为空气。历史中心整个 TERRAIN 竖列逐字节一致，-64..-63 基岩、-62..86 石头、87..90 泥土、91 草、92..319 空气。Y=320 超出维度。历史整块 98,304 个方块的 TERRAIN 指纹由 `21ee3cb784f71b1fd93175f8dc837180697e3876e9b59f5577660b034cf63be0` 变为 `6c377aa66ae563ccc34ee0f5d6a1d41b9a8e6169a3f886a13617ad11399ed1e4`，反映其余列的新增起伏。

| 绝对 X、Z | FULL 高度范围与总体标准差（前 → 后） | TERRAIN 毫秒（前 → 后） | FULL 毫秒（前 → 后） | 高于草层的方块数（前 → 后） |
| --- | --- | ---: | ---: | ---: |
| +1.8e24、0 | 92–95 / 0.518635 → 86–94 / 2.637514 | 141.267 → 91.964 | 2633.832 → 1296.116 | 11 → 0 |
| -1.8e24、0 | 95–98 / 0.503997 → 90–98 / 1.950170 | 94.988 → 119.639 | 1955.396 → 1372.696 | 16 → 0 |
| 1e307、-32 | 91–93 / 0.691572 → 86–97 / 2.591934 | 58.489 → 77.824 | 1456.199 → 1643.970 | 10 → 0 |
| 1808764368955220359643137、0 | 92–96 / 0.868128 → 87–95 / 2.007052 | 58.896 → 54.088 | 1635.333 → 1561.586 | 10 → 0 |

- 计时为每个新世界的一次请求。FULL 含依赖与探针开销。正向候选复跑高度矩阵一致，TERRAIN / FULL 为 60.870 / 1308.971 ms。运行标记为 `testgen-grid-v4`、`terrain-probe-v1` 和 `terrain-dump-v1`，绝对路径 `vanilla=false`、`pathInterp=0`。候选均保存三维度并正常退出。
- JDK 25 `gradlew.bat --offline --no-parallel :mod:build` 通过，含 `frameCoordinateCheck`。首次构建和首次重试遇到已有 Windows 自检目录清理错误 `DirectoryNotEmptyException`，构建改用工作区临时目录后通过。已覆盖 26.3-A FarLands 的 mod，构建件、测试件、安装件 SHA-256 均为 `7A15829E4DA81DA6AC6DA4483287FDEA4EEB68797F561CBCB007E484A4A3A67A`。原件备份后缀 `.before-far-terrain-9f2c60c`，备份哈希等于开工安装件。配套 fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 极远传送后鞘翅与烟花 · 01

- **closed**。起点 `abd21e3`，安装基线同前一节。独立新普通主世界，种子 1729，生存、结构及并行生成关闭。专服视距/模拟距离 4/4，隐藏窗口的集成客户端 4/5。专服用内存玩家驱动收包入口，集成客户端确认 `isMemoryConnection=true`，走客户端起飞和使用道具入口。两个夹具为临时探针，未纳入发布 JAR。预期及验收清单见 [TASK.md](TASK.md)。
- 01.1 以配套 fork 的 javap 核对：`Entity.position/chunkPosition` 对应位置与局部列，`ServerChunkCache.getChunkNow` 非空表示当前 FULL；`LivingEntity.isFallFlying` 读同步标志位 7，`Entity.getPose/onGround/isNoGravity/getDeltaMovement` 提供真实状态，`LivingEntity.isInWall` 调用 `Entity.isInWall` 的方块碰撞检查，模式来自 `ServerPlayer.gameMode`。采样每 20 个服务端 tick，严格比较任一轴的绝对位置与 2^53，默认开启，`-Dfarlands.player.diagnostics=false` 可关闭。
- 01.2 专服诊断基线在目标 `(1.8e24,94,0)` 的局部列 `[0,0]` 已 FULL，中心柱地表空气起始于 Y=95，落点 `inWall=true`。同列 Y=103 时 `inWall=false`，原版收包入口接受起飞和烟花，消耗 1 枚并附着火箭。隐藏窗口将正在滑翔的玩家传送至 Y=94，服务端在地形中记录到 `onGround=true, inWall=true, pose=FALL_FLYING`。客户端被推出方块后着地。无跳跃的试次烟花为 `Pass`，4→4。追加同条件 OpenGL 对照仍复现落点碰撞和短时姿态滞留，被推出后主动跳跃则能重新起飞，4→3 且有助推。Y=105 空中基线同样通过。永久卡姿态未复现。
- 01.3 根因及修复范围：本条件下命令的精确落点与实际地形相交，着地使原版滑翔停止，地面使用烟花无助推。精确自传送需要换帧时，目的地准备完成后给非旁观玩家检查站立包围盒与方块碰撞。碰撞才向上选第一个足够站立的整数高度，命令反馈报告实际高度及原请求值。样本 X/Z 保持精确，Y=94→96；半径跨相邻高柱，中心柱的 Y=95 仍不足以容纳整个包围盒。空中精确落点和近域入口照常走原有行为。
- 01.4 最终件在隐藏窗口执行原命令后落在局部 `(0,96,0)`，`loaded=true, inWall=false`。跳跃后 `fallFlying=true, pose=FALL_FLYING`，使用前速度 `(0,0.281197,0)`，5 tick 后客户端 `(0,-0.008820,1.634124)`，数量 4→3。着地 `onGround=true, fallFlying=false, pose=STANDING`。同一 JAR 的近域 `tp 0 94 0` 也成功起飞、助推和退出，两组均保存刷新。独立专服复跑验证空中小数落点局部 `(0.5,105.25,0.25)` 按请求保留，关闭诊断时无采样行。专服人工移动包曾未复现自然着地，着地判据采用集成客户端。部分隐藏窗口在 JVM 资源加载阶段退出，最终复跑使用 OpenGL、4 个 JVM 可见处理器及 C1。日志和字节码在 `build/far-player`。
- 01.5 JDK 25 `gradlew.bat --offline --no-parallel :mod:build` 通过，含 `frameCoordinateCheck`。26.3-A FarLands 构建件与覆盖安装件 SHA-256 均为 `E1475D2E1B8F61A5FE89A01DB2BF09741C6D6D09FCA0B8EBC29F6DB4695ECAD3`。原 mod 备份后缀为 `.before-far-player-abd21e3`，哈希与开工一致。配套 fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 原版密度链 · 01

- **closed**。三处生成及存档、CWG 受控拒绝、构建与配套覆盖安装均通过。开工共享状态、完成条件和运行前预期见本轮 [TASK.md](TASK.md)。CWG 实现维持暂停，恢复条件为三轴无限完成后接入 infs-noise。
- 01.1 旧安装件基线命中 `testgen-grid-v4` 和 `terrain-probe-v1`，三个独立新世界均完成 FULL 请求，保存三维度后退出码 0。零帧 (50,-29) 和 X=2^31 的 TERRAIN 均为 Y=62、`vanilla=true pathInterp=25`。X=1.8e24 为 Y=86–94、`vanilla=false pathInterp=0`。Y 为最高非空气方块的坐标。临时探针和日志在 `build/terrain-mode-01`。
- 01.2 候选三个点均完成 FULL 和保存。近域两阶段方块字节和解压 NBT 与基线完全一致。两个远点的 256 柱地表均为 Y=62，但各柱方块状态仍有差异。下一试次只增加只读探针，直接比较 `doFill` 的最终密度缓冲区。预期 X=1.8e24 的精确 X 投影到同一个 double，最终密度是否沿 X 或 Z 恒定由样本判定。沿用固定种子、坐标和独立新世界。
- 01.3 原配套 fork 的字节码仍直接将采样器局部 X/Z 转为 double。探针在 1.8e24 测得工作线程 X 投影相等，但最终密度有 42,945 个样本沿 X 与同一 Y/Z 的首列不同。检查发现发布补丁器默认关闭了 `WideSamplerPatch`。本轮固定候选生成逻辑，只换启用坐标投影的 fork 复验。预期普通零帧仍逐字节一致，远点最终密度按真实绝对坐标采样。
- 01.4 补测 Z 轴。以 (X=0, Z=1.8e24) 作为唯一坐标改动，预期同一 FULL 请求正常保存，并观察 Z 投影是否与 X 一样失去方块分辨率。
- 01.5 实测新 fork 两轴均成功生成 FULL，地表 256 柱均为 Y=62。两组皆有 81,920/98,304 个最终密度样本非有限。补做一个同坐标新世界，仅将旧折叠开关 `farlands.mode` 从默认 `aligned` 切到 `vanilla`，检查非有限样本是否依赖折叠实现。预期大坐标投影仍压平相邻 X，最终密度的有限性与地表由数据判定。
- 01.6 配套 fork 从干净 26.3-A JAR 重建，仅五个噪声采样类的内容有差异，点采样和体采样都核对了 X/Z 投影。安装前在固定种子 1729、结构与并行生成关闭、4/4 视距和模拟距离的独立新世界测试。日志命中 `terrain-mode-v1`、`testgen-grid-v4`、`final-density-v1` 和 `doFill`，四个采样世界均保存三维度并以 0 退出。

| 样本 | TERRAIN / FULL 最高非空气高度 | 附加证据 |
| --- | --- | --- |
| 零帧区块 (50,-29) | Y=62 / Y=62，各 256 柱 | 两阶段各 98,304 个方块状态（393,216 字节）与基线逐字节一致。完整解压 NBT 26,407 字节一致。 |
| 方块坐标 (2^31,0) | Y=62 / Y=62，各 256 柱 | 98,304 个最终密度样本全部有限。FULL 首柱最高固体 Y=54。 |
| 方块坐标 (1.8e24,0) | Y=62 / Y=62，各 256 柱 | 16 个相邻 X 投影为同一个 double。默认旧折叠 `aligned` 下，最终密度 81,920 个非有限值，余下 64 个 Y 切片各自水平恒定。完整方块柱仍有 49 种，样本首柱水面 Y=62。 |
| 方块坐标 (0,1.8e24) | Y=62 / Y=62，各 256 柱 | 16 个相邻 Z 投影为同一个 double。最终密度同样记录 81,920 个非有限值。 |

- 01.7 仅改变旧折叠为 `farlands.mode=vanilla` 的 X=1.8e24 对照也成功保存。最终密度 98,304 个样本全部有限，同 Y/Z 的 X 方向样本全部相等，Z 方向仍有变化。地表仍为 Y=62。本轮保留既有折叠模式的选择，仅启用绝对坐标采样。近域 TERRAIN / FULL / 解压 NBT SHA-256 分别为 `2e690b14ccf9297dd7b464888fcf55b3316c82d6b38c871b81008c4d74cabe36`、`ab0ea5c0cf0c197b2ace8332097e648fd3e455f65436c5e91322bc495a02bd52`、`e10d677ee7a13a97e1a302c0af411685c6f4d66c4395400201bbcdd063302c13`。
- 01.8 专服分别通过世界文件及 JVM 设置 CWG，均记录明确的 `UnsupportedOperationException`，退出码 0，无崩溃报告或 `level.dat`。JVM `vanilla` 覆盖文件 `cwg` 后成功生成并保存，文件值保留。隐藏窗口的单人新世界显示错误提示，未启动集成服务器，存档锁可重新取得，客户端正常退出。
- 01.9 JDK 25 的 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 通过，含 `frameCoordinateCheck`。26.3-A FarLands 实例的构建件、实测件和覆盖安装件 SHA-256 一致，mod 为 `2D770556AF1A71DB92B7774BC90F7F94A0802F7FC2EB15AEAC0640B7F653E6F8`，fork 为 `5FE9B05EB3C41BFC4DC387D14ADA498BF3BA86A8D70B1501BF6ABB15C37D1B6E`。补丁器 SHA-256 为 `C061545AE3F19F5FCEB23DDE2C30E9AAACCD4B1CD2F44E06E9E6C3B3C86733C3`。原两件已备份为 `.before-terrain-mode-33f5ac9`，备份哈希与开工一致。构建、探针、日志及安装记录在 `build/terrain-mode-01`，生产 JAR 无探针。

## V2 · 远域与原版方块状态

- **closed**。诊断对照已按 V2.08–V2.12 在两个内退样本完成，两列均存在残余差异。V2.01–V2.07 的近域对照通过，干净原版在指定远域拒绝 FULL 请求，仅放宽坐标检查后的旧内退样本有 13,885 格差异。
- V2.01 开工 HEAD `4d5b464`，工作树干净，原版密度链战线已关闭。JDK 25 `gradlew.bat --offline --no-parallel :mod:build` 通过，含 `frameCoordinateCheck`。所有试次均使用独立全新默认主世界，种子 1729，关闭结构，视距和模拟距离均为 4，FarLands 并行生成关闭，`terrain.mode=vanilla`，折叠档位默认 `mode=aligned`。原版使用 Loom 缓存的 Mojang 26.3 专服包，SHA-1 与本地版本元数据的 `33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c` 一致。SHA-256 为 `d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64`。FarLands 构建 mod 及配套 identity fork SHA-256 与 01.9 一致。实例仅作只读输入。
- V2.02 近域基线预期逐格一致。原版日志为 26.3，外部 JDI 探针 `jdi-full-v1` 在服务端线程调用 `getChunk(FULL,true)`，返回 `LevelChunk`，随后 `save-all flush` 并退出 0。FarLands 日志为 `1.0.3 no-epoch build (wide identity)` 和 `testgen-grid-v4`，原点 `(0,0,0)`、`grid=1 n=1 seed=1729 pathInterp=21`，保存三个维度后退出 0。两边 (3,-2) 的 98,304 格一致，解压 NBT 的 `LastUpdate` 分别为 44 和 1。
- V2.03 指定远域 (134217727,0) 的最小块 X 为 2,147,483,632。原版 `forceload add 2147483632 0` 报 `That position is out of this world!`。JDI 的等效 FULL 请求在 `GenerationChunkHolder.<init>` 触发 `Trying to create chunk out of reasonable bounds: [134217727, 0]`。原版 `ChunkPyramid.MAX_CHUNK_COORDINATE_VALUE=2097061`。FarLands 以 `(134217727,0,0)` 为帧原点，局部 (0,0)，`grid=1 n=1 pathInterp=25`，保存三个维度后退出 0。
- V2.04 诊断试次从同一原版 JAR 开新世界，外部 JDI 仅在该进程内重定义 `ChunkPos.isValid(int,int)`，放宽坐标检查。预期推进至下一阻塞点或取得 FULL。实测同一坐标在 FEATURES 的 `ChunkGenerator.applyBiomeDecoration → WorldGenRegion.getChunk` 报 `Requested chunk unavailable during world generation`，FULL 请求超时，未写出该目标。保持此诊断条件，目标向内退到 (134217711,0)，最小 X 为 2,147,483,376，原版返回 `LevelChunk`、刷新并退出 0。FarLands 日志确认对应绝对地址、`pathInterp=25`、正常保存并退出 0。实验仅用本地临时探针，磁盘 JAR 和生产生成代码均未被改动。

| 绝对区块 | 组别 | 方块状态 SHA-256 | 解压 NBT 字节 |
| --- | --- | --- | ---: |
| (3,-2) | 干净原版和 FarLands | `1c50e0741ce7c146d494709a692e77026ee8816433959bad19073316231f64dd` | 各 30,472 |
| (134217727,0) | 干净原版 | 无 FULL 存档 | — |
| (134217727,0) | FarLands | `7990943c6b937adcda916f79e205ca36aa8aa3e54ce585f2329bb29ddd0ba48f` | 31,638 |
| (134217711,0) | 原版诊断组，仅放宽坐标检查 | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` | 38,547 |
| (134217711,0) | FarLands | `b8f11a81d83abf35e997957864387cd04bbea5b8420aaf4e7eb6d6d028d4e7f2` | 32,483 |

- V2.05 内退样本 13,885 / 98,304 格不同（14.12%）。以绝对 `(x,y,z)` 数值顺序，第一处为 (2147483376,-63,0)，原版 `minecraft:bedrock`，FarLands `minecraft:deepslate`。140 个 Y 层有差异。峰值 Y=52 有 249 格差异。最多的单向状态变化是原版水、FarLands 空气（3,126 格）。[逐 Y 层差异及状态计数](../build/v2-blockstates/result-far-inset/report.json)。

| Y（闭区间） | -64…-60 | -59…-33 | -32…-1 | 0…31 | 32…63 | 64…77 | 78…319 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 差异格数 | 395 | 1,095 | 2,702 | 3,805 | 5,213 | 675 | 0 |

- V2.06 只将 FarLands 旧折叠切到 `mode=vanilla` 后，内退样本的方块 TSV 逐字节一致，差异仍为 13,885 格。另用默认折叠档位，只把帧原点 X 从 134217711 移到 134217710，同一绝对目标的 FULL 方块有 9,830 格变化，其中 Y=-64…-60 有 427 格变化。偏移帧的指纹为 `9c8c2779ab6905349b6a693b6be7d0998769b5f70719526ceb7616dcb55dbb9c`。实测支持生成结果依赖局部帧。基岩过渡层与 `VerticalGradientConditionMixin → FarRandom.at` 仍用局部 X/Z 播种的源码路径吻合。水、空气和地物多层差异尚未按生成阶段隔离。
- V2.07 [比对脚本](../tools/compare-chunk-blockstates.py) 核对 region 槽位、NBT 的 FULL 状态、坐标与 DataVersion（本轮 5023），解码 26.3 调色板并覆盖 Y=-64…319。导出 UTF-8/LF 的坐标状态 TSV、两份解压 NBT 和逐层 JSON。校验 98,304 个坐标、每层 256 格、属性状态、5 位调色板填充以及单格差异与退出码。原始存档和日志在 `build/v2-blockstates`，输出包括 [近域结果](../build/v2-blockstates/result-near-final/report.json)、[指定远域 FarLands 结果](../build/v2-blockstates/result-far-farlands-only/report.json)、[折叠对照](../build/v2-blockstates/result-far-inset-vanilla-fold/report.json) 和 [帧原点对照](../build/v2-blockstates/result-far-inset-frame-shift/report.json)。

## 生成期绝对坐标播种 · 01

- **closed**。开工 HEAD `b402578`。适用条件为 26.3 identity fork、种子 1729、默认主世界、视距和模拟距离 4、并行生成关闭。全部试次使用全新世界。受控验收固定绝对目标和邻区块的 FEATURES 顺序，四次都保存了 FULL。该阶段结束时 V2 远域对照处于暂停状态，后续诊断见 V2.08–V2.12。
- 01.1 开工验收判据为两组双帧 98,304 格零差异，近域 (3,-2) 的解压 NBT 和 V2 旧基线逐字节一致。近域原点取 (0,0,0)／(1,0,0)。远域 (134217711,0) 无法在零帧保持局部坐标合规，原点取 (134217711,0,0)／(134217710,0,0)。基线差异分别为 9,690 和 9,830 格，远域基岩过渡带原有 427 格差异。原两件安装 JAR 的 SHA-256 已在开工时记录并复制到实验目录。

### 播种入口审计

下表行号来自 26.3 专服包的 `LineNumberTable`。开工时旧 epoch 种子重定向已经退出装载，仍装载的基岩、矿脉和含水层桥接也都使用局部输入。

| 文件与行号 | 修改前 | 修订路径 |
| --- | --- | --- |
| `ChunkGenerator.java:328`、`NoiseBasedChunkGenerator.java:511` | 装饰和生成时刷怪的 `setDecorationSeed` 使用局部方块列 | 绝对方块列 |
| `ChunkGenerator.java:352,393` | 结构装饰和地物的 `setFeatureSeed` 继承局部装饰种子 | 继承绝对装饰种子。索引和阶段仍交给原版 |
| `NoiseBasedChunkGenerator.java:284` | 雕刻器使用局部源区块列和雕刻器索引。26.3 此处调用 `setLargeFeatureSeed` | 绝对源区块列 |
| `VerticalGradientCondition.java:41`、`MaterialSystem.java:234–241,337` | 基岩梯度、表层厚度和冰山随机使用局部方块列 | 绝对方块列。表层噪声按原版比例采样 |
| `OreVeinRule.java:87`、`WorldGenRegion.java:110` | 矿脉和区域位置随机使用局部方块列。普通矿石地物继承装饰种子 | 绝对方块列 |
| `Aquifer.java:322,720–735,756–760`、`FarAquiferHelper.java:12`（开工版） | 含水层位置随机使用局部格点。水位及熔岩噪声用局部格点计算后又叠加方块尺度偏移 | 位置随机使用与区块同尺度的绝对列。水位和熔岩噪声分别按 16／64 方块的绝对格点采样 |
| `ChunkGenerator.java:513`、`Structure.java:146`、`StrongholdStructure.java:32`、`OceanMonumentStructure.java:66` | 结构集合选取、起点、要塞及神殿重建使用局部区块列 | 起点使用绝对区块列。新神殿持久化播种列，旧记录继续按保存时的坐标读取 |
| `RandomSpreadStructurePlacement.java:62–72`、`AbstractSpreadingStructurePlacement.java:117–147` | 局部区块列。散布和掠夺者前哨另分格 | 按绝对坐标定位散布格点，再返回局部放置位置 |
| `BiomeManager.java:105–124` | 模糊边界使用局部 quart 坐标 | 绝对 quart 坐标 |
| `PoolAliasLookup.java:24`、`DesertPyramidPiece.java:398`、`DesertPyramidStructure.java:45`、`NetherFossilPieces.java:81`、`CappedProcessor.java:54`、`RuleProcessor.java:28`、`StructurePlaceSettings.java:120` | 结构位置随机和模板独立散列使用局部方块列 | 绝对方块列 |

同步生成阶段与 BIOMES、TERRAIN 异步工作传递同一份帧快照。int 范围的绝对坐标保留原版种子算式，超出范围时完整折叠有符号 BigInteger 字节。圆环位置生成的种子只取世界种子，方块与区块派生种子不参与此入口。

### 测量记录

- 01.2–01.4 仅修正绝对种子后，近域余 31 格海草／水，远域余 154 格，远域基岩过渡带已为 0。模糊群系边界也切换为绝对坐标。近域零帧曾与旧基线逐字节一致。
- 01.5–01.10 阶段探针在远域确认 TERRAIN 已出现差异，表层材质噪声补上绝对采样后，指定远域剩 3 格。近域目标曾在 TERRAIN 一致并在 FEATURES 首次分歧。普通启动的探针记录了跨区块海草写入顺序不同。验收排除启动落点搜索，并固定邻区块 FEATURES 的绝对 X/Z 顺序。此设置只用于全新测试世界。
- 01.11–01.12 远域残差集中于 (2147483384,68,6) 一列。两帧密度样本为 `-0x1.75dp-14`／`0x1.08dp-13`，填充时已经分别为空气与石头。修正 `ShiftNoiseFunction.java:101–123` 的噪声轴映射 (Z,X,0)，受控远域对照降至 0 格。补丁修订号为 21。
- 01.16–01.18 附加样本 (3,3) 首次测到 352 格差异，其中 278 格集中于 Y=-25／-24。关闭结构后逐格重现。修复含水层的水位及熔岩格点后，打开和关闭结构两组均为 0／98,304。结构打开的试次村庄引用一致，本列未生成海底神殿。
- 01.19 最终验收件四次记录 `absolute-worldgen-seeds-v1`、FULL 完成与停服保存。近域 (3,-2) 两帧相差 **0／98,304**，指纹为 `1c50e0741ce7c146d494709a692e77026ee8816433959bad19073316231f64dd`。远域 (134217711,0) 两帧相差 **0／98,304**，指纹为 `46cfcbc09a02984f99ec9469d7efc26aa8dd272c61fbb7cbbbb0fd81fa1695d9`。近域零帧解压 NBT 与 V2 旧基线逐字节一致，共 30,472 字节，SHA-256 为 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。[受控测试](../tools/test-worldgen-frame.py) · [运行证据](../build/frame-seeds/aquifer-acceptance)
- 01.20 普通启动的远域移帧对照差 16 格，主要为金合欢树叶。固定原点 (134217711,0,0) 重开世界，逐格重现同样 16 格差异，且方块指纹与移帧后的样本一致。地表最高均为 Y=67。[普通启动移帧](../build/frame-seeds/aquifer-ordinary-far-frames/report.json) · [普通启动同帧重开](../build/frame-seeds/aquifer-ordinary-same-frame/report.json)
- 01.21 干净 Mojang 26.3 专服再次拒绝 (134217711,0) 的 `forceload` 和 FULL 请求。实测运行上限为 2,097,061 区块。用同一原版 JAR 开新世界，只在诊断进程内放宽 `ChunkPos.isValid`，目标 FULL 保存并执行 `save-all flush`。对比普通启动 FarLands，差异由 **13,885** 降到 **3,729／98,304**（3.79%）。基岩过渡带 Y=-64…-60 为 **0 格**。最多的是原版水／FarLands 空气 3,191 格。首次不同为 (2147483376,20,15)，原版石头、FarLands 空气。[干净原版拒绝日志](../build/frame-seeds/vanilla-far-inset-clean-rerun/console.log) · [逐层诊断对照](../build/frame-seeds/v2-aquifer-final/report.json)
- 01.22 JDK 25 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 通过，含 `frameCoordinateCheck`。最终 CLI 重打 fork 后，ZIP 内逐项内容与验收 fork 一致。构建、实测与安装 mod SHA-256 为 `80126de5a4bf560a9392098eefbe67b5f57cdb2b3651bb005ca42cb180027d29`，fork 为 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`。原件备份后缀为 `.before-absolute-worldgen-b402578`，SHA-256 与开工一致。实验探针只留在实验目录。[构建](../build/frame-seeds/build-aquifer.log) · [安装核对](../build/frame-seeds/install-aquifer.log)

## V2.08–V2.12 · 绝对播种后的远域诊断对照

- V2.08 起点 `e18790e`，受跟踪工作树干净，播种战线已关闭。验收为四个独立新世界保存目标 FULL、每组覆盖 98,304 格、记录双方指纹、逐层计数及前十处差异。预期首样本少于旧 V2.05 的 13,885 格，基岩过渡带为零，第二样本检查主类是否重复。JDK 25 离线 `:mod:build :patcher-cli:build` 通过，`frameCoordinateCheck` 已执行。实测 mod 与配套 fork 的 SHA-256 同 01.22，当轮重打的 fork 与实测 fork 的 ZIP 项名和内容逐项一致。安装实例及历史存档仅读取。[构建](../build/v2-rerun/build.log) · [配套校验](../build/v2-rerun/fork-verify.log)
- V2.09 两侧用默认主世界、种子 1729、结构关闭、视距与模拟距离 4/4。先跑 Mojang 26.3 专服，SHA-1 和 SHA-256 同 V2.01。两个试次的 `forceload` 均报告超出世界范围，沿用本地 JDI 探针 `jdi-full-v1`。反汇编确认探针重定义仅改变 `ChunkPos.isValid(int,int)` 的比较上限。等效 FULL 请求均返回 `LevelChunk`，`save-all flush` 后退出 0。首样本诊断原版指纹与旧 V2 一致，98,304 格逐格匹配。[711 日志](../build/v2-rerun/vanilla-far-inset-relaxed/force-full.log) · [710 日志](../build/v2-rerun/vanilla-far-inset-next-relaxed/force-full.log)
- V2.10 FarLands 使用串行生成、`terrain.mode=vanilla`、`mode=aligned`、以目标列为帧原点。普通启动，两次日志均有 `absolute-worldgen-seeds-v1`、`testgen-grid-v4`、`grid=1 n=1 seed=1729 pathInterp=25`，保存三个维度后退出 0。两侧存档确认 `Status=minecraft:full`、坐标匹配且 DataVersion 为 5023。[711 日志](../build/v2-rerun/mod-far-inset/console.log) · [710 日志](../build/v2-rerun/mod-far-inset-next/console.log)

| 绝对区块 | 诊断原版方块状态 SHA-256 | FarLands 方块状态 SHA-256 | 差异格数 |
| --- | --- | --- | ---: |
| (134217711,0) | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` | `b350d2a2f0b3df1d94fcd456aec37ce85347289c6eaa704c22fbbd2644b3cc04` | 3,737／98,304（3.80%） |
| (134217710,0) | `9a1c5a73a2b2141ac24cc24de1a2939cace90f2bb0d07419469ad93354ea826e` | `f21fd474275c9afcb2279d35b14cc8008d0427c88dc53e71d510e807d246f295` | 1,771／98,304（1.80%） |

- V2.11 逐层分布。711 有 56 个非零层，Y=-4…77，峰值 Y=50 有 223 格。710 有 40 个非零层，Y=-36…74，峰值 Y=48 有 140 格。双方在两个样本的 Y=-64…-60 均逐格相同。按列取最高非空气方块，711 从原版 62–77 到 FarLands 56–77，有 13 列高度变化。710 两侧均为 67–75，256 列逐列高度一致。[逐层 CSV](../build/v2-rerun/differences-by-y.csv) · [711 完整 JSON](../build/v2-rerun/result-134217711/report.json) · [710 完整 JSON](../build/v2-rerun/result-134217710/report.json)

| Y 区间 | 711 | 710 |
| --- | ---: | ---: |
| -48…-33 | 0 | 14 |
| -16…-1 | 74 | 0 |
| 0…15 | 262 | 11 |
| 16…31 | 246 | 89 |
| 32…47 | 1,189 | 454 |
| 48…63 | 1,928 | 1,196 |
| 64…79 | 38 | 7 |

| 观测类别（每处只计一次，水优先于矿石及地物） | 711 | 710 |
| --- | ---: | ---: |
| 原版水 → FarLands 空气 | 3,191 | 1,346 |
| 原版水 → FarLands 其他方块 | 29 | 281 |
| 固体与空气变化 | 206 | 124 |
| 矿石相关 | 180 | 2 |
| 岩种互换 | 101 | 0 |
| 地物（树叶、地衣等） | 17 | 9 |
| 其他表层或岩浆块变化 | 13 | 9 |
| 基岩 | 0 | 0 |

- 711 的前十处均在绝对 X=2147483376，按 `(Y,Z)` 依序为 `(20,15) (22,0) (22,1) (22,2) (22,3) (22,4) (22,5) (23,0) (23,1) (23,2)`，原版石头 → FarLands 空气。710 的前十处均在绝对 X=2147483360，依序为 `(-36,2) (-36,3) (-36,4) (-36,5) (-36,6) (-35,4) (-35,5) (-35,6) (-35,7) (-34,6)`，原版深板岩 → FarLands 空气。两组均属固体与空气变化。[711 分类 JSON](../build/v2-rerun/result-134217711/categories.json) · [710 分类 JSON](../build/v2-rerun/result-134217710/categories.json)
- V2.12 两个相邻样本共有单向水残差，分别占全部差异的 86.17% 和 91.87%。原版含水层字节码使用 `BlockPos.asLong` 编码并从缓存解码中心坐标。只读探针实测两个目标最小 X 经同一编解码分别回读为 -272 和 -288，确认诊断原版在该坐标范围存在系统性的坐标截断。它是水差异的具体候选机制，方块对照尚未量化其独立贡献。固体与空气差异可能涉及密度或雕刻。矿石和岩种可随母岩、水体及地物放置变化，当前证据无法定位到矿脉入口。711 的 FarLands 普通启动较 01.21 的普通启动输出变化 16 格，以金合欢树叶为主，原版水 → FarLands 空气仍为 3,191 格。基岩带未见残差。探针与分类汇总仅存实验目录；本轮没有生成逻辑改动。[原版坐标往返](../build/v2-rerun/vanilla-blockpos-roundtrip.log) · [验收校验](../build/v2-rerun/check.log)

## Vanilla 生成期坐标语义 · 01

- **closed**。从 `2dbedae` 开工，上一轮 V2 对照已关闭。开工共享状态、预期与逐轮清单见 [TASK.md](TASK.md)。全部验收样本为种子 1729 的独立新默认主世界，视距／模拟距离 4／4，结构与 FarLands 并行生成关闭，`terrain.mode=vanilla`、默认 `mode=aligned`。FarLands 记录 `vanilla-generation-keys-v1`、目标 FULL 和三个维度保存。原版使用既有 Mojang 26.3 专服，诊断进程仅放宽 `ChunkPos.isValid(int,int)`，执行 `save-all flush`。受控 V2 双方先按绝对 X/Z 顺序完成目标邻域半径 1 的 FEATURES，再请求 FULL。双帧组使用同一顺序。

| 生成期入口 | 审计结论 |
| --- | --- |
| `Aquifer.computeSubstance/getAquiferStatus` | 含水层中心使用绝对方块坐标的 int 低位，执行原版 `BlockPos` 26/12/26 位编解码。距离保持原版 int 减法及乘加回绕。水位采样使用解码后的绝对点。 |
| `Aquifer.surfaceLevel/maxSurfaceLevel` | `ChunkPos.pack(int,int)` 的实参是量化后的方块 X/Z，按绝对 int 以 32/32 位编码。缓存预填、点查和回退采样采用同一键域，绕过宽键别名。 |
| `SamplerContext.sampleValueCached` | 点键使用当前采样投影的绝对 int 和原版 `BlockPos` 低位。含水层以绝对点采样时，现有体积缓冲的索引仍按建缓冲时的帧局部坐标查找。 |
| `Biome.getTemperature` | 只在生成期间以绝对位置缓存并计算温度，恢复原版 `BlockPos` 窄键。 |
| `BulkSectionAccess.getSection` | 生成期缓存恢复绝对 section 坐标的 22/20/22 位打包。缓存未命中时仍用原局部位置获取实际区块。 |
| `TreeFeature.place/updateLeaves` | 树位置集合以绝对 int `BlockPos` 的原版哈希表迭代，迭代结果交回局部放置与传播。 |
| `Blender`、宽键及其他打包 | Blender 在正常移帧路径通过局部 32/32 位列键查旧区块的混合数据，无生成宽键别名。legacy 宽别名只由显式宽命令及旧探针安装。存档、结构引用、网络、区块持有表、票据及光照键保持原路径。 |

| 验收 | 结果 | SHA-256 |
| --- | --- | --- |
| V2 (134217711,0)，含历史指纹复比 | **0／98,304** | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` |
| V2 (134217710,0)，含历史指纹复比 | **0／98,304** | `9a1c5a73a2b2141ac24cc24de1a2939cace90f2bb0d07419469ad93354ea826e` |
| 近域 (3,-2)，零帧与旧基线解压 NBT | **30,472 字节逐字节一致** | `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f` |
| 同一绝对区块 (134217711,0)，帧原点 (134217711,0,0)／(134217710,0,0) | **0／98,304** | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` |
| 附加帧原点 (134217728,0,0)，(134217711,0) 对原版历史样本 | **0／98,304** | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` |
| `terrain.mode=cwg` | `farlands.terrain.mode=cwg is not implemented`，启动拒绝、未生成目标区块 | — |

- 01.1–01.2 既有普通对照为 3,737／1,771 格差异。含水层中心修正后为 118／7，水残差归零。补上各生成采样缓存键后，普通对照计数相同。有序的 711 余 4 格树叶距离。
- 01.3–01.5 用绝对 int 哈希恢复树的遍历顺序后，两个受控 FULL 样本同时匹配历史和新跑的原版指纹。随后替换缓存容器实现和 BulkSectionAccess 窄键复验，受控输出继续一致。普通启动在此期间实测 711 有 114 格差异（102 格闪长岩／花岗岩和 12 格树叶／空气），710 为 0 格。跨区块写入探针确认例子 (2147483382,14,13) 可先由 (134217711,0) 写花岗岩，再由 (134217711,1) 写闪长岩。探头引入的调度变化使另一轮普通 711 降到 8 格，彼时树位置集合修复尚未加入。普通 FULL 的位级比较应固定相同的 FEATURES 写入顺序；生产执行顺序没有改动。探针只留在实验目录。
- 01.6 额外帧原点 (134217728,0,0) 导致目标局部最小 X 与截断坐标均为 -272。只改点采样使用局部缓存体积时的索引，差异从 614 降到 0 格。近域 (3,-2) 原点 (0,0,0)／(1,0,0) 也为 0／98,304 格。
- 01.6 最终件普通启动额外试次中，711 和 710 分别有 4 和 0 格差异。711 的 4 格为花岗岩／安山岩 2 格、矮草／高草 1 格及空气／高草上半部 1 格。
- 01.7 JDK 25 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。验收 mod、构建 mod、覆盖安装 mod SHA-256 同为 `5af0a844ae0f699404edf2459695f4f28b8770f1fec93639f2b1573165bd65b0`。原安装备份后缀 `.before-vanilla-generation-keys-2dbedae`，SHA-256 与开工相同。配套 identity fork 保持 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`，与本轮补丁器重打件的 ZIP 项名及内容逐项一致。

[构建](../build/vanilla-cache/build.log) · [V2](../build/vanilla-cache/release-v2) · [近域、移帧、CWG](../build/vanilla-cache/release-regression) · [附加帧](../build/vanilla-cache/round-06-point-volume) · [最终件普通 FULL 对照](../build/vanilla-cache/release-ordinary) · [安装校验](../build/vanilla-cache/install.log)

## V3 · 远域结构与地物原版对照

- V3.01–03 为历史诊断。该轮停在结构开启时的原版矿井溢出，以及海带计数和晶洞采样差异。后续验收见本页「V3 · 结构整数边界与双组验收」。
- V3.01 开工 HEAD `25d0bdf`，已跟踪工作树干净。V1 近域逐位一致，V2 的 (134217710,0)、(134217711,0) 各 0／98,304 格差异。V3 固定种子 1729、全新默认主世界、视距和模拟距离 4、FarLands 串行、`terrain.mode=vanilla`、默认 `mode=aligned`、帧原点 (134217711,0,0)。预期逐块 98,304 格和起点字段一致。先按相同绝对 X/Z 顺序完成 FULL 矩形外一圈及矩形内的 FEATURES，再同序请求 FULL。逐块检查 DataVersion 5023、状态、坐标与指纹；世界生成设置从落盘 NBT 回读。
- V3.02 JDK 25 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 通过，含 `frameCoordinateCheck`。mod SHA-256 `5af0a844ae0f699404edf2459695f4f28b8770f1fec93639f2b1573165bd65b0`，identity fork `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`，Mojang 26.3 专服包 `d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64`，原版 SHA-1 与本地版本元数据一致。沿用 V2 的 JDI 类重定义，字节码唯一变更为 `ChunkPos.isValid(int,int)` 的坐标上限比较。日志确认原版 26.3、FarLands `vanilla-generation-keys-v1`、JDI `jdi-batch-v1`、种子、帧、请求顺序及成功试次的 `save-all flush` 和停服保存。JDI 和写入探针只存在实验目录。[构建](../build/v3/build.log)
- V3.03a 开启结构时 FarLands 完成全部 54 个 FULL，原版在请求 `(134217704,2)` 的 FEATURES 时阻塞。V3.03b 东侧缩窗在 `(134217709,2)` 阻塞。V3.03d 西侧含沉船的较高 Z 窗口在 `(134217700,3)` 阻塞。三次堆栈均指向 `MineshaftPieces$MineShaftPiece.isInInvalidLocation → getBiome → WorldGenRegion.getChunk`，未得原版 FULL。V3.03f 西侧收至 Z=0 后，双方完成报告区两块及直接邻块共 12 个 FULL；另有一圈共计 30 次 FEATURES。V3.03e 单独关闭结构后，全窗口两侧各完成 100 个 FEATURES 请求及 54 个 FULL。V3.03c/g 在新世界单独请求 STRUCTURE_STARTS，分别存下双方 54／270 个同坐标 protochunk。[全窗原版阻塞](../build/v3/structures-on/vanilla/console.log) · [东侧](../build/v3/subset-on/vanilla/console.log) · [西侧外圈](../build/v3/west-on/vanilla/console.log)

### 方块状态与起点

下表 Z=0，每个方块样本 98,304 格。「缺」表示全窗结构开启试次受阻，缺满足直接邻块 FULL 判据的双边样本。每块的双方 SHA-256、首十处及逐层计数见 [开启结构西侧](../build/v3/west-row-on/comparison.json) 和 [关闭结构全窗](../build/v3/structures-off/comparison.json)。

| 区块 X | 开启结构差异格 | 关闭结构差异格 | STRUCTURE_STARTS |
| ---: | ---: | ---: | --- |
| 134217700 | 94 | 94 | 一致，均空 |
| 134217701 | 197 | 192 | 一致，均空 |
| 134217702 | 缺 | 286 | 一致，均空 |
| 134217703 | 缺 | 101 | 一致，均空 |
| 134217704 | 缺 | 0 | 一致，均空 |
| 134217705 | 缺 | 0 | 一致，均空 |
| 134217706 | 缺 | 124 | 一致，均空 |
| 134217707 | 缺 | 12 | 一致，均空 |
| 134217708 | 缺 | 0 | 一致，均空 |
| 134217709 | 缺 | 0 | 一致，均空 |
| 134217710 | 缺 | 0 | 一致，均空 |
| 134217711 | 缺 | 0 | 一致，均空 |
| 134217712 | 缺 | 0 | 一致，均空 |
| 134217713 | 缺 | 0 | 一致，均空 |
| 134217714 | 缺 | 0 | 一致，均空 |
| 134217715 | 缺 | 0 | 一致，均空 |

- 结构开启西侧目标合计 291／196,608 格。关闭结构全窗合计 809／1,572,864 格，其中水生地物 673、晶洞地物 136。(134217710,0) 和 (134217711,0) 双方指纹均重复 V2。起点扩窗 X=134217699…134217716、Z=-7…7，双方 270 块逐一检查，5 个非空起点的 ID、ChunkX/Z、piece 数和逐 piece 包围盒相同。NBT 未保存总包围盒时按 `Children.BB` 取并集。FarLands 用 `FarlandsLocalChunk` 把 piece 盒换成绝对坐标，并从 `FarlandsChunkX/Z` 复核起点列。[结构起点原始和换算值](../build/v3/starts-wide/comparison.json)

| NBT id | ChunkX / ChunkZ | 双方绝对包围盒 (minX,minY,minZ → maxX,maxY,maxZ) | 双方 piece 数 |
| --- | --- | --- | ---: |
| `minecraft:shipwreck` | 134217699 / -6 | (2147483184,90,-96 → 2147483192,98,-69) | 1 |
| `minecraft:shipwreck` | 134217701 / 1 | (2147483205,90,27 → 2147483221,98,35) | 1 |
| `minecraft:mineshaft` | 134217701 / 6 | (2147483124,-31,44 → 2147483312,-7,184) | 183 |
| `minecraft:mineshaft` | 134217705 / 6 | (2147483202,-22,39 → 2147483374,4,182) | 172 |
| `minecraft:mineshaft` | 134217716 / 2 | (2147483394,-35,-55 → 2147483535,-12,101) | 107 |
| `minecraft:shipwreck`（放置后） | 134217701 / 1 | (2147483205,49,27 → 2147483221,57,35) | 1 |

- 沉船放置后的包围盒跨 4 块，Z=1 两块为 FULL，Z=2 两块已完成 FEATURES 并保存为 INITIALIZE_LIGHT。包围盒内 1,377 格仅一格水／海带不同，338 格木制方块及箱子状态相同。该沉船起点所在 FULL 块 `(134217701,1)` 共 30 格状态差异，均涉及水生地物。[分块检查](../build/v3/check-evidence.log)

### 首处差异、跨块写入与后续修法

- **结构**。原版 `MineshaftPieces$MineShaftPiece.isInInvalidLocation` 在群系查找前将裁剪后包围盒的 X 最小值和最大值以 int 相加再除以 2。该远域正坐标之和发生回绕，群系查询落到当前生成区以外。起点一致，差异出现在放置阶段。后续可在单独标注的诊断原版组把中点加法提升为 long、保留原除法舍入，并以不加此补丁的对照记录阻塞点。当前 FarLands 用局部帧传递坐标，完成了全窗生成。[字节码](../build/v3/mineshaft-bytecode.txt)
- **水生地物**。最早差异 `(2147483200,47,7)` 为诊断原版 `kelp[age=20]`、FarLands `water`，追踪到 `(134217700,0)` 的 `kelp_warm`。`NoiseBasedCountPlacement` 读取局部 BlockPos。用原版 `count` 实现按 `kelp_warm` 配置、Z=0 复算，X=134217700…134217703 的绝对坐标计数为 13、41、67、56，对应局部坐标为 -43、-37、-21、-21。两侧还记录到海草从邻块写入目标的行为。建议仅在生成期将计数噪声输入换算为绝对坐标，保持放置和区域查询使用局部坐标，再量化海草余差。[计数](../build/v3/kelp-counts.log) · [写入归因](../build/v3/trace-evidence.log)
- **晶洞地物**。关闭结构后 `(2147483304,-26,0)` 的原版平滑玄武岩由 `(134217706,-1)` 的 `amethyst_geode` 写入，FarLands 同点最后观察到 `ore_tuff` 写凝灰岩。该晶洞的源区块向 `(134217706,0)`／`(134217707,0)` 的成功写入次数分别为原版 184／32、FarLands 118／25。现有 `GeodeFeatureRealCoordsMixin` 使用已恒为 false 的 `FarProjection.isEpochActive()`。建议恢复仅在生成帧上下文使用绝对坐标的 `Noise.get` 输入，再复比同源晶洞。写入探针复跑的 54 个 FULL 样本双边指纹与无探针运行完全一致。[写入归因](../build/v3/trace-evidence.log)
- **矿脉及水**。上述目标行的水状态差异均伴随海带或海草。凝灰岩写入来自普通 `ore_tuff` 地物，存在原版晶洞覆盖的直接证据；目标行无独立矿脉或含水层差异的证据。本轮仅扩展了 NBT 读取脚本的状态参数，用于读取起点阶段 NBT。

## 远域生成缓存键开关

- **closed**。开工 HEAD `bc8ba91`，V3 保持原暂停边界。完成条件与五步清单见 [TASK.md](TASK.md)。
- `farlands.properties` 使用 `terrain.cacheKeys=vanilla|wide`，JVM 的 `-Dfarlands.terrain.cacheKeys` 优先。默认 `vanilla` 按绝对坐标复现原版编码。方块键为 X/Y/Z 26/12/26，含水层表面键为 32/32，矿石区段键为 22/20/22，树位置集合沿用绝对 int 哈希顺序。
- `wide` 保留含水层中心及表面、密度点、群系温度、矿石区段和树叶传播的位置身份。含水层及矿石批量访问使用各自生成作用域内的无碰撞局部键。密度点、温度和树位置保留采样投影中的完整 X/Z；树位置哈希在原版 int 域延续原来的顺序。含水层以实际中心采样。
- 01 验收使用 26.3-A identity fork 和独立新建的默认主世界，种子 1729，结构及并行生成关闭，视距和模拟距离为 4。固定目标邻域半径 1 的绝对 FEATURES 请求顺序，再取 FULL。14 个有效试次均记录 `generation-cache-keys-v1`、实际模式、帧、FULL、三维度停服保存；落盘世界设置已回读。V2 比较同时使用既有独立历史样本和上一轮成对运行的原版样本。有序 testgen 和比对脚本为验收探针。

| 对照 | vanilla | wide |
| --- | ---: | ---: |
| 与 V2 原版 (134217710,0) 的方块状态差异 | 0／98,304 | 1,764／98,304 |
| 与 V2 原版 (134217711,0) 的方块状态差异 | 0／98,304 | 3,620／98,304 |
| 近域 (3,-2) 零帧对旧基线的解压 NBT | 30,472 字节一致 | 30,472 字节一致 |
| 近域 (3,-2)，原点 (0,0,0) 对 (1,0,0) | 0／98,304，解压 NBT 一致 | 0／98,304，解压 NBT 一致 |
| 远域 (134217711,0)，原点 (134217711,0,0) 对 (134217710,0,0) 及 (134217728,0,0) | 各 0／98,304，解压 NBT 一致 | 各 0／98,304，解压 NBT 一致 |
| 远域 (134217711,0)，原点 (134217711,0,0) 同模式独立重跑 | — | 0／98,304，42,694 字节解压 NBT 一致 |

- 开关生效证据。两模式之间的差异计数同表中 wide 列。方块 (2147483376,20,15) 在 `vanilla` 为石头，在 `wide` 为空气。区块 (134217711,0) 的方块状态 SHA-256 依次为 `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` 和 `90d5673e7766f79f33431a824f5760e48ae711b06c55e1dcb01285cf37f77cfa`。两次 wide 该区块的解压 NBT SHA-256 均为 `56791601387df6b1446a6a92e2b5cdbbfe7b6dcaadc8dbfcbf5eb1772548c4e1`。两模式近域零帧解压 NBT SHA-256 均为 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。
- 配置验收。世界文件单独设 wide、JVM 单独设 wide 均生效。世界文件设 wide 且 JVM 设 vanilla 时运行 vanilla，世界文件保留 wide。世界文件和 JVM 分别输入非法值，均记录 `POLICY VIOLATION` 和 `FarConfig.ConfigException` 并在生成前退出。
- JDK 25 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。测试、构建与 26.3-A FarLands 覆盖安装的 mod SHA-256 均为 `c401dba16817f611d46a596bdc6fa3f9c92c1a000d055401f85689f468a680a1`。备份旧 mod 为同目录后缀 `.before-generation-cache-keys-bc8ba91`。已安装的 identity fork SHA-256 为 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`，与同版补丁器重打件的 ZIP 项名及内容逐项相同。

[构建](../build/cache-keys/build.log) · [逐格及 NBT 对照](../build/cache-keys/comparison.log) · [各试次启动与保存日志](../build/cache-keys/candidate) · [覆盖安装校验](../build/cache-keys/install.log)

## V3 · 结构整数边界与双组验收

- **closed**。开工 HEAD `c53fe0f`，工作树干净。完成条件见 [TASK.md](TASK.md)。种子 1729，普通主世界，视距与模拟距离 4，串行，同序请求 FEATURES 再取 FULL，生成轮次各用新世界。运行标记为 `structure-wide-midpoint-v1`，世界设置从存档回读。诊断原版使用 SHA-1 经版本元数据验证的 Mojang 26.3 专服，JDI 唯一字节码改动为放宽 `ChunkPos.isValid(int,int)` 的坐标上限。JDI 及 NBT 脚本为验收探针。
- V3.04 基线在 `(134217704,2)` 的 FEATURES 重现。堆栈落在 `MineshaftPieces.java:100` 的群系查询。该处原版中点加法回绕后访问生成区外。运行到这里的方块坐标仍在 32 位有符号范围。该试次无法用作 B 的方块或结构对照。 [原版日志](../build/v3-wide/boundary-baseline/vanilla/console.log)

### 26.3 结构坐标审计

行号取自 Mojang 26.3 专服类的 LineNumberTable。反汇编检查 257 个类，覆盖结构包及其区块生成、定位入口，并复核 mod 的帧迁移和保存边界。下表区分绝对坐标进入 int 后的风险和实际进入局部窗口时的取值范围。

| 位置 | 运算与处理 |
| --- | --- |
| `MineshaftPieces.java:93–98` | 裁剪盒边界先扩 1 格，随后 `(min + max) / 2`。两端同为高位正数或负数时会回绕。裁剪使用局部坐标；群系采样替换为宽中点。 |
| `JigsawPlacement.java:302–303` | 村庄、试炼密室等起点盒的 X/Z 端点直接相加再除 2；回绕会传入高度采样和拼接。用宽中点替换保存的 X/Z 中心。 |
| `ChunkPos.java:126–138,170–174`、`ChunkGenerator.java:421–429,564–594` | 区块乘 16、加格偏移、构造写入盒和结构引用窗口。在 2^31 方块边界若用绝对 int 即可回绕。运行时输入是局部区块；绝对起点和引用走宽键。 |
| `BoundingBox.java:77–90,140–169,175–181,206–212,229–241`、`StructurePiece.java:135–159,171–180,469–470`、`StructureStart.java:86–102` | 盒朝向、边界偏移、跨度、块距、放置坐标。通用盒中心为 `min + (max - min + 1) / 2`，计算的是局部短跨度，加回局部端点；保持它自己的取中语义。跨帧几何偏移在 `FrameStructureGeometry.translate` 用 long 求差，再校验后缩窄。 |
| `MineshaftPieces.java:179`、`StrongholdPieces.java:205`、`StrongholdStructure.java:25–48` | 比较距起始件的局部坐标差，生成和移动局部盒。要塞同心环在 `ChunkGeneratorStructureState.java:118–167` 计算；本轮没有把近域环外推到远域。 |
| `OceanMonumentStructure.java:35–52,62–80`、`OceanMonumentPieces.java:88–114,172–176` | 群系检查、起点减 29、重读后重建、旋转房间盒与区块相交。查询和几何按局部帧，重建种子列有宽地址。高位绝对 int 若直接减偏移会跨界。 |
| `RuinedPortalStructure.java:121–137`、`RuinedPortalPiece.java:155–177,231–265` | 模板盒中心采样、扩盒和局部距离。用 `BoundingBox.getCenter`，跨度和局部距离有界。Jigsaw 子件及其他模板盒的平移见 `JigsawPlacement.java:75–260`、`StructureTemplate.java:235,511–550,577–589`，以局部锚点加模板偏移。 |
| `RandomSpreadStructurePlacement.java:62–72`、`BuriedTreasureStructure.java:25–27`、`EndCityStructure.java:27–50`、`NetherFortressStructure.java:36–57` | 区块网格乘加、区块中心和结构锚点偏移。随机网格由现有 `RandomSpreadStructureFrameMixin` 先走宽绝对网格再回局部。其余锚点经局部区块/模板入口。fork 的 `FarStructureSkipPatch` 守卫读取局部列，阈值 67,108,863 列，局部安全域约 1,875,000 列。 |

- V3.05 矿井和 Jigsaw 用 long 求局部和，以绝对坐标 BigInteger 的符号还原原版对奇数和的向零舍入；返回值仍为局部查询坐标。移除了旧矿井跳过注入。独立算术探针以 BigInteger 绝对坐标相加、除 2 后回局部为基准，检查 140,000 项，含 int 两端、正负 2^31 和正负 2^100 的原点。 [算术记录](../build/v3-wide/midpoint-check.log)
- V3.06 只修中点时，A 两处完整起点 NBT 已 0 差异，方块尚差 97 和 95 格。分别启用晶洞采样、海带计数的绝对坐标。先修晶洞，同一个村庄样本从 97 降到 0，海底废墟仍为 95。再修海带计数，两处都为 0。仅对采样坐标投影，写入位置仍走局部帧。

### A · 诊断原版双端对照

种子 1729，开启结构，`cacheKeys=vanilla`。每组同序生成目标及外一圈的 9 个 FEATURES，再取目标 FULL。逐格检查 Y=-64…319。对完整结构起点 NBT 统一绝对坐标，核对包围盒、模板坐标与 Jigsaw 接点及其余字段。FarLands 的帧专用存储字段在归一化时处理。

| 绝对区块 | 起点 | 方块状态 | 起点 NBT |
| --- | --- | ---: | ---: |
| (8388600,9)，约 2^27 | `village_plains`，137 件 | 0／98,304 | 0 |
| (67108847,8)，约 2^30 | `ocean_ruin_warm`，1 件 | 0／98,304 | 0 |

- (8388600,9) 双方方块 SHA-256 `08f1aaf37a7b49256e8735f34b3924e57c4d190ac9053a855f702565cb2abf6d`，归一化起点 `c7008cd4d1af57dc1236f4828a08d61bfad2c9839be4d5522ba0b0a31d43a120`。
- (67108847,8) 双方方块 SHA-256 `b4db9e4d99b8125c1ec3c740bda1b1b8e2611f46ba4affe888c4d613874543d9`，归一化起点 `5a79c1ade991db30d889fead71efe0252361cbdabefa484e9379784aa24e6505`。 [A 双端对照](../build/v3-wide/a-evidence.log)

### B · 2^31 邻域生成与重读

V3.07 开启结构，`cacheKeys=vanilla`，种子及生成条件同 A。绝对区块 X=134217699…134217729、Z=-1…6，原点 (134217711,0,0)。330 次 FEATURES 请求和 248 次 FULL 请求完成，覆盖原版失败的 (134217704,2) 及 2^31 方块坐标两侧。失败列在 FarLands 的方块 SHA-256 为 `05f8b9e4246d93b356a0eef2df524e10ded148988c5305c2bea06ad892fbe50e`。

| 起点类型 | 数量 | 件数 | 绝对区块 |
| --- | ---: | ---: | --- |
| `minecraft:mineshaft` | 4 | 630 | (134217701,6)、(134217705,6)、(134217716,2)、(134217726,5) |
| `minecraft:shipwreck` | 1 | 1 | (134217701,1) |
| `minecraft:ruined_portal` | 1 | 1 | (134217726,5) |
| `minecraft:shipwreck_beached` | 1 | 1 | (134217729,2) |

执行 `save-all flush` 后正常停服。重启从存档读取原点，请求 EMPTY 直接返回 248 个持久 FULL 区块，运行时逐块起点数与保存前一致。独立校验同时读取 MCA 和远端搁浅沉船所在的 G2C1，核对绝对坐标、块状态和完整起点 NBT，重启前后均 0 差异。B 的宽中点取正确绝对位置；在导致原版回绕的输入上，不能同时保留该错误采样位置和取得成功生成的原版对照。 [生成](../build/v3-wide/b31-release/farlands/force-full.log) · [重读](../build/v3-wide/b31-release/farlands/reload-force-full.log) · [落盘核对](../build/v3-wide/b-evidence-final.log) · [地形统计](../build/v3-wide/terrain-stats.log)

### 回归与安装

- V3.08 两种 `cacheKeys` 在近域 (3,-2) 的零帧解压 NBT 均与前版逐字节一致，共 30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。远域 (134217711,0) 关闭结构时，每个模式与自己的前版、以及帧原点 X=134217711 对 X=134217710，均为 0／98,304 差异且解压 NBT 一致。两模式之间仍差 3,620 格，与前版相同。  [缓存键回归](../build/v3-wide/regression-evidence.log)
- (134217705,6) 开启结构、按同序生成，帧原点 X=134217711 对 X=134217696。两种缓存模式各为 0／98,304 差异，172 件矿井的归一化完整起点 NBT 同样 0 差异。 [结构移帧回归](../build/v3-wide/frame-structure-evidence.log)
- V3.09 JDK 25 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。测试件、构建件及覆盖至 26.3-A FarLands 的 mod SHA-256 均为 `195b5d9a45d590a4e68b7a84864ee307a57135755b8df1798dd69a85c0173c9e`。旧件备份后缀 `.before-v3-wide-c53fe0f`。已安装 identity fork SHA-256 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`，本轮同步重打后 34,225 个 ZIP 项名及内容与其逐项相同。 [构建](../build/v3-wide/build-release.log) · [安装](../build/v3-wide/install.log)

# 26.3 官方边境之地旗标 · F26

- **closed**。起点 `79acb40`，已记录工作树、安装件和官方包摘要。固定种子 1729、默认主世界、结构关闭，每个试次独立新建世界。原版和 FarLands 均设 `max.bg.threads=1`，FarLands 另设 `farlands.worldgen.parallel=false`。可保存的远域样本均核对 FULL、DataVersion 5023、绝对坐标、`save-all flush` 和停服保存。JDI 和单噪声脚本为诊断探针。 [共享状态](../build/official-farlands-26.3/shared-state.txt) · [取证脚本](../tools/test-official-farlands.py)
- F26.01 官方服务端 SHA-1 `33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c`，与 Mojang 版本元数据一致，SHA-256 `d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64`。`DEBUG_ENABLED` 与 `DEBUG_ENABLE_FARLANDS` 是字段名，实际 JVM 属性带 `MC_` 前缀。未加前缀和仅设 `MC_DEBUG_ENABLE_FARLANDS` 时两字段均为 false。设置 `-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true` 时两字段均为 true，`GradientNoise.wrap` 原样返回输入。 [原版字节码](../build/official-farlands-26.3/SharedConstants.txt) · [运行时旗标](../build/official-farlands-26.3/noise-official.log) · [仅设子旗标](../build/official-farlands-26.3/noise-ungated.log)

### F26.02–03 · 原版可用性和 FarLands 高度

原版两组分别使用任务所给属性和实际生效属性，结果相同。区块 X=134217727 和 134217711 的块起点为 2147483632、2147483376，`forceload` 命中 ±30,000,000 方块命令边界。两个极远值的块起点在整型参数解析阶段被拒绝，区块 X 本身也超出原版 `ChunkPos(int,int)` 的表示范围。原版这些目标没有 FULL。FarLands 两组均以 `mode=native` 保存四个目标，两组在各坐标的 NBT 和 98,304 格方块分别完全相同。

高度取 256 列各自最高非空气 Y，另算排除水、熔岩的高度，两种口径在以下 FarLands 样本均相同。空列以 -65 表示，标准差为总体标准差。最高可放置层为 Y=319。指纹将绝对坐标和规范化方块状态逐格编码为 TSV 后计算 SHA-256。

| 目标区块 X（Z=0） | 干净原版 | FarLands FULL 地表 min／max／σ；触顶列 | FarLands 方块 SHA-256 |
| --- | --- | --- | --- |
| 134217727 | 超出世界 | -65／-65／0；0／256 | `8fc1c87021cce5124e0f3555346110853b6b1dbba0eafb714e91982729869631` |
| 134217711 | 超出世界 | -65／-65／0；0／256 | `85e6971dbd5b37338583d93c9d97cac0e549b17bd43220ec70da57dd6d0d6c92` |
| 112500000000000000000000，X=1.8e24 方块 | 无效整数 | -65／-65／0；0／256 | `abd86913a6aad752ad633e9aab86f2edcaba2d8262987792a678b08bc0a3b74e` |
| 113047773059701280866304，X=k0 | 无效整数 | -65／-65／0；0／256 | `5bbfb335eec95a7ccec00b0ffd00a7fe9a9998eefaa31e3833be9789c5cba340` |

- k0 方块 X 精确为 1808764368955220493860864。FarLands 样本全部为空气，256 列只有一种垂直剖面，Y=316…319 均无方块，未出现近顶或条板墙。原版没有同址形态，跨实现一致性无法判定。官方原样类的单噪声探针对 k0/32（`0x1.7f05501b506d5p75`）开启旗标后保留输入，`SmearedPerlinNoise` 在该 X、Y=64、Z=0、`LegacyRandomSource(1729)`、`fudgeYScale=1.0` 下返回 NaN。关旗标时折叠到 8,388,608，并返回有限值。该探针直接传 double，提供采样层对照。 [727](../build/official-farlands-26.3/int-edge.json) · [711](../build/official-farlands-26.3/int-inset.json) · [1.8e24](../build/official-farlands-26.3/extreme.json) · [k0](../build/official-farlands-26.3/k0.json)

### F26.04 · 替代对照和回归

- 生效旗标下，未修改的直接请求仍报告 `Trying to create chunk out of reasonable bounds`，原版内部区块最大值为 2097061。仅在诊断进程通过 JDI 放宽 `ChunkPos.isValid` 上限，固定双方邻域半径 1 的 FEATURES 顺序。727 首个邻块 FEATURES 遇到 `applyBiomeDecoration → WorldGenRegion.getChunk` 的 `Requested chunk unavailable during world generation`，待 70 秒未完成。711 成功落盘，数据如下。 [直接请求](../build/official-farlands-26.3/diag-inset-direct/console.log) · [727 诊断](../build/official-farlands-26.3/diag-edge-final/console.log) · [711 诊断](../build/official-farlands-26.3/diag-inset-relaxed/full.log)

| 711 诊断原版 | 最高非空气 min／max／σ；触顶 | 排除水和熔岩 min／max／σ | 方块 SHA-256 | 对 FarLands 同参数差异 |
| --- | --- | --- | --- | ---: |
| 任务所给属性，实际关旗标 | 62／77／3.488953；0 | 56／77／3.629501 | `1095662a194d0d704180664d941f780e58d4ec71decbc3299db45759d5d22733` | 32,801／98,304 |
| 实际生效属性 | 62／62／0；0 | -65／-65／0 | `4ea522ead7c92776c9a2b29dea113c1914b983c1d2b1954354ce8e3b86472c9b` | 17,122／98,304 |

- 711 诊断原版只切换边境之地旗标时有 29,581 格变化。生效组在 256 列均无固体地表，差异全为原版水 14,562 格、熔岩 2,560 格对应 FarLands 空气。在合法坐标 (1874980,0)，用未修改的原版生成器作直接 FULL 请求，关旗标为 78–92、σ=3.108040，开旗标为 -55 至 -55（仅熔岩）、σ=0，相差 36,089 格。此处 FarLands native 为全空气，与原版开旗标差 2,560 格熔岩。 [711 逐格差异](../build/official-farlands-26.3/int-inset.json) · [合法坐标对照](../build/official-farlands-26.3/legal-edge.json)
- 在生效旗标组只额外设置 `-DMC_DEBUG_DISABLE_FLUID_GENERATION=true`，711 诊断原版、合法坐标 (1874980,0) 和近域 (3,-2) 都与 FarLands native 达到 **0／98,304 格方块状态差异**。三个坐标各自的原版和 FarLands 方块指纹相同，序列化 NBT 仍有差异。源码中的 `AquiferFluidNativeMixin`、`NoiseBasedChunkGeneratorFluidNativeMixin` 和 `FlowingFluidNativeMixin` 让 native 同时关闭液体生成和扩散。本组逐格差异归零只需改变液体生成旗标。 [711](../build/official-farlands-26.3/int-inset.json) · [合法坐标](../build/official-farlands-26.3/legal-edge.json) · [近域](../build/official-farlands-26.3/near.json)
- 近域 (3,-2) 零帧。实际默认折叠模式 `aligned` 和显式 `mode=vanilla`，关旗标或传任务所给属性，均与历史基线逐字节一致，解压 NBT 30,472 字节，SHA-256 `19e12b4bc920231fca7cf10ad6ec04ec050563b18363f8e59c8fd78b2037775f`。实际生效属性在这两个模式均触发 `POLICY VIOLATION` 并拒绝加载。native 的关旗标及两组参数样本间也逐字节一致，解压 NBT 32,377 字节，SHA-256 `107fab350ac99ba437e790629f90054a21b3afc96a6105a01055f73bca0d5890`。native 对历史默认基线差 4,686 格，生产模式行为保持原样。 [近域 NBT](../build/official-farlands-26.3/near.json)

### F26.05 · 构建与安装

JDK 25 下 `gradlew.bat --offline --no-parallel :mod:build :patcher-cli:build` 成功，`frameCoordinateCheck` 通过。以构建件覆盖安装至 `26.3-A FarLands`，安装前同哈希旧件备份为 `.jar.before-official-farlands-79acb40`。实测、构建、安装 mod SHA-256 均为 `bca5514b48bcc2982a95059772b8271e30c0a4ea290f1f678864c3bc1680a069`。已安装 identity fork SHA-256 为 `9ba9fda02ed8c74b6563047cd5c4d5bdf6719d9aae8447be5580e1894cf2986e`，重打件与之 34,225 个 ZIP 项名及解压内容逐项一致。补丁器报告可选 `GsuPatch` 目标签名缺失，与此前重打一致。 [构建](../build/official-farlands-26.3/build.log) · [fork 核验](../build/official-farlands-26.3/fork-verification.log) · [安装](../build/official-farlands-26.3/install.log)

## pre118 洞穴与峡谷

- **closed，CARVE.01–05**。起点 `c74b278`，跟踪工作树干净。种子 1729，默认主世界，结构及并行生成关闭，视距和模拟距离均为 4。专服各试次新建世界，记录构建件哈希、模式、帧原点、FULL 完成、`save-all flush` 和正常停服。非零帧另记录 `pre118-carvers-v1` 及实际局部坐标。首批零帧专服因脚本等待只在非零帧发出的坐标标记而停止，改正判据后用新世界重跑。官方 JAR 对照、专服矩阵和合成支路夹具均为验收探针。[清单](TASK.md) · [共享状态](../build/pre118-carving/shared-state.txt)
- **CARVE.01–02**。Mojang 1.12.2 服务端 SHA-1 `886945bfb2b978778c3a0288fd7fab09d315b25f`。该 JAR 的 `aze` 先填充、再铺表层、再调用 `aza` 洞穴与 `ayv` 峡谷。pre118 按本轮要求在填充后、表层前雕刻。两类雕刻扫描绝对区块半径 8 的起点，使用 Java Random 的原版区块种子运算和三角表。步进几何使用相对目标区块的坐标。洞穴保留房间、分叉及较陡的游走，峡谷采用独立的逐层宽度和更大的竖向比例。雕刻步遇到包围面水体即跳过，Y≤10 的切口按旧规则放置岩浆。峡谷短支路独立播种。合成石层在 (5,1) 开启支路后多挖 678 格，最长新增竖向切口 20 格。加入 Y=45 水层后 256 格水全部保留，水层下额外保留 2,410 格石头。[支路和水体探针](../build/pre118-carving/branch-validation.txt)
- **CARVE.03**。专服从 81 个 FULL 区块中的 13 块取样。近域包括 (0,0)、(3,−2) 的 512 列和 133 个固定补充列。Y=0…255 的完整固体掩码 **645／645 列**，逐格 **165,120／165,120**，最高固体 Y **645／645 列**，均为 100%。实装与生产采样探针的方块类型逐格一致。官方对照的 300 格材质变化分布在 Y=5…58、239 列，269 格石头变砂砾、31 格石头变泥土。按 Y=0–7、8–15、16–23、24–31、32–39、40–47、48–55、56–63 分别为 9、71、61、68、30、18、12、31 格。只交换表层与雕刻的顺序即可复现这 300 格，表层在新空洞底部铺料。再启用支路及关闭坐标折叠，近域样本均无新增差异。使用官方顺序、折叠及无额外支路时，三个窗口共 1,935 列的四个阶段逐格状态均与官方一致。近域相对未雕刻表层有 1,844 格新增空气、242 格新增岩浆。[分布](../build/pre118-carving/comparison-final/summary.json) · [FULL 网格日志](../build/pre118-carving/candidate/grid/worlds/near-grid/console.log)
- **CARVE.04**。区块 (3,−2) 在帧原点 (0,0,0) 和 (3,0,0)，以及区块 (784426,0) 在帧原点 (784426,0,0) 和 (784429,0,0)，各为 **0／98,304** 格方块差异，解压 NBT 逐字节一致。正边境 Z=0 首高列仍为 X=12,550,821，由 Y=68 升到 246。X=12,550,824 的 9 段固体区间全部保留，目标区块与旧版 0 格差异。邻块 (784426,−2) 实际有 308 格变化，均在 Y=2…81，256 列最高固体 Y 全部一致，墙侧 176 列均仍有多段固体。正侧探针 645 列中 142 列发生方块状态变化，其中墙侧 36 列，变化限定于 Y=4…103。post118、mc263 各比较近域 (3,−2) 与远域 (113047773059701272477696,0)，四组前后版均 **0／98,304** 格差异，解压 NBT 逐字节一致。[专服逐块验收](../build/pre118-carving/runtime-acceptance.json) · [正侧窗口](../build/pre118-carving/wall-window.txt)
- **CARVE.05**。JDK 25 离线 `:mod:build :patcher-cli:build` 成功，含 `frameCoordinateCheck`。覆盖至 `26.3-A FarLands` 的 mod 与构建、实测 SHA-256 均为 `99efe1242a9139dc566e990b8848db7ee5b39fcea39cdc3a0a4b49fd8a7215d0`，旧版备份后缀为 `.jar.before-pre118-carving-c74b278`。实测与已装 identity fork SHA-256 为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`。用同步补丁器重打，34,225 个 ZIP 项名与解压内容逐项一致。[构建](../build/pre118-carving/build-01.log) · [fork 核验](../build/pre118-carving/fork-verification.log) · [安装](../build/pre118-carving/install.json)


## Y 窗口的绝对高度生成

- **closed（AY.01–05）**。起点 `c4ba706`，跟踪工作树干净。测试种子 1729、普通主世界、结构和并行生成关闭。生成对照每次使用独立新世界，确认 `terrain=absolute-y-v1`、`world-noise-v1`、`testgen-grid-v4`、绝对坐标、区块 FULL、`save-all flush` 和正常停服。ytest 和合成玩家属于本地验收探针，保存在构建目录。旧 ytest 将展平方块索引误作 Y，旧计数 98,288 不具备逐格对比意义。本轮解码双方同一绝对 Y 范围 `[-48,320)`，每个试次 368×16×16 格。[清单](TASK.md) · [共享状态](../build/vertical-window/absolute-y-shared-state.txt) · [ytest](../build/vertical-window/ytest.py)
- **AY.02**。现代三模式在完整原始高度域内执行群系、密度、含水层、表层、雕刻和地物路径。投影到局部区段时保留已有 X/Z 采样机制。pre118 以绝对 Y=0…255 为高度域，地形和填充后布景按窗口换算写入。非零 Y 的结构和现代自然刷怪沿用既有窗口策略。
- **AY.03**。绝对区块 (6,6)，帧 Y 原点 0 和 1 的 FULL 方块状态各自逐格比较。pre118、post118、mc263、mc263_debug 均为 **0／94,208**。以 +1,000,000 为窗口原点时，四模式各有 98,304 格空气，pre118 的 −1,000,000 窗口也有 98,304 格空气。pre118 两侧全窗各有 17,542 格非空气，三个现代模式分别为 31,684 和 27,588 格。[pre118](../build/vertical-window/absolute-y-pre118-06.log) · [post118](../build/vertical-window/absolute-y-post118-06.log) · [mc263](../build/vertical-window/absolute-y-mc263-06.log) · [mc263_debug](../build/vertical-window/absolute-y-mc263_debug-06.log)
- **AY.04**。合成玩家传送至绝对 Y=±1,000,000，原点分别为 ±62,500 节，落点局部 Y=0，双向站位、放置、挖掘均通过。正常停服重启后，原点仍对应各方向，局部方块 (100,0,101) 保留。X/Z 的 near-grid 与 near-3-frame 分别匹配 `7743E999` 版 `de1a1d16…`、`becbfc9d…`。pre118 的远域条板墙在 Z=0、X=12,550,821 由最高固体 Y=69 升到 247，X=12,550,824 的 9 段固体区间一致。含两个条板墙帧、两个 X/Z 样本、post118/mc263 近域和同处远域四样本的共 8 组，逐组 **0／98,304** 格差异。[正向玩家](../build/vertical-window/absolute-y-player-pos.log) · [负向玩家](../build/vertical-window/absolute-y-player-neg.log) · [逐格和墙体剖面](../build/vertical-window/absolute-y-regression-evidence.json)
- **AY.05**。JDK 25 离线 `:mod:build :patcher-cli:build` 通过，包含 `frameCoordinateCheck`。覆盖安装至 `26.3-A FarLands`，构建件、测试件和装机 mod SHA-256 均为 `7716c268955c30f8ed402d5dad3cb56d1593d8107e00a196ca6e7932cf924a5e`，上版备份后缀 `.jar.before-absolute-y-c4ba706`。identity fork 的测试件及装机 SHA-256 均为 `116cad8d9ba3c3b0917afb1681f666a0b59a086755a8570fae5c0a9281adc921`，与同步补丁器重打件的 34,225 个 ZIP 项名及解压内容逐项一致。[构建](../build/vertical-window/absolute-y-build-06.log) · [fork 核验](../build/vertical-window/absolute-y-fork-verification.log) · [安装](../build/vertical-window/absolute-y-install.json)
