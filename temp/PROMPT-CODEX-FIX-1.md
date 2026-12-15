继续 `C:\Project-G1.1-moving-origin-int`（HEAD `91a692a`）。不 push、不启动游戏。

## 实测数据（固定种子超平坦，/tp 跨 6 段）

```
switch ms=74.01 [maps=31.81 tickets=2.37 ent=10.20 light=29.63 resend=1.63] chunks=2601
switch ms=24.67 [maps=12.22 tickets=0.36 ent=0.25 light=11.83 resend=0.59] chunks=2601
switch ms=18.21 [maps=9.81 tickets=0.25 ent=0.30 light=7.85 resend=0.25] chunks=3519
client apply ms=36/17/10, dropped=0
resend: sent=0 remaining=118 连续 398 条（卡死）
```

## 本轮任务（两个 bug + 一个方案，不做过早优化）

### Bug 1：补发队列卡死

`sent=0 remaining=118` 每 tick 重复打印。要求：

- 队列里的列在发送前检查是否仍被追踪；**不再被追踪的直接丢弃**（计数 `droppedStale`）；
- 若某列连续 N 次（例如 3 次）因“不可发送”被跳过，也丢弃并计数；
- 日志只在**数量变化**时打印，禁止每 tick 刷；
- 队列必须能收敛到 0；若 10 秒仍未清空，打一次 warn 并给出最小可诊断信息（剩余列、最后一次失败原因）。

### Bug 2：Y 轴 tp 偏移

实机 `/tp` 后 Y 坐标有固定偏移。查：

- `FrameSwitch` 迁移房主时对 Y 的处理（Y delta 应为 0，不应加减任何值）；
- `ClientFrameSwitch` 应用帧时对房主/实体 Y 的处理；
- `MovingOrigin` 的 `Origin` 构造是否把 y 当成了 section 单位（`Address.fromBlocks` 对 Y 的换算）；
- 检查 `/tp` 命令路径是否经过了帧换算（`TeleportCommand`/`ServerPlayer.teleportTo`）。

要求：定位到具体一行，修掉，并写一个断言（切帧前后 `player.getY()` 不变）。

### 方案（只写结论，不改代码）

针对 `maps` 与 `light` 两段耗时，给出把 2.8µs/chunk 降到 <0.5µs/chunk 的具体做法（例如预分配 fastutil map、避免装箱、复用 key 数组、light 只迁移索引不迁移数据等）。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改包格式、不改生成。
- Bug 2 必须给出“哪一行导致了偏移”的结论。

## 交付

改动文件、Bug 2 的根因（文件:行）、补发队列收敛策略、maps/light 优化方案。不要提交 git。
