# H1 / GeneratorLab v2 本轮清单

> 历史 v2 定稿见 [GENERATORLAB-V2.md](GENERATORLAB-V2.md)；GL2 工作流状态以 [STATUS.md](STATUS.md) 为准。
> **GL3.10 Terrain Pack v1** 已按用户确认标准交付，剩余的硬化/验证项作为 post-v1 backlog；详细计划/验收边界见
> [TERRAIN-PACK-V1.md](TERRAIN-PACK-V1.md)。每项判据通过后才勾选；探针/世界/日志只留 `build/`。

## GL3.10 Terrain Pack v1（v1 标准已交付；post-v1 硬化/验证 backlog 见下）

- [ ] Terrain v2 最小方向（进行中）：Terrain Pack v1 推翻；编辑器只留三页；
  H1 Noise 只列 5 种内置噪声 + lab 生成器；清理旧 Terrain 代码/协议；测试后另发。
  已做：Beta6 下架、隐藏 ④⑤、移除 H1 Terrain 选择项与旧命令注册、端口拖拽修复。
- [x] Terrain v2 编辑器预览原型：恢复 ④ World 俯视布局（自由/网格房间）与
  ⑤ Terrain 高度场（5 preset）；纯函数测试 + Electron smoke；仅预览，未接运行时。

- [x] post-v1 Beta 3：游戏内 `/generatorlab terrain status` 与
  `switch <features|structures|mobs> on confirm|off|default`（H1+Runtime）；
  `TerrainWorldSwitches` 写世界 `runtime-switches.properties`，不改 manifest/hash，
  新 chunk 生效，重启保持；core 60/0，picker check PASS，H1/Runtime RCON 实测通过。
- [x] post-v1 Beta 4：H1 创建世界画面新增独立 `Terrain 地形` tab；
  `WorldDraft` 三态 draft（默认/开/关）→ `WorldDraft.writeTo` 写新世界
  `runtime-switches.properties` → install/activate 后生效，不改 pack hash；
  `:mod:terrainPickerCheck` PASS，`:mod:build` 成功；NAS Beta 4 已发布。
- [x] post-v1 Beta 5：创建世界画面新增独立 `噪声 Noise` tab；
  `GeneratorLibrary.providerOptions()` 已安装的 `lab:<id>@<hash>` 生成器与内置
  pre118/post118/mc263/mc263_debug/cwg 一起列出；选择写 WorldDraft noise，
  选择 lab 会清空 terrain；`:mod:terrainPickerCheck` PASS、`:mod:build` 成功。
- [x] post-v1 Beta 6：原版 Fabric 独立 Runtime 也新增创建世界 `噪声 Noise` 页；
  `StandaloneNoiseTab` 列出 `generatorlab/packages/<id>/<hash>`，选中写
  `config/generatorlab.properties` `generator=<id>@<hash>`，清空 terrain；
  `StandaloneCreateWorldScreenMixin` 注册；standalone compile/build 成功。
- [x] Beta 6 原地重写（只 vanilla Runtime）：简化 `StandaloneNoiseTab` 为单标签/
  单下拉；一个包自动选中、无包一行提示；H1/G1.1 客户端改动回退，不再改 H1。
- [x] Beta 6 最终：H1 清掉重复 Noise/Terrain 标签；FarLands Noise 按钮改为带滚动条的
  `ObjectSelectionList`（内置噪声 + `lab:` + Terrain pack），库根从 `farlands-g1` mod origin
  解析；`GeneratorLibrary` 单坏包跳过；真图形界面用户确认可用；最终 ZIP SHA256
  `017c6b93…42e4f33`。

> 交付结论见 STATUS GL3.10 顶部。以下未勾选的 `[ ]` 项是 post-v1 硬化/验证 backlog，
> 不是 v1 用户功能未实现；仍未验证的边界（图形 client、原生对话框、carvers、完整 M6 矩阵）
> 继续诚实保留，不伪装为全部计划门已通过。

用户确认基线：Java 方块级 `TerrainGenerator` + 可编辑源码；版本目录
`<versionDir>/generatorlab/terrains/<id>/<hash>/`，内嵌数据包；直接替换主世界（不新增维度）；
普通坐标；原版 worldgen 开关默认关、开启需确认；可选安全出生点；2D 方块预览；Backrooms 只是
能力例子，不发行 Backrooms 内容。参考 [TERRAIN-PACK-V1.md](TERRAIN-PACK-V1.md)（中英标题 +
GPT/Codex 完整英文计划）与 STATUS GL3.10。

- [x] **M0** 26.3 主世界内嵌数据包 + overwrite 方块写入阶段的技术门 spike（最高不确定性）；
  证据：服务端 RCON/保存区块体积、原版阶段开关、Nether/End 未受影响、重启后包仍生效。
  未通过 M0 不得开始 M1；若替代方案失败则暂停并记录边界。
  - [x] M0.0 记录共享 rig 状态（HEAD、server.properties、config 备份路径、runtime 构建）和基线。
  - [x] M0.1 新世界放 `data/minecraft/worldgen/noise_settings/overworld.json` override
    （default_block=gold_block），空生成器库，启动 26.3 服务端、RCON forceload，保存后用
    dump_states 看 gold_block，证明内嵌数据包能覆盖主世界 noise settings 而不增加维度。
  - [x] M0.2 环境变量门控的临时 `NoiseBasedChunkGenerator.buildTerrain` HEAD cancel 探针：
    按绝对坐标写多 block（floor + worldZ mod16∈{0,15} 墙 + worldX mod16∈{0,15} 墙 + 棋盘），在 chunk (0,0)/(-1,0)/(0,-1)/
    (-1,-1)/(1,0) 看接缝、非空；首次未关 feature 时观察到 stone/cobblestone 泄漏，已记录。
  - [x] M0.3 证明特征阶段不污染：`GENERATORLAB_TERRAIN_PROBE_FEATURES=off` 取消
    `applyBiomeDecoration`；5 chunk / 491,520 方块逐格对照绝对坐标公式 0 mismatch，
    仅 gold/diamond/emerald/lapis/air，无原版残块。
  - [x] M0.4 重启同一世界，新 chunk (2,0) 仍 exact；Nether/End 样本为正常 netherrack/end_stone
    且无 probe 哨兵。Runtime 侧重启/其他维度验证。
  - [x] M0.5 H1 零 frame 侧 probe：临时 H1 mixin + 预置 `farlands.properties` 的
    `world-m0-h1`，forceload signed seam；5 chunk/491,520 方块逐格 0 mismatch，且
    5 个 chunk SHA-256 与 Runtime 同坐标完全相同；`MovingOriginStorage`/`[Frame]` 日志确认
    overworld/nether/end 均 zero frame。
  - [x] 观察保护：Runtime/H1 保存的 `spawn.pos=[96,6,16]` 下方 y=5 diamond、y=6/7 air
    （仅 level.dat/区块 dump，未做真实客户端落地）。
  - [x] M0.6 版本库内嵌数据包 pre-registry 装载（Runtime + H1 零 frame；`PackRepository` +
    `WorldLoader.load` HEAD probe，env root 指向
    `version-mock/generatorlab/terrains/m0probe/<64a>/datapack/`；`world/datapacks` 为空仍
    gold_block=11884）；重启新 chunk (1,0) SHA/runtime/H1 一致；H1 Nether/End 样本正常。
  - [ ] 观测边界移到后续门：无头服务端之外的 integrated client 创建流程、light array 数值、
    真实客户端出生落地（M2/M3/M5a/M6 回归项，不在 M0 宣称已验）。M0 技术门已满足并关闭。
