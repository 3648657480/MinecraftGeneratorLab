# MinecraftGeneratorLab

**GeneratorLab** 是一个 Minecraft 26.3 世界生成工作室：用模板、节点图或 Java 编写噪声/密度生成器，
先在 H1（宽坐标补丁 fork）里预览和测试，再把同一份生成器包带到普通 Fabric 版本里运行。

它包含四块：

- **编辑器**：Electron 桌面界面；Tune 调参 / Template 模板 / Author 节点图与 Java 源码，XY/XZ 密度预览，
  BigInt 坐标输入，portable 与 exact 两种精度。
- **精确 API**：`generatorlab-api` / `generatorlab-core`；BigInteger/BigDecimal 的坐标、格点和噪声原语，
  以及生成器文档模型、代码生成、编译和 neutral 包。
- **两套运行时**：H1 `farlands-g1` 模组的 `noise=lab:<id>@<hash>` provider，以及原版 26.3 + Fabric
  Loader 0.19.5 使用的 `generatorlab_runtime` / `generatorlab-standalone`。
- **安装件**：版本库、世界快照、H1 就地打补丁、独立 Fabric 运行时安装、ZIP 导出和版本生成器管理器。

> **状态（2026-12-20）**：这是源码级可用原型，不是正式发行安装包。仅目标 **Minecraft Java 26.3 +
> Fabric Loader 0.19.5**；开发和自动验收在 Windows 上完成。H1 本身需要本地打补丁。
> 完整的已验收范围、已知问题和暂停边界见 [docs/STATUS.md](docs/STATUS.md)，设计定稿见
> [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md)。

## 从哪里看起

- 想了解能做什么：本文下面「工作流」和「安装模式」。
- 想看设计： [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md)（v2 定稿）和
  [docs/GENERATORLAB.md](docs/GENERATORLAB.md)（v1 背景）。
- 想看哪些已经实测、哪些还没做： [docs/STATUS.md](docs/STATUS.md) 搜索 `GL2.23`、`GL2.21`、`GL2.20`。
- 想看代码入口： [editor/src/main.ts](editor/src/main.ts)、
  [editor/src/install.ts](editor/src/install.ts)、
  [editor/src/publish.ts](editor/src/publish.ts)、
  [mod/src/main/java/com/farlands/g1/worldgen/generatorlab/GeneratorLibrary.java](mod/src/main/java/com/farlands/g1/worldgen/generatorlab/GeneratorLibrary.java)、
  [generatorlab-standalone/src/main/java/com/generatorlab/standalone/StandaloneGeneratorRuntime.java](generatorlab-standalone/src/main/java/com/generatorlab/standalone/StandaloneGeneratorRuntime.java)。
- 旧 FarLands G1 工具链的说明移到了 [FARLANDS-G1-README.md](FARLANDS-G1-README.md)（中文：
  [FARLANDS-G1-README.zh-CN.md](FARLANDS-G1-README.zh-CN.md)）；H1 的基础使用手册仍在
  [docs/USAGE.md](docs/USAGE.md)。

## 环境要求

- Windows 10/11（当前实测环境）；仓库里也有 Gradle 通用脚本，但其他系统未做验收。
- JDK **25**（Gradle 构建和游戏运行；patcher CLI 自身只要求 Java 21+）。
- Node.js 与 npm（已带 `editor/package-lock.json`，建议 Node 22+）。
- 自备合法拥有的 **Minecraft: Java Edition 26.3** 和 **Fabric Loader 0.19.5**。
  Minecraft 本体、libraries、assets 都不随本仓库分发。
- 编辑器默认调用 PATH 上的 `java`；可用环境变量 `GENERATORLAB_JAVA` 指向某个 Java 可执行文件。

## 从源码启动

首次构建需要 Gradle 能解析 Minecraft/Fabric 依赖（网络或已有缓存）。在仓库根目录：

```powershell
git clone https://github.com/3648657480/MinecraftGeneratorLab.git
cd MinecraftGeneratorLab

.\gradlew.bat --no-daemon :generatorlab-core:installDist :generatorlab-standalone:build :mod:build :patcher-cli:build

cd editor
npm ci
npm test
npm start
```

`npm start` 会先 TypeScript 构建，再启动 Electron 编辑器。编辑器安装/导出时使用
`mod/build/libs/farlands-g1-mod-*.jar`、`generatorlab-standalone/build/libs/generatorlab-standalone-*.jar`、
`patcher-cli/build/libs/patcher-cli-*.jar` 和 `generatorlab-core/build/install/...`；这些目录不存在会明确报错。

自动化检查：

```powershell
cd editor
npm test
```

