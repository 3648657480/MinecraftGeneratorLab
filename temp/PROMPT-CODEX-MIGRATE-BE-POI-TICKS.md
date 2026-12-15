继续 `C:\Project-G1.1-moving-origin-int`（HEAD `60b061a`）。不 push、不启动游戏。

## 背景

切帧已在“干净区域”实机通过（tag `moving-origin-clean-area-ok`）：无重载、无掉列、坐标正确。
当前 `FrameSwitchGate` 要求“无 block entity、无 POI、无计划 tick”，所以正常地形世界会一直推迟切帧。

## 本轮：迁移这三类状态，放开限制

按 `docs/B3A-IMPLEMENTATION-SPEC.md` §3 的第 5–7 步实现，要求可回滚、可自检。

### 1. 方块实体（BE）

- 迁移 `LevelChunk.blockEntities`（`BlockPos` 键）、`pendingBlockEntities`、`tickersInLevel`；
- 更新每个 `BlockEntity` 的 `worldPosition`（或其等价字段）；
- 处理持久引用（末地折跃门 `exit_portal` 等），列出你发现的全部特殊字段；
- 迁移后断言：抽查 1 个 BE，`新 pos == 旧 pos − delta*16`。

### 2. POI

- 迁移 `PoiManager` 的 `SectionStorage`：section 表、已加载列、脏列、待加载表；
- 脏回调捕获的 section 键按新帧重算；
- region 地址仍按绝对列（已有 `SectionStorageFrameMixin`，确认不要重复迁移）；
- 断言：抽查 1 个 POI 记录位置。

### 3. 计划 tick

- 迁移 `LevelChunkTicks` 的 `pendingTicks`/`tickQueue` 与 `LevelTicks.allContainers`；
- 不允许丢弃调度记录（磁盘无法恢复当前队列）；
- 断言：抽查 1 个 tick 位置。

### 4. 放开闸门

以上迁移完成后，把 `FrameSwitchGate` 里“BE/POI/tick 必须为空”的三项检查删掉（保留“只有房主一个实体”和静止门其余项）。

### 5. 日志

扩展现有日志：

```text
[Frame] switch epoch=N delta=(dx,0,dz) ms=T [maps=.. tickets=.. ent=.. light=.. be=.. poi=.. ticks=..] chunks=C ok=true/false
```

## 约束

- 编译必须通过（我跑 Gradle）。
- 失败必须逆序回滚；BE/POI/tick 的迁移顺序要在报告里写明。
- 若某项在 26.3 上确实不可迁移，给出方法名+偏移证据，并保留对应闸门检查。

## 交付

三类迁移的实现位置与 javap 依据、迁移顺序、自检与日志、仍保留的限制（如果有）。不要提交 git。
