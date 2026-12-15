你在 `C:\Project-G1.1-moving-origin-int`（worktree，HEAD `d8c92ef`）工作。不 push、不启动游戏、不改其它工作区。

## 参考（只读）

`C:\Project-G2\mod\src\main\java\com\farlands\g2\` 下这些文件是已验证过的同类实现，先读再动手：

- `mixin\NoiseChunkFarDensityMixin.java`
- `runtime\SurfaceWide.java`、`mixin\SurfaceSystemWideOriginMixin.java`
- `mixin\AquiferComputeWideMixin.java`、`runtime\FarAquiferHelper.java`
- `runtime\RealContext.java`、`runtime\ClimateWide.java`
- `docs\WIDE-CORE-TECH.md` 的 §1

G2 是 26.2，**签名必须用本机 26.3 jar 的 `javap` 重新核对**，不要照抄。

## 本轮：M5-lite —— 远域生成走精确坐标

目标：**远域 chunk 的密度/表层采样使用真实绝对坐标**，不要求把 `DensityFunction`/`DensityVolume` 的 int ABI 迁移。

### 必须完成

1. **远域判定**：用现有 `FarProjection`/`FrameCoordinates` 判断当前 chunk 是否为“远域”（绝对块坐标超出 int 安全域，或帧原点非零）。近域必须走原版路径，逐位一致。
2. **`NoiseChunk` 远域采样**：移植 G2 的 `NoiseChunkFarDensityMixin` 思路——远域 chunk 绕过插值格点，用真实 long 坐标直接采样 router 的 finalDensity（26.3 的字段/方法名以 `javap` 为准）；近域不动。
3. **表层规则**：移植 `SurfaceWide` 上下文（`SurfaceSystem.topMaterial` 生命周期内发布绝对 X/Z），并让读噪声条件的地方取到它；26.3 若已改名（例如 `MaterialSystem`/`MaterialRuleContext`），按实际结构适配——注意我们分支里这两个类**没有源码覆盖**，所以只能靠 mixin。
4. **Aquifer**：本分支已有 `FarAquiferHelper` 与 patcher 的 `AquiferContextPatch`/`AquiferLatticePatch`，先确认它们是否已经覆盖远域；缺什么补什么，不要重复实现。
5. **开关**：`-Dfarlands.widegen.raw=true` 默认开；关闭时行为与现在完全一致。

### 约束

- 近域行为逐位不变（这是硬要求）。
- 不改 `DensityFunction`/`DensityVolume` 签名，不做 120 个实现的迁移。
- 不改客户端/包格式/存档。
- 编译必须通过（我跑 Gradle）。
- 若 26.3 的 `NoiseChunk` 结构导致“绕过插值”无法在 mixin 层实现，停下说明，并给出替代（例如只在 `computeSubstance`/`forIndex` 入口替换坐标）。

## 交付

每处改动的 26.3 `javap` 依据、远域判定的阈值、改动文件、与 G2 实现的差异、下一轮验证方式。不要提交 git。
