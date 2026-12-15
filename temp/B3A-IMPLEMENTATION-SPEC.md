# B3a 切帧实施规格（一次性版）

> 目的：把前几轮 `javap` 调研的结论固化成**一次可执行**的实施清单，避免下一轮重复调研、浪费额度。
> 分支：`migration/moving-origin-int`；前置提交：`d8c92ef`（存档地址边界）、`48f2c82`（静止门）。

## 0. 已就位

| 组件 | 位置 | 状态 |
| --- | --- | --- |
| 坐标换算 | `window/LocalFrame`、`window/FrameCoordinates` | 已验证（实机 4000 次往返） |
| 存档地址边界 | `mixin/ChunkMapFrameStorageMixin`、`FrameChunkStorage`、`FrameTicketStorage` | 编译通过，未实机 |
| 静止门 | `window/FrameSwitchGate` | 只读检查，已编译 |
| 帧通道 | `net/FrameChangePayload`、`FrameAckPayload` | 实机 21 次收发一致 |
| 原点持久化 | `storage/MovingOriginStorage` | 写入 `farlands-origin.txt` |

## 1. 触发的唯一条件

`MovingOrigin` 提交后，三轴 origin 与上一帧不同 → `delta = new − old`（X/Z，Y 固定 0）。

## 2. 静止门（先跑，失败就推迟）

```
FrameSwitchGate.isQuiet(level, reason) == true
```

内部检查（字段名来自 26.3 字节码审计）：

- `ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 均为空；
- `ChunkMap.activeChunkWrites == 0`；
- `worldgenTaskDispatcher.hasWork() == false`；
- 每个 `ChunkHolder` 的 `task == null`、`futures` 无未完成项、`generationRefCount == 0`、两个保存 future 均完成；
- 实体段中只有房主一个实体（`EntitySectionStorage.sections` 的实体总数 == 1）。

失败：`deferred++`，本 tick 不切；连续 101 次告警一次。

## 3. 迁移顺序（同 tick，失败即回滚）

按以下顺序执行，**每一步先记录旧值**，失败时逆序恢复：

1. **房主**：`position`、`blockPosition`、`chunkPosition`、包围盒、插值历史（`xo/yo/zo`、`xOld/yOld/zOld`）。
2. **实体段**：`EntitySectionStorage.sections`、`sectionIds` 的键；`ChunkMap$TrackedEntity.lastSectionPos`。
3. **区块身份**：`ChunkMap.updatingChunkMap`、`visibleChunkMap`、`pendingUnloads`（均为 `Long2ObjectLinkedOpenHashMap`，按原迭代顺序重建）；`GenerationChunkHolder.pos`、`ChunkAccess.chunkPos`（`final`，`@Shadow @Final @Mutable`）。
4. **票据**：`DistanceManager.playersPerChunk`、距离传播队列、`TicketStorage` 的 active/deactivated 表与强制加载集合。
5. **方块实体**：`LevelChunk.blockEntities`（`BlockPos` 键）、`pendingBlockEntities`、`tickersInLevel`；持久引用（如末地折跃门 `exit_portal`）。
6. **POI**：`PoiManager` 的 `SectionStorage.sections`、已加载列、脏列、待加载表；`PoiRecord.pack` 的位置。
7. **计划 tick**：`LevelChunkTicks.pendingTicks`、`tickQueue` 按新键重建（不可丢）。
8. **光照**：清空并计数（可从区块数据重建）。
9. **缓存**：`ChunkMap` 的距离/类型/保存时间索引。

## 4. 自检（发布新帧之前）

抽查并断言：

- 3 个 chunk：`新局部键 + delta == 旧局部键`；
- 1 个方块实体：`新 BlockPos == 旧 BlockPos − delta*16`；
- 1 个实体段：`新 section + delta == 旧 section`；
- 1 个票据：同上。

任一失败 → 逆序回滚 → 抛 `IllegalStateException`（消息含 epoch、delta、期望/实际值）。

## 5. 日志

```text
[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C be=B poi=P entities=E ticks=X deferred=D ok=true/false
```

计时覆盖 §2–§4。>2ms 记 `SLOW`。

## 6. 不要做

- 不清空 ChunkMap 重载（会破坏 <1ms 预算）；
- 不迁移非玩家实体（有就推迟）；
- 不动 Y、生成算法、客户端、包格式。

## 7. 已知风险

- `pendingUnloads` 的异步回调已用 `ChunkMapPendingUnloadMixin` 修正为按对象删除；
- 生成/保存任务携带绝对地址，回来时按当前帧换算（`FrameCoordinates`）；
- POI 脏列若在迁移时被清空，未落盘变更会丢——所以必须重映射而不是清空。

## 8. 验收

1. 单人、和平、只有房主；固定种子新世界；
2. 沿 X 走 3 段：`[Frame] switch` 出现 3 次，`ok=true`，`ms<2`；
3. 跨段前后放一个方块，确认位置不漂；
4. 正常世界指纹不变；
5. 2^31−1：切帧后 `local` 为小值，`Aquifer` 不再溢出。
