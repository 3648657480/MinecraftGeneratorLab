你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## 目标：把“疾跑飞出加载范围”按暴力方式压下去（参考 C2ME 核心思路，不整包移植）

现状：并行 worldgen 已移植（`14b552b`），加载有提升但不够；疾跑仍会跑过已加载区域。

## 本轮做三件事

### 1. 速度前瞻加载

- 计算玩家水平速度（`deltaMovement` 或位置差分，取 20 tick 滑动平均）；
- 窗口中心沿速度方向前移 `clamp(speed * 40 tick, 0, radius/2)` 个 section；
- **传送/切维度时禁用前瞻**（当帧速度视为 0），避免把窗口甩到荒谬位置；
- 玩家必须始终在窗口内：前瞻后若玩家距中心 > radius-2，则回退到玩家位置。

### 2. 动态加载预算

- 静止或慢速（<0.1 格/tick）：预算 3ms / 32 列；
- 中速：6ms / 48 列（当前默认）；
- 高速（>0.5 格/tick 或飞行）：**12ms / 96 列**；
- 用现有 `farlands.load.budgetMs` / `farlands.load.columns` 作为**上限**，动态值不得超过上限。

### 3. 队列深度日志（默认开，低频）

每 100 tick 打印一次：

```text
[Load] speed=… windowRadius=… pendingCols=… genQueue=… sentPerTick=… clientChunks=… budgetMs=…
```

`genQueue` 用 `worldgenTaskDispatcher.hasWork()` + 池中未完成任务计数（自己维护一个 AtomicInteger 即可）。

## 验收

- 构建成功、覆盖安装、提交（中文，含根因与改动）；
- 报告里说明：前瞻的 clamp 公式、动态预算阈值、日志字段含义；
- 不做整包 C2ME 移植，不引入新依赖。
