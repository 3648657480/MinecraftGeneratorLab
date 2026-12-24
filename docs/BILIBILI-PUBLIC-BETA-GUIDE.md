# GeneratorLab 自定义地形公测用户指南

> Terrain Pack v1 公测版
>
> 先说结论：这不是一个新维度，也不是可视化方块拼图。你写 Java `TerrainGenerator`，
> 在编辑器里用真实生成结果看三张 2D 切片，然后把地形包装进版本目录，在 H1 或 Runtime
> 的**新世界**里直接替换主世界。

公测有风险：**请一定先备份存档，只用新建的测试世界试。** 现有世界不会自动迁移，
也不要拿重要存档做第一次测试。

---

## 1. 公测前置

- Minecraft Java **26.3**
- Fabric Loader **0.19.5**
- 按下载页说明安装对应版本的 GeneratorLab 编辑器 / H1 或 Runtime 模组

### 下载

- **NAS 主镜像（推荐）**：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.6/GeneratorLab-Terrain-Beta-6-Windows-x64.zip
- GitHub 预发布页（备用）：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.6
- 文件：`GeneratorLab-Terrain-Beta-6-Windows-x64.zip`（约 185 MB）
- SHA-256 以发布页 / 包内 `SHA256SUMS.txt` 为准
- 解压后直接双击 `GeneratorLab.exe`；包内已带 Java 运行时，不需要自己 build。
- **Beta 6** 更新：**安装到原版 Fabric 的独立 Runtime 模式**也在创建世界页面
  新增 **噪声 Noise** 页，选择已安装的 GeneratorLab 生成器生成主世界
  （写入 `config/generatorlab.properties` 的 `generator=<id>@<hash>`）。
  H1 仍有自己的 Noise 页（列内置噪声 + `lab:` 生成器）。

版本不匹配时不要硬塞。地形包会绑定 Minecraft/Fabric 版本目录，换版本请重新构建。

---

## 2. 先认识两个运行端

### H1

面向客户端/整合包的 FarLands H1 模式。

创建新世界时，可以在 FarLands 设置页的 **Noise** 下拉中选：

```text
Terrain <名字> @ <hash前8位>
```

选中后会自动写：

```properties
terrain=<id>@<完整64位hash>
noise=mc263
```

### Runtime

独立专用服务器使用的 GeneratorLab Runtime。

在服务器工作目录的 `config/generatorlab.properties` 中写：

```properties
terrain=<id>@<完整64位hash>
```

然后创建**新的专用服务器世界**。

> 同一个 config 里同时写 `generator=...` 和 `terrain=...` 会报错。
> 已有世界、已有 region/datapack/binding 不会被自动改写。

如果你只是单人测试，建议先用 H1 + 全新世界；喜欢开独立服的再走 Runtime。

---

## 3. 编辑器：写出你的第一块地形

打开 GeneratorLab 编辑器，进入：

```text
⑤ 地形 Terrain
```

### 3.1 先选一个源码模板

「源码模板」下拉里有：

- Pattern：gold / lapis / diamond / oak_log 的合成测试地形
- Flat：一层 stone
- Void：不写任何方块
- Param Flat：填「模板方块」和「模板 Y」，生成带常量的源码

第一次玩建议先选 Pattern 或 Param Flat 熟悉流程。

### 3.2 Java 代码怎么控制方块

核心就是：

```java
out.setBlock(x, y, z, "minecraft:gold_block");
```

- `TerrainChunk` 提供 `chunkX()`、`chunkZ()`、`minY()`、`maxYExclusive()`、`seed()`
- `x/z` 是区块内 0..15，`y` 是世界 Y
- 不写的方块就是空气
- 普通方块和常见 block state 都可以写
- block entity、自定义结构模板、自定义 biome / surface rule 不在这次第一版里

你改的是真正的 Java 源码，不是配置文件里的几个数字。源码可以随时保存、重新打开、
复制给别人或从 ZIP 导入后继续编辑。