- [x] **M1** Runtime 最小垂直切片：共享 API/编译/验证、方块写入、CLI 期望体积；
  证据：编译→打包→验证→启动→生成→保存→重开、跨区块接缝/负坐标体积一致。
  - [x] `generatorlab-api` terrain API：`TerrainGenerator`、`TerrainChunk`、`TerrainWorld`、
    `TerrainWriter`、`SpawnPoint`、`TerrainApi`（版本 1）。
  - [x] core：`TerrainDocument`/strict `TerrainDocumentCodec`、`TerrainBlockState`、
    `TerrainBuffer`（98,304 格/块，写越界/非法 state 拒绝，TSV 绝对坐标含 air）、
    `TerrainBundle`、`CompiledTerrainGenerator`、`JavaTerrainCompiler`；
    CLI `terrain-validate` / `terrain-compile` / `terrain-fill`。
  - [x] 单测：`TerrainCoreTest` 4 项（确定性/负坐标/越界/非法 state/bundle 篡改拒绝/CLI/编译字节一致）；
    全 core 44 tests 0 failure（`m1-core-test-summary.txt`）；legacy density bundle 测试仍在。
  - [x] Runtime M1 developer gate：`StandaloneTerrainRuntime` 读 env
    `GENERATORLAB_M1_TERRAIN_PACK_ROOT`；`StandaloneTerrainMixin` 替换 buildTerrain；
    `StandaloneTerrainFeatureMixin` 取消 decoration；`StandaloneTerrainBootstrapMixin` pre-registry
    加 datapack；新世界 `world-m1-runtime` 启动 Done (0.779s)，日志 id=m1_fixture
    documentHash=006612b6… bundleHash=fd53dcd6…。
  - [x] CLI↔Runtime 体积：5 个 signed seam chunk（(0,0),(-1,0),(0,-1),(-1,-1),(1,0)）保存后
    dump，与 CLI TSV 排序后逐行 equal_sorted=True（每 chunk 98,304 lines）；nonAir 416/415，
    最高 y=5；重启后新 chunk (2,0) 同样 CLI≈Runtime（98,304 lines equal_sorted=True）且
    Done (0.505s)。证据 `m1-parity-cli-runtime.log`、`m1-parity-restart.log`、
    `runtime-states/`、`runtime-states-restart-chunk_2_0/`、`m1-runtime-server.log`。
  - [x] 跨进程编译重现：CLI 两次 compile 的 bundleHash 均 `fd53dcd6…`、class hash
    `3a4835ae…`、class bytes 完全相同（`m1-compiler-repro.log`）。
  - [x] M1 收尾 gate：新世界 `world-m1-concurrency`，按 (12,12)→(11,12)→(12,11)→(11,11)
    逆序请求四个远 chunk，服务端 worker 生成并保存；每 chunk 98,304 行与 CLI `terrain-fill`
    排序后逐行 `equal_sorted=True`（nonAir 416/415；最高 y=5）；见
    `build/generatorlab/v3/terrain/M1/concurrency/` 的 `rcon.log`、`parity.log`、
    `runtime-states/`、`server.log`。
  - 边界（不宣称已验证）：light array 数值没有逐格读（保存 chunk 只有 `isLightOn=1`；
    继续列 M6 回归）；完整 26.3 block-state 注册表等价未生成，M1 只覆盖 fixture 的
    gold/lapis/diamond + `oak_log[axis=x]`，运行时会用 `BlockStateParser` 拒绝未知状态；
    本项不作为 M1 关闭的已证能力。
  - 边界：Runtime 激活是 developer env，不是用户选择；快照/绑定/管理器属 M2；H1 属 M3；
    无自定义方块/实体/结构模板/visual 编辑器。
- [ ] **M2** Runtime 创建选择、快照/绑定/受管数据包、旧生成器路径兼容。
  - [x] `TerrainPack`（terrain.json schema `generatorlab.terrain/1`、bundle/document/dataPackDigest/
    terrain hash 校验）与 `TerrainWorldStore`（snapshot `generatorlab-export/terrain/snapshot`、
    binding `generatorlab-export/terrain/binding.json` schema `generatorlab.terrain.binding/1`、
    managed data pack `datapacks/generatorlab-terrain-<terrainHash>`）；CLI
    `terrain-pack-validate`、`terrain-install-world <pack> --world <dir>`；
    managed 缺失从 snapshot 重建、被篡改 digest 拒绝。core 45 tests 0 failure。
  - [x] Runtime world-bound dev gate（env `GENERATORLAB_M2_WORLD_DIR`）：`WorldLoader.load` HEAD
    读 binding/snapshot、ensureManagedPack、reload PackRepository 并启用 managed pack；
    `StandaloneGeneratorRuntime.bindWorld` 见 terrain binding 时跳过 density；新世界
    `world-m2-a`（CLI install 后）启动 Done (0.596s)，日志 `bound-world terrainHash=fb532aa3…`、
    `world-bootstrap packId=file/generatorlab-terrain-fb532aa3… enabled=true`、
    `terrain-bound world=true density=skipped`；5 个 signed seam chunk 98,304 行与 M1 CLI 全部
    `equal_sorted=True`；删除 managed datapack 后重启由 snapshot 重建（Done 0.387s），
    chunk (2,0) 与 CLI `equal_sorted=True`。
  - [x] 同一 id 两 hash：同 id `m1_fixture`、同 datapack 的变体 B（gold→emerald 源码，bundle
    `c1e382b1…`、pack hash `0ea7ecb9…`）与 A（pack hash `fb532aa3…`）并存版本库；CLI 安装
    `world-m2-b` 后 Runtime bound-world/world-bootstrap 选择 B；chunk (0,0) 与 CLI B
    `equal_sorted=True`（98,304 行），与 A 体积 `equal=False`（B gold=0/emerald=256）。
    core 测试亦验证 terrain.json hash 被替换为全 0 时 TerrainPack.read 拒绝（测试 5/5 仍通过）。
  - [x] 版本库枚举：`TerrainLibrary.list/find` + CLI `terrain-library-list <versionDir>`；
    M2 mock 版本库返回 A/B 两 hash、id `m1_fixture`，按 hash 排序，路径名与 pack id/hash 不匹配拒绝。
  - [x] dedicated 无 env：`StandaloneTerrainRuntime.locateWorldDir()` 在 dedicated（Fabric
    EnvType.SERVER）读取 cwd/server.properties level-name；world-m2-a 启动不带
    `GENERATORLAB_M2_WORLD_DIR`/`M1_TERRAIN_PACK_ROOT`，仍 `bound-world terrainHash=fb532aa3…`、
    `world-bootstrap … enabled=true`、`terrain-bound density=skipped`、Done (0.481s)。rig 1.0.14。
  - [x] 旧/未绑定世界不迁移：新世界 `world-m2-plain`（无 terrain binding、空库、无 config、无 env）
    启动 Done (3.362s)，日志无任何 generatorlab-terrain/bound/world-bootstrap；chunk (0,0)
    non_air=32405、stone/deepslate/water，gold_block=0/emerald_block=0，不是 fixture。
  - [x] density 默认回归：`world-m2-density`（无 terrain binding、config generator=rolling_hills、
    runtime-library-customdim）Done (3.653s)，`active=new-world id=rolling_hills …`、
    `router seed=1729 … dimension=minecraft:overworld`，无 terrain-bound 日志。
  - [x] Runtime config 选择（dedicated 新世界）：`config/generatorlab.properties`
    `terrain=m1_fixture@fb532aa3…`、无 env/无 CLI 预安装，新世界 `world-m2-select` 启动：
    `selected terrain=… for new world=…`、`bound-world …`、`world-bootstrap … enabled=true`、
    `terrain-bound density=skipped`、Done (0.633s)；chunk (0,0) 与 CLI A 98,304 行
    `equal_sorted=True`。同一 config 指向已有未绑定世界 `world-m2-plain`：
    `terrain config selection ignored for existing/newly-bound world=…`，保持不变；Done (1.830s)。
    Runtime 1.0.16；TerrainLibrary 现在也接受 generatorlab library root（terrains 直接子目录）。
  - [x] invalid hash 与重试：新世界 `world-m2-retry` 配置 hash 全 0 时 mod init 以
    `terrain pack is not a local directory …000…` 失败，无 world dir/binding 被创建；
    改回有效 A hash 后同一世界名重试成功：`selected terrain=…` → `bound-world` →
    `terrain-bound density=skipped` → Done (0.634s)；chunk (0,0) 与 CLI A
    `equal_sorted=True`。`m2-retry-invalid.log`、`m2-retry-valid.log`、`m2-retry-parity.log`。
  - [ ] M2 剩余 gate：用户可见 GUI picker / 集成客户端 creation timing；invalid preset
    （当前无 preset 声明）；其余（hash 校验/重试/旧世界/density-vanilla 默认）已过。
    未完成不关闭 M2。**暂停边界**：M2 的剩余项是 GUI picker/integrated timing；重启条件为
    M4 编辑器地形页/安装入口接上 `TerrainWorldStore` 与 `TerrainPackBuilder`。dedicated
    CLI/config 选择、自动绑定、快照/受管包与回归都已通过。
  - [x] Runtime config 冲突拒绝（本轮）：新 world `world-m5-config-conflict` 的
    `config/generatorlab.properties` 同时写 `generator=rolling_hills` 与 terrain=A；
    Runtime 1.0.24 在 entrypoint 失败：
    `IllegalStateException: config/generatorlab.properties cannot set both generator and terrain`，
    未创建 binding；server/config 备份恢复。证据 `m5-runtime-config-conflict.log`、
    `server.properties.runtime-conflict-before`、`generatorlab.properties.runtime-conflict-before`。
  - 边界：`TerrainWorldStore.install` 事务/回滚/锁将在 M6 硬化；目前 snapshot 和 managed pack
    先复制后写 binding，失败恢复未完整证明；无每维度/多 pack。
