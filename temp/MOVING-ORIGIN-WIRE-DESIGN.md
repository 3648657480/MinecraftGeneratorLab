# 滑动原点 · 局部线协议设计（方案 B）

> 状态：设计稿 v2（按 2026-12-01 反馈修订）。基线 `migration/moving-origin-int`。
> 适用范围：单人（集成服务端 + 本地客户端）。多人不在本文范围。

## 0. v2 修订摘要

1. **切换是增量 delta，不是重建**：绝大多数切换只移动 1 个 section，代价是 O(已加载 chunk + 实体)，预算 **< 1 ms/tick**，实测为准。
2. **不再"冻结输入"**：切换在 tick 边界内同步完成，玩家当 tick 的移动包按新帧解释。
3. **同步失败直接抛错**：不做增量修补，也不做全量重同步；错误信息必须带 epoch/origin/玩家位置。
4. **三轴滑动**：origin 含 Y，X/Y/Z 都做，为 CWG 打基础；Y 的局部域目前是 320，CWG 后扩展到段窗口。

## 1. 一句话

整个世界在**局部坐标系**里运行；绝对地址只出现在三处：存档键、生成输入、帧切换时刻。网络也传局部坐标，两端共享同一帧并按 epoch 切换。

## 2. 坐标模型

| 概念 | 定义 |
| --- | --- |
| 绝对地址（permanent） | `BigInteger` 的 section 坐标（X/Y/Z 各自一个） |
| 帧（frame） | `origin`：绝对 section 三元组；`localBlock = absoluteBlock − origin*16` |
| 帧序号（epoch） | 单调递增 `long`；origin 每变一次 +1 |
| 局部坐标 | 方块 `int`、chunk `int`、section `int`，恒在原点附近 |
| Y | 与 X/Z 同等对待；当前高度域 320，CWG 后由窗口决定 |

不变量：

- 同一物理方块，两端任何时候都用同一个 `(epoch, local)`；
- epoch 不同的坐标不可比较，必须丢弃或按 §9 抛错；
- 绝对地址只允许出现在 `LocalFrame`、存档层、生成层。

## 3. 切换：增量 delta，tick 内完成

玩家跨过 section 边界时：

```
delta = newOrigin − oldOrigin        // 通常是 (±1,0,0) 或 (0,0,±1)
epoch += 1
所有局部坐标执行 localNew = localOld − delta*16（方块）/ − delta（chunk、section）
```

**代价分析**（这就是"会不会卡死"的答案）：

| 状态 | 数量级 | 操作 | 预算 |
| --- | --- | --- | --- |
| ChunkMap 键 | 视距内约 400–1000 | 改 key（`long`） | 微秒级 |
| 已加载实体 | 几十–几百 | 位置字段 + 包围盒 + 插值历史 | 微秒级 |
| 玩家三份位置 | 1 | 直接改 | 纳秒级 |
| 光照/POI/计划 tick | 视距内 | **第一版清空重建**，不重映射 | 毫秒级，仅切帧时 |
| 渲染缓存（客户端） | 可见 section | 清空并重建 | 数十毫秒，仅切帧时 |

所以：

- **服务端**：每次切换 < 1 ms，tick 内同步完成；
- **客户端**：切帧会掉 1–2 帧，但不需要"冻结输入"，也不持久重建整个世界；
- 连续移动时每跨一个 section 切一次，20 次/秒的上限远达不到（走路 4.3 格/秒 ≈ 每 3.7 秒跨一段）。

**性能红线**：切换耗时写入日志（`[Frame] switch epoch=… ms=… chunks=… entities=…`）；单次 > 2 ms 视为不达标。

## 4. 包分类（带 epoch）

| 包 | 坐标字段 | B 方案 |
| --- | --- | --- |
| `ClientboundLevelChunkWithLightPacket` | `x,z:int` | 局部 chunk + epoch |
| `ClientboundMoveEntityPacket` / `RotateHead` | `VecDelta` 增量 | 增量基准随 epoch 重置；切帧后首包发绝对局部位 |
| `ClientboundEntityPositionSyncPacket` | `PositionPath` | 同上 |
| `ClientboundTeleportEntityPacket` | `double x,y,z` | 局部坐标 + epoch |
| 方块事件 / 声音 / 粒子 | `BlockPos` 打包 long | 局部 `BlockPos` + epoch；跨帧迟到包丢弃 |
| `ServerboundMovePlayerPacket` | `double x,y,z` | 局部坐标 + epoch |
| 容器 / 物品 / 进度 | 无坐标 | 不改 |

