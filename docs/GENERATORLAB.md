# GeneratorLab 设计定稿（H1）

> 状态：in progress（2026-12-19 立项）。实现事实与验收证据只记在 `docs/STATUS.md`；
> 本轮清单在 `docs/TASK.md`。本文是设计决定，不是完成声明。

## 1. 名称与范围

- **H1** 是独立项目（派生自 FarLands G1.1 1.1.0 内核）；**GeneratorLab** 是 H1 的用户功能名。
- GeneratorLab 让用户用编辑器自己写噪声/密度生成器，并加载到 H1 主世界运行、探索；
  同一生成器可导出为独立 Fabric 模组，在未打补丁的 MC 26.3 + Fabric 上运行。
- **v1 只自定义主世界密度链的 `finalDensity`。** 群系、表层、雕刻、含水层/流体、地物、
  结构沿用现有 mc263 世界生成；正密度不保证最终显示为石头。所有层使用同一个编译后的
  密度采样器。
- v1 只支持 **portable** 语义（纯 Java API，float/double，vanilla 可复现的坐标域）。
  H1 的 BigInteger 滑动帧/`exact_terrain` 目前是内建后端的精确路径，GeneratorLab v1
  不声称支持任意用户生成器的 H1-exact 语义，也不导出它。

## 2. 三层（编号越小越简单）

| 编号 | 名称 | 用户做什么 | 产物 |
| --- | --- | --- | --- |
| 第 1 层 | **调参 Tune** | 打开 GeneratorLab 预设或已保存的生成器实例，只改 schema 暴露的参数并看结果；不能增删结构 | 同一生成器的参数变体 |
| 第 2 层 | **模板 Template** | 选官方模板 → 填参数 → 新建生成器实例 | 一份生成器文档 |
| 第 3 层 | **编写 Author** | 自由编写：节点图，或 Java 源码（只针对兼容层 API） | 一份生成器文档 |

三层共用同一份生成器文档模型、参数 schema、求值器和预览。第 2 层模板是官方预制的
“固定结构 + 参数槽”；第 1 层可调的对象是 GeneratorLab 预设和已保存实例，**不是**给
G1 的五个内建噪声模式硬造参数面板。五个内建后端只作只读参照。

第 1 层种子：密度预览 + 在 H1 世界试运行。第 2 层的实例可以“升层”到第 3 层，升层是
快照，之后与模板脱钩；模板版本更新不影响已有实例。旧模板版本仍必须可加载。

## 3. 编辑器形态

- **Electron + TypeScript 独立桌面编辑器**；v1 先 Windows，代码/配置保持跨平台。
- 编辑器只是 UI；所有语义工作交给纯 Java 的 `generatorlab-core` 子进程
  （JSON-RPC/stdio 或 CLI）。UI 不重新实现噪声求值，避免“编辑器预览 ≠ 游戏结果”。
- 分工：编辑器负责项目管理、节点图画布、参数表单、Java 文本编辑、错误定位、调用核心、
  显示结果和导出；核心负责 schema 校验、规范化/哈希、模板展开、javac 编译、求值、
  切片数据、打包生成器包与独立模组 jar。
- 渲染进程开启 `contextIsolation`、关闭 `nodeIntegration`；Java 生成器代码只在核心
  子进程里编译/运行。
- Java 源码编译在编辑器侧的 Java 核心进程完成；**H1 运行时只加载编译好的生成器包**，
  不要求游戏进程带 `javac`。编辑器可携带精简 JDK 运行时，或明确要求安装 JDK。
- 进入源码编程器/编译运行 Java 生成器时弹出安全提示：源码是以游戏进程权限运行的
  本地可信代码，未沙箱；“仅暴露兼容层 API”只约束可移植接口，不是安全边界。

## 4. Java 兼容层 API（`generatorlab-api`）

- 纯 Java、无 Minecraft 类型。生成器实现 `DensityGenerator`，核心入口：
  `float density(SamplePoint p)`（实现细节以 API 源码为准）。
- `SamplePoint` 从第一天提供绝对 `BigInteger` 坐标、便捷 `double` 值与 seed；
  portable 生成器必须只使用兼容层暴露的数值/噪声原语。
- API 版本（`apiVersion`）锁定语义：数值、坐标域、种子派生、运算顺序、舍入、
  采样/插值约定、确定性、并发调用要求（并行 worldgen 会多线程调用，必须纯函数）。
- 编译：`javac --release 21`，classpath 只有兼容层 API，`-proc:none`，无注解处理。
- 兼容层是契约与可移植性边界，不是安全沙箱。对 portable 导出做源码/常量池静态检查
  （禁反射、IO、网络、线程、时钟/随机、`System` 等），只有通过者才可导出。
  任意 Java 仍可绕过静态检查；弹窗与文档明确风险。
