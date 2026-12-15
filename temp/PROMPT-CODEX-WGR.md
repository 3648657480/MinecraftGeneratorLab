继续 `C:\Project-G1.1-moving-origin-int`（HEAD `506359c`）。不 push、不启动游戏。

## 崩溃（普通地形，切帧后第一次生成）

```
java.lang.IllegalStateException: Requested chunk unavailable during world generation
  at WorldGenRegion.getChunk(WorldGenRegion.java:156)
  at LevelReader.getChunk(LevelReader.java:150)
  at StructureManager.fillStartsForStructure(StructureManager.java:75)
  at StructureManager.startsForStructure(StructureManager.java:56)
  at Beardifier.forStructuresInChunk(Beardifier.java:59)
  at NoiseBasedChunkGenerator.createNoiseChunk(NoiseBasedChunkGenerator.java:110)
  at NoiseBasedChunkGenerator.lambda$buildTerrain$0(NoiseBasedChunkGenerator.java:387)
  at FarProjection.withRawOrigin(FarProjection.java:49)
  at FarProjection.generateRaw(FarProjection.java:63)
```

## 诊断方向

`FarProjection.generateRaw` 的 raw 生成路径使用了 `WorldGenRegion`，但结构查询（`StructureManager.fillStartsForStructure`）需要的邻块不在该 region 的范围内。原版 `ChunkStatus` 的 region 半径本应覆盖这些邻居，我们的 raw 路径可能：

- 用了比原版更小的 region；
- 或在切帧后 region 的 center 与请求列不在同一帧；
- 或用错了 `ChunkStatus` 步（例如拿 `FEATURES` 区域做 `STRUCTURE_STARTS` 查询）。

## 本轮任务

1. `javap` 核对 `WorldGenRegion` 的构造/半径计算（`getChunk` 在偏移 156 抛错的条件），以及 `FarProjection.generateRaw` 里 region 的来源。
2. 修复二选一（按证据选）：
   - **让 region 半径覆盖结构查询**（对齐原版同一 `ChunkStatus` 的 region 半径）；
   - **或**在 raw 路径中让结构查询安全跳过：`Beardifier.forStructuresInChunk` 在邻块不可用时返回空 Beardifier（而不是抛错），并确认这不改变原版范围行为。
3. 若选第二种，必须证明：近域（无 raw 路径）逐位不变。
4. 加一条诊断日志（默认关，`-Dfarlands.widegen.diag=true`）：记录 region 的 center、半径、被请求但缺失的列。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改包格式/存档/切帧事务。
- 若两种修法都有副作用，说明取舍并选风险低的那个。

## 交付

根因（region 半径 vs 步进 vs 帧）、修复位置、javap 依据、日志示例。不要提交 git。
