按 `docs/B3A-IMPLEMENTATION-SPEC.md` 执行 B3a 切帧本体。你在 `C:\Project-G1.1-moving-origin-int`（HEAD `66a749d`）工作，不 push、不启动游戏、不改其它工作区。

## 要求

1. 严格按 spec 的 §2 静止门、§3 迁移顺序（9 步）、§4 自检、§5 日志实现。
2. 复用已有组件：`FrameSwitchGate`、`FrameCoordinates`、`ChunkMapFrameStorageMixin`、`FrameTicketStorage`；不要重写它们。
3. **一次做完**；只有在 spec 某一步在 26.3 上结构上不可行时才停下，并说明证据与最小替代。
4. 失败策略：迁移前记录旧值，任一步失败逆序回滚后再抛错（不得留下半迁移状态，因为 `stopServer()` 会写盘）。
5. 编译必须通过（我跑 Gradle）。
6. 不要改客户端、包格式、生成算法、Y 偏移；不迁移非玩家实体（有就推迟）。

## 交付

改动文件清单、每步对应的 javap 依据（只需 citations，不必贴长段）、静止门与自检的实现位置、日志示例、未完成项（如果有）。不要提交 git。
