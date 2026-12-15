继续 `C:\Project-G1.1-moving-origin-int`（HEAD `b27cb08`）。不 push、不启动游戏。

## 实测（固定种子超平坦，飞行）

```
switch epoch=1 delta=(-15,0,0) ms=51.77 [maps=19.27 tickets=2.01 ent=5.68 light=24.81] chunks=2601 deferred=180
switch epoch=2 delta=(-3,0,0)  ms=16.27 ...
resend epoch=3 sent=0 remaining=0 droppedStale=0 droppedUnsendable=167 clientChunks=519
resend epoch=4 ... droppedUnsendable=364 clientChunks=440
```

现象：切帧后大量列 `droppedUnsendable`（`getChunkToSend` 返回 null），客户端列数 519→467→440 持续下降，最终“飞出已加载范围”。

## 本轮任务

### 1. 查清 `droppedUnsendable`

对同一列在切帧前后分别记录：`ChunkMap.getChunkToSend(key)` 是否为 null、holder 的 `getTicketLevel()`、`getChunkToSend` 依赖的字段（`ChunkHolder` 的 future/status/`wasAccessible` 等）、以及 `ChunkMap.isChunkTracked(key)`。

要求输出一条诊断日志（前 5 个失败列）：
```text
[Frame] unsendable key=(x,z) tracked=? ticketLevel=? status=? future=? reason=...
```

根因可能是：迁移后 holder 的 ticket level / 距离索引（`DistanceManager` 的传播状态）没跟着迁移，导致 holder 被认为“不可发送”。

### 2. 修复

按根因修；如果确认是 `DistanceManager` 的距离传播索引没迁移，就把它纳入迁移（`playersPerChunk`、传播队列、`ChunkMap` 的 `chunkDistanceManager` 状态）。

### 3. 滞回放大

把切帧阈值从“偏离 >2 段”改为“偏离 >4 段”，减少高速飞行时的切帧频率；日志里保留 `delta` 以便验证。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改包格式/生成/存档。
- 诊断日志默认只在失败时打印前 5 条，避免刷屏。

## 交付

`droppedUnsendable` 的根因（字段级证据）、修复位置、滞回改动、日志示例。不要提交 git。
