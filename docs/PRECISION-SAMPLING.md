# 精度采样战线（2026-12-10 开线）

> 目标：在任意绝对坐标（目标量级 1e307）上生成**连续、可复现**的地形。
> 前置已完成：绝对坐标全链路 `BigInteger`（提交 `945dbd4`、`73fc88c`、`1e4db61`），运行期局部坐标仍是 `int`。

## 0. 状态（2026-12-15）

**已实现**（随 1.1.0-beta.1 预发布），以 `exact_terrain` 控制，默认关闭：

- `pre118`、`post118`、`mc263` 与 `cwg` 在缩放后采样坐标绝对值超过 `2^36` 时切换到精确路径；
- `pre118` 按八度检查 X/Z，保留 int32 晶格饱和与回绕；现代噪声使用 `BigDecimal` 等价实现；
  `cwg` 用 `BigDecimal` 复刻 `CwgNoise`/`FlowNoise` 的梯度、哈希、八度与饱和规则；
- 已测：`1e15`、`1e18` 开关前后方块哈希一致；CWG 在 X=-1e307 单区块：关闭时 130 个非空气方块
  （98,304 格），开启时 49,222 个，精确路径确认被调用，两帧一致。CWG 精确路径已补测到
  `10^308`、`Double.MAX_VALUE`（约 1.79e308）、负侧与 `2^1023` 两侧；换帧逐格 0 差异、存读
  0 差异。与上游 `ExPrecisionCwgNoise`/`ExPrecisionCwgSimulationNoiseSystem` 的对照见
  `STATUS.md` CE.04/CE.05，上限、存读与计时见 `STATUS.md` CWGX.01–06；
- 性能：现代精确路径约 3.1–8.2 s/区块（参照测量）；CWG 精确路径模组内单区块 TERRAIN
  近域约 2.7 s，1e15–1.79e308 精确约 3.9–5.2 s；
- 尚未覆盖：post118／mc263 的 `1.79e308` 量级（已验证到 1e307）；`BigInteger` 坐标的完整方块级容器（当前仍为滑动原点 + 局部 int 窗口）。

**以下第 1–5 节为 2026-12-10 的开线设计记录**，实际落地方式以上述状态和 `STATUS.md` 为准。

## 1. 核心决定（待实现验证）

采样后端采用**格点哈希型噪声**：

```
cell   = floorDiv(absolute, cellSize)      // BigInteger
frac   = absolute − cell * cellSize        // 小量级，可用 BigDecimal 或 double
value  = interpolate(hash(cell + corner), frac)
```

- `hash(BigInteger cell)` 用格点坐标做整数混合（非 `long` 打包），任意量级无碰撞；
- `frac` 永远落在 `[0, cellSize)`，与绝对量级无关 → **滑动原点把性能问题消掉**的前提；
- 连续频率型噪声（`noise(freq × absolute)`）在 1e307 处没有分辨率，**不采用**。

## 2. 分层

| 区间 | 采样实现 | 用途 |
| --- | --- | --- |
| \|坐标\| ≤ 2^53 | 现有 double 路径（vanilla 密度链） | 近域逐位不变 |
| 2^53 < \|坐标\| | 本战线：格点哈希 + 小量分数 | 远域 |

两段在**重叠区必须一致**（容差：方块 ID 完全一致，密度 ≤4 ULP）。

## 3. 接口

```java
interface TerrainSampler {
    double density(BigInteger x, BigInteger y, BigInteger z);
    int surfaceY(BigInteger x, BigInteger z);          // 最高非空方块
    BlockState blockAt(BigInteger x, BigInteger y, BigInteger z);
}
```

- 由帧层提供绝对坐标（`FrameCoordinates.absolute*`）；
- 结果直接写入当前帧的局部区块（`ChunkAccess`），不经过任何绝对坐标的方块级容器。

## 4. 验收（先做最小一条）

**单列验证**，不接 Minecraft：

1. 取 `x = 10^307`、若干 `z`、`y` 扫描一段，输出密度与“地表高度”；
2. 要求：**不同 x 之间结果不同**（证明不是常量），且相邻坐标平滑（相邻列高度差 ≤ 若干格）；
3. 同一坐标两次运行结果完全一致（确定性）；
4. 记录单点耗时，估算每区块成本。

通过后再谈接入 `NoiseBasedChunkGenerator`。

## 5. 风险

- 格点哈希的**地形观感**（噪声频率、八度、插值曲线）需要调参，否则在近域与 double 路径不一致 → 重叠区会断崖；
- `BigInteger` 哈希与取模是主要开销，需要缓存“当前区块用到的格点”；
- 流体/含水层/表层规则都要同一套格点语义，缺一个就会接缝。
