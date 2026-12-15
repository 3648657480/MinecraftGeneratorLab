继续 `C:\Project-G1.1-moving-origin-int`（HEAD `1135443`）。不 push、不启动游戏。

## 本轮只做两件事（门槛①）

### 1. 客户端两阶段重键（禁止因碰撞丢列）

`ClientFrameSwitch.rekeyChunkCache` 改为三阶段：

- 阶段 A：快照全部 `(旧槽位, LevelChunk)`，不写回；
- 阶段 B：清空槽位数组（保留 chunk 对象引用）；
- 阶段 C：按新键统一写回。

碰撞只可能来自“同一 chunk 被写两次”，必须去重后保留一个，不允许丢列。若某列无法迁移（例如目标槽位已被不同身份占用），把它加入补发队列并计数，日志里单列 `dropped=N`。

### 2. 切帧分阶段计时

在 `[Frame] switch` 日志里加分段耗时（毫秒，保留两位）：

```text
[Frame] switch epoch=N delta=(dx,0,dz) ms=T [maps=M tickets=K ent=E light=L resend=Q] radius=R chunks=C ok=true
```

要求：`T ≈ M+K+E+L`，若某段缺失就写 0。**本轮不改 `resetLevelRenderData`**（那是门槛②）。

## 验收方式（你只需保证可实现）

- 静止状态下强制切一次帧（例如用现有探针命令或临时开关），日志里能看出各段耗时；
- 两阶段重键后 `dropped` 应为 0。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改服务端迁移逻辑、不改包格式、不改生成。
- 不做“为了通过”而跳过阶段 B。

## 交付

改动位置、三阶段实现要点、计时实现、日志示例。不要提交 git。
