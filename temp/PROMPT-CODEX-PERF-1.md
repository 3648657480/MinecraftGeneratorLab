你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（可构建、提交、覆盖安装到游戏目录，不 push）。

## 现状（实机，普通地形）

```
[Frame] switch ms=274.31 [maps=34.93 tickets=19.10 ent=47.48 light=60.79 be=22.72 poi=70.74 ticks=18.55] chunks=2601 ok=true
[Frame] switch ms=88.46  [maps=10.56 tickets=4.09 ent=7.83 light=24.13 be=6.57 poi=28.41 ticks=6.86] chunks=2601
[Frame] resend sent=21 remaining=10 droppedStale=402 droppedUnsendable=34 clientChunks=637
[Frame] defer ... deferredTotal=939
```

用户反馈：**跨段有明显卡顿**，且**区块加载速度慢，会飞出加载范围**。

## 本轮目标（两条，都要数值验收）

### 1. 切帧耗时：目标 < 20ms（首次 < 40ms）

按实测拆解，优先攻 `poi` 与 `light`：

- **POI**：现在全量迁移 + 重建 `byType` 哈希与距离索引。改为只平移键（section 表、已加载列、脏列），**索引按需重建或延迟到首次查询**；已完成待读请求按帧换算而不是重打包。
- **light**：只迁移 section 键与必要索引，**不要搬运数据数组**；确认 `LayerLightSectionStorage` 的 `updatingSectionData/visibleSectionData/queuedSections` 迁移是否可只改键。
- **ent**：首次 47ms 来自实体数量，检查是否有重复遍历（例如实体段与实体列表各扫一遍）；能合并就合并。

要求日志保留分段，方便对比。

### 2. 列加载吞吐：目标“全速飞行也不飞出加载范围”

- `MovingOriginColumnLoader` 的 `REQUESTS_PER_TICK=8` 改成**时间预算**（例如每 tick 最多 3ms 或最多 32 列，取先到者）；
- 切帧后的补发队列同样用时间预算，不要固定 8 列；
- 若 `droppedUnsendable` 仍 >0，查清原因（这些列明明在追踪却不可发送）。

## 验证（你必须自己做）

1. `.\gradlew.bat :mod:build` 成功；
2. 覆盖安装到 `D:\Minecraft\.minecraft\versions\26.3-A FarLands\mods\farlands-g1-mod-1.0.3.jar`；
3. 提交（中文提交信息，含根因与数值）；
4. 报告里给出优化前后的分段耗时对比（预期值即可，注明未经实机）。

## 约束

- 近域逐位不变；不改包格式/存档格式。
- 不要为了快而跳过迁移：该迁的键必须迁，只是别重复搬运数据。
- 若某项优化会改变语义，放弃该项并说明。