- [ ] **M3** H1 创建选择/适配/与 Runtime 体积 parity、拒绝宽坐标和冲突 provider。
  - [x] M3 dedicated H1 terrain adapter：`H1TerrainRuntime` + `H1TerrainBootstrapMixin`
    （WorldLoader.load HEAD、server.properties level-name 读取 world binding/snapshot、
    ensureManagedPack、reload PackRepository + enable managed pack）、`H1TerrainGenerationMixin`
    （NoiseBasedChunkGenerator.buildTerrain HEAD 调 TerrainBuffer.fill 并写 sections/heightmaps）、
    `H1TerrainDecorationMixin`（默认 off 取消 applyBiomeDecoration）；mixin 注册在
    farlands-world.mixins.json。世界 `mod/run/world-m3-h1-terrain` 用 CLI terrain-install-world
    预安装 A pack + 复用 world-v2-mc263 farlands.properties；`:mod:runServer` 无 env，
    日志 bound-world/terrainHash `fb532aa3…`、world-bootstrap enabled=true、Done (1.041s)，
    `[Frame] ... section=Address[x=0,y=0,z=0]` 零 frame、noise=mc263。forceload 五个 signed
    seam chunk，与 M1 CLI A 同 98,304 行逐行 equal_sorted=True（H1_ALL_EQUAL True；SHA 同
    d3b2b154… / b9fbdeb0… / f5c68cd2… / 224383d9… / c17feac7…）。证据
    `build/generatorlab/v3/terrain/M3/`（m3-h1-compile1.log、m3-h1-server.log、m3-h1-parity.log、
    h1-states/）。H1 rig server.properties 已恢复。
  - [x] H1 新世界配置选择：`farlands.properties` 写 `terrain=m1_fixture@fb532aa3…`（noise=mc263），
    无 CLI 预安装；H1 bootstrap 在 `WorldLoader.load` HEAD 读 dedicated world 的 farlands.properties，
    只对无 world data 的新世界从 `GeneratorLibrary.root()/terrains` 安装 snapshot/managed/binding；
    日志 `selected terrain=… for new world=…`、`bound-world …`、`world-bootstrap … enabled=true`、
    Done (1.013s)；chunk (0,0) 与 CLI A 98,304 行 `equal_sorted=True`。世界
    `mod/run/world-m3-h1-select`，测试时临拷 `mod/run/generatorlab`（测试后移除），
    server.properties 恢复。证据 `m3-h1-select-*.log`、`h1-select-chunk_0_0/`。
  - [x] H1 冲突与零 frame 保护：新世界 `world-m3-h1-conflict` 同时
    `terrain=…` 与 `noise=lab:exact_island_fast@…` → `Failed to load datapacks` /
    `farlands.properties cannot select both terrain and a GeneratorLab density noise`，
    未写 binding。`H1TerrainRuntime.fillChunk` 新增 `FarRandom.frame().isIdentity()` 检查，
    非零/移动 frame 抛异常；零 frame 的 `world-m3-h1-select` 重启 Done (0.682s)，
    worker 继续生成 H1 terrain chunk 无异常。未实际跑非零 frame 世界失败场景。
  - [x] H1 创建世界界面地形 picker：`FarLandsWorldTab` Noise CycleButton 枚举
    TerrainLibrary packs；`WorldDraft.selectNoise` 写 terrain/noise；`WorldDraft.KEYS`
    加 terrain。**Codex/GPT 审查发现并修复基线 timing bug**：26.3 正常 create-world
    路径在写 draft 后不会再调用 WorldLoader.load，原 pendingWorldDir 方案会错过首次装载。
    新路径：CreateWorldScreenMixin `createNewWorld` redirect 写入 draft 后
    `H1TerrainRuntime.installForCreation(world)`；terrain 选择用
    `H1TerrainCreation.load` 在新 managed datapack 下重新加载 registry/stem（支持
    preset override/custom dimensions，要求 overworld 为 NoiseBasedChunkGenerator），
    再 `Minecraft.doWorldLoad`；普通选择仍走原 `createLevelFromExistingSettings`。
    reopen `H1TerrainReopenMixin` 恢复 managed pack，`ClientTerrainModeMixin` 在 disconnect
    后 `activateForLoad`/deactivate 并在未选中 managed pack 时拒绝；新世界创建允许 vanilla
    复制来的 packs。移除了全局 pendingWorldDir，dedicated locate 仅 server。
  - [x] H1 picker headless 检查：新 `:mod:terrainPickerCheck`（独立 source set +
    `:mod:check`）使用真实 draft writer / library / TerrainWorldStore / H1 block writer；
    无 level.dat、dummy level.dat、显式 client 创建、带 copied pack 的四个 fresh case
    均 install 并 0/98,304 mismatch、non_air 416；copied-pack case 经真实 registry load，
    overworld 被 pack 改成 `minecraft:the_void` 且 seed/structures 保持。重复安装、
    region/dimensions/generatorlab guards、terrain+density conflict、切换普通 noise、
    snapshot 恢复、disabled managed pack、Nether 隔离、后续普通世界 reset 均通过。
    lead 独立运行 `:mod:terrainPickerCheck` → `terrain-picker-check-v1 PASS`（20s），
    `lead-h1-picker-check.log`。Fabric Loader Knot headless 客户端/服务器 probe 也
    passed（Codex report）；`:mod:build` 成功。**未跑图形 integrated client 点击、FULL
    保存或 live reopen**；报告 `codex-h1-picker-review-report.md`、`picker-review/`。
- [x] M3 非零 frame 失败实测：fresh `world-m3-h1-nonzero`（仅 farlands.properties
  terrain=A + noise=mc263）用 H1 testgen `-Dfarlands.testgen=17,0
  -Dfarlands.testgen.grid=1 -Dfarlands.testgen.origin=1,0,0`，server 日志出现
  `ReportedException: Exception generating new chunk` /
  `IllegalStateException: H1 terrain packs require the zero world frame; wide/moving
  frame is not supported`，调用栈含 `NoiseBasedChunkGenerator.buildTerrain`。没有成功
  FULL 生成；测试进程已终止，临时 generatorlab library 已移除，H1 server.properties
  已恢复。证据 `m3-h1-nonzero-server.log`。
- [ ] M3 剩余：图形 integrated client 点击/进入世界与 live reopen 验收、
  宽坐标、其他冲突 provider；集成客户端 timing；M3 未关闭。
    BLOCKED（仅图形客户端实点）：2026-12-22 尝试 `:mod:runClient`，客户端窗口已创建、
    OpenGL 驱动打印后开始资源重载时进程以 `-1073741819` / `0xC0000005` 退出，无
    crash-report/hs_err；测试用 `mod/run/generatorlab` 已移除，没有 UI 成功证据。headless
    `terrainPickerCheck` 和 Fabric Knot probes 仍通过；需要可正常启动图形客户端的会话继续。
- [ ] **M4** 编辑器编写/重开源码、3 种 2D 方块预览、重采样、ZIP 导出/安装/重新编辑。
  - [x] M4 后端起步：`TerrainPackBuilder.build(document, datapackDir, versionDir)` 从可编辑
    `TerrainDocument` 编译、写 TerrainBundle、复制 datapack、算 digest/hash、写 terrain.json，
    经临时 staging 发布到版本库；不覆盖不同 pack；CLI `terrain-pack-build`。core 新增
    `TerrainCoreTest.terrainPackBuilderSealsIntoVersionLibrary`，**6 个 terrain 测试通过**；
    CLI 用 M1 fixture doc + m0-hook datapack 重建出已有 A pack hash `fb532aa3…`（幂等）。
  - [x] M4 编辑器 terrain 第一切片：第 5 标签「⑤ 地形 Terrain」（不动旧四页），Java 源码编辑
    （synthetic pattern starter，不是 Backrooms）、terrain id/name、signed seed、chunkX/Z、
    XY 局部 Z / Y 窗口、XZ 固定 Y；「预览/重采样」经真实 `terrain-fill` 临时 doc 执行（-64..319，
    完整 98,304 格），解析 TSV 为三视图（XY 16×49、XZ 16×16、top 16×16）并 canvas 着色/悬停；
    Java 诊断显示、旧请求失效、信任勾选；「构建到版本库…」用 `TerrainPackBuilder`/CLI
    `terrain-pack-build`，生成只含 pack.mcmeta（min/max 121）的最小 datapack，输出 hash 与
    Runtime M2 dedicated `terrain=<id>@<hash>` 提示。`npm test` 22/22（原 18 + 4 新预览测试），
    Electron smoke 五页通过（`TERRAIN SMOKE OK`，截图已看）；`editor-terrain-smoke.json`：
    seed 1729/0,0 →416 nonAir；seed 1728 重采样 checker 颜色变；chunk(-1,0) log 变；
    非法源码显示 javac 诊断；同源码重建 hash 幂等、改显示名 hash 改变、旧包仍 validate。
    证据目录 `build/generatorlab/v3/terrain/M4/`（`editor-npm-test.log`、`editor-smoke.log`、
    `editor-terrain-smoke.png/json`、`lead-editor-test.log`、`lead-editor-smoke.log`）。
  - [x] M4 ZIP 与源文件：`TerrainPackZip.export/importZip`（zip root 为 pack 目录内容；
    拒绝绝对路径/`..`/反斜杠/重复项、最多 512 entries/32 MiB；导入到临时 staging 校验
    `TerrainPack.read` 后移到版本库 `terrains/<id>/<hash>`，同 hash 幂等）；CLI
    `terrain-pack-export-zip` / `terrain-pack-import-zip`；core 新 ZIP round-trip 测试，
    TerrainCoreTest 7 项、全 core **47/0**。CLI 实测 A pack → ZIP 3323 bytes / 6 entries →
    imported-version，hash 仍 `fb532aa3…`。编辑器新增 4 个按钮/IPC：
    保存/打开 terrain-document JSON（`terrainDraftFromDocument`）、导出/导入地形包 ZIP；
    保存/打开源码与 ZIP 按钮 UI 已接 main dialogs；`npm test` **23/23**（新增 document
    round-trip 测试）；Electron smoke 仍过（`TERRAIN SMOKE OK`）。证据：
    `m4-zip-*.log`、`terrain-export-test.zip`、`imported-version/`、`m4-core-full-test2.log`。
