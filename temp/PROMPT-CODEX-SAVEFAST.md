你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## 两个问题（实机）

1. **退出存档巨久**：日志显示 `Saving chunks` 从 20:43:34 拖到 20:43:41（约 6–7 秒）。我们的存档层对每个区块都重写 NBT（坐标换算 + 方块实体/计划 tick 位置）。
2. **创建/进入世界时进度条形状异常（方形变圆形）**：怀疑我们的渲染平移在加载界面/无世界状态下也在改矩阵或 GUI 状态。

## 本轮任务

### A. 零帧快速路径（解决保存慢）

- 在 `SerializableChunkDataFrameMixin`、`FramePositionTags`、`FrameChunkStorage` 等所有存档换算入口加**快速返回**：
  ```
  if (frame.isIdentity()) { 走原版路径，不做任何 NBT 改写 }
  ```
- `FrameCoordinates` 增加 `isIdentity()`（origin 三轴均为 0）。
- 读取侧同理：零帧时不做换算。
- 目标：零帧世界的保存耗时回到原版水平（日志 `Saving chunks` 应在 1 秒内完成）。

### B. 渲染平移只在游戏内

- `ClientRenderShift` 与相关 mixin 增加前置条件：只有在**存在 ClientLevel 且不在加载/创建界面**时才执行；
- 具体判据：`minecraft.level != null` 且 `minecraft.screen` 不是加载/进度界面（用类名判断，不要用 instanceof 具体类以免跨版本失效）；
- 若不满足，直接跳过平移，保证 GUI/矩阵不被污染。

### 验证

- 构建成功、覆盖安装、提交（中文，含根因）；
- 报告里给出：零帧保存的预期耗时、加载界面判据的实现方式；
- 若你能无界面验证保存耗时，给出数据。

## 约束

- 非零帧行为不变（仍然换算）。
- 不改包格式/生成/切帧事务。