- 手写 Java 在不在这子集内的部分，在节点图里只能作为声明了输入输出的黑盒节点；
  图只生成 Java，不尝试反向解析任意 Java。手改图生成的 Java 后，该文件归手写所有，
  重新编辑图不得静默覆盖。

## 5. 文档与生成器包

- 生成器文档是声明式、版本化的 JSON；`schema` 为 `generatorlab.document/1`。
  顶层至少含 `schema`、`id`、`name`、`apiVersion`、`capability`、`kind` 与实现内容。
  未知字段、非法值、越界值一律拒绝（fail-fast），不静默忽略。
- v1 的 `kind`：
  - `java`：`source.entryClass` + `source.files`（相对路径 → 源码文本）。
  - `graph` / `template`：后续里程碑落地；未支持的类型必须明确拒绝。
- 上限（实现时写入校验器）：id `[a-z][a-z0-9_]{1,31}`；源码文件 ≤32 个、
  单文件 ≤64 KiB、合计 ≤256 KiB；只允许相对 `.java` 路径，拒绝 `..`/绝对路径。
- 文档内容哈希：规范化 JSON 的 SHA-256；编辑器、H1、导出模组与验收都用同一个算法。
- 安装到世界：`<world>/generatorlab/<id>/` 下为冻结的生成器包
  （文档、编译后的 class、manifest 哈希）。H1 只读包，不修改；世界记录绑定
  的生成器 id + 哈希。缺包、哈希不符、非法 → `POLICY VIOLATION` 拒绝加载。
  生成器包更新等于换生成器，v1 要求新世界（避免旧区块接缝与不可复现）。
- 已落地格式（M2）：`generator.json`（规范化文档）+ `manifest.json`
  （`generatorlab.bundle/1`：id/apiVersion/capability/kind/entryClass/documentHash、
  每个 class 的 SHA-256 `classHashes`、`bundleHash`）+ `classes/**.class`。
  `bundleHash = SHA-256("generatorlab.bundle/1\n" + documentHash + "\n" +
  按类名排序的 "name:classSha256" 行)`。世界首次成功加载写
  `<world>/generatorlab/bound.json`（`generatorlab.binding/1`：id、documentHash、bundleHash）。
- H1 世界配置：`noise=generatorlab` + `generatorlab.generator=<id>`（最终键名以实现
  和 CONFIG 为准）；五种内建噪声的设置与行为不变。
  实现：`noise=generatorlab` 固定 mc263 折叠/采样，`exact_terrain=true` 拒绝；
  JVM 覆盖不落盘，世界的持久配置必须写入 farlands.properties（编辑器安装时写）。

## 6. 模板（第 2 层）

- 模板是官方预制的生成器骨架，带 schema 参数表；物化为完整密度生成器，不是裸噪声值。
- 模板含：id、version、名称/分类/说明、参数 schema（double/int/枚举/seed，默认值、
  范围、步长、单位、提示）、能力标记、实现。参数表单从 schema 自动生成。
- 已落地首版 3 个：`heightfield.fbm`、`island.fbm3d`、`mountain.ridged`。
  `terrain.cwg4` **paused**：需要把 vanilla continents/erosion/ridges 与 TerrainProvider
  spline 完整重写到纯 Java core；当前没有与内建 cwg 的逐位对照声明。
- 实例只记录 `templateId@version + 参数值`，展开结果是同一份 `kind: java` 源码或
  `kind: graph` 文档；模板不是第二套引擎。
- 参数校验：schema 类型/范围 + 语义检查；非法即拒。升层到第 3 层后可自由改结构。

## 7. 预览

- 使用与世界生成同一份编译后的采样器；不能另写近似实现。
- 已落地：`generatorlab.preview/1`（160×120 双画布 XY/XZ，鼠标悬停密度读数）；切片步长 1。
- v1 的 `GeneratorLabDensity` **不加插值包装**：生成器在每个绝对方块坐标返回的就是
  该位置的 finalDensity（正=实心，非正=空气/流体由含水层决定）；预览与世界的
  密度值逐点对应。以后若加插值必须作为版本化的语义变更并同步预览。
- v1 预览至少提供：X–Y 竖直剖面（固定 Z）、X–Z 水平切片（固定 Y）、指定坐标的密度
  读数；可输入种子和坐标。
- 密度图明确标注为“密度预览”，不等于最终方块；最终以 H1 世界试运行为准。
- 第 1 层调参、第 2 层实例和第 3 层编写共用预览。

## 8. 导出独立 Fabric 模组

- 产物：自包含单 jar，目标 **Minecraft 26.3 + Fabric Loader 0.19.5+**（未打补丁版本，
  不依赖 H1/G1/Fabric API）。jar 名与 metadata 记录生成器 id、源码哈希、api/runtime
  版本、目标 MC 版本、能力。
- 预编译的 standalone 运行时（兼容层 API + 最小注入适配器 + 世界绑定）+ 生成器
  class + 文档 + 源码快照。运行时按 MC 版本预编译；导出时只编译/打包生成器。