- [x] 导入 pack 自动回填源码：main IPC `glab:terrain-load-pack-document` +
  `loadTerrainPackDraft` 读取 `<packDir>/terrain-document.json`，renderer 导入成功后填回
  id/name/entryClass/source、清 trust、请求重新预览；`npm test` 24/24（新增 pack-document
  reload 测试）。证据 `m4-import-draft-test.log`。
- [ ] M4 剩余：ZIP/保存/打开按钮的原生对话框未实点、ZIP/源文件 UI smoke 未做；构建源码可
  编辑/保存/打开，旧 hash 保留；无 H1 选择。
  - [x] M4 ZIP round-trip 端到端（Electron smoke 内部跳过原生对话框）：build default
    pack hash `02c3d355…` → `exportTerrainZip` 5 entries → `importTerrainZip` 到独立
    valid Fabric 263 版本目录，hash 不变 → `loadTerrainPackDraft` 回读 draft 与原始相等
    → 改名后 `buildTerrainPack` 新 hash `89ee3023…`，旧 `built.packDir` 仍存在且两个 pack
    均 `terrain-pack-validate` 通过。`TERRAIN SMOKE OK`，JSON 记录 exported/imported/
    reopened/roundTripEdited。npm test 首次出现既有 install rollback 测试的 Windows
    ENOTEMPTY 临时目录清理 flake，第二次 27/27 通过；记录该 flake。证据
    `m4-roundtrip-smoke.log`、`m4-roundtrip-test2.log`、`editor-terrain-smoke.json`。
  - [x] 清理 flake：`editor/test/install.test.mjs` 所有 temp `fs.rm` 加
    `maxRetries: 10, retryDelay: 100`（Windows 临时目录清理）；npm test 27/27
    （`m4-install-flake-fix.log`）。
  - [x] 编辑器地形库浏览（本轮）：Terrain 页新增「从版本库打开…」按钮与 pack 下拉；
    main IPC `glab:terrain-library-list` 选版本目录 → validateFabric263 → CLI
    `terrain-library-list` JSON → 每 pack 的 packDir；`glab:terrain-library-open` 调用
    loadTerrainPackDraft；renderer 自动载入首个/切换下拉回填源码并清 trust/preview。
    npm 27/27、Electron smoke `TERRAIN SMOKE OK`（`m4-library-browser-*.log`）。原生
    目录选择对话框未自动化实点。
  - [x] 源码文档 I/O helper：main 的 save/open document handler 改用
    `saveTerrainDocumentDraft`/`readTerrainDocumentDraft`；新增磁盘 round-trip 测试
    （JSON 写出→读回 draft 相等）；npm **28/28**、Electron smoke OK
    （`m4-document-io-test.log`、`m4-document-io-smoke.log`）。原生对话框仍未自动化。
  - [x] 预览 spawn 元数据（本轮）：core CLI 新增 `terrain-spawn <doc|bundle>
    [--seed] [--min-y] [--max-y]`，输出 `OK terrain-spawn id=… x=… y=… z=…` 或
    `NONE terrain-spawn …`；`previewTerrain` 在同一次预览中另调 spawn 并附 `spawn`；
    Terrain meta 显示 `Spawn (x,y,z)`/`Spawn none`。`parseTerrainSpawn` 单测加入；
    CLI 实测 spawn_terrain→7,6,9、m1_fixture→NONE；npm **29/29**、Electron smoke
    `TERRAIN SMOKE OK`（`m4-spawn-preview-*.log`）。仅文本提示，不做画布标记/安全校验
    复制（真正校验仍在 Runtime/H1）。
  - [x] 预览 spawn 画布 marker（本轮）：renderer 在三画布上以红色描边标出建议出生点：
    XY 仅在 spawn.z=切片 Z 且 Y 在窗口内、XZ 仅在 spawn.y=固定 Y、top 仅 spawn 列在
    chunk 内；对应格用 `strokeRect` 描边。npm 29/29、Electron smoke OK
    （`m4-spawn-marker-*.log`）。marker 只是建议点可视化，不是安全校验结果。
  - [x] Terrain 源码编辑器升级（本轮）：Terrain 源码不再用原生 textarea 记事本样式，
    改为与 Author Java 编辑器同款的 `.code-editor`：行号 gutter、Java 语法高亮 overlay、
    透明 textarea、滚动同步、Tab 插入 4 空格、模板/打开/导入回填后刷新高亮。
    editor npm 29/29、Electron smoke `TERRAIN SMOKE OK`，截图
    `build/generatorlab/v3/terrain/M4/editor-terrain-smoke.png` 已看（有行号/着色）；
    证据 `m4-terrain-code-editor-test.log`、`m4-terrain-code-editor-smoke.log`。
  - [x] Round 55 v1 验收矩阵：`:generatorlab-api:build :generatorlab-core:test
    :generatorlab-standalone:build :mod:build :generatorlab-core:installDist` → BUILD
    SUCCESSFUL 31s（`terrain-picker-check-v1 PASS`）；editor npm **28/28**、Electron
    smoke `TERRAIN SMOKE OK`。证据 `build/generatorlab/v3/terrain/M6/m6-v1-acceptance-*.log`。
    仍未关闭的边界照旧：图形 client 实点/原生对话框、carvers、M6 更完整矩阵/最终评审。
  - [x] 旧路径回归（本轮）：H1 baseline world `world-v2-perf-island-after` 启动，日志
    `world-noise-v1 noise=lab:exact_island_fast@bd32c2ec…`、`exact-terrain-v1 enabled=true`、
    `[Frame] … zero-frame-v1`、Done (0.832s)；Runtime 旧 density world
    `world-m2-density` + config `generator=rolling_hills` + `runtime-library-customdim`
    启动，日志 `loaded-external/active=marker id=rolling_hills … bundleHash=6741cc05…`、
    router seed=1729、Done (0.449s)，无 terrain-bound skip。两 rig 的 server.properties
    已恢复。证据 `m6-legacy-h1-server.log`、`m6-legacy-runtime-density-server.log`。
  - [x] 源码模板选择：Terrain 页新增「源码模板」下拉，`terrainTemplates()` 提供
    Pattern（gold/lapis/diamond/oak_log）、Flat（stone 层）、Void（空）三个可编辑源码
    模板；选择模板回填 id/name/entryClass/source、清 trust/preview/lastPack。
    editor npm **26/26**、Electron smoke `TERRAIN SMOKE OK`（`m4-template-selector-*.log`）。
  - [x] 参数化 Flat 模板（本轮）：下拉新增 Param Flat；Terrain 页「模板方块」「模板 Y」
    输入经 `terrainParameterizedFlat(block,y)` 验证（block 资源 ID、Y -64..319，非法回退
    stone/0）生成带 `SURFACE_BLOCK`/`LAYER_Y` Java 常量的源码，可直接再编辑；
    editor npm **27/27**、Electron smoke `TERRAIN SMOKE OK`（`m4-param-template-*.log`）。
    参数未单独持久化到 TerrainDocument；仍是轻量源码模板，不是通用参数 schema。
