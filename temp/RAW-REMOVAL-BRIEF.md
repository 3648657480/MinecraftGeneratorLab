# 推翻 raw 采样：设计讨论稿

> 目标：用“原点无关的插值”取代 `generateRaw` 的逐点采样，使远域生成回到原版速度，并为 2^31 常驻做准备。

## 1. 总体架构（已确定，不改）

- **绝对地址**：`Address(BigInteger x, y, z)`，section 单位，无位宽上限。
- **运行时局部帧**：`local = absolute − origin*16`，vanilla 永远只看到有界局部坐标。
- **兼容层**：切帧时迁移所有以坐标为键的容器（已实现：ChunkMap 三表、DistanceManager、票据、BE、POI、计划 tick、光照、结构起点、实体）。
- **存档**：持久化一律写绝对坐标；零帧走原版路径（已实现）。
- 2048/2560 宽键方案**已放弃**。

## 2. raw 路径是什么、为什么存在

`FarProjection.generateRaw`：远域区块**逐方块**采样 `finalDensity`，绕过 `NoiseChunk` 的插值缓存。

原因：插值缓存的下标由**会回绕的 int 绝对坐标**计算，跨过 2^31 后缓存键出错（实测误差 ~0.45，地形被写高）。raw 用绝对 long 坐标直接求值，值正确但慢。

代价（算术）：
- 原版插值：每 section `4×8×4 = 128` 个采样点；
- raw：每 section `16×16×16 = 4096` 个点；
- **≈32 倍**。这是结构性的，优化 raw 最多压到 20 倍。

已在实机确认：切过帧后 `identityFrame` 恒 false 导致**所有区块**误走 raw，是“160 格外生成占满、剧烈掉帧”的主因（该误判已修，但远域仍需 raw）。

## 3. 要替换成什么

**原点无关插值（origin-aware interpolation）**：

- 插值缓存下标改用**区块内局部格点**（例如 `x & 3`, `y & 7`, `z & 3`，具体步长以实际字节码为准），与原点无关；
- 噪声叶子通过 `WideSamplerBridge` 接收**绝对 long 坐标**（raw 路径已经在用同一桥）；
- 由此：任意原点下插值仍然 128 点/section，速度与原版一致，值也正确。

## 4. 已知组件（可直接复用）

| 组件 | 作用 |
| --- | --- |
| `FarProjection` | 线程内发布 `RawOrigin(localBlockX, localBlockZ, blockX, blockZ)`，提供 `x(local)/z(local)` |
| `WideSamplerBridge` | 让噪声叶子在求值时取到绝对 long 坐标（26.3 fork jar 中的补丁桥） |
| `SurfaceWide` / `AquiferWide*` | 表层规则与 Aquifer 的绝对坐标上下文（已工作） |
| `NoiseChunkWideMixin` | 目前只在 raw 时关闭 `enableCaches()` |

## 5. 需要回答的问题

1. 26.3 的 `NoiseChunk` 插值缓存具体结构是什么（字段、键的构造、`InterpolatedFunction` 的读写路径）？哪些地方用了绝对 int 坐标？
2. 把这些键改成“局部格点索引 + 当前 chunk 的绝对原点”是否足够？还是必须改 `SamplerContext` 的坐标语义？
3. 近域逐位一致的保证点在哪（同一 chunk、同一原点时，插值顺序与缓存命中必须完全相同）？
4. 远域时，哪些密度叶子必须拿绝对 long（噪声、shift、地表预采样、随机位置工厂），哪些可以继续用局部 int？
5. 实施顺序与验收：
   - 先让**近域**在开启新路径时与旧路径逐位一致（哈希对比）；
   - 再让**远域**（2^31 附近）与 raw 逐点结果一致（允许极小浮点差，需给判据）；
   - 最后测生成耗时，目标 ≤ 原版 1.5 倍。

## 6. 约束

- 不改生成算法语义，不改包/存档格式；
- 近域必须逐位不变；
- 一次性完成，不要保留“raw 默认开启”的中间态（raw 可留作对照开关，默认关）。