当前 `npm test` 覆盖版本识别、三种安装/导出模式的本地文件写入、运行时复用/兼容性、管理器、路径越界和 ZIP。
`Electron` 冒烟测试（在仓库根目录）：

```powershell
cd editor
$env:ELECTRON_RUN_AS_NODE = $null
.\node_modules\electron\dist\electron.exe . --smoke
```

## 工作流

1. 启动编辑器，左侧选预设，或切到 **② 模板** 选模板后点 `Exact` / `Portable`。
2. 在顶部的 **名称** 和 **ID** 中给它命名。名称是显示名，可用中文；ID 只允许小写字母、数字、下划线，
   决定包目录、Java 类名和 `lab:<id>@<hash>`。改完再安装/导出；已安装的包不能原地改名，
   要用新 ID/名称重新安装成新包。
3. 在 Tune/Template 调参数，看 XY/XZ 预览；预览用的是与生成相同的编译后采样器，但预览 float 值不等于最终方块。
4. **③ Author** 可改节点图或切到 Java 源码（会在首次切入时提示：源码是未沙箱的可信本地代码）。
5. 点 **安装 / 导出 ZIP…**，选择去向。

两个精度：

- **portable**：使用 double 的经典原语，面向原版 Fabric runtime。
- **exact**：GeneratorLab 自己的精确原语；坐标缩放、格点选择用 BigInteger/BigDecimal，
  不把很大的绝对坐标先转成 double。exact 的语义不保证和原版内建噪声逐位一致。

exact 的性能与语义说明见 [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md) 的 §7.1 和
[docs/STATUS.md](docs/STATUS.md) 的 `GL2.09`–`GL2.11`。其中 3D fBm / island 和 exact 节点图
的 `noise.fbm` / `noise.ridged` 使用 `fbmBinary64V1` / `ridgedBinary64V1`：格点选择仍精确，
格内局部插值使用 binary64；它可能与旧的 DECIMAL128 原语有低位差异，不是逐位等价。

## 安装模式

所有模式都在编辑器里点 **安装 / 导出 ZIP…**，然后在三选一里选择；原生文件对话框会要求选择版本目录或保存位置。

### H1 启动（就地打补丁）

选择一个已有的 **Minecraft 26.3 + Fabric Loader 0.19.5** 版本目录（例如 HMCL 生成的合并 JSON 版本也支持）。
Lab 会先验证版本 JSON 内容（`clientVersion`、`inheritsFrom`、`libraries` 或 HMCL `patches[]`），
不会只看目录名/ID。

- 备份原版本 jar 为 `<jar>.before-generatorlab`；
- 调用本地 `patcher-cli`，开启 wide + continuity，把补丁输出到临时文件并验证后替换版本 jar；
- 把 `farlands-g1-mod-*.jar` 放进版本的 `mods/`；
- 把生成器包写进 `generatorlab/packages/<id>/<hash>/`；
- 写 `GENERATORLAB-H1-INSTALL.json` 和 `GENERATORLAB-H1-README.md`（含法律声明、使用方法、恢复步骤）；
- 安装后自动打开 README；如果同一版本再次安装，已在 marker + jar SHA-256 匹配时跳过打补丁；
- 同一个 H1 版本可以安装多个生成器包；内建 `pre118/post118/mc263/mc263_debug/cwg` 不能删除；
- 若检测到 `fabric-api*.jar`，且不存在其他本地模组，会把它改名为 `*.jar.disabled`；存在其他模组时会拒绝并回滚，
  不擅自禁用可能的依赖。

恢复：关闭游戏，把 `<jar>.before-generatorlab` 还原为版本 jar，删除 `mods/farlands-g1-mod-*.jar`、对应生成器包、
marker 和 README。当前实现只保证编辑器进程内的安装事务/回滚，崩溃后的跨进程恢复仍属于已知边界。

### 独立版本（Fabric）

选择未打 H1 的 26.3 + Fabric 0.19.5 版本。Lab 不修改版本 jar，只释放：

- `generatorlab-standalone-*.jar`（Fabric mod id：`generatorlab_runtime`）到 `mods/`；
- 生成器包到 `generatorlab/packages/<id>/<hash>/`；
- `GENERATORLAB-STANDALONE-README.md`。

如果 `mods/` 中已有一个 `generatorlab-runtime` 类模组，它必须与 Lab 当前附带的 runtime **SHA-256 完全一致**
才会被复用；不一致或多个 runtime 都会拒绝并停止写包。没有 runtime 时才释放当前 runtime。
不要把这个模式装进已打 H1 补丁或已装 `farlands-g1` 的版本。

生成器选择：

- 只有一个包时，新世界自动使用它；
- 有多个包时，在版本的 `config/generatorlab.properties` 写 `generator=<id>`（有多个 hash 时写
  `<id>@<bundleHash>`）；现在显式配置始终优先，即使只有一个包；缺失/歧义会报错。