- [ ] **M5a/M5b** 可选安全出生点；原版 carvers/features/structures/mobs 开关默认关与确认、
  开关独立证据、伪造确认拒绝。
  - [x] M5b 起步（worldgen switch）：`TerrainPack` 可选 `switches` 对象，目前唯一可用
    `vanillaDecoration`（默认 false）；`confirmedSwitches` 必须与 enabled 精确相等；terrain
    hash 仅在 enabled 非空时加入排序后的 switch 名称（全 false 的旧 hash 不变）。
    `TerrainPackBuilder` overload + CLI `terrain-pack-build … --switch vanillaDecoration
    --confirm vanillaDecoration`；缺 confirm 拒绝。`TerrainWorldStore.Binding` 增加
    `enabledSwitches` 并据此校验 hash（旧无字段 binding 兼容）。
  - [x] Runtime/H1 decoration mixin 改为读取 `vanillaDecorationEnabled()`：默认 false 仍取消
    `applyBiomeDecoration`；enabled 时不取消。core 新增 switch 测试（默认 false、缺确认拒绝、
    有确认 true、hash 改变），TerrainCoreTest 8、全 core **48/0**
    （`m5-switch-test4.log`、`m5-core-test-summary.txt`）。Runtime 1.0.18。
    实测 enabled pack hash `0e1a606a…` 安装到世界 `world-m5-enabled`，Runtime 启动
    Done (0.695s)，chunk (0,0) `non_air=672`（默认 CLI A 416），出现 `stone=255` +
    `cobblestone=1`（the_void 的 vanilla decoration 平台），证明 switch 真的生效；
    默认 off 的 A 仍为 416/CLI 相等。`m5-enabled-*.log`、`enabled-chunk_0_0/`。
  - [x] H1 enabled 开关实测：world `mod/run/world-m5-h1-enabled` 安装 enabled pack
    `0e1a606a…` + farlands.properties；H1 启动 bound-world/world-bootstrap enabled=true /
    Done (1.205s)；forceload chunk (0,0) 保存后 `non_air=672`, `stone=255`,
    `cobblestone=1`，SHA `02ced004…` 与 Runtime enabled 完全相同。证据
    `m5-h1-enabled-*.log`、`h1-enabled-chunk_0_0/`；H1 server.properties 已恢复。
  - [x] 伪造/不匹配 confirmation 拒绝：builder confirmed 多出未启用 switch 抛
    GeneratorLabException；把已启用 pack 的 terrain.json `confirmedSwitches` 改为 [] 后
    TerrainPack.read 抛错；恢复原 manifest 后可读。加入
    `vanillaDecorationSwitchRequiresMatchingConfirmation`；TerrainCoreTest 8/0，
    `m5-forged-confirm-test.log`。
  - [x] `mobs` 默认关开关：`AVAILABLE_SWITCHES` 加入 `mobs`；Runtime/H1 新 mixin 在
    `NoiseBasedChunkGenerator.spawnOriginalMobs` HEAD 对 active terrain 的 overworld
    在 `!mobsEnabled()` 时 cancel；CLI `--switch/--confirm` 接受逗号列表。core 测试默认
    mobs=false、缺确认拒绝、mobs=true 且 hash 改变；TerrainCoreTest 10、全 core **50/0**。
    Runtime 1.0.23、H1 compile 通过；`world-m2-a`（默认 off）启动 Done (0.622s) 无异常。
    实体观测（最终）：`grass_terrain`（y=0 grass_block，normal biome 最小 datapack）
    off hash `53aac2e0…`、on hash `b473876a…`；启动后仅 spawn chunks 查询时两边都
    `Test failed`（未决）；随后 RCON `forceload add 256 0` 强制生成新 chunk (16,0) 再查询：
    off `Test failed`、on `Test passed. Count: 4`。这证明 Runtime mobs 开关在新 chunk 的
    初始生物生成中实际生效（off 无、on 4）。证据 `m5-mobs-off-second-rcon.log`、
    `m5-mobs-on-second-rcon.log`；此前启动即查的 `m5-mobs-off/on-*.log` 保留为未决尝试。
    H1 同样实测（本轮）：world-m5-h1-mobs-off/on，`forceload add 256 0` 新 chunk (16,0)；
    off `Test failed`、on `Test passed. Count: 4`；Done off 3.469s / on 3.095s；H1
    server.properties 已恢复。证据 `m5-h1-mobs-off/on-*.log`。mobs 实体效果 Runtime+H1 均已验。
  - [x] 独立 `features` / `structures` 开关（Codex/GPT）：AVAILABLE_SWITCHES 加
    features/structures；legacy `vanillaDecoration` 执行时展开为两者，但不改 manifest/
    confirmation/hash 名称；granular 选择只启用对应阶段。Runtime/H1 mixin：
    `createStructures`/`createReferences` 在 structures=false 时 cancel；用
    `ModifyExpressionValue` 仅对 `StructureManager.shouldGenerateStructures` 与
    `BiomeGenerationSettings.features()` 应用 terrain 许可，保持 vanilla step order/seed/
    world veto。编辑器新增 features/structures/mobs checkbox、CLI 逗号列表、文档打开清空
    switches、ZIP 恢复 declarations。core 54/0、editor 25/25（lead 独立复跑）、
    `:mod:terrainPickerCheck` PASS（lead）。**证据**：`codex-independent-switches-report.md`、
    `independent-verify.log`、`independent-trials-1..4.log`、`independent-editor-*.log`；
    18 个 dedicated fresh-world trial（Runtime/H1 成对）：fixture A off 416；features-only
    672 (stone255/cobble1)；structures-only（test-only fortress probe）7,557（nether_bricks
    7,092；starts/references 1/1）；features+structures 7,813；legacy true 7,813 同 SHA；
    world veto 下 features-only 672 等。features-only 相对 off 仅 256 行不同；dual/legacy
    逐行相同。Runtime 1.0.24。
  - [ ] M5 剩余：`carvers` 独立开关（Codex 确认 `NoiseBasedChunkGenerator.generateCarvers`
    在已被替换的 buildTerrain 内，未找到独立安全 pass；当前仍不可启用，不伪装支持）；
    编辑器仍只允许已声明开关，H1/Runtime 图形 UI 实点未完成；M5 未关闭。
  - [x] M5b 编辑器/确认入口：Terrain 页新增 checkbox「开启原版 vanilla decoration（默认关…）」；
    `terrainBuild(draft, switches)` IPC，main 校验白名单/重复，版本确认后再弹
    「确认开启原版 worldgen 开关」warning（默认取消），确认后才向 core CLI 传
    `--switch vanillaDecoration --confirm vanillaDecoration`；worker `TerrainBuild.switches`
    返回并显示启用列表；导入 ZIP 从 terrain.json 读取 switches。`npm test` 24/24；
    Electron smoke 通过（`TERRAIN SMOKE OK`），断言 enabled pack hash ≠ default、manifest
    switches.vanillaDecoration=true、confirmedSwitches=[vanillaDecoration]、
    `terrain-pack-validate` 通过。证据 `m5-editor-switch-smoke2.log`、
    `editor-terrain-smoke.json`。未自动化点原生 warning 对话框。
  - [x] M5a 第一切片（Runtime optional spawn）：`StandaloneServerMixin.createLevels` RETURN 调
    `StandaloneTerrainRuntime.applySpawn`，用 overworld seed/minY/height 构造 `TerrainWorld`，
    调 `TerrainGenerator.spawn`；非空时做 Y 边界检查并写
    `server.getWorldData().overworldData().setSpawn(RespawnData.of(OVERWORLD,pos,0,0))`，
    日志 `terrain spawn applied x,y,z`。fixture `spawn_terrain`（重写 spawn 返回 7,6,9）
    pack hash `9e757faa…` 安装 world-m5-spawn，Runtime 1.0.19 Done (0.742s)、日志 applied
    7,6,9；保存后读 level.dat `Data.spawn.pos=[7,6,9]`，dimension overworld。
    未做 solid/headroom/chunk 安全校验和 fallback，H1 spawn 未接线；默认 spawn absent 时
    不覆盖原版（A pack 未改）。证据 `m5-spawn-*.log`、`spawn-document.json`。
  - [x] M5a spawn 安全校验：`applySpawn` 先加载目标 chunk；要求脚下 `isSolidRender()`、
    feet/head `isAir()`，否则打印 `terrain spawn rejected unsafe point …; keeping vanilla spawn`
    并不写世界出生点。Runtime 1.0.20。有效 fixture 仍 applied 7,6,9 / Done 1.082s；
    新 `bad_spawn_terrain`（返回 8,6,8，脚下空气）→ rejected，Done 0.889s；保存后 level.dat
    spawn pos=[96,3,16]（原版搜索），不是 8,6,8。证据 `m5-spawn-safe-*.log`、
    `m5-bad-spawn-*.log`、`m5-bad-spawn-leveldat.log`。
  - [x] M5a H1 接线：`H1TerrainRuntime.applySpawn` 与 `H1TerrainSpawnMixin`
    （MinecraftServer.createLevels RETURN）复用同一 seed/minY/height → `spawn(TerrainWorld)`
    → Y 边界/目标 chunk/脚下 solidRender/feet+head air，写 RespawnData；日志带
    `generatorlab-h1-terrain-v1` 前缀。fresh world `world-m5-h1-spawn` 用 CLI 安装
    spawn_terrain pack (`9e757faa…`) + farlands.properties，H1 启动 applied 7,6,9 /
    Done (1.365s)；保存后 level.dat `spawn.pos=[7,6,9]`、overworld。
  - [x] H1 不安全 spawn fallback 实测：fresh `world-m5-h1-spawn-bad` 安装 bad_spawn_terrain
    （spawn 8,6,8，脚下空气）+ farlands.properties；H1 日志
    `terrain spawn rejected unsafe point 8,6,8; keeping vanilla spawn` / Done (1.330s)；
    保存 level.dat `spawn.pos=[96,3,16]`，不是 8,6,8；`m5-h1-bad-spawn-*.log`。
  - [ ] M5a 剩余：附近安全点搜索/完整碰撞检查/持久化校验结果、编辑器 spawn 声明/配置/确认。
