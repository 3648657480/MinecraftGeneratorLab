# 实机测试指南（三状态 / 冲突 halt / 矩阵）——2026-09-30

> 原则（R8）：每项**先看"预期"再看实际**；不符就记录（截图/日志）并回报。
> 本轮改动清单见文末。

## 准备

1. **重启游戏**（mod 已重新部署；fork jar 未变）。
2. 测试**用新世界**：`mode` 只影响**新生成**区块，旧区块不会变。
3. 创建世界时："地形"页需要先勾选 **"我已阅读手册…"**，模式下拉框才可用。
4. 日志位置：`D:\Minecraft\.minecraft\versions\26.3-Fabric 0.19.5\logs\latest.log`
5. `/realtp` 需要作弊开启（世界创建时允许作弊）。
6. **vanilla 模式下 `/realtp` 会被拒绝**（提示"epoch 已禁用"）——这是预期；该模式用原版 `/tp`。

## 测试 1：三状态（核心）

新建 3 个世界，创建时在"地形"页选不同 mode（或建好后改 `<存档>\farlands.properties` 的 `mode=` 再重进）：

| # | mode | 做什么 | 预期 |
|---|---|---|---|
| **0** | — | 打开**创建世界**界面 | 出现 **3 个新页签**（世界/地形/测试）；"地形"页含 `mode` 下拉框；页签内容需勾"我已阅读手册"后可用 |
| 1a | `vanilla` | 出生点转一圈；再 `/realtp 9007199254740992 100 0`（三态都这样去远处） | 远处 = **普通地形**（无任何边境现象，与出生点同款正常生成） |
| 1b | `native` | `/realtp 9007199254740992 100 0` | **官方 Like = 空地形**（实测 ≥~2.9M 起全空；见 PORT §17.12。若你们有条纹的实测点请提供坐标再复现） |
| 1c | `aligned` | `/realtp 9007199254740992 100 0` | 与现在的 C 一致（现象在、起点 ~1.18e21 那套） |

建完后看一眼 `<存档>\farlands.properties` 里 `mode=` 是否 = 你选的（✓/✗）。  
三态用**同一个** `/realtp` 到达远处（epoch/relocation 是三态共用基础设施）；区别只在**远处的地形**。  
1a 若在远处看到**任何**边境现象 → 立刻告诉我（那是注入泄漏 bug）。

## 测试 2：native ≡ 官方 4 旗标（推荐）

1. 再建一个 `mode=native` 的世界（或复用 1b，同种子同坐标）；
2. 在 PCL 给该启动配置加 4 个 JVM 参数（文末原样）；
3. 与不带参数的 `native` 世界**同坐标对比**。

- 预期：**完全一致**（一个方块都不差）。
- ⚠️ 只有世界也是 `mode=native` 时才允许开这些参数；否则见测试 3。

## 测试 3：冲突中止（fail-fast）

1. PCL 加最小参数：`-DMC_DEBUG_ENABLED -DMC_DEBUG_ENABLE_FARLANDS`；
2. 进一个 `mode=aligned`（或 `vanilla`）的世界。

- 预期：**世界加载被拒绝**（故意中止，不是崩溃 bug）：先见正常崩溃报告（含
  `FarConfig$ConfigException`）与关停日志，之后游戏退出；`logs\latest.log` 搜 `POLICY VIOLATION`，
  应见 `official JVM flags are ON ... mode='aligned'...`。
- 出路：去掉 JVM 参数，或把该世界改成 `mode=native` → 正常进入。

## 测试 4（可选）：JVM 覆盖与 UI

- `-Dfarlands.mode=vanilla` 应覆盖世界文件里的 `mode`（不动文件也能全局切换）；
- 创建世界"地形"页的下拉框可选三值，且选完后世界文件 `mode=` 跟着变。

## 测试 5（可选，重要）：A 态 = 纯原版？

- 用版本列表里的 **`26.3-A 原版`**（干净 jar、无 mod、无参数）去同样远处（原版 `/tp ...`）；
- 与 1a（`mode=vanilla`，fork jar+mod）对比。

- 预期：**两者一致**（都是"原版行为"）。
- 若不一致、或 `26.3-A 原版` 出了边境现象 → **立即记录回报**（前者=我们 fork jar 远域有残留差异；
  后者=原版行为与认知不符，属排查信号）。

## 不用实机测

- `mat=` 矩阵浮雕：无头测试台指纹（游戏内不可见），已无头验证（`PORT-26.3.md` §17.8）。

## 记录表（照填）

| 测试 | 世界/mode | 坐标 | 实际看到 | 截图/日志 | 判定 |
|---|---|---|---|---|---|
| 1a | | | | | |
| 1b | | | | | |
| 1c | | | | | |
| 2 | | | | | |
| 3 | | | | | |
| 5 | | | | | |

## 官方 4 个 JVM 参数（原样）

```
-DMC_DEBUG_ENABLED
-DMC_DEBUG_ENABLE_FARLANDS
-DMC_DEBUG_DISABLE_LIQUID_SPREADING
-DMC_DEBUG_DISABLE_FLUID_GENERATION
```

## 本轮改动清单

- **代码（10 文件）**：`FarConfig`（`mode` 键/默认值/校验/冲突 halt）、`FarProjection`（vanilla 门控
  `setEpoch`）、`WorldDraft`（键表）、`FarLandsTerrainTab`（模式下拉框）、`MinecraftServerTestGenMixin`
  （`mat=` 矩阵）、`RealTpCommandMixin`（vanilla 提示）；新增 4 个 mixin：
  `GradientNoiseNativeMixin` / `FlowingFluidNativeMixin` / `AquiferFluidNativeMixin` /
  `NoiseBasedChunkGeneratorFluidNativeMixin`；`farlands-world.mixins.json` 注册。
- **文档（4）**：`CONFIG.md` / `CONFIG.en.md`（§1.10 `mode`）、`THREE-STATES.md`（重写为配置版）、
  `PORT-26.3.md`（§17.6–17.8）。
- **工具/目录**：+`tools/make-vanilla-control.ps1`；−`tools/make-abc.ps1`；−`26.3-B 原生调试` 版本目录；
  留 `26.3-A 原版` 作对照。
- **提交**：`2636dcf`（配置切换+验收）、`9c07958`（矩阵+冲突 halt）；`7ec091b` 为已废弃的分版本方案。