> 预览会执行 Java 源码，且与你当前用户权限相同。**只运行你信任的代码。**

---

## 4. 2D 预览与 param template

勾选“我信任当前 Java 源码”，然后设置：

- Seed
- Chunk X / Chunk Z
- XY 的局部 Z
- XZ 的固定 Y
- XY 垂直显示窗口

点 **预览 / 重采样**：

1. 编辑器实际调用 core `terrain-fill`，编译并填充全世界高度（-64..319，98,304 格）；
2. 显示三张真实结果图：
   - X-Y 垂直切片
   - X-Z 水平切片
   - top-down 每列最高非空气方块
3. 鼠标悬停在方块上可看坐标和 block state；
4. 改 seed/chunk 再点一次，观察确定性变化。

Param Flat 的「模板方块」「模板 Y」会生成：

```java
private static final String SURFACE_BLOCK = "minecraft:emerald_block";
private static final int LAYER_Y = 7;
```

之后可以继续把源码改成更复杂的地形。

### 建议出生点

如果你的 Java 源码重写了：

```java
@Override
public Optional<SpawnPoint> spawn(TerrainWorld world) {
    return Optional.of(new SpawnPoint(7, 6, 9));
}
```

预览信息会显示 `Spawn (7,6,9)`，对应视图上会有红色描边 mark。

注意：红框只是**建议点**，不是安全校验结果。真正生成新世界时还会在工作端检查：

- Y 是否在世界范围
- 脚下方块是否足够结实
- 脚部和头部是否是空气

不合格就保留原版出生点，不会把玩家卡进方块。

---

## 5. 构建到版本库

点 **构建到版本库…**，选择你的 Minecraft 26.3 + Fabric Loader 0.19.5 版本目录。

编辑器会生成：

```text
<versionDir>/generatorlab/terrains/<id>/<hash>/
  terrain.json
  terrain-document.json
  terrain-manifest.json
  classes/
  datapack/
```

构建成功后，编辑器会显示类似：

```properties
terrain=<id>@<64-hex full hash>
```

把它复制到 H1 或 Runtime 的配置里即可。注意要用**完整 hash**，不要只复制前 8 位。

### 构建后还能做什么

- **导出地形包 ZIP…**：分享给别人
- **导入地形包 ZIP…**：读入别人分享的源码/包
- **保存源码… / 打开源码…**：交换 `terrain-document.json`
- **从版本库打开…**：选版本目录，再在下拉中切换已安装的地形包
- 导入/从版本库打开成功后会回填源码，可继续编辑再构建

同一个 ID 的不同内容会得到不同 hash；旧 hash 的包不会被覆盖。不要把 hash 当成版本号，
它代表具体内容。

---

## 6. worldgen 开关：默认都关，开之前要确认

编辑器 Terrain 页有对应 checkbox；CLI 也支持：

- `features`：运行原版 biome feature placement
- `structures`：运行原版结构 starts/references/placement
- `mobs`：允许原版初始生物生成
- `vanillaDecoration`：兼容旧包，执行时等价于 features + structures

规则：

- 默认全是 false；
- 要开启必须确认；
- 只勾一个 `features` 时，结构不会生成；
- 只勾一个 `structures` 时，biome features 不会生成；
- 同时开启两者或 legacy `vanillaDecoration` 时才两边都跑；
- `carvers`（洞穴雕刻）当前公测版不提供独立开关。

开启后 vanilla 的 features/structures/mobs 会和你的自定义地形一起工作，方块来源就不再只有
你的生成器。请先在全新测试世界验证，再用于正式地图。

### 6.1 游戏内切换开关（Beta 3+）

进入已激活自定义地形的世界后，在开启作弊/OP 权限（需要权限等级 2）的聊天栏里可用：