- [ ] **M6** 恢复/发布硬化、全矩阵回归、文档关闭（含实验 guard 移除条件）。
  - [x] M6 install 事务起步：`TerrainWorldStore.install` 先复制 pack 到
    `terrain/.snapshot-stage-*` 并 `TerrainPack.read` 验证，再 move 到 snapshot；
    `ensureManagedPack` 先 copy 到 datapacks 下的 staging、校验 `dataPackDigest` 再 move；
    binding 写临时文件后 move 到 `binding.json`；新安装（此前无 binding）失败时清理本次
    新建的 snapshot/managed。新增 `terrainInstallRollsBackNewSnapshotOnManagedFailure`
    （managed 目标被文件占用→抛 IOException→snapshot/binding 不留→删除 blocker 重试成功），
    TerrainCoreTest 9、全 core **49/0**（`m6-rollback-test2.log`、`m6-core-full-test.log`、
    `m6-core-test-summary.txt`）；Runtime 1.0.21 构建、H1 compile 通过（未重跑 runtime
    server 矩阵）。
  - [x] M6 真正跨进程锁测试：`TerrainLockProbe` 子 JVM 用 `FileChannel.lock()` 持有同一
    `.install.lock` 30s；父测试确认子进程 alive 后 `TerrainWorldStore.install` 抛
    GeneratorLabException，kill/wait 子进程后重试成功并 readBinding 正确。
    TerrainCoreTest **11**、全 core **51/0**（`m6-cross-process-lock-test.log`、
    `m6-cross-lock-full.log`、`m6-core-test-summary3.txt`）。
  - [x] M6 managed 损坏恢复：新增 `TerrainWorldStore.restoreManagedPack(world)` 与 CLI
    `terrain-repair-world <worldDir>`；先校验 binding + snapshot/hash/bundle/document/
    digest/enabledSwitches，再显式删除并重建 managed，staging 校验 digest 后发布。
    正常 `ensureManagedPack` 仍严格拒绝损坏，不静默修复。测试在已有 tamper 断言后调用
    restoreManagedPack → digest 恢复、ensureManagedPack 通过；TerrainCoreTest 11、
    全 core **51/0**（`m6-repair-test1.log`）。
  - [x] M6 已有 binding 安装失败保护：安装 A 后删除 managed 并放 blocker 文件，再次安装
    抛 IOException；binding 字节不变、readBinding hash 不变、snapshot hash 仍为 A；删除
    blocker 后 ensureManagedPack 重建 managed，digest 与 pack 相同。新测试
    `terrainInstallWithExistingBindingFailureKeepsOldWorldReadable`；TerrainCoreTest 12、
    全 core **52/0**（`m6-existing-binding-test.log`）。
  - [x] M6 输入/归档拒绝补强：`corruptedBindingAndSnapshotAreRejected` 验证 binding
    非法 JSON / hash 篡改、snapshot manifest hash 篡改均抛错，恢复后 ensureManagedPack
    通过；`TerrainPackZip.importZip` 用大小写折叠后的 entry 名去重，拒绝
    `a.txt`/`A.txt` 别名及 `../outside.txt` 穿越（外部 sentinel 不存在）；TerrainCoreTest
    13、全 core **56/0**（`m6-corrupt-validation-test.log`、`m6-zip-alias-test.log`）。
  - [ ] M6 剩余：更完整异常注入/发布后失败恢复 matrix、跨平台链接/reparse、完整
    性能与旧路径矩阵、最终关闭评审。
  - [x] 玩家使用文档：`docs/TERRAIN-PACK-GUIDE.md`（地形源码、编辑器预览/构建/ZIP、
    features/structures/vanillaDecoration/mobs 开关与确认、Runtime/H1 选择、安全出生点、
    snapshot/binding/repair 与当前边界）+ README 链接。
  - [x] 本轮 release matrix 快照：`:generatorlab-api:build :generatorlab-core:test
    :generatorlab-standalone:build :mod:build` → BUILD SUCCESSFUL 33s（含
    `terrain-picker-check-v1 PASS`；core 56/0）；`:generatorlab-core:installDist` 后
    editor npm **25/25**、Electron smoke `TERRAIN SMOKE OK`。证据
    `m6-release-matrix-gradle.log`、`m6-release-matrix-installDist.log`、
    `m6-release-matrix-editor.log`、`m6-release-matrix-smoke.log`、
    `m6-release-matrix-summary.txt`。仍非性能/旧路径/图形 client 完整矩阵。
  - [x] 不迁移现有世界：same id 的 A/B（不同 datapack digest）构建两个 hash；world
    安装 A 后安装 B 被拒绝，binding/snapshot 仍为 A，ensureManagedPack 通过；再次
    install A 幂等。新测试 `terrainInstallDoesNotMigrateExistingWorldToDifferentPack`，
    全 core **57/0**（`m6-no-migration-test.log`）。
  - [x] 性能探针（H1 testgen）：fresh `world-m6-perf`（terrain=A + noise=mc263）以
    `-Dfarlands.testgen=0,0 -Dfarlands.testgen.grid=8` 跑 64 chunks；
    `[Bench] grid=8 n=64 totalMs=564.738 p50=5.256 p95=15.185 max=165.351
    chunksPerSec=113.327 origin=(0,0,0) seed=1729 pathInterp=0`，Done (0.972s)。
    这是 H1 dedicated testgen 的 FULL 网格时间，不是完整 light/palette/磁盘 flush 基准；
    证据 `m6-perf-h1-server.log`；server 已自动停止，H1 server.properties/library 已恢复。
  - [x] M6 Windows junction/reparse 拒绝：`TerrainPackBuilder.copyTree` 与
    `TerrainWorldStore.copyTree` 先 `BasicFileAttributes`（NOFOLLOW）检查
    `isSymbolicLink() || isOther()`；Windows junction 对 Java 报告 `isSymbolicLink=false`
    但 `isOther=true`，已拒绝。新测试 `terrainPackBuilderRejectsJunctionInsideDatapack`
    用 `cmd mklink /J` 在 datapack 内放 junction，builder 抛 GeneratorLabException；
    TerrainCoreTest 14、全 core **58/0**（`m6-junction-test3.log`、`junction-probe.log`）。
  - [x] 读取路径 likewise：`TerrainPack.treeDigest` 的 walk 先以 BasicFileAttributes
    (NOFOLLOW) 检查 isSymbolicLink||isOther，防止库内已有 junction 被 digest 遍历；
  测试在合法 pack 生成后再 datapack 内加 junction，`TerrainPack.read` 抛错
  （`m6-junction-read-test.log`）。
  - [x] 本轮最终矩阵：`:generatorlab-api:build :generatorlab-core:test
    :generatorlab-standalone:build :mod:build :generatorlab-core:installDist` → BUILD
    SUCCESSFUL 38s（terrain-picker-check-v1 PASS，core 58/0）；Runtime 1.0.25 重新构建
    （210,341 bytes flat），在 world-m2-a 启动 `bound-world … fb532aa3…` / `terrain-bound`
    / Done (0.472s)；editor npm 27/27、Electron smoke `TERRAIN SMOKE OK`；rig 已恢复。
    证据 `m6-final-matrix-47-*.log`、`m6-final-runtime-125-server.log`。
  - [x] 最终发布点失败回滚：把 `generatorlab-export/terrain/binding.json` 目录占位再
    install，写入最终 binding 的 move 失败；新安装清理新建 snapshot/managed，不留下
    半成品；删除占位后重试成功。新测试 `terrainInstallRollsBackWhenBindingTargetBlocks`，
    core **59/0**（`m6-binding-target-test.log`）。
  - [x] 本轮回归快照：core 51/0、editor npm 24/24、Electron smoke `TERRAIN SMOKE OK`
    （installDist 刷新后）、Runtime 1.0.23 在 `world-m2-a` 启动 Done (0.622s)、H1
    `world-m3-h1-select` 启动 Done (0.927s)（bound-world id=m1_fixture hash fb532aa3…）。
    证据 `m6-final-*.log`。这不是完整矩阵；M2 GUI picker、M3 H1 创建 UI/非零 frame、
    M5 独立 carvers/features/structures、M6 已有 binding 回滚/损坏恢复仍未完成。
  - [x] M6 安装文件锁：`TerrainWorldStore.install` 对
    `terrain/.install.lock` 用 `FileChannel.tryLock`；占用或同 JVM overlapping 抛
    GeneratorLabException，try-with 释放。新测试
    `terrainInstallRejectsConcurrentFileLock`：持锁 install 拒绝，释放后同 pack 成功并
    readBinding hash 正确。TerrainCoreTest **10**、全 core **50/0**
    （`m6-lock-test1.log`、`m6-lock-full-build.log`、`m6-core-test-summary2.txt`）；
    Runtime 1.0.22 构建、H1 compile 通过，未重跑 server 矩阵；跨进程并发测试见下一条。
- 判据：完整物块体积（含 air）在 core/cli、Runtime、H1 同种子/坐标一致；旧密度/自定义维度路径
  不回归；具体每阶段入口/文件/证据见长计划。计划来源：GPT/Codex 计划文件已在
  `build/generatorlab/v3/codex-terrain-long-plan.md`（未提交）。

## GL2.00 设计冻结

- [x] `docs/GENERATORLAB-V2.md` 写入 v2 定稿；TASK/STATUS 标 in progress；单独提交。
- 判据：v2 文档覆盖 provider 统一、exact 原语、版本库、neutral 包、runtime 双驱动、并行精度、
  第三方暂缓；`git status` 无本轮以外文件。

