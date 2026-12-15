你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## 现状

加载速度已经很好了。剩两个问题：

1. **进入世界时先卡一会儿才开始加载**（不是预热问题，用户明确要求不能用预热方案，因为远域 TP 没时间预热）；
2. **加载过程中掉帧严重**。

## 本轮任务

### A. 启动分段计时（先测量，不改逻辑）

在单人世界进入路径上加一次性计时日志（默认开，每次进入打一组）：

```text
[Boot] t0=… originRead=…ms entityStorage=…ms chunkSource=…ms spawnPrep=…ms firstRequest=…ms
```

覆盖：
- `ServerLevel` 构造（我们的 `farlands$loadOrigin` 读取 origin 文件）；
- 实体存储创建；
- `ServerChunkCache` 创建；
- `prepareLevels`/spawn 准备；
- 第一次列请求（`MovingOriginColumnLoader` 或 `ServerChunkCache.getChunk`）。

目标：定位“卡住”的那一段到底是谁。

### B. 自适应加载预算（治掉帧）

把固定预算改为**按上一 tick 的实际耗时反馈**：

- 记录上一 tick 的服务端耗时（`MinecraftServer` tick 前后差）；
- 若上一 tick > 25ms，则本 tick 预算减半（最低 1ms / 8 列）；
- 若上一 tick < 15ms 且队列非空，则本 tick 预算提高（最高 12ms / 96 列）；
- 保证：队列非空时每 tick 至少请求 1 列，不能饿死。

### C. 如果有明显阻塞，修掉

如果 A 的计时显示某一段（例如 origin 读取或实体存储）占了绝大部分，直接把该段改成惰性/异步（但**不要**预热区块，不要提前生成）。

## 验证

- 构建成功、覆盖安装、提交（中文，含根因）；
- 报告里给出 `[Boot]` 日志格式、自适应预算的上下限、以及你认为是哪一段导致卡顿的证据。
