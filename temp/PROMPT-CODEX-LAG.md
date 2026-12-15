你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## Bug：重进世界后卡得要死

日志证据：

```
[Frame] adapter ok n=594000 ... n=597000   （每 tick 都在涨）
[Frame] storage ok n=7300 written=7300 region=7000 sidecar=0   （保存期间连续输出）
```

两个诊断自检默认开启：

- `FrameCoordinates` 的 `farlands.frame.adapter.check` 默认 `true`：**每次坐标换算**都做往返断言；
- `FrameChunkStorage` 的 `farlands.frame.storage.check` 默认 `true`：**每写一个区块就回读并逐字节比对**，保存时等于双倍 I/O。

## 本轮任务

1. 两个自检默认改为 **false**；开启时也改为**抽样**：
   - adapter：每 1000 次抽样 1 次（用计数器，不引入随机）；
   - storage：每 256 次写入抽样 1 次，且**只在非主线程/保存线程**执行回读（避免卡 tick）。
2. 增加统一开关 `-Dfarlands.frame.diagnostics=true`：打开时把上面两个都设为抽样开启，并输出原有的计数日志；默认关闭时**完全不打印**。
3. 审计其他“每 tick 都做”的诊断：
   - `[Frame] adapter ok` 的自增计数是否仍在热路径；
   - `FrameSwitchGate` 每次 tick 是否都做全量扫描（chunks/POI/实体段）；若是，改为**每 10 tick 最多检查一次**，或先用廉价计数短路。
4. 验收：`.\gradlew.bat :mod:build` 成功、覆盖安装、提交（中文，含根因与改动）。

## 约束

- 关闭自检不得改变功能行为，只去掉校验。
- 近域逐位不变。
- 如果发现其他明显热路径（例如 resend 队列每 tick 全量遍历），一并说明并可修。
