你在 `C:\Project-G1.1-moving-origin-int`（worktree，HEAD `d8c92ef`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/STATUS.md`（B3a·05）与 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`。

## 前置已完成

- 存档地址边界：读/写都按**绝对列**选后端（|x|,|z| ≤ 2^27 → region，否则只写/读 NBT 侧车）。
- 票据编解码已按绝对列处理。
- 坐标适配 `FrameCoordinates` 与自检已通过实机 4000 次换算。

## 本轮：切帧本体（X/Z，Y 固定 0）

### 验收场景（写进注释）

单人、和平、只有房主一个实体。存在其它实体 → 推迟切帧并计数。

### 必须完成

1. **运行时帧跟随 origin**：去掉固定零偏移，X/Z 取 `MovingOrigin.origin().section()`。
2. **静止门**（全部满足才切）：
   - `ChunkMap.pendingUnloads` 与 `unloadQueue` 为空；
   - 无在途生成/保存（用上轮审计的字段：`activeChunkWrites`、`worldgenTaskDispatcher.hasWork()`、holder 的 task/future/refCount）；
   - `level.getAllEntities()` 中只有房主；
   - 不满足 → `deferred++`，下 tick 重试，第 101 次连续推迟告警一次。
3. **同 tick 迁移**（顺序固定，全部在一个方法内，禁止跨 tick）：
   a. 房主三份位置 + 包围盒 + 插值历史；
   b. `ChunkMap` 三表与 `ChunkHolder.pos`、`ChunkAccess.chunkPos`（`@Shadow @Final @Mutable`）；
   c. `DistanceManager`/`TicketStorage` 的玩家索引与两套票据表；
   d. 光照、POI、计划 tick 清空并计数。
4. **自检**：抽 3 个 chunk 断言 `新局部键 + delta == 旧局部键`，失败抛带 epoch/delta/新旧键的异常。
5. **日志**：
   `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`

### 不要做

- 不迁移非玩家实体（有就推迟）；
- 不改客户端/包格式；
- 不动 Y、不动生成算法；
- 不用“清空整个 ChunkMap”绕过键迁移。

## 约束

- 迁移必须同 tick 完成；中途失败要回滚到切帧前状态（或直接抛错并停服，但必须说明选择）。
- 编译必须通过（我跑 Gradle）。
- 无法安全实现的地方停下说明。

## 交付

迁移实现与 javap 依据、静止门字段、日志格式、失败回滚策略、下一轮客户端 B3b 建议。不要提交 git。
