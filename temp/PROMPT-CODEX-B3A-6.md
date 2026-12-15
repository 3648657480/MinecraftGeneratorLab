你在 `C:\Project-G1.1-moving-origin-int`（worktree，HEAD `d8c92ef`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/STATUS.md` 的 B3a·06（含你上轮发现的 block entity / POI / 实体存档 / 生成起点问题）。

## 本轮：把 B3a 的迁移补全并接上（路 1：全量重标记）

### 原则

- 切帧必须**同 tick 完成**；任何一项无法迁移 → **整体拒绝切帧**（`deferred++`），不允许半迁移。
- 迁移失败 → 同 tick 回滚到旧状态并抛错（你已经指出崩溃后 `stopServer()` 会写盘，回滚必须先做）。

### 必须迁移的容器（逐项给 javap 依据）

1. `LevelChunk` 的 block entity（键是 `BlockPos`，按 delta*16 平移键与内部记录）——注意 `LevelChunk.getBlockEntity` 用 `BlockPos` 查表。
2. POI（`PoiManager`/`SectionStorage` 的 section 键与脏列）。
3. 实体段存储（`EntitySectionStorage` 的 section 键、`TrackedEntity.lastSectionPos`）。
4. 计划 tick（上一轮计划“清空”，这轮确认清空是安全的：方块 tick 丢一帧可接受，但**不能丢持久数据**）。
5. 生成起点：`buildTerrain`/`MaterialSystem` 从 `ChunkAccess.getPos()` 取局部列，生成时必须换算成绝对列（复用已有的绝对地址适配）。

### 另外

6. **静止门**：按你上轮核对的字段实现（`pendingUnloads`、`unloadQueue`、`pendingGenerationTasks`、`activeChunkWrites`、`worldgenTaskDispatcher.hasWork()`、holder 的 task/futures/refCount/saveSyncFuture），外加“只有房主一个实体”。
7. **自检**：迁移后抽查 3 个 chunk 与 1 个 block entity，断言 `新键 + delta == 旧键`。
8. **日志**：
   `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C be=B poi=P entities=E ticks=X deferred=D ok=true/false`

### 不要做

- 不改客户端/包格式；
- 不动 Y（delta y=0）、不动密度栈；
- 不用“清空 ChunkMap 重载”的降级路径。

## 约束

- 任何“清空”都必须说明丢了什么、能否从磁盘恢复；不能丢持久数据。
- 编译必须通过（我跑 Gradle）。
- 某项确实无法迁移 → 停下报告，不要部分实现。

## 交付

逐项迁移实现与 javap 依据、静止门实现、回滚策略、日志格式、剩余风险。不要提交 git。