> 具体签名以 26.3 字节码为准；本表是分类依据。

## 5. 握手（简化版）

```
S→C  FrameChange { epoch=next, origin(3×BigInteger), playerLocal(3×double) }
C→S  FrameAck     { epoch }
```

- 服务端在**同一 tick 内**完成服务端状态迁移后才发送 `FrameChange`；
- 客户端收到后在同一帧边界应用，回 `FrameAck`；
- 服务端收到 ack 前，若又需要切换，则合并（只发最新 origin，epoch 跳到最新）；
- **没有重传、没有超时重试**：ack 不匹配/k 超时 → 抛错（见 §9）。

## 6. 服务端状态迁移（切帧时）

必须一起改：

1. 玩家：`position`、`blockPosition`、`chunkPosition`、插值历史；
2. 实体：三份位置、包围盒、`TrackedEntity.lastSectionPos`；
3. `ChunkMap` 键与 `ChunkHolder.pos`；
4. 票据与 `DistanceManager` 键；
5. **光照 / POI / 计划 tick：第一版清空重建**（不重映射，简单且可验证）；
6. 未完成的生成/保存任务：任务里保存**绝对地址**，回来时按当前帧换算。

## 7. 客户端状态迁移

1. `ClientChunkCache`：清空并按新帧重发可见 chunk；
2. 实体表：位置按 `localNew = localOld − delta*16`；
3. 渲染：`ViewArea`、`SectionOcclusionGraph`、`SectionRenderDispatcher` 重建；
4. 粒子/音效：丢弃旧帧实例；
5. 相机：按新帧重建。

## 8. 存档

- 已有：`farlands-origin.txt`（三轴，每维度）；
- 已有：`FarSectionStore` 以 `永久 chunk = origin + 局部 chunk` 为键；
- **加载顺序**：先读 origin 建立帧 → 再发 chunk；
- origin 必须与侧车同批落盘；崩溃时允许丢最后一帧，不允许 origin 与侧车不一致。

## 9. 同步失败：直接抛错

判据（任一成立）：epoch 不匹配的包到达、ack 超时、切换后位置校验失败。

处理：

- 服务端：抛 `IllegalStateException`，消息含 `expectedEpoch/actualEpoch/expectedOrigin/actualOrigin/playerLocal`；
- 客户端：抛错并断开，日志带同样字段；
- **不做**增量修补、**不做**全量重同步——错位继续跑比崩溃更难查。

## 10. 明确不做

- 生成器 ABI（密度栈仍 int，生成正确性另立战线）；
- 多人；
- 旧存档迁移；
- 切换期间"冻结输入"（v2 删除）。

## 11. 验收矩阵

| 编号 | 场景 | 通过标准 |
| --- | --- | --- |
| W1 | 正常世界 | 指纹不变，帧不切换 |
| W2 | 单轴跨一段 | epoch +1，局部坐标连续，切换 < 1 ms |
| W3 | 连续走 10 段 | 无累积误差，`local` 恒在 0..15 |
| W4 | 冷传送 1.2e9 | 一次切换完成，只加载目标区 |
| W5 | 切换中放方块 | 要么旧帧生效要么拒绝，不能半生效 |
| W6 | 存档重进 | 方块还在，origin 与侧车一致 |
| W7 | 人为错 epoch | 两端抛错并断开，不进入错位状态 |
| W8 | Y 跨段 | 上下移动跨 section，Y 局部坐标同样连续 |

## 12. 风险

1. **实体增量编码**：`VecDelta` 基准必须随帧重置，否则实体位置漂移。
2. **切帧时序**：服务端同 tick 内先迁移再发包；客户端必须整帧应用，不能逐包应用。
3. **光照清空重建**的成本可能高于预期（CWG 前 Y 只有 320，风险可控）。
4. **调参**：origin 跟随玩家的阈值决定切换频率，太低会频繁重建光照。

## 13. 分阶段

- **B1**：`FrameChange/FrameAck` 通道 + epoch/origin 广播，客户端只记录。
- **B2**：客户端按 epoch 校验，旧包丢弃（计数），不做迁移。
- **B3**：服务端切帧（§6）+ 客户端应用（§7），玩家与 chunk 先做，光照清空重建。
- **B4**：实体与 Y 轴纳入；验收 W2/W3/W8。
- **B5**：验收矩阵全跑，性能红线达标。

B3 之前行为与现在一致；B3 是真正的分水岭。
