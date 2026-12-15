继续 `C:\Project-G1.1-moving-origin-int`（HEAD 见 `git log -1`）。不 push、不启动游戏。

## 本轮范围（缩小，但必须真正落地）

只做**干净区域**的切帧：超平坦世界、无方块实体、无 POI、无计划 tick、只有房主一个实体。

### 必须完成

1. **门控扩展**：在现有 `FrameSwitchGate` 上增加三项检查（用反射或 accessor）：
   - 已加载 chunk 内没有任何 block entity；
   - `PoiManager` 没有已加载记录、没有脏列、没有待加载项；
   - 已加载 chunk 的 `LevelChunkTicks` 为空（`pendingTicks` 与 `tickQueue`）。
   任一不满足 → 本 tick 不切，`deferred++`。
2. **迁移（只做这四步）**：
   a. 房主：`position`、`blockPosition`、`chunkPosition`、包围盒、插值历史；
   b. 实体段：`EntitySectionStorage.sections/sectionIds`、`TrackedEntity.lastSectionPos`；
   c. 区块身份：`ChunkMap.updatingChunkMap/visibleChunkMap/pendingUnloads`、`GenerationChunkHolder.pos`、`ChunkAccess.chunkPos`；
   d. 票据：`DistanceManager.playersPerChunk`、`TicketStorage.tickets/deactivatedTickets`。
3. **帧发布**：以上完成且自检通过后，才让 `FrameCoordinates` 的 X/Z 取新 origin，并 `epoch++`（客户端只记录）。
4. **自检**：3 个 chunk + 1 个实体段 + 1 个票据，断言 `新键 + delta == 旧键`。
5. **日志**：`[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C entities=E deferred=D ok=true/false`。

### 明确不做（下一轮再做）

- 方块实体、POI、计划 tick 的**迁移**（本轮用门控保证它们为空）；
- 客户端坐标同步（B3b）；
- Y 偏移、生成算法。

## 约束

- 编译必须通过（我跑 Gradle）。
- 失败必须逆序回滚再抛错。
- 如果某项在 26.3 上确实无法在 mixin 层实现，给出方法名+偏移级证据。

## 交付

改动文件、门控新增检查、四步迁移实现、自检与日志、未完成项。不要提交 git。
