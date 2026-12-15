**只改缓存键不够。** 两份 worktree 内的 26.3 Loom JAR 经 `javap -p -c` 核对，下列偏移一致。未改代码，未运行生成实验。

1. **缓存结构。** `NoiseChunk.<init>@105–114` 启用缓存并绑定 `cachingSamplers`，`DensitySamplerSet.sampleValue@2–11` 转发给绑定 sampler。`
SamplerContext` 每个 cache ID 有一格 `(volume, buffer, valueKey, value)`。`sampleVolumeCached@38/87/98` 比较含 int 起点的 `DensityV
olume`、填充、复制。`sampleValueCached@30/89/129` 用 `BlockPos.asLong` 打包 int 坐标，亦可查体积缓冲，未命中回写。`InterpolatedFunction$Sampler.sa
mpleWithBlockStep@8–76/178–233/299–483` 用 int 边界算格点、批量采角点，再按相对索引读八角点。

2. **坐标契约。** `InterpolatedFunction$Sampler.sampleValue@5/15/26/93` 还用 int 坐标决定格相位和角点体积。保留有界局部 int，给每个 worker 的绑定上下文固定绝对
帧，缓存不跨帧复用，点键须无碰撞。原点不与格宽对齐时，按绝对 `floorMod` 校相位，覆盖边界角点。拆开绝对坐标传播与 raw 开关，恢复批采、插值和缓存。

3. **近域逐位。** 保留 `sampleVolume@106/148` 的分支及 `fillCell@154–237/299` 的 lerp 顺序和 float 写入。点采另保留 `sampleValue@55/251` 的直采和 
`lerp3`。同帧核对缓存命中轨迹及密度原始位、区块哈希。

4. **绝对坐标入口。** `NoiseFunction$Sampler.sampleValue@5/22`、`ShiftNoiseFunction$ShiftB$1.sampleValue@6/14` 已桥接 X/Z。`NoiseFu
nction$ShiftedXyzSampler.sampleVolume@73/99` 仍直接把 int 转 double，批采也须接桥。`MaterialRuleContext.getMinSurfaceLevel@87/122` 的
批采和点采都须带帧。`Aquifer$NoiseBasedAquifer.computeSubstance@243` 的位置随机须用绝对格坐标播种。缓冲索引、块写入和未平移 Y 可保留 int。

5. **实施与验收。** 先录固定种子、坐标、新世界、运行标记和地形统计，再逐轮验近域零差、±2³¹ 两侧及同址换帧、最后测性能。远域角点对 raw ≤4 float ULP，体素对独立绝对坐标插值参考 ≤4 ULP，另报告对 raw 
的最大误差、P99 和符号翻转率。`sampleWithBlockStep@233/483` 表明格内误差含算法差，不能承诺仅有舍入差。预热后同配置生成耗时 P50/P95 均 ≤原版 1.5 倍，再默认关闭 raw。

brief 的 128 点和 32 倍不成立：`sampleWithBlockStep@117–177` 会补末端角点，4×8×4 步长的对齐 section 单独采是 5×3×5 点。`generateRaw` 本身只绑定上下文，逐点化
和跳过插值由 mixin 执行。现有桥是 X/Z 的 long→double，不能据此承诺无限地址采样。
tokens used
76,805
**只改缓存键不够。** 两份 worktree 内的 26.3 Loom JAR 经 `javap -p -c` 核对，下列偏移一致。未改代码，未运行生成实验。

1. **缓存结构。** `NoiseChunk.<init>@105–114` 启用缓存并绑定 `cachingSamplers`，`DensitySamplerSet.sampleValue@2–11` 转发给绑定 sampler。`SamplerContext` 每个 cache ID 有一格 `(volume, buffer, valueKey, value)`。`sampleVolumeCached@38/87/98` 比较含 int 起点的 `DensityVolume`、填充、复制。`sampleValueCached@30/89/129` 用 `BlockPos.asLong` 打包 int 坐标，亦可查体积缓冲，未命中回写。`InterpolatedFunction$Sampler.sampleWithBlockStep@8–76/178–233/299–483` 用 int 边界算格点、批量采角点，再按相对索引读八角点。

2. **坐标契约。** `InterpolatedFunction$Sampler.sampleValue@5/15/26/93` 还用 int 坐标决定格相位和角点体积。保留有界局部 int，给每个 worker 的绑定上下文固定绝对帧，缓存不跨帧复用，点键须无碰撞。原点不与格宽对齐时，按绝对 `floorMod` 校相位，覆盖边界角点。拆开绝对坐标传播与 raw 开关，恢复批采、插值和缓存。

3. **近域逐位。** 保留 `sampleVolume@106/148` 的分支及 `fillCell@154–237/299` 的 lerp 顺序和 float 写入。点采另保留 `sampleValue@55/251` 的直采和 `lerp3`。同帧核对缓存命中轨迹及密度原始位、区块哈希。

4. **绝对坐标入口。** `NoiseFunction$Sampler.sampleValue@5/22`、`ShiftNoiseFunction$ShiftB$1.sampleValue@6/14` 已桥接 X/Z。`NoiseFunction$ShiftedXyzSampler.sampleVolume@73/99` 仍直接把 int 转 double，批采也须接桥。`MaterialRuleContext.getMinSurfaceLevel@87/122` 的批采和点采都须带帧。`Aquifer$NoiseBasedAquifer.computeSubstance@243` 的位置随机须用绝对格坐标播种。缓冲索引、块写入和未平移 Y 可保留 int。

5. **实施与验收。** 先录固定种子、坐标、新世界、运行标记和地形统计，再逐轮验近域零差、±2³¹ 两侧及同址换帧、最后测性能。远域角点对 raw ≤4 float ULP，体素对独立绝对坐标插值参考 ≤4 ULP，另报告对 raw 的最大误差、P99 和符号翻转率。`sampleWithBlockStep@233/483` 表明格内误差含算法差，不能承诺仅有舍入差。预热后同配置生成耗时 P50/P95 均 ≤原版 1.5 倍，再默认关闭 raw。

brief 的 128 点和 32 倍不成立：`sampleWithBlockStep@117–177` 会补末端角点，4×8×4 步长的对齐 section 单独采是 5×3×5 点。`generateRaw` 本身只绑定上下文，逐点化和跳过插值由 mixin 执行。现有桥是 X/Z 的 long→double，不能据此承诺无限地址采样。