## GL2.01 GeneratorLab 自有 exact 原语

- [x] `generatorlab-api` 增加纯 Java exact 原语：BigInteger 格点、BigDecimal 残差、确定性哈希、
  gradient noise、fBm、ridged、精确算术/夹取/lerp、最终 float 窄化规则。
- [x] 单测：确定性；1e15、1e307、负坐标、移动 Y 窗口下相邻格点不塌；同绝对坐标帧无关；
  portable 原 API/测试不回归。
- 判据：`:generatorlab-api:build` 通过；新增 exact 测试 0 fail；测试向量的具体数值写 STATUS。

## GL2.02 H1 噪声 provider 统一（不重写内建噪声）

- [x] `pre118/post118/mc263/mc263_debug/cwg` 与 lab 生成器统一到 provider 选择层；
  `noise=lab:<id>@<bundleHash>`；删除/拒绝 v1 的 `noise=generatorlab` 特殊旁路。
- [x] `exact_terrain=true` 对 lab provider 放行；GeneratorLab 密度使用绝对 X/Z BigInteger；
  移动 Y 窗口时使用绝对 Y（不再把局部 Y 当绝对坐标）。
- [x] portable/exact 能力声明进入文档/清单/日志；内建模式回归。
- 判据：`noise=lab:<id>@<hash>` 可加载版本库包；exact_terrain 开启并核对日志；
  Y 窗口测试见 `GL2.07`；旧模式基线 0 差异。

## GL2.03 版本目录生成器库与世界快照

- [ ] H1 定位 `<版本目录>/generatorlab/packages/<id>/<bundleHash>/`，不跟 gameDir 隔离开关
  （**paused**：代码已按 Minecraft 码源定位并回退 gameDir，但只在 `-Dfarlands.generatorlab.home` 覆盖下实跑；
  真实启动器/隔离关闭实机定位重启条件：有可用启动器 profile 后补测）；
  `-Dfarlands.generatorlab.home` / `-Dgeneratorlab.home` 覆盖；专服回退。
- [x] 包校验/不可变；世界首次绑定复制到 `<world>/generatorlab/<id>/` 并写
  `bound.json`（id/documentHash/bundleHash）；旧世界只认快照/hash；库更新不影响旧世界；
  快照丢失可从库恢复，否则 POLICY VIOLATION。
- [x] 多 hash 并存；新世界选择规则；缺包/篡改/错 hash 拒绝。
- 判据：两个 hash 同名包，旧世界仍出旧结果、新世界可用新 hash；删除/改包被拒；证据在 v2。

## GL2.04 模板/节点图 precision 并行

- [x] instance、graph、document 增加/兼容 precision；旧文档无字段 = portable。
- [x] 3 个模板各出 portable 与 exact 变体（同参数 schema/结构）；可成对创建（两独立 id/hash）。
- [x] 节点图 same node types in exact profile = BigDecimal/exact noise codegen；不混用两套原语。
- [x] 现有 portable 基线不变；exact 模板语料核心采样与直写 exact 参考一致。
- 判据：JUnit 通过；每种精度生成/编译/采样；exact 1e307 有分辨率；文档/清单 capability 正确。

## GL2.05 Electron：双精度与 H1 版本库

- [x] Tune/Template/Author 显示 precision；模板/图新建时并列选 exact/portable；
  支持成对创建（两个实例）。
- [x] BigInt 字符串坐标输入与预览（1e15/1e307），不能把大坐标转为 JS number。
- [ ] “安装到 H1 版本库”写 `<versionDir>/generatorlab/packages/<id>/<hash>/`
  （**paused**：renderer→IPC→core compile→临时目录 rename 代码已实现并 build；原生目录对话框未做自动化/实机点击，
  重启条件：有人工 GUI 会话时对真实 `versions/<id>` 实点）；
  旧的“安装到世界”不再写旧配置。
- 判据：`npm run build`、`npm test`、Electron smoke；预览/库目录/日志证据。

## GL2.06 neutral 包 + 通用 runtime（H1/vanilla 驱动）

- [x] Lab/core 导出 neutral generator package（generator.json/manifest/classes/source/元数据，
  不含 api/core/runtime/mixin）；H1 版本库可直接消费。
- [x] 新增通用 `generatorlab_runtime` Mod（MC 26.3 + Fabric Loader 0.19.5+）：原版实例只装它 +
  包；读取同一版本目录约定；vanilla 驱动。
- [x] H1 驱动：同一个包在 H1 下由 H1 provider/驱动使用（绝对坐标/exact）；有 H1 时 vanilla
  适配不注入；同一包两端运行，hash 一致。
- [x] 多包：世界 marker 优先；新世界单包自动、多包需 `config/generatorlab.properties`
  `generator=<id>`，未配置拒绝。可选自包含分享 jar 保留。
- 判据：干净未打补丁 26.3 Loom 环境同一包与 H1 portable/exact 普通坐标 chunk 0/98,304；
  H1 内部不重复 runtime；版本不符拒绝。

## GL2.07 终验与收尾

- [x] H1 exact 生成器在 1e15、1e307、负坐标、换帧原点、移动 Y origin 做**密度层逐点 hash 0 差异**
  （H1 sampler 与 core 相同的 raw float bits）；相邻方块有分辨率；exact_terrain 日志；
  portable 旧证据回归。全方块状态若因 H1 其它世界生成阶段（含水层/雕刻/地物）不同，单独记录，
  不冒充 GeneratorLab 密度差异。（实际 wide2560 `farlands.y.window` 世界生成未装、日志 ignored；
  完整 Y-window 世界验收 **paused**，重启条件：安装 wide2560 补丁集。）
- [x] 同一 exact 包原版 runtime 普通坐标域可用（不承诺原版到 1e307）。
- [x] 世界快照/库更新/多包/缺包/篡改/API 版本不符的负向测试；冲突时明确拒绝。
- [x] 更新 USAGE/CONFIG/README/CHANGELOG/AGENTS、STATUS 全部 closed 或 paused；最终离线构建、
  测试、提交；不推 origin。
- 判据：所有 GL2.00–07 勾选（除明确 paused）；最终 commit + 证据路径。

## 明确暂停/不做（不阻塞本轮）

- 第三方坐标破限 Mod 兼容（包括 Ultimate Scaler）——暂缓，不为假设 API 写适配器。
- `terrain.cwg4` 模板逐位对照；任意 Java→节点图反解析 / Java 黑盒节点；
  Electron 安装包打包；错误 MC 版本/重复 runtime 独立双装试次。

## GL2.14 三种安装/导出模式（closed）

> 用户 2026-12-20 新决定：不做 Lab 自带启动器；Lab 安装件按三种模式工作。
> 验收仅做本地版本校验/文件写入/压缩包与 node 单测；不做游戏内启动验收。

- [x] 版本识别：只接受 Minecraft 26.3 + Fabric Loader 0.19.5 + 版本 jar 的版本目录；
  拒绝错 MC/错 Loader/缺 jar/普通文件夹。判据：新增 node 单测通过。
- [x] H1 启动：识别通过后按宽坐标 + continuity 打补丁版本 jar（先备份原 jar、可重复调用不重打），
  释放 `farlands-g1-mod` 与当前生成器包，并写 README（含法律声明、启动/选择方法、恢复方法）。
  判据：stub patcher 流程单测验证备份/补丁 jar/模组/生成器/README；真实 patcher 参数由代码审查。
- [x] 独立版本：识别通过（拒绝已带 H1 标记或 farlands-g1 的版本）后就地释放
  `generatorlab-standalone` runtime 模组与生成器包，写独立版 README；判据：单测文件树/README。
- [x] 导出压缩包：保存对话框 + 路径合法性检查（空/根/非法字符/保留名/目录/不存在父目录拒绝，
  临时文件+原子替换），zip 内含 README、生成器包、H1 patcher/mod、standalone runtime；
  判据：单测用合法路径生成 zip 并读回条目；非法路径全部被拒绝。
- [x] 判据：editor `npm test`（8 项通过，含新增用例）、`npm run build`、Electron smoke 通过；
  文档/STATUS 记录证据并提交；不碰既有用户版本/存档。
- [x] 细节：同一 H1 版本可安装多个生成器包；后续生成器复用已打补丁 marker（不二次打补丁），
  README 列出所有已安装 `lab:` 包；独立版本先建生成器目录，已有 runtime 直接复用、无需释放，
  再发布生成器包。判据：扩展 install 测试通过（editor-test9）。
- [x] 细节修正（GL2.16）：已有 runtime 必须先通过 SHA-256 与当前 Lab runtime 一致性检测才复用，
  不一致/多个 runtime 拒绝写生成器包；测试覆盖不兼容 sentinel、多 runtime 与同内容复用
  （editor-test10）。
- [x] 细节修正（GL2.17）：MC 版本只能从版本 JSON 的 `clientVersion`/`inheritsFrom`/`libraries`
  内容读取，不再用目录名或 `versionId` 推断；测试名 26.3 但 JSON 无版本字段时拒绝（editor-test11）。
