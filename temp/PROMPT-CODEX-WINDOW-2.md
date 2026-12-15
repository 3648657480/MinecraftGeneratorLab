继续 `C:\Project-G1.1-moving-origin-int`（HEAD `f18a3cd`）。不 push、不启动游戏。

## 现象（实机，高速飞行）

1. “整个重载”变少了但仍会出现；
2. 仍会飞出加载范围：客户端“已加载区块数”从 637 逐渐掉到很低。

## 诊断（按这个改）

1. **客户端不要在切帧时重建缓存**：现在 `ClientFrameSwitch` 会预建/重建区块缓存，速度一快就相当于反复清空重来。
   - 改为**原地重键**：遍历现有 `ClientChunkCache` 的列，把键从旧帧换算到新帧后放回（槽位冲突时保留新数据、丢弃旧的），不销毁 chunk 对象、不触发重新请求。
   - 只有真正无法重键的列（例如目标槽位已被占用且身份不同）才丢弃并标记待重发。
2. **服务端补发要“追平”而不是固定 8 列**：切帧后把**当前所有被追踪的列**都标记为待重发，并按时间预算摊还（例如每 tick 最多耗时 2ms，而不是固定 8 列）；补发队列清空前持续。
3. **玩家追踪中心跟随帧**：切帧后立即用新局部列调用 `ChunkMap.move`/`ChunkTrackingView` 的等价更新，确保服务端认为玩家在新区块周围，不会把重叠列判为离开。

## 验收日志

```text
[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C radius=R resend=Q ok=true
[Frame] resend epoch=N sent=S remaining=M clientChunks=CC
```

`clientChunks` 取客户端 `ClientChunkCache` 的列数（可通过反射或已有探针）。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改生成/存档/包格式。
- 若某步在 26.3 上不可行，给方法名+偏移级证据。

## 交付

改动文件、原地重键与追踪中心更新的实现位置、摊还策略、日志示例。不要提交 git。
