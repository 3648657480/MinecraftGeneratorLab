# 工作流速查（FarLands G1）

> 版本：见仓库根目录 `VERSION`（唯一权威）

## 构建

```powershell
cd C:\Project-G1.1
.\gradlew.bat :patcher-cli:build :mod:build --no-daemon
```

产物：`mod/build/libs/farlands-g1-mod-<版本>.jar`（mod）
+ `patcher-cli/build/libs/patcher-cli-<版本>.jar`（补丁工具）

版本号来自仓库根目录 `VERSION`（唯一权威），并进入 `fabric.mod.json` 与 jar 名。

**铁律**：构建失败（`build: False`）**禁止部署**旧产物。

## 打 fork jar（patcher）

```powershell
$java = "C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot\bin\java.exe"
& $java "-Dfarlands.wide=true" "-Dfarlands.continuity=true" `
  -jar "patcher-cli\build\libs\patcher-cli-<版本>.jar" `
  --in "<你的 26.3 客户端 jar>" `
  --out "<输出 fork jar>"
```

**注意**：fork jar 与 mod 的补丁集必须匹配（identity 补丁 = wide + continuity）。
CLI 默认开启 wide + continuity；epoch 标记补丁已退役。

## 无头测试（服务器 rig）

```powershell
# 删世界跑（干净测试）
tools\server-test.ps1 -Tag "名字" -TestGen "0,0" [-TimeoutMin 20] [-Extra "-Dfarlands.mode=aligned"]

# 保留世界跑
tools\server-test-nodel.ps1 -Tag "名字" -TestGen "0,0"
```

- `-TestGen "cx,cz[,n]"`：生成 chunk（n×n 区域），输出 topY/biome/相邻格高度
- `-Extra "-Dfarlands.xxx=..."`：附加 JVM 覆盖（当前只有 `mode` / `fluid_tick_limit` / `debug` /
  `testgen*` / `testspawn` 有效；旧 epoch 键已退役）
- **种子**：现象实验必须固定并记录 `level-seed`（写在两侧 `server.properties`）；远域"起点坐标"**随种子浮动**，
  不记种子 = 不可复现（见 [EXPERIMENTS.md](../temp/EXPERIMENTS.md) §8.1/§8.2）
- 结果看 `RESULT(tag):` 行；日志在
  `C:\Users\EASON\AppData\Local\Temp\opencode\server-<tag>.log`

**注意**：rig = dedicated（无客户端流程）。客户端特有路径（prepare_spawn/渲染/F3）
rig 覆盖不到——**无头 ≠ 实际**。

### 实验基建（F0/S0）

```powershell
# 确定性生成固定区块集 + WG 指纹（exp-F0-4-M1.log 等）
tools\exp-run.ps1 -Tag F0-x -OutDir <证据目录> -TestGen "0,0;62,62;..." `
  -Rig mod|vanilla [-Delay 300] [-Settle 400] [-BgThreads 1] [-Extra "-Dfarlands.xxx=..."]

# 区块字节对比（粗筛；含种子/出生点校验、合并哈希）
.\gradlew.bat :mod:worldDiff -PworldA=<世界A> -PworldB=<世界B> -Preport=<报告> --no-daemon
```

- `vanilla-rig` 子项目 = 原版参照（无补丁 jar + 仅测量桩）
- 指纹行：`[FarLands-Test] ... wgHash=surf=... floor=... biome=...`（生成期确定性指标）

## 客户端测试

1. 部署 mod jar 到 `D:\Minecraft\.minecraft\versions\26.3-A FarLands\mods\`（示例路径）
2. 启动（配置从世界配置读，无需 JVM 参数；日志应有 `[FarLands-G1] <版本> ...`）
3. 日志：fork 目录 `logs/latest.log`（grep `[FarLands`）
4. 游戏内：F3 显示 XYZ/Block/Chunk + `Render origin`；`/tp` 支持宽坐标，
   `/farlands wide load|read|unload` 为侧车命令。

## 游戏内工具

世界配置见 [CONFIG.md](CONFIG.md)：全局模板 `config/farlands-g1.properties` +
创建世界界面 FarLands 页签 + `<世界>/farlands.properties`。旧 epoch 键出现即
`POLICY VIOLATION`，世界加载中止。解锁模式用 `-Dfarlands.unlock=true`。

## 日志标记

| 标记 | 来源 |
|---|---|
| `[FarLands-G1] <version> no-epoch build (wide identity)` | mod 版本，`<version>` 来自仓库根目录 VERSION（测试第一项必看） |
| `[FarLands-G1] global template loaded: ...` | 全局配置模板初始化 |
| `[FarLands-G1] created world config: ...` / `wrote world config: ...` | 新世界配置落盘 |
| `[FarLands-G1] POLICY VIOLATION: ...` | 配置被拒（旧 epoch 键 / 非法值 / 不可读），世界加载中止 |
| `[FarLands-G1] fluid tick limit hit (N/tick)` | 流体限流命中（`debug>=2`） |
| `[FarLands-Test]` | 无头探针 |
| `[FARSEC-TEST]` | 远段 sidecar 探针（`-Dfarlands.y.window` opt-in） |

## 诊断习惯（教训五条铁律）

1. **先写域账本**：动代码前先写下坐标的域（int / double / 宽身份 key）
2. **先验证代码在跑**：println 必须 `flush()`；构建失败禁部署；测试第一项看版本行
3. **两次理论失败转测量**：二分 / JFR / 打印键值
4. **每轮单变量**
5. **双端共享状态第一轮上日志**（谁设的、什么时候设的）

## 提交与推送

- 每过一个里程碑一个 commit
- **推送由用户控制**（`git config --global http.proxy http://127.0.0.1:17891` 已配置）
- 公共仓库只提交可用态

## 目录速查

```
C:\Project-G1.1\
├─ patcher-core\     字节码补丁（wide / continuity 等；epoch 补丁已移除）
├─ patcher-cli\      补丁 CLI
├─ vanilla-rig\      原版参照（无补丁 jar + 仅测量桩）
├─ mod\              Fabric mod（mixin 分类）
│   ├─ src/main/java/com/farlands/g1/y\   远段 sidecar 存储（opt-in）
│   └─ src/main/resources\
│       ├─ farlands-core.mixins.json      坐标容器/投影
│       ├─ farlands-world.mixins.json     世界/生成/光照
│       ├─ farlands-entity.mixins.json    实体/玩家/交互
│       ├─ farlands-stability.mixins.json 稳定性/性能
│       ├─ farlands-test.mixins.json      无头探针
│       └─ farlands-client.mixins.json    客户端渲染 / F3
├─ tools\
│   ├─ server-test.ps1       无头 rig（删世界）
│   ├─ server-test-nodel.ps1 无头 rig（保留世界）
│   ├─ exp-run.ps1           实验运行（确定性协议 + WG 指纹）
│   ├─ world-diff\           区块字节对比工具
│   └─ chunk-translator\     存档平移工具
└─ docs\
    ├─ USAGE(.en).md         玩家手册（安全红线 R1-R6；R7-R10 见 AGENTS.md）
    ├─ CONFIG(.en).md        配置参考 + 预设组合
    ├─ STATUS.md             唯一台账（全部验收证据与已知限制）
    ├─ GENERATOR-OPTIONS.md  噪声/生成器设计记录
    ├─ PRECISION-SAMPLING.md 精度采样设计记录
    ├─ CWG-*.md               CWG 笔记
    ├─ INSTALL.md（根目录）   一页安装
    ├─ WORKFLOW.md           本文件
    └─ ../temp/              历史记录（当前操作说明不在 temp）
```