- [x] 细节修正（GL2.18）：支持 HMCL 合并版本 JSON 的 `patches[game=26.3, fabric=0.19.5]` 字段；
  用户实际 `Project-H1-1` 目录只读校验通过（editor-test12）。
- [x] 细节修正（GL2.19）：H1 安装自动把版本 `mods/` 的 `fabric-api*.jar` 改名为 `.jar.disabled`
  并写入 README 恢复说明；H1/独立版安装成功自动 `shell.openPath` 打开 README 并回传打开失败；
  测试通过（editor-test13）、smoke 通过（editor-smoke13）。
- [x] 细节修正（GL2.20）：H1 创建世界噪声选择显示 package `generator.json` 的 name，而不是
  hash；同名多 hash 追加 8 位 hash 区分；写入配置的值仍为 `lab:id@hash`。判据：`:mod:build`
  通过；GUI 实点未做。
- [x] 细节修正（GL2.21）：独立 Fabric runtime 创建世界时把包复制到世界
  `generatorlab-export/snapshot/`；已有 marker 优先读快照；实测删库包后同世界可重启加载
  （snapshot-runtime-first/second.log）。
- [x] 细节修正（GL2.22）：编辑器版本生成器管理器：列内置五项（不可删）+ 自定义包、删除包、
  添加当前生成器（自动 H1/独立模式）；测试 9 项通过（editor-test14）、smoke 通过，GUI 未实点。

## GL2.24 内测前端体验修复（closed）

- [x] 样式重写：石墨深灰 Blender/Photoshop 式视觉、紧凑面板、低饱和强调、细滚动条、focus 状态；
  各滚动容器隔离 overscroll。
- [x] 节点图视口：空白拖动平移、滚轮以鼠标为中心缩放 0.3–2.6、缩放 HUD/适配视图/重置 100%、
  节点拖动按 zoom 换算、选中连线强调、首次自动适配。
- [x] Java 编辑器：行号 gutter、语法高亮（注释/字符串/annotation/关键字/类型/数字）、
  高亮与行号滚动同步、Tab 四空格、wrap=off。
- 判据：`npm test` 13/13、Electron smoke 通过，截图/JSON 记录 viewport、64%→77% zoom、
  gutter 22 行与 39 个 highlight span。证据见 STATUS GL2.24。

## GL3.01 自定义维度数据包 spike（closed）

- [x] 从 26.3 客户端 jar 读取真实 schema/pack_version（data_major 121），生成最小数据包
  （dimension 文件夹）并在 vanilla runtime rig 服务端加载。
- [x] RCON `execute in glabtest:test_world run forceload add 0 0` 成功并生成
  `world/dimensions/glabtest/test_world/region/*.mca`。
- [x] 追加克隆的自定义 `dimension_type` 与自定义 `noise_settings`（final_density=0.0 probe），
  新维度 forceload 成功、无解析错误；证明 dimension 目录方式在 26.3 仍可用。
- [ ] 下一步：WorldProfile schema + 编辑器页 + 把 GeneratorLabDensity 接入自定义维度 runtime；
  未做，不在此声明。判据/证据见 STATUS GL3.01。

## GL2.23 Codex 剩余审计批量修复（closed：P0/P1；P2/发行 paused）

> 依据 `build/generatorlab/v2/codex-remaining-2026-12-20.md`（HEAD ea7629a 的只读审计）。
> Codex/GPT 批量实现，lead 审 diff + 独立回归；每项都需对应测试或可复现证据。

- [x] **P0 目录边界**：版本 JSON id 必须单一路径段；真实路径/祖先/链接核验（jar、版本根、
  packages、id/hash、README/备份）；manager 所选版本根绑定在主进程，不接受 renderer 任意
  versionDir；删除需要隔离/可恢复策略。判据：新增越界/链接/错误 id 测试拒绝且不写外部。
- [x] **P1 存档安全**：缺 marker/孤立 snapshot、旧世界补建、可恢复删除、快照+marker 重试；
  H1 marker/备份完整性、补丁输出/模组配套校验；standalone 显式选择始终优先、单包/多 hash。
- [x] **P1 安装一致性**：同 hash 损坏包验证、统一库枚举忽略 staging/bak、事务顺序/失败回滚/
  并发互斥、重命名模组检测、有效 gameDir mods、README 指引（Properties、卸载安全、ZIP 路径）。
- [ ] **P2 管理器/标签/ZIP（paused 剩余）**：manager 异步过期、Add 模式显示、内置 id 与自定义包共存、
  长名/同名/失效标签、ZIP 后缀/覆盖/大小预检；发行前缺口写清边界。
- [x] **P1 已验证子项**：H1 marker、备份和配套模组校验，安装失败回滚与进程内串行，
  同 hash 缺文件修复、目录身份冲突过滤、独立版选择优先级、README 配置与 ZIP 布局。
- [x] **P2 已验证子项**：自定义内置同名 id 可隔离，ZIP 扩展名和防覆盖校验。
- [x] **lead 独立验收（本轮已做）**：editor 13/13、core 40/0、mod/standalone 编译、Electron smoke；
  standalone runtime 1.0.6 新世界快照后移走库包并删 `binding.json`，同世界从 snapshot 恢复 binding
  并正常启动（lead-snapshot2-first/second.log）。
- [ ] **未完成 / paused**：真实世界的 H1 旧绑定补建与 marker 写入失败重试、启动器实际 gameDir/隔离
  矩阵、GUI 实点、发行打包、跨进程事务、编辑器与 Java 全量校验一致、删除后 README、H1 长标签/
  失效选择、ZIP 流式写入。上述列出的是边界，不在本轮声称已修完。
- 判据：editor tests 与离线 Java build/test 通过；越界测试保留外部哨兵；真实世界恢复保留原绑定 hash。

## GL3.02 自定义维度 runtime 接入 spike（closed）

- [x] standalone runtime 读取世界内 `generatorlab-export/dimensions.json` 的自定义维度列表，
  `ChunkMap` 的 `RandomState.create` hook 对列出的维度（不只 overworld）用 active GeneratorLab
  `NoiseRouter`；日志记录 dimension id。
- [x] 验证：用 26.3 服务端 + glabtest:test_custom 数据包 + 有生成器包的新世界，RCON 在自定义维度
  forceload，验证日志/router 注入、保存区域与方块非空；与 final_density=0 的未注入结果对比。
- 边界：此步只是 runtime probe（世界文件手工写），不是 WorldProfile 编辑器/安装器；H1 不在此步。

## GL3.03 WorldProfile 自定义维度产品层第一版（closed）

Acceptance before implementation: npm test passes; Electron verifies the World tab, a live JSON edit, and a screenshot. Fresh 26.3 rig baseline uses seed 1729 and chunk (0,0), runtime 1.0.7 and rolling_hills. Expect the new dimension in the router log, a successful forceload, and a populated region file after shutdown. Preserve and restore the rig configuration.

- [x] `editor/src/world.ts`：schema `generatorlab.world/1`；维度 ID、显示名、固定 biome、
  dimension_type 子集（min_y/height/logical_height/ambient_light/has_skylight/has_ceiling）、
  noise_settings 子集（sea_level/default_block/default_fluid/disable_mob_generation）。
  校验标识符/范围（height 16 的倍数，min_y+height 有效，logical_height<=height）；错误拒绝。
- [x] 从选中的 26.3 版本 jar 读取 `dimension_type/overworld.json` 与
  `worldgen/noise_settings/overworld.json` 作为基线克隆，不把完整原版 JSON 硬编码进仓库；
  生成 `pack.mcmeta`（min/max_format 121）、`data/<ns>/dimension/<path>.json`、
  `dimension_type/<path>.json`、`worldgen/noise_settings/<path>.json`。
- [x] 导出世界包 ZIP（data pack + `generatorlab-export/dimensions.json` + README）；安装到存档：
  只接受 `<versionDir>/saves/<world>/level.dat` 布局，安全写 data pack、合并 dimensions.json
  保留现有维度，不覆盖其他 datapack；回滚失败。
- [x] 编辑器新增「④ 世界 World」页：字段表单、WorldProfile JSON 预览、导出/安装按钮与状态；
  说明自定义维度共用该世界当前绑定的 GeneratorLab 生成器（不是每维度独立）。
- [x] 新 Node 单测覆盖 profile 校验/模板应用/文件包/合并写入；Electron smoke 检查 World 页。
  真实 26.3 服务端用生成的 data pack 安装到世界，确认维度可 forceload 且 runtime router 日志
  指向 active GeneratorLab 生成器、区域非空；不改 H1。判据：单测 + 服务端日志 + 截图。
- [x] 版本标识核对：rig 本地 Maven 坐标 1.0.7 是试装坐标，产物 `fabric.mod.json` 按仓库
  `VERSION` 为 `1.1.0`；验收已针对同一构建完成。生成 README/UI 的版本说明已改为
  “含 GL3.02 自定义维度注入的构建（Fabric 元数据版本 1.1.0）”，不要求额外的 1.0.7
  Fabric 元数据工件。
