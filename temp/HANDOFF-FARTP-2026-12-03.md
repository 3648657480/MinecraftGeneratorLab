# 交接：远距传送 ≤2 秒（2026-12-03）

> 供外部评审用。仓库：`C:\Project-G1.1-moving-origin-int`（分支 `migration/moving-origin-int`，HEAD `f7cceb0`）。

## 1. 用户需求（硬指标）

- 在任何位置正常游玩；
- `/tp` 到任意远域后，**等待不超过 2 秒**到达目的地；
- 不允许“先卸载整个世界再切帧”这种几十秒的方案。

## 2. 当前架构

- **绝对地址**：`Address(BigInteger x, y, z)`，section 单位；
- **运行时局部帧**：`local = absolute − origin*16`，vanilla 只见有界局部坐标（安全域 ±30,000,000）；
- **常规切帧**（玩家走动触发）：`FrameSwitch.migrate(level, owner, dx, dz, epoch, …)` 在一个事务里迁移所有坐标键容器：ChunkMap 三表、DistanceManager、票据、光照、BE、POI、计划 tick、结构键、实体；**不需要卸载区块**，实测 20–90ms；
- 客户端收到 `FrameChange` 后在渲染帧边界应用（重键缓存、平移实体、平移 render origin）；
- 存档写绝对坐标。

## 3. 当前“远距传送”实现（有问题）

文件：`mod/src/main/java/com/farlands/g1/window/FarTeleport.java`、`EmptyFrameSwitch.java`、`TeleportCommandMixin.java`、`ServerGamePacketListenerImplMixin.java`。

流程：

1. 解析目标绝对坐标，算目的帧 `FrameCoordinates destination`；
2. 若超出当前帧安全域 → 拒绝并登记 `FarTeleport` 请求；
3. 每 tick：
   - `FrameSwitchGate.isQuiet` 通过后，把玩家/实体从 level 摘出，**移除全部票据**；
   - 然后等待 `EmptyFrameSwitch.ready(level)`：要求 `ticketStorage.tickets`、`updatingChunkMap`、`visibleChunkMap`、`pendingUnloads`、`entityMap`、实体段、POI 脏列**全空**；
   - 全空后才 `EmptyFrameSwitch.commit(level, destination)` 发布新帧，再落脚。

## 4. 为什么它做不到 2 秒（诊断）

1. **“全空”条件几乎不可达**：出生点常驻票据 + 区块自然卸载速度，使 `ready` 需要几十秒；实测 20 秒超时（已临时把超时放到 120 秒）。
2. **任何一次自动保存都会打断等待**，用户截图即：
   `Far teleport rejected: level save interrupted the pending teleport`。
3. 即便等到全空，代价也是 O(已加载区块数) 的卸载+保存，和 2 秒目标矛盾。

## 5. 建议方案 A（待评审）

**远距传送直接复用常规切帧事务，不等卸载。**

流程：

1. 目标绝对坐标 → 目的 section 原点 `destinationOrigin`；
2. 用**常规迁移事务**把当前帧从 `origin` 切到 `destinationOrigin`：所有已加载区块、实体、BE、POI、tick、结构、票据、光照按 `delta = destinationOrigin − origin`（可上百万 section）一起重标记；
3. 事务提交后，把玩家放到目标局部坐标（`target − destinationOrigin*16`），发 `FrameChange` 给客户端；
4. 旧位置的区块在新帧里变成“远处区块”，由常规卸载机制自然回收，不需要预先卸载。

预期耗时：与常规切帧同量级（20–90ms）＋客户端应用帧（10–40ms），落在 2 秒内。

**需要评审的点**：

1. `FrameSwitch.migrate` 是否隐含“|delta| 很小”的假设（例如按 delta 平移票据/实体段/结构包围盒时用 int 运算、或 delta 参与 SectionPos 打包）？
2. 巨大 delta 下，`ChunkMap` 的距离索引与 `DistanceManager` 传播队列是否仍正确（现有实现按 delta 平移缓存键）？
3. 玩家传送与切帧的先后：先切帧再改位置，还是先摘出玩家再切帧再放回？摘出会触发 `removePlayerImmediately`，可能引发额外的区块/实体状态变化。
4. 客户端 `FrameChange` 与应用顺序：TP 的 `ClientboundPlayerPositionPacket` 与新帧标记的先后，是否需要保证“先应用帧再应用位置”？
5. 旧位置区块在新帧坐标系下的卸载路径：它们会变成远离玩家的区块，走 vanilla 卸载即可，还是有额外风险（例如仍持有票据）？
6. 与自动保存的交互：保存发生在切帧事务中间是否会破坏一致性（现有事务有回滚，但保存是否在服务端线程同一 tick 内可能插入）？

## 6. 备选方案（供对比）

- **B. 双帧共存**：逻辑帧（存档/协议）与渲染帧分离，传送时只改逻辑帧，渲染帧随后追赶。实现大，但不要求一次性迁移。
- **C. 分段迁移**：把一次大 delta 拆成若干次小 delta（每 tick 一次），玩家在若干 tick 后到达。简单但可能超过 2 秒。
- **D. 目的帧预建**：先在目的地建一个新帧实例，再把玩家迁过去，旧帧延后回收。内存翻倍，但可做到接近瞬时。

## 7. 关键文件与入口

| 文件 | 作用 |
| --- | --- |
| `window/FrameSwitch.java` | 常规切帧事务（`migrate`、`logSwitch`、`updateTrackingCenter`） |
| `window/FrameSwitchGate.java` | 切帧前的静止门（`isQuiet`、`isLightQuiet`） |
| `window/EmptyFrameSwitch.java` | 当前远距传送用的“空帧发布” |
| `window/FarTeleport.java` | 当前远距传送状态机（本文件即被建议替换） |
| `mixin/TeleportCommandMixin.java` | `/tp` 入口，判断是否需要目的帧 |
| `mixin/MovingOriginTickMixin.java` | 每 tick 的窗口/切帧驱动 |

## 8. 已有实测数据（可作为基线）

- 常规切帧：首帧 190–270ms，后续 20–90ms（`poi`/`light`/`ent` 为主）；
- 2^31 处生成：纯插值 5.7 块/秒，跨 2^31 高度差 0～1 格；
- 客户端应用帧：10–40ms；
- 远距传送当前实现：20 秒超时或保存打断，**不可用**。
