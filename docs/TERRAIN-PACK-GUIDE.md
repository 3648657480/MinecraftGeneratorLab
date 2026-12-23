# Terrain Pack v1 使用指南

Terrain Pack v1 让普通用户用 Java `TerrainGenerator` 写方块级主世界地形，在编辑器里
2D 预览、构建为版本库地形包，并在 Runtime 或 H1 的新世界中替换主世界。它不是新维度，
也不发行 Backrooms 内容；所有示例都是合成测试地形。

## 1. 写一个地形

最小 API：

```java
package generatorlab.testing;
import com.generatorlab.api.terrain.*;

public final class PatternTerrain implements TerrainGenerator {
    @Override
    public void generate(TerrainChunk chunk, TerrainWriter out) {
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                out.setBlock(x, 0, z, "minecraft:gold_block");
    }
}
```

- `TerrainChunk` 提供 chunkX/chunkZ、minY/maxYExclusive、seed 和局部坐标。
- `TerrainWriter.setBlock(localX, y, localZ, "minecraft:...")` 写方块，不写即空气。
- 可选实现：
  ```java
  @Override
  public Optional<SpawnPoint> spawn(TerrainWorld world) {
      return Optional.of(new SpawnPoint(7, 6, 9));
  }
  ```
  出生点只做单点安全校验；失败会保留原版出生点。

## 2. 编辑器「⑤ 地形 Terrain」

1. 在 Terrain 页编辑 terrain ID、名称、入口类、源码；
   可从「源码模板」下拉载入 Pattern / Flat / Void 三个可编辑 starter；Param Flat 还可用
   「模板方块」「模板 Y」生成带 `SURFACE_BLOCK` / `LAYER_Y` 常量的源码，之后可直接编辑；
2. 勾选信任源码，设置 seed / chunk / XY 的 Z / XZ 的 Y 等，点「预览 / 重采样」：
   编辑器实际调用 core `terrain-fill`，显示 X-Y、X-Z、top-down 三张 2D 方块预览；
   同时调用 `terrain-spawn`，在预览 meta 中显示生成器建议的 `Spawn (x,y,z)` 或 `Spawn none`；
   在对应 XY/XZ/top 视图上用红色描边标出该建议点（仅建议点，不是安全校验结果）；
3. 点「构建到版本库…」选择 Minecraft 26.3 + Fabric Loader 版本目录；
   构建结果为：

   ```text
   <versionDir>/generatorlab/terrains/<id>/<hash>/
     terrain.json
     terrain-document.json
     terrain-manifest.json
     classes/
     datapack/
   ```

4. 构建结果可「导出地形包 ZIP…」，其他安装可用「导入地形包 ZIP…」；
   导入成功会回填可编辑源码。也可「保存源码…」「打开源码…」交换 terrain-document JSON；
   「从版本库打开…」选择 26.3 版本目录后会列出已安装地形包，切换下拉即可回填源码。

## 3. worldgen 开关

以下开关都默认 false。构建时勾选或 CLI 同时提供 `--switch` 与 `--confirm`；
缺少确认、确认与启用不匹配、未知开关都会被拒绝：

```text
terrain-pack-build <doc> --datapack <dir> --version <versionDir> \
  --switch features,structures --confirm features,structures
```

- `features`：运行原版 biome feature placement；
- `structures`：运行原版结构 starts/references 与 placement；
- `vanillaDecoration`：兼容旧包，执行时等价于 features + structures；
- `mobs`：允许原版初始生物生成；默认关。Runtime/H1 新 chunk 均实测 off 无实体 / on 4 个；
- `carvers`：当前**不可启用**，没有安全独立 pass。

开关写入 `terrain.json` 的 `switches` 与 `confirmedSwitches`，并参与 terrain hash；
开启开关后是新的包身份。编辑器 Terrain 页有对应 checkbox 和第二道确认框。

## 4. 在 Runtime 选择

Runtime 的 dedicated 新世界用 `config/generatorlab.properties`：

```properties
terrain=<id>@<64-hex full hash>
```

- 只对**新 dedicated 世界**生效（世界目录不存在或为空、无 binding/region 等）；
- 已有世界不会迁移；同时写 `generator=...` 与 `terrain=...` 会被拒绝；
- 新世界会安装 snapshot、binding 和 world-local managed datapack；
- 不再需要手工把包复制到世界；如需预安装，可运行
  `terrain-install-world <packDir> --world <worldDir>`。

当前编辑器构建后会在输出区显示 `terrain=<id>@<hash>` 配置提示。

## 5. 在 H1 选择

H1 有两种选择方式：

1. 创建世界页的 Noise picker 中，地形包显示为 `Terrain <name> @ <hash8>`：
   选中后写入 `terrain=<id>@<hash>`，noise 自动用 `mc263`；
2. 为新的 dedicated 世界提前写 `world/farlands.properties`：

   ```properties
   noise=mc263
   terrain=<id>@<64-hex full hash>
   ```

   H1 启动在 registry 加载前安装 snapshot 并启用 managed datapack；
   已有世界/region/generatorlab 数据不会被改写；同时 `noise=lab:...` 与 terrain
   会被拒绝。

创建世界界面路径和 H1 dedicated 路径均有 headless 测试；真实图形客户端的点击
验收在本机仍受 native 启动崩溃影响，详见 STATUS。

## 6. 世界数据

Runtime 与 H1 使用同一格式：

```text
<world>/generatorlab-export/terrain/binding.json
<world>/generatorlab-export/terrain/snapshot/
<world>/datapacks/generatorlab-terrain-<terrainHash>/
```

受管 datapack 缺失会从 snapshot 重建；损坏会被严格拒绝，显式修复可用：

```text
terrain-repair-world <worldDir>
```

snapshot 是冻结内容，不改写已有世界。安装/修复有 staging、hash/digest 校验和
install 文件锁；失败回滚与恢复证据在 `docs/STATUS.md` 的 GL3.10 段落。

## 7. 当前边界

- 坐标先做普通坐标；H1 非零/移动 frame 会被明确拒绝；
- 仅替换主世界，不新建维度；Nether/End 继续 vanilla；
- 已有世界不迁移；不做旧密度包自动转换；
- `carvers` 开关不可用；`mobs` 实体已在 Runtime/H1 新 chunk 实测；
- H1 图形 integrated client 的点击/进入世界/live reopen 尚未验证；
- 原生 Electron 保存/打开对话框尚未自动化实点；
- 详细验收证据、未完成事项和里程碑状态以 `docs/TASK.md`、`docs/STATUS.md` 为准。
