你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## 目标：移植 MCRe 的并行 worldgen 调度（C2ME A2 简化版）

参考实现（只读）：
`C:\Project-G1.1-aux\MCRe-NoiseFarlandsJava-26.2-Permanent\src\common\net\minecraft\`
- `util/thread/GlobalWorldGenExecutors.java`
- `util/thread/WorldGenLocks.java`
- `server/level/ChunkTaskDispatcher.java`（`scheduleForExecution` 的 parallel 分支）
- `server/level/ChunkMap.java` 第 193–194 行（worldgen=true，light=false）

26.3 现状：`ChunkTaskDispatcher` 只有两参构造器，`scheduleForExecution` 是“批内串行 + `allOf` 等批 + `pollTask`”，即**全局串行**。这正是“疾跑飞出去、加载追不上”的根因之一。

## 本轮任务

1. 移植两个类到 `com.farlands.g1.worldgen`：`GlobalWorldGenExecutors`（线程池：`max(2, cores/2)`，名字 `farlands-worldgen-N`，优先级 `NORM-1`）与 `WorldGenLocks`（±2 半径、按 `(x,z)` 排序加锁、`ReentrantLock`）。
2. 用 mixin 给 `ChunkTaskDispatcher` 增加并行路径：
   - 识别“worldgen dispatcher”（可从 `ChunkMap` 的字段引用判断，或从 `executor.name()`/队列名判断，选可靠的方式）；
   - `@Inject(method="scheduleForExecution", at=HEAD, cancellable=true)`：worldgen 时提交到全局池并 `WorldGenLocks.runLocked(...)`，随后 `pollTask()` 补货并 `ci.cancel()`；
   - **light dispatcher 必须保持原版串行**。
3. 开关：`-Dfarlands.worldgen.parallel=true` 默认开；关闭时完全走原版。
4. 安全：
   - 锁必须按坐标排序获取（无死锁）；
   - 与切帧事务互斥：切帧前已要求生成队列静止（`FrameSwitchGate`），确认这条门仍有效；
   - 出现异常时记录一次 `[WorldGen] parallel task failed` 并把异常抛回（不要吞）。
5. 构建、覆盖安装、提交（中文，含根因与改动）。

## 约束

- 不改生成算法、不改包格式、不改存档。
- 必须能一键退回串行（关闭开关后行为与原版一致）。
- 若发现 26.3 的 `scheduleForExecution` 结构无法安全注入（例如没有 `TasksForChunk` 结构），给方法名+偏移证据并说明替代方案。