- 创建世界时会把选中包复制到 `<world>/generatorlab-export/snapshot/`；之后只读世界快照。
  验证过的快照不会被删库包破坏；如果 `binding.json` 丢失而快照还在，重新打开会从快照恢复绑定。

### 导出 ZIP

导出到任意合法的新 `.zip` 路径（拒绝覆盖已有文件、非法文件名、目录目标、不存在父目录等）。
ZIP 内含 `README.md`、neutral 生成器包、`standalone/mods/` runtime、`h1/mods/` farlands-g1 和
`h1/patcher-cli-*.jar`。ZIP 是手工安装/分享用的，不是启动器；其中不含 Minecraft jar。
手工复制生成器包时必须保留 `generatorlab/packages/<id>/<hash>/` 的**两层**目录。

## 版本生成器管理器

编辑器侧栏 **「管理版本生成器…」**：

- 选择版本目录后，列出 H1 内建的五个噪声（不可删除）和该版本的自定义包（名称、id、hash）；
- **删除** 把包移入 `<versionDir>/generatorlab/quarantine/`，不是直接永久删除；需要恢复时把目录移回
  `generatorlab/packages/<id>/<hash>/`。已有世界用的是世界内快照，不依赖这个库目录；
- **添加当前生成器到此版本** 会编译当前 Tune/Template 或 Author 项目并加入版本：已有 H1 marker 时自动走 H1
  （不重打补丁），否则走独立 Fabric 模式。共享 `gameDir` 或无法确认的模式会拒绝并说明原因；
- 删除不会刷新安装时生成的 README 列表，下一次安装会重写它。

## 自定义维度（WorldProfile v1）

编辑器第四页 **「④ 世界 World」** 为独立 Fabric 26.3 世界生成一个自定义维度。第一版支持固定
生物群系和部分维度类型/noise settings 字段；右侧实时显示 `generatorlab.world/1` JSON。

- **安装到存档…**：先退出世界，选择 `<versionDir>/saves/<world>/`（内有 `level.dat`）。编辑器从
  该版本 26.3 客户端 jar 克隆原版 overworld 的 dimension_type/noise_settings，写
  `<world>/datapacks/generatorlab-…/`（`pack.mcmeta` 的 min/max_format 为 121，以及
  `dimension`、`dimension_type`、`worldgen/noise_settings` JSON），把维度 ID 合并进
  `<world>/generatorlab-export/dimensions.json`，并写 `GENERATORLAB-WORLD-README.md`；
  不覆盖已有数据包或其他维度 ID，数据包发布失败会回滚。**导出世界包 ZIP…** 生成同样的数据包、
  dimensions 配置和 README，供手动安装。
- **前提**：该世界已由 `generatorlab_runtime` 独立模式绑定生成器（含 GL3.02 自定义维度注入的
  构建；Fabric 元数据版本 1.1.0）。自定义维度共用世界当前绑定的 GeneratorLab 生成器。
  worldgen 数据需要离开并重新进入世界/重启服务器后才生效，传送到新维度：
  `/execute in <dimensionId> run tp @s ~ ~ ~`。
- **v1 边界**：每维度独立生成器/快照、H1 自定义维度、世界预设方式、多噪声生物群系布局、
  surface/material rules、features、structures 均尚未实现；没有游戏客户端目视验收。

## 地形 Terrain

桌面编辑器的「⑤ 地形 Terrain」页可编辑单文件 Java `TerrainGenerator`，按 seed 和区块坐标
采样 XY、XZ 和俯视方块图，并将地形包构建到 Minecraft 26.3 + Fabric Loader 0.19.5 版本库。
预览会执行 Java 源码，请先确认信任当前源码。

使用含 M2 地形选择功能的 GeneratorLab Runtime 专用服务器时，将页面返回的完整
`terrain=<id>@<hash>` 写入 `config/generatorlab.properties`，然后创建**新世界**。
现有世界不会迁移。

完整的使用说明（Java 地形写法、worldgen 开关、Runtime/H1 选择、安全出生点、恢复与边界）见
[docs/TERRAIN-PACK-GUIDE.md](docs/TERRAIN-PACK-GUIDE.md)。

## 目录与持久化

