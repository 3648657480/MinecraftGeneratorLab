# CWG 概念笔记（2026-12-15）

> 依据：`C:\Project-G1.1-aux\infs-noise`（`dd5d6ae`，MIT）源码阅读；
> 摘要中的类名、常量、公式均出自该仓库。**没有**外部臆测的部分单独标注。

## 1. CWG 是什么

CubicWorldGen（CWG）是一套**立方体/三维噪声地形生成器**：它不靠“2D 高度图 + 表层规则”决定地表，
而是直接用三维密度场决定每一格是实心还是空气。后果是：

- 可以生成**悬浮岛、洞穴、悬崖**这类三维结构（没有“地表”这个概念）；
- 高度、深度、起伏由多条**二维形状样条**（height / volatility）调制；
- 它有自己的“边境之地”：在 ±2^31 方块之外，格点索引饱和，噪声退化成平面/穹顶。

## 2. 噪声内核：Flow Noise

`FlowNoise`（infs-noise 的 `util/math/flow/noise`）是 libnoise 风格的**三维梯度噪声**：

- 256 项梯度表（由固定种子 `123456789` 与 `nextInt(16)` 生成，`CwgNoise.GRADIENTS`）；
- 格点哈希：`X_NOISE_GEN=1619, Y_NOISE_GEN=31337, Z_NOISE_GEN=6971, SEED_NOISE_GEN=1013, SHIFT_NOISE_GEN=8`；
- **特意保留** Java double→int 的饱和转换与 int 回绕语义；
- 坐标折叠：`fold` 时 `|coord| > FOLD_LIMIT=1.073741824e9` 会折回；
- 8 度曲线的平滑插值；多八度求和，persistence 0.5、lacunarity 2.0、gradientScale 1.0、gradientOffset 0.5。

**关键点**：这些 int 饱和/回绕**不是 bug，是 CWG 地貌语义的一部分**。

## 3. 四路噪声 + 两条样条

`CwgNoiseSystem`（普通版）/ `CwgSimulationNoiseSystem`（模拟版，无样条、height/volatility 用常量）：

| 噪声 | 八度 | 频率（XZ / Y） |
| --- | ---: | --- |
| selector | 8 | `(684.412/80/128)/4` / 同值 `/8` |
| low | 16 | `(684.412/32768)/4` / 同值 `/8` |
| high | 16 | 同 low |
| depth | 16 | `(200/32768)/4`，**无 Y 频率** |

- 采样格：水平 4 格一个 cell、竖直 8 格一个（`noiseSampleSizeX/Z=4, Y=8`）；
- height / volatility：普通版取 vanilla 路由的 `overworldOffset` / `overworldFactor` 样条，输入 `continents/erosion/ridges`；
- 模拟版没有这些样条，用常量。

## 4. 密度公式（`CwgDensity.compute`）

```
selector = clamp(selectorNoise*selectorFactor + selectorOffset, 0, 1)
low, high = 各自的 low/high 噪声
depth = depthNoise*depthFactor + depthOffset
        if depth < 0: depth *= -0.3
        depth = depth*3 - 2; clamp(-2, 1)
        if depth < 0: depth /= (2*2*1.4) else depth /= 8
        depth *= 0.2*17/64

height = offsetSpline*heightFactor + heightOffset
variation = |factorSpline|
if height > y: variation *= specialHeightVariationFactor
volatility = variation*heightVariationFactor + heightVariationOffset

density = (low + selector*(high-low) + depth) * volatility + height
          - signum(volatility) * y
```

`selector` 决定 low/high 之间的混合；`depth` **先钳后分两段缩放**（顺序是契约）；
`volatility` 取绝对值；最后减 `sign(volatility)*y`——Y 是三维密度的一部分。

## 5. 流体与含水层

`CwgNoiseSystem`：

- `createFluidPicker` 恒返回 `FluidStatus(Integer.MIN_VALUE, AIR)`；
- `createAquifer` 的 `computeSubstance`：`substance > 0 ? null : AIR`；
- **没有水/岩浆**（至少这套实现里如此）。想保留海洋/河流需要另外决策。

## 6. 边境之地机制（`farLands` 开关）

`CwgNoiseSystem` 注释原文：

> farLands 打开时坐标不做折叠，越过 2^31 后格点索引冻结，密度在顶点区退化成一片平面，
> 三条轴都越过门槛的位置就是分界平面出现的地方。关掉折叠后坐标被折回 int32 范围，
> 饱和不会发生，退化成普通的重复噪声。

- 竖直频率是水平的一半 → **竖直门槛是水平的两倍** → 顶点区是**八分体**不是立方体；
- 采样格与水平门槛同源：改小采样格会让 cell 不足以覆盖一个门槛周期。

这正是 CWG 的“边境之地”之所以长成**穹顶/平面**的原因。

## 7. 精度路线

两套并行：

| 路线 | 类 | 坐标 | 运算 |
| --- | --- | --- | --- |
| double | `CwgNoise` → `FlowNoise` | `double` | double |
| 精确 | `ExPrecisionCwgNoise` → `ExPrecisionFlowNoise` | `Int1024` | `Binary1280`（1252 位精度，指数上界 2^27-1） |

- 精确版与 double 版**同梯度表、同种子折叠、同归一化**，要求逐位一致（除一处 fold 语义差异）；
- 依赖 `love.crysh.long2:Long2:0.2.2`（Maven Central，MIT）；
- `Dyadic`/`Interval53`/`TileAnchor` 是优化用的工具，非必需。

## 8. 对我们 G1.1 意味着什么

- **CWG = 第三种噪声模式**（`noise=cwg`），接在 `buildTerrain` 下游的 `NoiseRouter.finalDensity`；
- 高精路径的坐标语义与我们的“绝对 BigInteger + 局部帧”天然吻合：绝对坐标检查范围后转 `Int1024`，Y 原生参与；
- 需要决策的三件事：
  1. **普通版还是模拟版**（样条 vs 常量）；
  2. **流体**：接受 CWG 的无水，还是套我们的含水层；
  3. **群系/表层/地物**：沿用哪套（post118/pre118），它们由现有阶段决定，CWG 只管实心/空气。
- 风险：CWG 的 int32 饱和/回绕必须逐位复刻，否则穹顶不会出现。
