继续 `C:\Project-G1.1-moving-origin-int`（HEAD `322bed6`）。不 push、不启动游戏。

## 现象（实机）

1. 速度快时“整个世界重载”（连续切帧 + 整包重发 + 缓存重建）；
2. 很容易飞到窗口边界外，**窗外完全不渲染**。

## 诊断（按这个改，不要再论证）

1. **窗口半径过小**：`FARLANDS_MOVING_ORIGIN_RADIUS = 8` section（128 方块），而视距 12 chunk（192 方块）。窗外区块被取消，所以边界外不渲染。
   - 改为：`radius = max(8, server.getPlayerList().getViewDistance() + 4)` section；
   - 视距变化时重建窗口（或至少每 tick 检查并扩容）。
2. **没有滞回**：玩家在 section 边界来回走会反复切帧。
   - 规则：只有当 `|playerSection - originSection| > 2` 时才切帧；切帧时把 origin 设为玩家当前 section（一次到位），而不是每次跨段都切。
3. **切帧重发过重**：整包 `ClientboundLevelChunkWithLightPacket` 对全部可见列重发，速度一快就卡。
   - 改为只重发“光照索引确实变化”的列；若无法判定，改为分帧摊还（每 tick 最多 N 列，N=8），并在日志里记 `resendRemaining`。

## 目标

- 高速飞行时不再出现整世界重载感；
- 视野内不留窗口外空洞；
- 切帧频率从“每跨一段”降到“每 2 段以上”。

## 约束

- 编译必须通过（我跑 Gradle）。
- 不改生成/存档/包格式。
- 日志保留 `[Frame] switch`，新增字段 `radius=R resend=Q remaining=M`。

## 交付

改动文件、半径与滞回的实现位置、重发摊还策略、javap 依据（如需）、日志示例。不要提交 git。
