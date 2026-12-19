# GeneratorLab（H1）实现清单

起点 `aafef72`（G1.1 1.1.0 `main`）；工作分支 `generatorlab`。工作目录 `C:\Project-H1`。
设计定稿：`docs/GENERATORLAB.md`；唯一状态账本：`docs/STATUS.md`。
旧一轮 1.1.0 发布清单（REL.06–12）已在状态账本 closed，此处按 R13 覆盖为本轮清单。

## M0 立项与设计

- [x] GL.00 写 `docs/GENERATORLAB.md` 设计定稿（范围、三层、API、模板、导出、兼容性、里程碑）。
- [x] GL.00 `docs/TASK.md` 本轮清单，每步带判据。
- [x] GL.00 `docs/STATUS.md` 顶部新增 GeneratorLab 段并标 **in progress**。
- 判据：三份文档存在且互相链接；提交后工作树只含本里程碑改动（预存未跟踪项不纳入）。

## M1 generatorlab-core（无头、纯 Java）

- [x] GL.01 建立 `generatorlab-api`（纯 Java、无 Minecraft）与 `generatorlab-core` Gradle 子项目；
      `generatorlab-api` 含 `DensityGenerator`、`SamplePoint`（绝对 BigInteger 坐标 + double + seed）、
      API 版本常量与最小确定性数学/噪声原语。
- [x] GL.02 文档模型 `generatorlab.document/1`（v1 `kind: java`）：严格 JSON 校验、
      源码文件相对路径与大小上限、id 规则、未知字段拒绝、规范化 JSON/SHA-256。
- [x] GL.03 Java 编译与加载：`javac --release 21`、classpath 仅 API、`-proc:none`；编译失败带
      行列诊断；拒绝不实现接口/无无参构造的入口；编译产物可加载并按固定坐标逐位复现。
- [x] GL.04 CLI 与自检：`validate`、`sample`、`compile` 命令；Gradle `:generatorlab-core:check`
      含正向/负向测试（非法 schema/id/路径/超限/编译错误/可复现）。
- 判据：`gradlew --offline :generatorlab-api:build :generatorlab-core:check` 通过；日志写出
  `PASS generatorlab-core-v1` 与测试计数；固定样例两次采样哈希相同；证据留 `build/generatorlab/m1/`。

## M2 H1 世界接入

- [x] GL.05 H1 世界键 `noise=generatorlab` + `generatorlab.generator=<id>`；加载
      `<world>/generatorlab/<id>/` 冻结生成器包并校验文档/类/哈希；缺包、非法、哈希不符 →
      `POLICY VIOLATION` 拒绝世界加载；内置五种噪声不变。
- [x] GL.06 主世界密度接入：在 RandomState 构造处把 `finalDensity` 换成生成器采样器
      （仅 portable，沿用 G1 的 CWG 接入层思路），不改变其他 router 字段。
- [x] GL.07 验收：种子 1729、新世界、专服生成指定区块 FULL；记录生成器哈希、版本行、
      `world-noise-v1`、`save-all flush`；逐格读出与 GeneratorLab 核心同坐标采样结果对比；
      重启读回一致；非法配置/缺包拒绝；内置四模式近域回归 0/98,304。
- 判据：`gradlew --offline :mod:build :patcher-cli:build frameCoordinateCheck` 通过；
  证据 `build/generatorlab/m2/`；至少 1 个 Java 生成器在 H1 世界产出 FULL。

## M3 Electron 编辑器：壳 + Tune/Template

- [x] GL.08 `editor/` Electron + TypeScript 工程；主进程以子进程调用 generatorlab-core
      （CLI/RPC）；`contextIsolation: true`、`nodeIntegration: false`；安全提示由 IPC 白名单隔离。
- [x] GL.09 模板运行时：首版 3 个模板（`heightfield.fbm`、`island.fbm3d`、`mountain.ridged`），
      schema 自动表单、实例化、版本锁定。
      **paused**：`terrain.cwg4` 需要纯 Java core 重写 vanilla continents/erosion/ridges +
      TerrainProvider splines；边界与重启条件见 STATUS（不阻塞 M3/M4）。
- [x] GL.10 Tune/Template 页面 + 密度预览（XY 竖直剖面、XZ 切片、坐标读数），预览与
      世界采样同一编译结果；非法参数拒绝。
- [x] GL.10b 升层到 Author 的快照接口（`btn-promote` → `glab:materialize` → Java 源码快照，手写归属）。
- [ ] GL.08b Electron 安装包打包配置（Windows 优先，随 M5 一起验收）。
- 判据：编辑器能打开模板、改参数、预览并保存文档；`npm test`/`npm run build` 通过；
  截图与调用日志留 `build/generatorlab/m3/`；模板实例化与直接采样逐位一致。

## M4 Author：节点图与 Java 源码

- [x] GL.11 图文档 `generatorlab.graph/1`（节点/边/参数），图编译为 Java；白名单原语与算术；
      图 → Java 文档的单向物化（升层）。
- [ ] GL.11b 手写 Java 作为黑盒节点、任意 Java → 节点图反解析（paused；边界见 STATUS）。
- [x] GL.12 源码编辑器：进入时安全提示（未沙箱、只针对兼容层 API、仅运行可信代码）、
     编译诊断行列、保存/重载；portable 静态检查。
- 判据：同一节点图与发射的 Java 采样逐点一致；手写 Java 生成器可加载运行；
  非法图/源码被拒；警告弹窗在设计位置出现；证据 `build/generatorlab/m4/`。

## M5 独立 Fabric 模组导出

- [x] GL.13 standalone 运行时（MC 26.3 + Fabric Loader 0.19.5+）：加载生成器 class、
      主世界 finalDensity 注入、世界创建写 id+哈希标记、旧世界不碰、第二个导出模组拒绝。
- [x] GL.14 导出器：自包含 jar（metadata、生成器 class/source、预编译 runtime），
      精确 MC 依赖与哈希校验，固定日志行；只允许 portable。
- [x] GL.15 验收：干净 26.3 Fabric 实例（无 H1/G1/Fabric API）新世界种子 1729 区块 (3,−2)
      与 H1 portable 同生成器 0/98,304 差异；重启/专服一致；绑定篡改被拒（错误版本/重复模组见 GL.15b）。
- [ ] GL.15b 错误 MC 版本、重复导出模组的双装试次（paused；依赖 Fabric Loader 的 depends/重复 mod id 标准拒绝，尚未独立试次）。
- 判据：导出 jar 可在干净实例启动并生成 FULL；证据 `build/generatorlab/m5/`。

## M6 文档同步与收尾

- [x] GL.16 同步 `docs/CONFIG.md`、`docs/USAGE.md`、README、CHANGELOG、AGENTS 相关事实；
      写入全部证据与已知限制；`docs/STATUS.md` 各条 closed 或 paused（写明边界与重启条件）。
- 判据：离线全量构建通过；文档链接无断链；`git status` 只含本轮应提交内容；
  最终提交在 `generatorlab` 分支，不推 G1.1 origin。
