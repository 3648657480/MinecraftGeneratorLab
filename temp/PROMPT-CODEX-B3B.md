继续 `C:\Project-G1.1-moving-origin-int`。不 push、不启动游戏。

## 现状

服务端切帧（干净区域）已工作：`[Frame] switch ... ok=true`，反射缓存后帧率正常。
客户端目前只记录 epoch 并回 ACK，**不应用帧**。因此切帧后客户端把新区块包按旧坐标存放，表现为**偶发渲染空洞**（交互/选中框正常，因为服务端状态正确）。

## 本轮：B3b —— 客户端应用帧

### 必须完成

1. **应用时机**：客户端收到 `FrameChange` 后，在**下一个渲染帧边界**应用（不要在处理网络包的线程里直接改世界状态）。
2. **应用内容**（按顺序）：
   a. 更新客户端帧（`ClientLevel` 的 origin 与 epoch）；
   b. 房主位置：绝对→局部；
   c. 所有已加载实体位置与插值历史；
   d. `ClientChunkCache`：清空并在新帧下重新请求可见区块（或按 delta 重键，选你认为安全的）；
   e. 渲染：`ViewArea`/`SectionOcclusionGraph`/`SectionRenderDispatcher` 状态重置；
   f. 粒子/音效：丢弃。
3. **ACK**：以上完成后才回 `FrameAck`；失败不放 ACK，并抛错（附 epoch/origin）。
4. **日志**：`[Frame] client apply epoch=N origin=(x,y,z) ms=T chunks=C entities=E ok=true/false`
5. **开关**：`-Dfarlands.frame.clientApply=true` 默认开；关闭时退回当前只记录行为。

### 不要做

- 不改服务端切帧逻辑、不改包格式、不改生成；
- 不动 Y 偏移；
- 不引入新的自定义包（复用已有 FrameChange/FrameAck）。

## 约束

- 编译必须通过（我跑 Gradle）。
- 应用帧必须在一个渲染帧内完成；若某项无法在该帧完成，说明取舍。
- 明确说明你如何避免“应用帧那一帧把旧坐标数据写回”。

## 交付

改动文件、应用顺序、26.3 javap 依据（`ClientLevel`/`ClientChunkCache`/`ViewArea` 的入口）、日志示例、剩余风险。不要提交 git。
