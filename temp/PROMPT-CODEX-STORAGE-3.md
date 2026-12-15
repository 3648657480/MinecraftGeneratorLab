你在 `C:\Project-G1.1-moving-origin-int`（worktree）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/STATUS.md` 的 B3a 记录（含你上一轮发现的读写错位）与 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`。

## 本轮：存档地址边界（切帧的前置）

### 坐标策略（已决定，不要再讨论）

- 运行时 chunk 键：**局部**（小整数）。
- 绝对列：`FrameCoordinates.absoluteChunkX(localX)`。
- **区域安全范围**：`|absoluteChunk| ≤ 2^27`（SectionPos 28 位有符号域）。
  - 范围内：走原版 region 文件（键用**绝对**列）。
  - 范围外：**只写 sidecar**，不写 region（region 文件名表达不了）。
- 这样同时解决“4014 个侧车文件”的问题：近域不再双写。

### 必须完成

1. **读**：`ChunkMap` 的读取入口（`readChunk`/`scheduleChunkLoad` 实际签名以 javap 为准）：
   - 先把局部键换算成绝对列；
   - 若在区域安全范围 → 用绝对列走原版 region 读取；
   - 若在外 → 从 `FarSectionStore` 按绝对键读取并还原成 ChunkAccess；找不到就返回“空/未生成”，不要抛错。
2. **写**：`ChunkMap.save`（或实际写盘入口）：
   - 同上判断范围；
   - 范围内 → 原版 region，键用绝对列；
   - 范围外 → 只写 `FarSectionStore`，**不写 region**。
3. **票据**：`TicketStorage.packTickets` 序列化前把 live 键换成绝对键；`unpack` 反向换算。若 `packTickets` 只在静止点调用，说明并在报告中标注。
4. **删除双写**：移除当前 `SerializableChunkDataFarStoreMixin` 里“所有区块都写侧车”的行为，改成上面的范围策略。
5. **自检**（`-Dfarlands.frame.storage.check=true`，默认开）：
   - 写后立刻按绝对键读回，断言字节一致；
   - 每 100 次打印 `[Frame] storage ok n=100 written=W region=R sidecar=S`。

### 不要做

- 不切帧、不动实体/光照/POI/客户端；
- 不改生成算法与 Y；
- 不改 region 文件格式（只改“用哪个键”）。

## 约束

- 范围判断必须用绝对列，不能用局部列（这是上一轮错位的根因）。
- 编译必须通过（我跑 Gradle）。
- 若某条路径（例如 region 槽计算）无法改成绝对键，停下来说明。

## 交付

读写入口的 javap 证据、范围策略代码位置、日志格式、自检输出格式、无法完成项。不要提交 git。