```text
/generatorlab terrain status
/generatorlab terrain switch features on confirm
/generatorlab terrain switch structures on confirm
/generatorlab terrain switch mobs on confirm
/generatorlab terrain switch features off
/generatorlab terrain switch features default
```

- `on` 必须带 `confirm` 才会生效（默认开启需要确认）；
- `off` 强制关闭该阶段；
- `default` 删除运行时覆盖，回到地形包 manifest 的默认值；
- `status` 同时显示 manifest 值与 effective 值，`override` 表示当前被游戏内覆盖；
- 覆盖只影响之后新生成的区块，不会重写已生成区块、不会改 pack hash；
- 覆盖保存在 `<world>/generatorlab-export/terrain/runtime-switches.properties`，
  重启世界后保持，`default` 可恢复；
- 游戏内切换只有 `features` / `structures` / `mobs`；`carvers` 仍不可启用。

---

## 7. 选择地形：H1 / Runtime

### H1 创建新世界

新建世界 → FarLands 页 → 「自定义地形 / Terrain」下拉选：

```text
Terrain <名字> @ <hash8>
```

选择后 Noise 会自动用 `mc263`。创建世界页面还新增了独立的 **Terrain 地形** 页：

- **原版地物 (features)**、**原版结构 (structures)**、**初始生物 (mobs)** 各有一个选择器；
- 每个可选 `默认（跟随包）` / `开` / `关`；
- 默认跟随地形包 manifest；开/关只覆盖这个新世界；
- 选择结果写入新世界的 `generatorlab-export/terrain/runtime-switches.properties`，
  不改地形包 hash，也不需要重建 ZIP；
- `carvers` 仍然没有开关。

### 主世界噪声选择：创建世界页的独立「噪声 Noise」页

创建世界时打开 **噪声 Noise** 页，下拉可选：

- 内置噪声：`pre118` / `post118` / `mc263` / `mc263_debug` / `cwg`；
- 已安装的 GeneratorLab 生成器：`lab:<id>@<hash>`，显示生成器名称；
- 选 GeneratorLab 生成器会写入 `noise=lab:<id>@<hash>` 并清空 `terrain`；
- 选 Terrain 包时噪声固定自动为 `mc263`；
- 选中后只影响这个新世界的主世界生成；已有世界不迁移。

### 安装到原版 Fabric（独立 Runtime 模式）

用编辑器把独立 Runtime 安装到未打 H1 补丁的 Minecraft 26.3 + Fabric 0.19.5
版本后，创建世界页面也会有一个独立的 **噪声 Noise** 页：

- 列出 `<versionDir>/generatorlab/packages/<id>/<hash>/` 下已安装的 GeneratorLab 生成器；
- 选择后写 `config/generatorlab.properties` 的 `generator=<id>@<hash>`；
- `自动（按配置 / 唯一包）` 会删除 `generator=`，回到唯一包自动或按配置；
- 选择生成器会清空 `terrain=`（两种模式不会同时写）；
- 只影响之后新建的世界；已有世界用自己的 binding/snapshot，不改写；
- 原版 Fabric 模式没有 H1 的 pre118/post118/mc263/cwg 内置噪声选择，只列 GeneratorLab 生成器；
  要选这些内置噪声请用 H1 版本。

如果界面中没有出现这个选项，或选择后没有生效，先改用：

在新世界目录的 `farlands.properties` 中写：

```properties
noise=mc263
terrain=<id>@<完整64位hash>
```

然后启动 H1。注意：

- 只能用于**新建世界**，已有 world data/region/generatorlab 不会安装；
- 同时写 `noise=lab:...` 和 `terrain=...` 会被拒绝；
- 新世界会在启动时生成 snapshot/binding 并启用 managed datapack。

### Runtime 独立服

在 `config/generatorlab.properties` 写：

```properties
terrain=<id>@<完整64位hash>
```

创建新世界/新专用服务器世界。

再次提醒：

