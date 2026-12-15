你在 `C:\Project-G1.1-moving-origin-int`（worktree，分支 `migration/moving-origin-int`）工作。不 push、不启动游戏、不改其它工作区。

先读 `docs/MOVING-ORIGIN-WIRE-DESIGN.md`（方案 B，v2）。

## 本轮任务：B1（通道 + epoch 广播，客户端只记录）

只做传输层，**不改任何坐标**，不改区块/实体/渲染。

1. **自定义 payload**（vanilla `CustomPacketPayload`，仓库没有 Fabric API，不要引入）：
   - `FrameChangePayload(long epoch, byte[] originX, byte[] originY, byte[] originZ)`：origin 是 `BigInteger.toByteArray()`；带一个 `seq` 可选，先用 epoch 即可。
   - `FrameAckPayload(long epoch)`。
   - 各写一个 `Type`/`Codec`（用 26.3 的 `StreamCodec` 或 `FriendlyByteBuf` 写法，以 `javap` 为准）。
2. **注册**：在 mod 初始化处把两个 payload 注册进 `PayloadTypeRegistry.playS2C()/playC2S()`（26.3 的真实 API 用 `javap` 核对；若注册必须在静态初始化，选一个只执行一次的入口）。
3. **服务端发送**：`MovingOriginTickMixin` 在 origin 变化（`change.entered()/left() != 0` 或 origin 与上次不同）时，向该 level 的所有玩家发送 `FrameChange`，并把该 level 的 `epoch` 自增。日志：
   `[Frame] send epoch=N origin=(x,y,z) players=K`
4. **客户端接收**：在客户端 custom payload 处理处打印
   `[Frame] recv epoch=N origin=(x,y,z) expected=M`，并立刻回 `FrameAck(epoch)`；如果收到的 epoch 与本地记录不一致，只打印 `[Frame] epoch mismatch`，**不抛错**（B1 阶段只观察）。
5. **失败处理**：发送失败只记录错误，不影响 tick。

## 约束

- 不改 `ClientChunkCache`、`ServerChunkCache`、实体、渲染、存档逻辑。
- 不用 `BigInteger` 直接进 codec（26.3 不一定支持）；用 byte[]。
- 网络包只在 origin 真正变化时发送，禁止每 tick 刷。
- 编译必须通过（我跑 Gradle）。

## 交付

新增/修改文件、26.3 payload API 的 `javap` 依据、日志格式、下一轮（B2 epoch 校验）建议。不要提交 git。
