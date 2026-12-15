你在 `C:\Project-G1.1-moving-origin-int`（worktree）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/STATUS.md` 里 B3a 的记录与 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`。

## 本轮范围（X/Z 适配，Y 不切）

**Y 的 delta 固定为 0**：这一轮只做 X/Z，不碰 `LevelHeightAccessor`、不做 Y 局部高度视图（留给 B4）。

目标：为“运行时局部 chunk 键 + 存档/生成绝对地址”建立**双向适配层**，为下一轮真正切帧做准备。本轮**仍然不切帧**（不改 origin 语义），只把适配层和调用点接好，并可在开关打开时验证换算正确。

### 必须完成

1. **适配 API**（新类 `FrameCoordinates` 或类似）：
   - `absoluteChunkX(int localChunkX)` / `localChunkX(long absoluteChunkX)`，Z 同理；
   - 从当前 `ServerLevel` 的 frame 读取 origin；
   - 越界抛带数值异常。
2. **存档边界**：在 `SerializableChunkData.copyOf`（或 `ChunkMap.save`）处，把 `chunkPos` 从局部换算成绝对再交给 `FarSectionStore`；原版保存路径仍用局部（保持现状）。
3. **生成边界**：在 `ChunkMap.scheduleGenerationTask` / `ChunkGenerator` 入口处，把局部 chunk 换算成绝对地址供生成使用；生成结果仍写回局部 chunk。
   - 若这需要改 `ChunkAccess.chunkPos`（`getPos()` 返回值），**不要硬改字段**；用 mixin 在生成入口把绝对地址作为参数传递，或者在生成任务对象上携带绝对地址。
4. **自检开关**（`-Dfarlands.frame.adapter.check=true`，默认开）：每次换算后做一次往返断言（local→absolute→local 相等），失败抛带数值异常，成功每 1000 次打印一次 `[Frame] adapter ok n=...`。

### 不要做

- 不切帧、不改 `ChunkMap` 的键、不动实体/光照/POI；
- 不改客户端与包格式；
- 不动生成算法（密度栈仍 int）。

## 约束

- 任何换算必须显式（禁止用 `/16`、`>>4` 之类隐式假设）；
- 编译必须通过（我跑 Gradle）；
- 若某处无法在不改 `final` 字段的前提下接上，说明清楚并给出最小替代方案。

## 交付

改动文件、javap 依据（`copyOf`/`scheduleGenerationTask` 的真实签名）、自检日志格式、下一轮切帧需要的剩余改动。不要提交 git。