- 只对于新世界生效；
- 同时写 `generator=...` 与 `terrain=...` 会被拒绝；
- 以前生成的旧世界不会自动迁移。

---

## 8. 世界数据与恢复

Runtime 和 H1 都会生成：

```text
<world>/generatorlab-export/terrain/binding.json
<world>/generatorlab-export/terrain/snapshot/
<world>/datapacks/generatorlab-terrain-<terrainHash>/
```

受管的 datapack 如果丢失，会从 snapshot 重建。

如果它被改坏，程序不会静默相信损坏内容；显式修复可用：

```text
terrain-repair-world <worldDir>
```

公测版仍然建议：在改包/升级前复制一份世界目录。

---

## 9. 公测版已知限制（请先看完再反馈）

- 仅支持 Minecraft **26.3 + Fabric Loader 0.19.5**；
- 只替换**主世界**，不新建维度；Nether / End 保持原版；
- 坐标先只支持普通坐标/零 frame；H1 的非零、移动 frame 会明确拒绝；
- 旧世界**不迁移**；旧密度包不会自动转换为地形包；
- 一个世界只支持一个地形包；
- `carvers` 独立开关未提供；
- 目前只支持方块/常见 block state，不含 block entity 编辑器、自定义结构模板、自定义 biome/
  surface rule；
- H1 创建世界界面的地形选择和部分图形交互是本次公测要重点验证的路径；
  如果 UI 路径异常，请先走上面 `farlands.properties` 或 Runtime 配置路径，并带日志反馈；
- 公测版不内置、不发行 Backrooms 内容；示例和测试都是合成地形（gold/lapis/diamond 等）。

---

## 10. 出问题怎么反馈

请附上：

1. Minecraft 版本、Fabric Loader 版本、GeneratorLab 版本/包名；
2. Windows/Linux/macOS；
3. 用的是 **H1 还是 Runtime**；
4. 新世界还是旧世界（旧世界直接说不支持迁移）；
5. 地形包 `id@hash`、这次使用的 seed/chunk；
6. 你预期看到什么、实际看到什么；
7. 截图 + 最新日志；有失败时附 `binding.json` 或 `terrain.json` 的 hash（不要上传整份个人存档）。

例如：

```text
H1 / Windows / MC 26.3 / Loader 0.19.5
新世界，seed 1729，chunk 0,0
选 Terrain param_flat_terrain @ xxxxxxxx
预期 y=0 stone，实际预览/进世界后是空气
日志：...
```

---

## 11. 快速流程卡（可以放视频简介/置顶评论）

```text
GeneratorLab 自定义地形公测

1. 准备 MC 26.3 + Fabric 0.19.5
2. 编辑器 → ⑤ 地形 Terrain
3. 选模板（Pattern / Flat / Void / Param Flat），改 Java 源码
4. 勾选信任 → 预览/重采样（XY/XZ/俯视）
5. 构建到版本库… → 记下 terrain=<id>@<完整hash>
6. H1：新建世界 → FarLands → Noise 选 Terrain <name> @ <hash8>
   Runtime：config/generatorlab.properties 写 terrain=<id>@<hash>
7. 只试新世界，先备份，不要拿正式存档试
8. BUG 反馈请带：版本、H1/Runtime、新/旧世界、id@hash、seed/chunk、日志、截图

完整文档：docs/TERRAIN-PACK-GUIDE.md
项目：https://github.com/3648657480/MinecraftGeneratorLab
```

---

## 12. 公测欢迎反馈什么

- 编辑器三张 2D 预览是否符合你的预期；
- 构建→ZIP→导入→继续编辑是否顺畅；
- H1 创建世界页的地形选择能不能正常出现并进入世界；
- Runtime 新世界配置是否生效；
- 有没有崩、卡、方块明显错位、旧密度路径被影响；
- 你最想要哪些参数模板 / 展示方式 / 地形能力。

欢迎把可复现的测试世界配置和截图发出来，这比“看起来不对”有用得多。
