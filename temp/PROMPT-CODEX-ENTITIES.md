继续 `C:\Project-G1.1-moving-origin-int`（HEAD `8557f70`）。不 push、不启动游戏。

## 事实

正常地形世界里 `[Frame] switch` 出现了 **0 次**：500 格全程没有切帧。原因是门控仍要求“只有房主一个实体”，正常世界有动物/怪物，直接拒绝。

## 本轮任务

### 1. 迁移全部实体（不只是房主）

对 level 内**所有**实体（含乘客、载具、掉落物、经验球、弹射物、已加载但未 tick 的）：

- `position`、`blockPosition`、`chunkPosition`；
- 包围盒 `bb`；
- 插值历史（`xo/yo/zo`、`xOld/yOld/zOld`、`lerpX/Y/Z` 等）；
- `EntitySectionStorage` 的 section 键与 `sectionIds`；
- `ChunkMap$TrackedEntity.lastSectionPos` 与 `entityMap` 相关索引；
- 乘客/载具链接保持有效（迁移后 `getVehicle()`/`getPassengers()` 关系不变）。

要求：迁移后抽查 2 个实体（1 个房主 + 1 个非房主），断言 `新位置 == 旧位置 − delta*16`。

### 2. 删除“只有房主一个实体”的门控检查

改为：只要实体迁移可实现，就允许切帧。若某类实体确实无法迁移（例如正在跨维度的实体），把该情形加入门控“推迟”，并说明是哪一类。

### 3. 门控推迟原因日志

当本 tick 因门控未切帧时，累计计数；每 100 tick 打印一次：

```text
[Frame] defer reason=<pendingUnloads|unloadQueue|genTasks|writes|other-entity:类型|poi|...> count=N deferredTotal=M
```

## 约束

- 编译必须通过（我跑 Gradle）。
- 失败必须逆序回滚。
- 不改包格式/生成/存档。

## 交付

实体迁移实现位置、无法迁移的实体类型（如果有）、门控改动、日志示例。不要提交 git。