- 只导出 portable。只替换主世界 `finalDensity`；结果应等于 H1 portable 模式同一
  生成器的结果。
- 每实例只装一个 GeneratorLab 导出模组（共用固定 mod id/运行时，第二个安装必须
  明确报错）；与同样替换 `finalDensity` 的模组互斥，文档写清。
- 只影响新世界：世界创建时写生成器标记（id + 哈希）；旧世界默认不碰；带标记世界
  装错哈希拒绝加载；中途移除模组会回原版，区块接缝由 README 说明。
- 单人需装在客户端实例（逻辑服务端）；专服装服务端；无新增注册表/自定义包，
  客户端可不装（实测后再写为承诺）。安装到客户端不影响其他游戏。

## 9. 兼容性与通用性

- 纯生成器只依赖 `generatorlab-api`；每个 MC 版本×加载器一个适配器；导出 jar 锁定
  一个适配器。换 MC 版本/加载器要新适配器通过同一套验收，不声明未测范围。
- 运行时校验：MC/加载器/Java 版本范围、API 与运行时版本、字节码哈希、内置参考向量
  逐位复现、世界标记。不匹配就明确诊断并拒绝加载。
- portable 生成器的跨端黄金验收：种子 1729、新世界区块 (3,−2)、98,304 格方块状态与
  H1 portable 模式同生成器 0 差异；重启读回、单人集成服、专服分别跑。
- 语义约定：运算顺序、舍入、种子派生、采样/插值由兼容层固定；超越函数只走固定实现
  （如 StrictMath/API 包装），不依赖平台 `Math` 差异。未验证的 Java 版本不写入承诺。
- 三个编写层、模板和预设最终都是同一文档模型 → 同一 Java 编译 → 同一采样器；
  portable 约定检查通过才允许导出。这就是“通用性”的边界与保证方式。

## 10. 实现顺序（里程碑）

1. **M0 立项**：本文、`docs/TASK.md`、`docs/STATUS.md` 标 in progress；提交。
2. **M1 generatorlab-core**：文档模型/校验/规范化/哈希、Java 编译与求值、CLI、单测。
3. **M2 H1 世界接入**：`noise=generatorlab`、生成器包、世界绑定、密度适配器；
   专服/无头逐格验收。
4. **M3 Electron 编辑器**：壳 + core RPC/CLI；Tune/Template 页面、参数自动表单、
   密度预览；3～4 个模板（含 CWG 四路）。
5. **M4 Author**：节点图 → Java；Java 源码编辑/安全提示/诊断；升层。
6. **M5 独立模组导出**：standalone runtime、jar 组装、干净 26.3 Fabric 实例验收。
7. **M6 文档同步与最终验收**：CONFIG/USAGE/README、STATUS 证据、最终提交。

## 11. 实现状态（2026-12-19）

- 已落地并按 GL 条目验收：generatorlab-api/core（GL.01–04）、H1 `noise=generatorlab` 接入与
  冻结 bundle/绑定（GL.05–07）、模板运行时与 Electron Tune/Template 编辑器 + 双画布预览
  （GL.08–10、10b）、Author 节点图/Java 源码 + 安全弹窗 + portable lint（GL.11–12）、
  standalone 运行时与自包含导出 + 干净 Loom 运行环境对照（GL.13–15）。
- 与最初设计不同的落地事实：
  - v1 `GeneratorLabDensity` 不加插值：生成器在每个绝对方块位置的值就是 finalDensity。
  - 模板只落地 3 个（`heightfield.fbm`、`island.fbm3d`、`mountain.ridged`）；`terrain.cwg4`
    paused，未与内建 cwg 做逐位对照。
  - 节点图是 `generatorlab.graph/1`（17 种节点），只做图→Java 文档单向物化；没有黑盒
    Java 节点或 Java→图解析。端口连线在检查器里用下拉选择，画布用 SVG 画边。
  - 导出 jar 把 API/core 的 class 摊平到同一个 jar（不是嵌套 jar）：Fabric 开发运行环境
    不加载嵌套 jar；生产/开发都作为自包含单 jar 使用。导出 metadata 为
    `generatorlab.export/1`（`/generatorlab-export.json` + `/generatorlab-export/generator.json`）。
  - 导出世界绑定文件为 `<world>/generatorlab-export/binding.json`；旧世界无 marker 时跳过，
    新世界（未 initialized 且无 region 文件）首次创建 marker。
  - Electron 安装包打包（GL.08b）、错误 MC 版本/重复导出模组独立试次（GL.15b）仍 paused；
    已知边界与重启条件见 `docs/STATUS.md`。
- 证据与命令：`docs/STATUS.md` 的 `GL.*` 段；构建/测试入口
  `gradlew.bat --offline :generatorlab-core:test :mod:build frameCoordinateCheck :generatorlab-standalone:build`、
  `cd editor && npm test`。
