继续 `C:\Project-G1.1-moving-origin-int`（HEAD `382d572`）。不 push、不启动游戏。

## 崩溃

```
java.lang.IllegalStateException: [Frame] epoch=1 delta=(-6,0,-1) Cannot write frame field pos
Caused by: java.lang.IllegalAccessException: Can not set final net.minecraft.core.BlockPos field
  net.minecraft.world.level.gameevent.BlockPositionSource.pos to net.minecraft.core.BlockPos
```

`FrameSwitch.write` 用普通反射写 final 字段失败，导致切帧抛错、服务端崩溃。

## 本轮任务

1. **实现 final 字段写入**：在 `FrameSwitch`（或新的 `FrameFields` 工具类）里提供 `writeField(Object, Field, Object)`：
   - 普通字段直接 `Field.set`；
   - final 字段用 `sun.misc.Unsafe`（反射取 `theUnsafe`，`objectFieldOffset` + `putObject/putInt/putLong/putDouble`），失败再退回 `Field.set`；
   - 缓存 `(Class, name) -> Field + offset`，避免每实体重复解析。
2. **审计所有迁移点**：列出会写 final 字段的位置（至少 `BlockPositionSource.pos`、`BlockEntity.worldPosition`、`TrackedEntity.lastSectionPos` 等），确保都走新工具。
3. **失败策略**：仍无法写入时，不要崩溃——把该实体/对象记入 `skipped`，日志输出一次 `[Frame] skip field=<类.字段>`，并继续；若跳过数超过阈值（例如 10），则放弃本次切帧并回滚。
4. 保持现有断言与回滚逻辑。

## 约束

- 编译必须通过（我跑 Gradle；JDK 25 下 `sun.misc.Unsafe` 会有告警，可接受但要在报告里注明）。
- 不改包格式/生成/存档。

## 交付

工具实现位置、final 字段清单、跳过策略、日志示例。不要提交 git。
