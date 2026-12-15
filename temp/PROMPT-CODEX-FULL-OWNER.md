你现在对 `C:\Project-G1.1-moving-origin-int`（worktree，分支 `migration/moving-origin-int`，HEAD `9847fa3`）**拥有完全操作权**：可以读写仓库、运行 Gradle、创建 git 提交、把构建产物安装到游戏目录。不要 push 远端。

## 目标：一次性完成“结构键帧换算”，让普通地形跨段不再崩

### 已知崩溃（普通地形，切帧后）

```
IllegalStateException: Requested chunk unavailable during world generation
  WorldGenRegion.getChunk
  StructureManager.fillStartsForStructure(StructureManager.java:75)
  StructureManager.startsForStructure(StructureManager.java:68)
  ChunkGenerator.applyBiomeDecoration(ChunkGenerator.java:358)
  ChunkStatusTasks.generateFeatures(ChunkStatusTasks.java:117)
```

同一根因此前也从 `Beardifier.forStructuresInChunk` 入口崩过（已被临时回退挡住）。根因：**结构起点按切帧前的列键存储**，切帧重键区块后没有同步，FEATURES 阶段用旧键向 `WorldGenRegion` 请求邻列，超出依赖半径。

### 必须完成的实现

1. **结构存储键换算（治本）**：`StructureManager` 的内部表（`structureStarts`、`structureChecks`、以及 `startsForStructure`/`fillStartsForStructure` 的查询）统一以**绝对列**为键：
   - 写入时：局部列 → 绝对列；
   - 查询时：局部列 → 绝对列；
   - 遍历结构引用时按当前帧换算回局部列再去 `WorldGenRegion` 取列。
2. **移除临时回退**：`WorldGenRegionRawStructureMixin` 的 EMPTY 回退如果不再需要就删掉；若保留，写清理由。
3. **自检**：切帧后抽查 1 个结构，断言其绝对列不变。
4. **验证**（你必须自己跑）：
   - `.\gradlew.bat :mod:build` 必须成功；
   - 若你能在不启动游戏的前提下做离线验证（例如用反射/夹具），做掉并记录；
   - 安装：把 `mod/build/libs/farlands-g1-mod-1.0.3.jar` 复制到 `D:\Minecraft\.minecraft\versions\26.3-A FarLands\mods\farlands-g1-mod-1.0.3.jar`（覆盖），并确认文件时间更新。
5. **提交**：用清晰的中文提交信息提交到当前分支，包含“改了什么、根因、验证结果”。不要 push。

### 约束

- 近域（未切帧）行为必须逐位不变。
- 不改包格式、存档格式、切帧事务顺序。
- 若某处确实无法在 mixin 层实现，必须给出方法名 + 字节码偏移级证据，并给出替代方案。

### 交付

最终回答里给出：改动文件清单、根因结论、Gradle 构建输出摘要、提交哈希、安装确认、仍存在的风险。
