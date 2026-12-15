# W 线：宽身份（ChunkPos 2048b / SectionPos 2560b）

> 状态：W1 进行中。决策（用户 2026-11-25）：**目标 2^31−1，彻底宽值（对象键，不走打包键）**。前置：C-real 已 closed（≤67,108,863）。
> 原则：每闸门只认实测证据；默认构建与正常世界逐位不变。

## 0. 目标与边界

- 目标：玩家在远 XZ（先到 ±2^31 方块 = int 域上限）可持续游玩：看见、走动、交互、存档重载。
- 身份宽度：持久化身份用 2048-bit（ChunkPos）/ 2560-bit（SectionPos）；**运行时不必全程 2048b**，否则热路径不可接受。
- 非目标：CWG 噪声、远 Y 生成（Y 保持 320，直到 CWG）。

## 1. 现状清点（为什么现在只能到 67M）

| 约束 | 位置 | 现状 |
|---|---|---|
| 方块身份打包 | `BlockPos.asLong` / `BlockPosPackingPatch` | 27+10+27 位，XZ ±67,108,863 |
| 区块合法性 | `ChunkPos.isValid` / `WorldBoundsPatch` | 被我们放宽到 67,108,863 |
| 区段键 | `SectionPos.asLong` / `SectionPosPatch` | 27+27+10，±1.07e9 方块 |
| 交互/更新载荷 | `BlockPos.STREAM_CODEC`（packed long） | 依赖 `asLong`，是 67M 的真正天花板 |
| 实体/方块更新广播 | 远域直发/回退（已修） | 在 67M 内工作 |

关键事实：`ChunkPos.pack()` 本身是 **32+32 位**，int 区块坐标域（±2^31 方块）其实装得下；
真正装不下的是 **BlockPos 把 X/Y/Z 塞进一个 long**。所以 W 的主战场是“方块身份”，不是区块键。

## 2. 三条路线

### A. 远域方块身份外置（推荐）
- `asLong` 在可打包范围内保持原值（默认世界逐位不变）；
- 超出范围时返回**每区块稳定的合成键**，真实 (x,y,z) 存在按 chunk 组织的 side table；
- `BlockPos.STREAM_CODEC` 改为宽载荷（直接写 3×int / varint），客户端同步改；
- 好处：不动 ChunkMap/ticket 的 long 键，改动集中在 BlockPos 与协议；
- 代价：合成键表需要生命周期管理（chunk 卸载/重载）；跨存档持久化靠 side table。

### B. long 键换成值对象（WideChunkPos）
- 把 ChunkMap/tickets/区块缓存全部改成 wide 值对象键；
- 影响 `ChunkPos` 引用点 260 处、`SectionPos` 172 处（STATUS 已统计）；
- 好处：语义最干净、可直达 2048b；
- 代价：工程量大，几乎重写调度层；风险高。

### C. int 域直接放开 + 协议宽载荷
- 只改 `ChunkPos.isValid`/世界边界到 int 域，并把所有打包 long 的**载荷**改成宽格式；
- 内存键仍用 long（区块 32+32 够用），方块键用 A 的外置方案；
- 本质是 A + 区块域放宽，最贴近“可玩”目标。

## 3. 建议：W1 = C 的区块部分 + A 的方块部分

**W1 完成定义（DoD）**
1. 新世界在 x=100,000,000（1e8）可生成、可渲染、可走；
2. 放置/破坏方块与门在 1e8 立即生效；
3. 存档退出重进后，上述方块仍是原状态（重载一致）；
4. 默认世界（0,0 指纹）逐位不变；
5. 客户端/服务端协议一致，无 Network Protocol Error。

**闸门**
- G-W1a：区块域放宽到 int（`ChunkPos.isValid` + 世界边界），1e8 能生成/渲染；方块交互仍可能坏（预期）。
- G-W1b：方块身份外置 + 宽流编解码，1e8 拆/放方块立即生效。
- G-W1c：重载一致性（退出重进），side table 命中。
- G-W1d：默认指纹复核 + 近域回归（0/1e5/1e6）。

## 4. 风险与未决

- 合成键的生命周期与内存上限（长期远域探索会产生多少键）；
- 协议改动必须客户端+服务端同版本，旧客户端不兼容；
- 方块实体/计划刻/结构引用可能各自持有 packed long，需要逐一清点；
- 2048b/2560b 持久化格式的序列化成本（只在存档边界发生，可接受）。

## 5. 决策与当前进度（W1）

- 目标：2^31−1 方块（±2,147,483,647）。
- 身份策略：对象键（`ChunkPos`/`SectionPos`/`BlockPos` 的 equals/hashCode），`pack()/asLong()` 仅保留给网络/NBT/旧 API 桥接。
- **G-W1a 已实施**：`WorldBoundsPatch` 的 `MAX_CHUNK_COORDINATE_VALUE` 67,108,863 → **134,217,727**（=2^31−1 方块 / 16）。\n- **G-W1a 实测通过（2026-11-25，真实客户端，1e8）**：地形渲染、碰撞、走动正常。\n- **G-W1b 已实施**：`BlockPos.STREAM_CODEC`/`FriendlyByteBuf.writeBlockPos/readBlockPos` 改 3×int（幽灵方块、门半截、交互错位消失）；`BlockPos.asLong/of` 远坐标合成键（光照斑纹、红石间歇失效消失）。\n- **G-W1c 已实施（2026-11-25）**：`SectionPos.asLong` 由 27+27+10 改为 **28+28+8**（覆盖 2^31−1 方块，不再需要合成键）；超远结构放置短路（`FarStructureSkipPatch`，避免 WorldGenRegion 越界卡死）；1.2e9 实测通过（渲染含低 Y、碰撞、方块、光照、红石）。\n- 已知限制：1.07e9 以外暂无结构/矿脉（结构放置未宽化）。\n- 下一步：存档退出重进一致性（sidecar/NBT 里的远坐标）、2^31−1 边界 seam、默认指纹回归。
  预期：1e8 可生成/渲染/走动；拆放方块与交互**可能仍坏**（BlockPos 打包仍是 27 位），这是 W1b 的范围。

## 6. 后续（W1b+）

- W1b：方块身份离开 `asLong`——`LevelGetBlockState`/`LevelChunk` 走对象键，`BlockPos.STREAM_CODEC` 改宽载荷；
- W1c：SectionPos 键 27 位不够（2^31 方块需要 2^27 个 section），改对象键/2560b；
- W1d：客户端渲染相机相对偏移（渲染 section 原点用 long 差值）；
- 每步先测 seam（2^31−1 / 2^31 / 2^31+1）与默认指纹。

## 7. 旧的 W0 步骤

1. 用 `ConstantAudit`/引用扫描列出所有 `asLong`/`pack`/`streamCodec` 消费点，产出清单；
2. 选一条最小切片：先做 **G-W1a（区块域 int 放宽）**，用 1e8 实测渲染；
3. 再决定方块身份是走合成键表还是改协议为宽载荷。
