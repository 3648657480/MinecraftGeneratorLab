# 生成器选项（5 噪声 + 正交轴）

> 2026-11-18 设计记录。当前可用选项见 [CONFIG.md](CONFIG.md)，实现与验收见 [STATUS.md](STATUS.md)。
> 依据：用户 2026-11-18 决策（"5 选项"）；R10：外部现象起点只作特定条件记录，不作更正/优劣判断。
>
> **2026-12-15 状态**：`pre118`、`post118`、`cwg` 已实现，`mc263` / `mc263_debug` 已有；
> 精确采样以 `exact_terrain` 开关落地。§2 的正交轴与 §3 的预设是原设计记录，当前实现以
> `noise` + `exact_terrain` + 窗口/宽度选项为准，见 `CONFIG.md` 与 `STATUS.md`。

## 1. 噪声（`noise`）——决定"用哪套数学"

| 值 | 语义 | 现象起点（按其定义） | 实现来源 | 现状 |
|---|---|---|---|---|
| `pre118` | 1.17− 经典噪声 | 12,550,824（经典边境之地） | 自己实现；CWG 可作参考但非逐位 | **已做** |
| `post118` | 1.18–26.2 noise router | 大坐标 double 量化线（"64 位线"） | `C:\Project-G1`（26.2，只读参照） | **已做** |
| `mc263` | 26.3 float 密度管线 | 26.3 自身现象 | 当前代码 | **已有**（= 现 `mode=vanilla`/`aligned` 的底） |
| `mc263_debug` | 26.3 + 官方旗标（`MC_DEBUG_ENABLED` + `MC_DEBUG_ENABLE_FARLANDS`：跳折返、关流体） | 官方 like | 当前代码 | **已做**（`noise=mc263_debug`，需旗标） |
| `cwg` | CubicWorldGen 八度噪声 | CWG 自身的（2^31 后格点冻结→穹顶/平板） | `infs-noise` 移植（MIT） | **已做** |

说明：
- `mc263` 与 `mc263_debug` 是**同一算法**的两个状态，不是两种噪声；拆开是为了保留 A/B 参照。
- "64 位边境之地"是精度线（double 量化），不是新的整数宽度；`post118` 的实现仍是同一套 router。
- `cwg` 独立于 `pre118`：它是 CWG 自己的算子顺序与哈希，不承诺逐位复刻原版经典噪声。

## 2. 正交轴（只在引擎组开放）

| 轴 | 键（拟定） | 值 | 默认 | 依赖/限制 |
|---|---|---|---|---|
| 坐标身份 | `identity` | `local` / `wide2560` | `local` | `wide2560` 需要打了 wide2560 的 jar |
| 采样精度 | `sampling` | `float` / `double` / `wide1280` | `double` | `wide1280` 需要 `identity=wide2560` + vendor 1280 容器 |
| 垂直域 | `y_domain` | `dimension` / `window` | `dimension` | `window` 需要 `identity=wide2560`（Y-C） |

## 3. 两组预设（对外只暴露这两组，高级轴折叠）

**参照组（复现现象；必须 local + 原生精度，禁止 wide/1280/window）**

| 预设 | 等价组合 |
|---|---|
| `ref_pre118` | `pre118` + local + double + dimension |
| `ref_post118` | `post118` + local + double + dimension |
| `ref_mc263` | `mc263` + local + float + dimension（现 `mode=vanilla`） |
| `ref_mc263_debug` | `mc263_debug` + local + float + dimension（现 `mode=native`） |

**引擎组（修地形；允许宽身份/高精度/窗口）**

| 预设 | 等价组合 | 现状 |
|---|---|---|
| `wide_mc263_double` | `mc263` + wide2560 + double + dimension | P2a 已有（opt-in） |
| `wide_mc263_1280` | `mc263` + wide2560 + wide1280 + dimension | 等 P2c |
| `wide_mc263_y` | `mc263` + wide2560 + double + window | 等 Y-C2 |
| `wide_cwg_1280` | `cwg` + wide2560 + wide1280 + dimension | 等 CWG |

## 4. 合法性与校验

1. 参照组出现 `identity≠local`、`sampling=wide1280`、`y_domain=window` → **POLICY VIOLATION**（A/B 对照被污染）。
2. `wide1280`、`window` 缺 `identity=wide2560` → POLICY VIOLATION。
3. `mc263_debug` 与 JVM 官方旗标必须一致：有旗标而 `noise≠mc263_debug` → 中止；`noise=mc263_debug` 而无旗标 → 中止（沿用现有 native 规则）。
4. `cwg`/`pre118`/`post118` 未实现前，配置出现这些值 → `POLICY VIOLATION`（"not implemented yet"），不静默回退。

## 5. 与现有 `mode` 的关系（过渡）

当前 `mode = vanilla | native | aligned`。过渡映射：

| 现 `mode` | 新模型 |
|---|---|
| `vanilla` | `ref_mc263` |
| `native` | `ref_mc263_debug` |
| `aligned` | `wide_mc263_*` 的底（取决于 identity/sampling/y 轴） |

迁移策略（等 `noise` 键落地时）：
- 读旧世界配置：`mode` 存在则映射到新模型并**写回**新键；`mode` 保留为只读别名一个版本，之后删除；
- 旧世界不迁移的既有政策不变（epoch 键仍直接拒绝）。

## 6. UI

设置屏四组：`noise`（5 值）/ `identity` / `sampling` / `y_domain`；参照组选中时后三组置灰并显示"参照态固定"；引擎组才可编辑。预设下拉使用 §3 的两组名字。

## 7. 未决/依赖

1. `pre118`：自写还是参考 CWG 重写？需要单独立项（与 `cwg` 的关系要先定）。
2. `post118`：从 `C:\Project-G1`（26.2）对照移植的工作量评估未做。
3. `sampling=double` 在 26.3 上目前只做了坐标原点注入（P2a），float→double 的逐位语义恢复未做。
4. `wide1280` 依赖 scalarwide `mc.fp.Binary1280` vendor（见 `docs/SCALARWIDE-B1280-BUDGET.md`）。
5. `y_domain=window` 的生成扩界/Y-C2 未做（Y-C1 只做存储/band 持久化）。
