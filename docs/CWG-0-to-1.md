# CWG 从 0 到 1

> 一篇把 CubicWorldGen（CWG）讲明白的文案。
> 数学与常量部分依据 `C:\Project-G1.1-aux\infs-noise`（MIT）源码；社区背景部分为通行说法，已标注。

## 0. 一句话

**原版 Minecraft 用“高度图”决定地面在哪；CWG 用“三维密度场”决定每一格是实心还是空气。**

这一句把后面的所有东西串起来：为什么 CWG 有悬浮岛、为什么它的边境之地是穹顶、
为什么它需要双精度/高精度、为什么它跟原版的地形“长得不像”。

## 1. 先看原版怎么生成

原版（1.18 之后）的流程可以简化成三层：

```
[二维] 群系/气候：温度、湿度、大陆度、侵蚀度……
        ↓
[二维] 高度：地表大约在哪个 Y
        ↓
[三维] 密度场：在某个 Y 是实心还是空气（只用于“雕刻”出洞穴、悬崖的细节）
接着是表层规则（草/沙/雪）、含水层（水/岩浆）、地物、结构
```

关键：**原版有一个“地表”概念**。远离地表，密度基本是“上面空气、下面实心”，
因此你看到的地形总体是“铺开的一层”，洞穴和悬崖只是这层地表上的细节。

## 2. CWG 换了一个思路

CWG（CubicWorldGen，社区模组，通行说法）**去掉“2D 高度图 → 3D 密度”的两段式**，
直接把**一个三维噪声场**当作密度：正数=实心，非正=空气。

于是：

- 没有“固定地表”，地面可以出现在任意 Y；
- 自然出现**悬浮岛、空腔、倒挂地形**；
- 地形由“噪声”的形状决定，而不是“高度图”的轮廓。

这跟后来的原版 1.18 的“3D 噪声路由”是同一个方向，但 CWG 走得更早、更彻底。

## 3. 噪声基础（必须先懂这几件事）

### 3.1 梯度噪声

在每个整数格点放一个**随机的梯度向量**，然后对任意点 $p$：

1. 找到它所在的格子（4 个角或 8 个角）；
2. 算点到各角的方向与梯度点积；
3. 用**平滑插值**把角上的值混合起来。

“梯度噪声”与“值噪声”的区别是前者**有方向、结果更自然**。经典的 Perlin 噪声就是梯度噪声。

### 3.2 八度（octave）

单层噪声只有一种“粗糙度”。把不同**频率**（越往后越高）、不同**振幅**（越往后越低）的噪声叠起来，
就有了“大山脉 + 小山丘”的层次：

- `frequency`：每层的基本频率；
- `lacunarity`：每层频率乘以多少（CWG：**2.0**）；
- `persistence`：每层振幅乘以多少（CWG：**0.5**）；
- `octaves`：层数。

### 3.3 Flow Noise

CWG 用的不是 Perlin，而是 **Flow Noise**（libnoise 家族）。它同样是梯度噪声，
但有几个**刻意的细节**：

- 256 项梯度表，由固定种子 `123456789` + `nextInt(16)` 生成（`CwgNoise.GRADIENTS`）；
- 格点哈希常量：`X_NOISE_GEN=1619, Y_NOISE_GEN=31337, Z_NOISE_GEN=6971, SEED_NOISE_GEN=1013, SHIFT_NOISE_GEN=8`；
- **保留 Java `double→int` 的饱和转换与 int 回绕**——这不是 bug，是 CWG 地貌语义的一部分（见 §6）；
- 可选坐标折叠：`|coord| > FOLD_LIMIT = 1.073741824e9` 时折回。

## 4. CWG 的噪声设计：四路 + 两条样条

`CwgNoiseSystem` 里有**四路**独立的三维噪声（各自有自己的频率与八度）：

| 噪声 | 八度 | 频率（XZ / Y） | 作用 |
| --- | ---: | --- | --- |
| selector | 8 | `(684.412/80/128)/4` 与 `/8` | 决定 low 与 high 的**混合比例** |
| low | 16 | `(684.412/32768)/4` 与 `/8` | 低密度“基础形状” |
| high | 16 | 同上 | 高密度“细节形状” |
| depth | 16 | `(200/32768)/4`，**无 Y 频率** | 深度，把地形拉成“倒挂/实心”的形态 |

常量来源是 CWG 的经典参数；`/4` 与 `/8` 是把“每 4 格 / 8 格一个采样格”折算进频率。

另外两条**二维**样条（只和 X/Z 有关，与 Y 无关）：

- **height**：地形的大致高度基准；
- **volatility**：地形的波动强度。

普通版里两者来自原版路由的 `overworldOffset` / `overworldFactor` 样条，输入是
`continents / erosion / ridges`；**模拟版**（`CwgSimulationNoiseSystem`）没有这些样条，用常量。

## 5. 把四路噪声合成密度

`CwgDensity.compute` 的公式（按源码顺序）：

