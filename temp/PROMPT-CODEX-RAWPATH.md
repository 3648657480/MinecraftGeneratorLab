你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## Bug：切帧后所有区块都走 raw 慢采样，加载速度暴跌

在 `NoiseBasedChunkGeneratorWideOriginMixin.farlands$submitTerrain`：

```java
if (!identityFrame || FarProjection.outsideGenerationDomain(x) || FarProjection.outsideGenerationDomain(z)) {
    var origin = new RawOrigin(...);
    return CompletableFuture.supplyAsync(() -> FarProjection.generateRaw(origin, task), executor);
}
```

切过帧后 `identityFrame == false` 恒成立，于是**每个区块**都走 `generateRaw` 的逐点采样，绕过插值缓存。这就是“疾跑飞出加载范围、停下才慢慢涨”的直接原因。

## 本轮任务

1. **修正判定**：raw 慢路径只在**绝对坐标超出 int 生成域**时启用，即：
   ```java
   if (FarProjection.outsideGenerationDomain(x) || FarProjection.outsideGenerationDomain(z)) { ... raw ... }
   ```
   删掉 `!identityFrame ||`。
2. **确保非 raw 路径仍然拿到正确绝对坐标**：帧非零但坐标在安全域内时，应走已有的 `withGenerationOrigin(int localX, int localZ, long blockX, long blockZ, task)` 分支（它已经存在），而不是 raw。
3. **自检日志**：在 `[Frame]` 之外新增一次性计数（默认关，`-Dfarlands.widegen.diag=true`）：
   ```
   [WideGen] terrain path=raw count=N | path=origin count=M
   ```
   每 1000 个区块打印一次，用来确认绝大多数区块回到快路径。
4. **顺带**：检查 `NoiseChunkWideMixin` 里 `builder.enableCaches()` 是否也受同一条件影响——cache 应该在非 raw 路径启用。
5. 构建、覆盖安装、提交（中文，含根因与改动）。

## 约束

- 近域（零帧）行为逐位不变。
- raw 路径保留给真正超出 int 域的区块（2^31 附近），不得删除。
