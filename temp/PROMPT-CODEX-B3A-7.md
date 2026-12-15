你在 `C:\Project-G1.1-moving-origin-int`（worktree，HEAD `2b67f95`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/STATUS.md` 的 B3a 各节（尤其 06/07）与 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`。

## 本轮：B3a 切帧本体（必须一次做完，或明确报告“不可能”）

背景纠正：当前运行时帧固定零偏移，导致 `local == absolute`，远域仍看到 `2^31` 并触发旧溢出。**本轮必须让帧真正跟随 origin**，这样 `local` 才会变成小值。

### 必须全部完成

1. **帧跟随 origin**：`FrameCoordinates`/`ServerLevel` 的 X/Z 帧取 `MovingOrigin.origin().section()`（Y 固定 0）。
2. **静止门**（你已核对的字段）：`pendingUnloads`、`unloadQueue`、`pendingGenerationTasks`、`activeChunkWrites`、`worldgenTaskDispatcher.hasWork()`、holder 的 `task`/`futures`/`generationRefCount`/保存 future；外加“只有房主一个实体”（从实体段判定）。不满足 → `deferred++`，下 tick 重试。
3. **同 tick 全量重标记**（缺一不可）：
   a. 房主三份位置 + 包围盒 + 插值历史；
   b. `ChunkMap` 三表（`updatingChunkMap`/`visibleChunkMap`/`pendingUnloads`）、`ChunkHolder.pos`、`ChunkAccess.chunkPos`；
   c. `DistanceManager`/`TicketStorage` 玩家索引与两套票据表；
   d. **`LevelChunk` block entity 表**（`BlockPos` 键 + `tickersInLevel` + 持久引用）；
   e. **POI**（`SectionStorage` 的 section 表、已加载列、脏列、待加载表）；
   f. **实体段存储**（`EntitySectionStorage.sections`/`sectionIds`、`TrackedEntity.lastSectionPos`）；
   g. **计划 tick**（`LevelChunkTicks` 的 `pendingTicks`/`tickQueue`，按新键重建；不允许丢掉不可恢复的调度记录）；
   h. 光照：清空重建并计数。
4. **回滚**：迁移前保留旧状态；任一步失败 → 同 tick 恢复旧状态再抛错（你已指出 `stopServer()` 会写盘）。
5. **自检**：抽查 3 个 chunk、1 个 block entity、1 个实体段、1 个票据，断言 `新键 + delta == 旧键`。
6. **日志**：
   `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C be=B poi=P entities=E ticks=X deferred=D ok=true/false`

### 停止条件（只有这几种允许停）

- 某一项在 26.3 上**结构上无法迁移**（例如字段不可达且没有等价重建路径）：停下，说明该项、证据、最小替代方案。
- 需要改客户端/包格式/生成算法才能完成：停下说明。
**不允许**只做一部分就交差。

## 约束

- 编译必须通过（我跑 Gradle）。
- 任何“清空”必须说明丢了什么、能否从磁盘恢复；不能丢持久数据。
- 不做“清空 ChunkMap 重载”的降级。

## 交付

逐项实现与 javap 依据、静止门、回滚策略、日志格式、无法完成项（如果有）。不要提交 git。
