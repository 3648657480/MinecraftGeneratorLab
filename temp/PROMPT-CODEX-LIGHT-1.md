继续 `C:\Project-G1.1-moving-origin-int`（HEAD `2291458`）。不 push、不启动游戏。

## 现状

B3b 客户端应用帧已工作：渲染空洞消失。但出现新问题：

**偶发 0 光照区块**——真 0（该区块内亡灵不燃烧，走出区块就燃烧）。说明切帧后该区块的 light data 丢失，且没有被重建或重发。

## 本轮：修光照

### 调查（先给结论再改）

1. 客户端 `ClientFrameSwitch` 重建 chunk 缓存时，`LevelLightEngine`/`LightEngine` 里该 chunk 的 light section 是否被丢弃？`LightUpdatePacket` 通常在区块包之后发送；切帧后是否还会重发？
2. 服务端切帧后，`ChunkMap` 的 holder 键变了，`PlayerChunkSender` 的“已发送”记录是否还认为这些列已发送（于是不再发 chunk+light）？
3. 若服务端不再重发，最小修复是：切帧后把可见列标记为“需要重发”（清 `PlayerChunkSender` 的 sent 记录 / 触发 `ChunkTrackingView` 重算），让客户端收到完整 chunk+light。

### 实现要求

- 优先修**服务端重发**（数据源正确），而不是客户端本地重算光照（客户端不算光）。
- 切帧后第一个 tick 内完成重发，避免长时间暗区。
- 日志：`[Frame] resend epoch=N chunks=C`。
- 开关：复用 `-Dfarlands.frame.clientApply` 与 `-Dfarlands.frame.cleanSwitch`，不新增。

### 不要做

- 不改生成、不改存档、不改包格式；
- 不在客户端伪造光照。

## 交付

根因结论（谁丢了光）、改动文件、26.3 javap 依据（`PlayerChunkSender`/`ChunkTrackingView`/`ServerChunkCache` 的入口）、日志示例。不要提交 git。
