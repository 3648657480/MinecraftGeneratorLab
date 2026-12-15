继续 `C:\Project-G1.1-moving-origin-int`（HEAD `9847fa3`）。不 push、不启动游戏。

## 新崩溃（普通地形，切帧后）

```
IllegalStateException: Requested chunk unavailable during world generation
  WorldGenRegion.getChunk
  StructureManager.fillStartsForStructure(StructureManager.java:75)
  StructureManager.startsForStructure(StructureManager.java:68)
  ChunkGenerator.applyBiomeDecoration(ChunkGenerator.java:358)
  ChunkStatusTasks.generateFeatures(ChunkStatusTasks.java:117)
```

上次修的是 Beardifier 入口（`createNoiseChunk`），这次从 **FEATURES 阶段**进来，说明同一个根因还有第二个入口。

## 根因

结构起点（`StructureStart`/`StructureCheck`）的键是**切帧前**的列键。切帧重键了区块，但结构存储里的键没换；FEATURES 阶段按旧键向 `WorldGenRegion` 请求邻列，落在依赖半径外 → 抛错。

## 本轮任务：在结构存储边界做帧换算（治本）

1. `javap` 核对 `StructureManager` 的实现（`structureStarts`、`structureChecks`、`fillStartsForStructure` 的键来源，以及它们底层是不是 `Long2ObjectMap`）。
2. 建立转换：**存储层永远用绝对列键**；`StructureManager` 的 get/put 入口把当前局部列换算成绝对列，再访问内部表。
3. 覆盖：
   - `startsForStructure` / `fillStartsForStructure` 的查询键；
   - 结构起点的写入（生成完成时的 put）；
   - 结构引用的缓存（若有）。
4. **移除**上一轮针对 Beardifier 的临时回退（`WorldGenRegionRawStructureMixin` 的 EMPTY 回退）——如果边界换算到位，它就不需要了；若你判断仍需保留，说明理由。
5. 断言：切帧后随机取 1 个结构，`绝对键 == 旧帧绝对键`，失败抛异常。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改包格式/存档/切帧事务。
- 近域（未切帧）行为必须逐位不变。
- 若 `StructureManager` 的键不在 mixin 可达范围，给方法名+偏移证据并给替代方案。

## 交付

结构存储的键结构（javap）、换算位置、移除/保留临时回退的决定与理由、断言实现。不要提交 git。
