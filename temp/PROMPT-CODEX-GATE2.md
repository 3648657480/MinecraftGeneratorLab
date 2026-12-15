继续 `C:\Project-G1.1-moving-origin-int`（HEAD `62f08c8`）。不 push、不启动游戏。

## 门槛②：消除“整体重载”的观感

现状：切帧时调用 `LevelRenderer.resetLevelRenderData()`（内部 `releaseAllBuffers()` + dispatcher `dispose()` + 遮挡图 `waitAndReset(null)`），导致所有 section 网格被丢弃重建，玩家看到整个世界闪一下。

### 目标

切帧时**保留重叠 section 的网格与对象**，只平移它们的 render origin；不重建整个世界。

### 要求

1. 先 `javap` 核对 26.3 的 `LevelRenderer`、`SectionRenderDispatcher`、`SectionRenderDispatcher$RenderSection`、`ViewArea`、`SectionOcclusionGraph` 的真实字段/方法（尤其 section 原点的存储位置、`resortTransparency`、`setSectionNode` 的坐标来源）。
2. 切帧时：
   - 对每个已存在的 `RenderSection`，把 origin 按 `delta*16` 翻译（顶点是 section 内局部坐标，**不需要重传**）；
   - 平移 `ViewArea` 的索引与遮挡图的 key；
   - 不清空 buffer、不 dispose dispatcher、不重建遮挡图（若某结构确实必须重建，单独说明并限制范围）。
3. 无法平移的部分（例如内部用绝对坐标缓存的视锥/排序）才允许重置，并在日志中计数 `rebuilt=N`。
4. 日志：`[Frame] render shift epoch=N sections=S rebuilt=R ms=T`。
5. 开关：沿用现有帧开关；新增 `-Dfarlands.frame.renderShift=true` 默认开，可关闭回退到 reset 路径。

### 约束

- 编译必须通过（我跑 Gradle）。
- 不改服务端迁移、不改包格式、不改生成。
- 若某一步无法在不重建的前提下完成，给出方法名+偏移证据，并说明代价。

## 交付

实现位置、javap 依据、`rebuilt` 的判定条件、日志示例、剩余会触发重建的场景。不要提交 git。
