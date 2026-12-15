你在 `C:\Project-G1.1-moving-origin-int`（worktree，分支 `migration/moving-origin-int`，HEAD `ac94ab6`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`（v2）与 `docs/STATUS.md` 里 B3a 的阻塞记录。

## 已决定的方案（不要再讨论）

你上轮发现的 `ChunkMap.scheduleUnload` 捕获旧键问题，用两条一起解决：

1. **按对象删除**：给 `ChunkMap` 打 mixin，让卸载回调的 `pendingUnloads.remove(oldKey, holder)` 改为按 `holder` 对象删除（例如遍历 values 或用对象集合）。如果你判断实现该 mixin 需要改动多个调用点，先列出所有 `pendingUnloads` 的使用点再动手。
2. **静止兜底**：切帧前检查 `pendingUnloads` 与在途生成/保存任务；非空则本 tick 不切、下 tick 重试，并计数推迟次数。

## B3a 目标（服务端切帧，客户端仍绝对坐标，允许错位但服务端不能崩）

1. 键迁移：`ChunkMap.updatingChunkMap`/`visibleChunkMap`/`pendingUnloads`、`ChunkHolder.pos`（父类 `GenerationChunkHolder.pos` 是 final，用 mixin 或重建实例的方式解决，给出你的选择）、`DistanceManager`/`TicketStorage` 的 long 键。
2. 玩家与实体：`position`、`blockPosition`、`chunkPosition`、包围盒、`TrackedEntity.lastSectionPos` 按 `delta*16` / `delta` 平移。
3. 光照、POI、计划 tick：第一版清空并计数。
4. 自检：切帧后抽 3 个 chunk，断言 `localToAbsolute(newKey)` 与旧帧换算一致；失败抛带数值异常。
5. 耗时日志：
   `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L deferred=K ok=true/false`

## 约束

- 不改客户端、不改包格式、不改存档、不改生成器。
- 任何静默收窄都要注释说明安全性。
- 如果某个键迁移确实不可能（例如 `final` 字段无法安全重建），**停下来说明**，并给出最小替代方案（例如该结构整体重建）。
- 编译必须通过（我跑 Gradle）。

## 交付

每个结构的 migrat ion 做法与 javap 依据、新增 mixin 的注入点、日志格式、无法迁移项。不要提交 git。
