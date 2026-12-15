你在 `C:\Project-G1.1-moving-origin-int`（worktree）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`、`docs/STATUS.md` 的 B3a 记录，以及 `FrameCoordinates`、`MovingOriginTickMixin`、`ChunkMapPendingUnloadMixin`。

## 本轮：真正切帧（X/Z），范围压到最小可验场景

### 允许的验收场景（写进代码注释）

单人、和平、**世界中只有房主一个实体**。若该 level 存在任何非玩家实体，**本轮直接推迟切帧并计数**（不迁移实体）。

### 必须完成

1. **运行时帧跟随 origin**：去掉“固定零偏移”，`ServerLevel` 的 frame 取 `MovingOrigin.origin().section()` 的 X/Z（Y 仍固定 0）。
2. **静止门**（先检查再切）：
   - `ChunkMap` 的 `pendingUnloads` 为空；
   - 视距内没有在途生成/保存任务（用你能核实的字段或计数）；
   - 不存在非玩家实体；
   - 任一不满足 → 本 tick 不切，`deferred++`，下 tick 重试；连续推迟超过 100 tick 打一次警告。
3. **同 tick 迁移**（顺序固定）：
   a. 玩家位置（`position`、`blockPosition`、`chunkPosition`）按 `delta*16` / `delta` 平移；
   b. `ChunkMap.updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 与 `ChunkHolder.pos` 按 delta 重建；
   c. `DistanceManager`/`TicketStorage` 的 player 索引与 active/deactivated 票据键；
   d. 光照、POI、计划 tick：清空并计数。
4. **自检**：抽 3 个 chunk，断言 `局部键 + delta == 旧键`；失败抛带数值异常。
5. **日志**：
   `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`
   计时覆盖 2–4 步。

### 不要做

- 不迁移非玩家实体（有就推迟）；
- 不改客户端、包格式、存档读回；
- 不改生成算法；
- 不动 Y。

## 约束

- 切帧必须在一个 tick 内同步完成；不允许跨 tick 的半迁移状态。
- 任何 `final` 字段的修改用 `@Shadow @Final @Mutable` 或等价手段，并在报告里说明。
- 编译必须通过（我跑 Gradle）。
- 如果某项迁移无法安全实现，停下来说明，不要用“清空整个 ChunkMap”绕过去。

## 交付

迁移步骤与 javap 依据、静止门的判定字段、日志格式、无法实现项、下一轮（客户端 B3b）建议。不要提交 git。