```text
<versionDir>/
  generatorlab/
    packages/<id>/<bundleHash>/   # neutral 生成器包
    quarantine/                    # 管理器移除的包（可手工还原）
  mods/
    farlands-g1-mod-*.jar          # H1 模式
    generatorlab-standalone-*.jar  # 独立模式（mod id generatorlab_runtime）
  GENERATORLAB-H1-INSTALL.json     # H1 安装记录（哈希/备份/配套）
  GENERATORLAB-H1-README.md
  GENERATORLAB-STANDALONE-README.md

<world>/
  farlands.properties              # noise=lab:<id>@<hash>, exact_terrain=true 等
  generatorlab/<id>/ + bound.json  # H1 世界快照与绑定
  generatorlab-export/
    binding.json
    snapshot/                      # 独立 runtime 世界快照
    dimensions.json                # 使用当前绑定生成器的额外维度 ID（generatorlab.dimensions/1）
  datapacks/generatorlab-…/         # WorldProfile 数据包（dimension / dimension_type / noise_settings）
  GENERATORLAB-WORLD-README.md
```

H1 创建世界时，FarLands 标签页的 noise 会显示生成器名称（来自包的 `generator.json`），
实际写入的是 `lab:<id>@<hash>`；同名多个 hash 时标签后附 8 位 hash。
`exact_terrain=true` 只影响 H1 的 exact 路径；portable 不需要。

## 已验证与已知边界

已通过的本地回归（2026-12-21）：

- editor `npm test`：**18 项通过**（含越界路径/junction、管理器会话、回滚、运行时哈希、marker/备份、改名模组、ZIP、WorldProfile 生成/合并/安装回滚）；
- core 测试：**40 项 / 0 failure**；`:mod:compileJava`、`:generatorlab-standalone:compileJava`、Electron smoke 通过；
- H1 和原版 vanilla 的 exact 轻量测试；真实独立 runtime 1.0.7 快照：新世界生成快照后移走库包并删除
  `binding.json`，同世界重启能从快照恢复绑定；
- 自定义维度：数据包 `generatorlab:worldprofile_accept` 在新鲜 26.3 世界加载、RCON forceload 成功，
  router 日志为 `rolling_hills`，保存后区域文件含已生成区块（`build/generatorlab/v3/worldprofile-server*.log`）。
- Codex 审查的 P0/P1 主体修复已提交，完整的复核结论见
  [docs/STATUS.md](docs/STATUS.md) `GL2.23`。

仍未完成或未实机验证：

- GUI 的系统目录对话框和三模式流程没有自动点击验收；真实启动器各隔离模式的 gameDir / mods / config / saves
  矩阵、H1 旧世界首次补建与 marker 写入失败重试、发行包、跨进程事务、编辑器与 Java 的完整一致性校验、
  删除后 README 更新、H1 超长/同名标签和失效选择、ZIP 流式写入仍是 paused 边界；
- exact 在 H1 极远坐标的强一致证据是**密度层** raw bits；整个区块方块状态还受 H1 的含水层/雕刻/地物等阶段影响，
  不是整区块帧无关（详见 [docs/STATUS.md](docs/STATUS.md)）；
- wide2560 的实际 Y-window、`mc263_debug` 重跑、真实启动器版本目录默认定位等前序 paused 项未变。

`docs/STATUS.md` 引用的大量 `build/generatorlab/v2/*.log` 是本地验收日志，`build/` 被 Git 忽略，不含在此仓库；
可用上面的测试命令重跑或在本地生成它们。状态账本文字是权威范围说明，不要仅凭日志链接是否存在判断。

## 法律与许可

- 本项目与 Mojang Studios / Microsoft 无关联，未获其认可。Minecraft 是其商标。
- 仓库**不包含** Minecraft code、decompiled source、game jar、assets 或 libraries。
  patcher 只读取用户自己提供的合法客户端 jar，在本地改写；打完补丁的客户端只供个人使用，**不得再分发**。
- 使用前请接受 [Minecraft EULA](https://www.minecraft.net/zh-hans/eula)。工具不对存档损坏或账号风险负责。
- 本仓库代码为 MIT（[LICENSE.txt](LICENSE.txt)）；第三方库、Fabric Loader 等按其各自许可。

## English overview

**MinecraftGeneratorLab** is a Minecraft 26.3 world-generation studio: author density generators through
templates, node graphs or Java; preview them with portable or exact precision; test them in the H1
wide-coordinate fork; package the generator and run it on vanilla Fabric with `generatorlab_runtime`.
The repository also includes a version-library manager, install modes for H1 (in-place client patch with
backup) and standalone Fabric worlds, world snapshots, and ZIP export. There is no bundled Minecraft
client/server or launcher/login implementation.

Status is an early source-build alpha. See [docs/STATUS.md](docs/STATUS.md) for the verification ledger and
paused boundaries, and [docs/GENERATORLAB-V2.md](docs/GENERATORLAB-V2.md) for the design. The legacy
FarLands G1 README is kept at [FARLANDS-G1-README.md](FARLANDS-G1-README.md).
