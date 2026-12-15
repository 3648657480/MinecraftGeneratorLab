你在 `C:\Project-G1.1-moving-origin-int`（worktree，分支 `migration/moving-origin-int`，HEAD `ac94ab6`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`（v2）与 `docs/MOVING-ORIGIN-MIGRATION.md`。

## 本轮：B3a —— 服务端切帧（客户端仍保持绝对坐标，会错位；本轮只求“内部自洽 + 有耗时数据”）

触发：`MovingOrigin` 提交后，若三轴 section 原点发生变化，记 `delta = newOrigin − oldOrigin`（通常是 ±1 个单位）。

### 必须完成

1. **键迁移**（核心，先 javap 认清结构再动）：
   - `ChunkMap` 的 `updatingChunkMap`、`visibleChunkMap`、`pendingUnloads`、`ChunkHolder` 的 `pos`；
   - `DistanceManager` / `TicketStorage` 的 `long` 键；
   - 规则：`newKey = oldKey 按 delta 平移`（chunk 单位）。若结构无法安全重建（例如存在按坐标排序的链表），**停下来说明**，不要硬改。
2. **实体与玩家**：同一 level 内所有实体的 `position`、`blockPosition`、`chunkPosition`、包围盒、`TrackedEntity.lastSectionPos` 按 `delta*16`（方块）平移。
3. **清空重建**：光照、POI、计划 tick 第一版直接清空（不要重映射），并记录被清空的数量。
4. **自检**：切帧完成后抽 3 个已加载 chunk，断言 `localToAbsolute(newKey) == oldKey`；失败抛带数值的异常。
5. **耗时日志**：
   ```text
   [Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L ok=true/false
   ```
   计时覆盖 1–4 步；`ok=false` 表示自检失败。

### 不要做

- 不改客户端行为、不改包格式、不改存档；
- 不改生成器/密度栈；
- 不引入新依赖。

## 约束

- 任何“为了编译通过”的静默收窄都必须写注释说明为什么安全。
- 本轮允许游戏行为暂时错位（客户端仍绝对），但**服务端不能崩**；如果切帧后服务端自身崩溃，那算失败，要修到不崩。
- 编译必须通过（我跑 Gradle）。

## 交付

键结构的 javap 证据、迁移方案、改动文件、日志格式、无法迁移的点（如果有）。不要提交 git。
