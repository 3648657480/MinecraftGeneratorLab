继续 `C:\Project-G1.1-moving-origin-int`（HEAD `66a749d`）。不 push、不启动游戏。

## 关键说明

你上一轮把“切帧后局部 tick 坐标写入存档、重进被原版过滤丢弃”当成阻塞。**那不是阻塞，那是本轮的实现项之一**。本轮要求：

1. 按 `docs/B3A-IMPLEMENTATION-SPEC.md` 完成 §2 门控、§3 九步迁移、§4 自检、§5 日志。
2. **把存档边界的嵌套坐标转换一起实现**：
   - 保存：`SerializableChunkData.copyOf` 取得快照时记录当时的帧；写盘时把 `xPos/zPos`、方块/流体 tick 的 `BlockPos`、方块实体的 `BlockPos`、POI 记录位置一并从快照帧转换到**绝对帧**。
   - 读取：`SerializableChunkData.parse` 在 `SavedTick.filterTickListForChunk` **之前**，把上述嵌套位置从绝对帧转换到**读取帧**。
   - POI：region 地址与脏回调捕获的 section 键同样按帧转换。
3. 若某处确实无法转换，必须给出**反编译片段级**证据（方法名 + 偏移 + 相关指令），不能只给抽象理由。

## 其余不变

- 不改客户端/包格式/生成算法；Y 偏移固定 0；不迁移非玩家实体（有就推迟）。
- 失败：迁移前记录旧值，逆序回滚后再抛错。
- 编译必须通过（我跑 Gradle）。

## 交付

改动文件、九步与存档转换的实现位置、javap 引用、日志示例。不要提交 git。