```
selector = clamp(selectorNoise*selectorFactor + selectorOffset, 0, 1)

low  = lowNoise*lowFactor + lowOffset
high = highNoise*highFactor + highOffset

depth = depthNoise*depthFactor + depthOffset
        if depth < 0: depth *= -0.3
        depth = depth*3 - 2
        depth = clamp(depth, -2, 1)
        if depth < 0: depth /= (2*2*1.4) else depth /= 8
        depth *= 0.2*17/64

height = offsetSpline*heightFactor + heightOffset
variation = |factorSpline|
if height > y: variation *= specialHeightVariationFactor
volatility = variation*heightVariationFactor + heightVariationOffset

density = (low + selector*(high-low) + depth) * volatility
          + height - sign(volatility) * y
```

读法：

1. **selector** 像“混音推子”，在 low 和 high 之间插值；
2. **depth** 先钳到 `[-2,1]` 再按正负两段缩放（**“先钳后分”是契约**，顺序反了会让干燥侧系数落到湿润侧）；
3. **volatility** 取绝对值——负号会让减 y 那一项反过来；
4. 最后 `− sign(volatility) * y`：**Y 是密度的一部分**，这就是为什么 CWG 的地形在垂直方向是“自由”的。

## 6. CWG 的边境之地：穹顶是怎么来的

打开 `farLands` 开关时，坐标**不做折叠**。当坐标越过 2^31：

1. 格点索引（int32）**饱和**、不再增长；
2. 插值权重跑出 [0,1] 的正常范围；
3. 密度在“顶点区”退化成**一张平面**。

结果是：

- 三轴都越过门槛 → 出现**分界平面**（你看到的“穹顶/砖墙”）；
- 竖直频率是水平的一半 → **竖直门槛是水平的两倍**；
- 所以顶点区是**八分体**，不是立方体。

**关掉 `farLands`**：坐标被折回 int32 范围，饱和不发生，地形退化成普通的重复噪声。

> 记住：CWG 的边境之地不是“画出来的”，是 int32 饱和的**几何结果**。

## 7. 流体与含水层

这套实现里：

- `createFluidPicker` 恒返回 `(Integer.MIN_VALUE, AIR)`；
- `createAquifer` 的 `computeSubstance`：`substance > 0 ? null : AIR`。

也就是 **CWG 没有水/岩浆**这一层。要海洋/河流得另外接。

## 8. 精度：两套路线

| 路线 | 类 | 坐标 | 运算 |
| --- | --- | --- | --- |
| double | `CwgNoise → FlowNoise` | `double` | double |
| 高精 | `ExPrecisionCwgNoise → ExPrecisionFlowNoise` | `Int1024` | `Binary1280` |

- 高精版与 double 版**同梯度表、同种子折叠、同归一化**，要求逐位一致；
- `Binary1280`：1252 位精度、指数上界 `2^27-1`；
- `Int1024`：有符号 1024 位整数——这正是为什么能在 1e307 处仍有“地形”；
- 依赖 `love.crysh.long2:Long2:0.2.2`（Maven Central，MIT）；
- 配套：`Dyadic`（任意精度二进制有理数）、`Interval53`（区间）、`TileAnchor`（分块锚点），主要用于优化。

## 9. 为什么要“滑动原点”+ 绝对坐标

CWG 的噪声是**绝对坐标的函数**。要在 1e307 处算它，必须有：

- 能表示 1e307 的坐标（**BigInteger**）；
- 能在 1e307 处有分辨率（**Int1024 / Binary1280**，double 的 ULP 早已大于方块）；
- 而 Minecraft 内部的方块、实体、渲染仍要小坐标（**局部帧**）。

所以 G1.1 的结构是：

```
绝对坐标（BigInteger）→ 采样：CWG 高精（Int1024/Binary1280）
                      → 落块：局部帧（int）
                      → 渲染/存档：局部帧
```

“滑动原点”负责把绝对坐标变成局部；“epoch”保证同一绝对位置在任何帧下得到同一结果。

## 10. 接入 Minecraft 的层次

CWG 只需要替换**密度**这一层：

```
NoiseRouter.finalDensity  ← 换成 CwgDensity（插值包装由 DensityFunctions.interpolated 套上）
其余不变：群系、表层规则、地物、结构、光照、存档
```

- 不加插值包装 → 每方块都算四路八度，成本高两个数量级；
- `createFluidPicker` / `createAquifer` 决定水；
- `NoiseRouter` 是按身份缓存的（每段构造一次）。

## 11. 常见误区

| 误区 | 正解 |
| --- | --- |
| “CWG 就是更精细的原版地形” | 它是另一套生成模型：没有“2D 地表”，地形是三维场 |
| “int32 饱和是 bug” | 是地貌语义，关掉就没有穹顶 |
| “double 就够” | 到 1e53 之后 double 不能区分相邻方块；高精版用 Int1024/Binary1280 |
| “换掉噪声就完事” | 还要决定群系、表层、水、地物、结构由谁提供 |
| “CWG 有海” | 这套实现里流体恒为空气 |

## 12. 术语表

- **密度**：>0 实心，≤0 空气；
- **八度**：一层噪声；**频率**/振幅的组合；
- **selector / low / high / depth**：CWG 的四路噪声；
- **height / volatility**：两条二维形状样条；
- **fold（折叠）**：把超出范围的坐标折回 int32；
- **farLands**：关闭折叠的开关（CWG 的边境之地模式）；
- **Flow Noise**：CWG 用的梯度噪声家族；
- **Int1024 / Binary1280**：高精度坐标 / 高精度浮点容器。
