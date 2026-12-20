# AGENTS.md

> Version 1.1.0 (authority: repo-root VERSION)

Working rules for any agent or contributor on this project.
These are binding. Violations waste time and produce wrong experimental results.

## R7 — Consequence descriptions must be factual

Do not use words more severe than the actual phenomenon (e.g. "CPU burned
up"). Write: CPU saturation / high CPU usage / chunk desync / data
corruption. Exaggeration devalues the real red lines.

## R8 — Be rigorous and strict

- Write expected results before an experiment; check them after.
- Never deploy on a failed build.
- One variable per round.
- Verify the code is actually running first (version marker, flush, logs).
- Switch to measurement after two failed theories.
- Log shared state before touching it.
- Public repo: only usable code is committed.

## R9 — Deep terrain-generator debugging domain (noise / DF level)

Before any experiment: baseline first (fixed seed, fixed coordinates, version
marker, terrain stats); fresh world only; one variable per round; expectation
before run; data-based conclusions; numbered records. Conclusions from
experiments violating any of these are void.

## R10 — Respect external records

Never claim to overturn, correct or refute community or official records
(e.g. the Minecraft Wiki). Every result is "a specific result under specific
experimental conditions" and must state those conditions. No "more accurate"
claims.

## R11 — No half-finished workstreams (the G2 lesson)

G2 rotted because new tracks were opened while old ones were still half-built;
the half-built pieces stacked into a mess. This is binding:

- Every workstream is in exactly one of three states: **closed** (with verified
  acceptance evidence), **paused** (with a written boundary and a restart
  condition), or **in progress** (actively worked this round).
- Before starting or resuming a new workstream, the previous one must be
  **closed** or **paused with its boundary written down**. There is no fourth
  state; "we'll come back to it" without a boundary is a violation.
- There is exactly one status ledger, `docs/STATUS.md`. Any state change is
  committed together with the code change, not in a separate later doc.
- A debug renderer, probe, or one-off harness is **not** a deliverable. It must
  be labeled as a probe in the ledger and either removed or promoted to a real
  path; leaving it as an implied feature is a violation.
- Write the definition of done and the acceptance evidence before starting.
  "Mostly works", "looks plausible", or "code exists" do not close a stream.

## R13 — 自动化任务执行协议（agent-driven work）

当人类明确要求“执行/做完/修掉”（而不是“给方案/评估”）时，采用本协议。
本协议与 R8/R9/R11 不冲突：证据要求照旧，但**不允许把“记录与汇报”当成收工点**。

1. **先建清单**：把任务拆成可勾选的步骤写进 `docs/TASK.md`（新建或覆盖本轮内容），
   每步附带判据（构建通过 / 测试数据 / 日志样例）。
2. **持续执行**：一轮调用内尽可能完成全部步骤；**禁止**每完成一步就返回等待确认。
   只有下列情况允许停：① 需要人类决策（例如两个方案互斥且影响产品行为）；
   ② 被外部阻塞（额度、缺少凭据、无法复现）；③ 清单全部勾完。
3. **阻塞时的最小动作**：先尝试替代路径并记录尝试；仍不行则在 `docs/TASK.md` 里标注
   `BLOCKED: <具体原因>`，然后**继续做清单里不依赖它的下一步**。
4. **收工标准**：清单全勾 + 构建通过 + 关键证据留在 `docs/STATUS.md`；
   最后才写总结，总结里给出清单的勾选状态。
5. **一次只改一个变量仍然有效**（R8），但“一个变量”指实验变量，不是“一次只能做一步”。

## The five iron rules (project history)

1. Establish the domain ledger before touching anything.
2. Verify the code actually runs (flush, no deploy on build failure, version
   line, jar marker).
3. After two failed theories, stop theorising and measure.
4. One variable per round.
5. Log shared state in the first round.

## Key facts

- **本分支（`migration/moving-origin-int`）的现行架构是滑动原点 + 局部帧**：
  绝对地址用 `Address(BigInteger x,y,z)`（section 单位）；vanilla 只见
  `local = absolute − origin*16`，安全域 ±30,000,000 方块；切帧事务迁移所有以
  坐标为键的容器（ChunkMap 三表、DistanceManager、票据、光照、BE、POI、计划 tick、
  结构键、实体）；存档写绝对坐标，零帧走原版路径。
- 远域生成使用**插值 + 绝对坐标传播**，逐点 raw 采样已删除（2026-12-02）。
- 噪声模式 `pre118` / `post118` / `mc263` / `mc263_debug` / `cwg`、`exact_terrain`
  精确采样（默认关）、可移动的 384 高度 Y 窗口与解锁模式（`-Dfarlands.unlock=true`）
  已实现，验收与限制见 `docs/STATUS.md` 与 `docs/CONFIG.md`。
- 2048/2560 宽键方案与“epoch / 归档搬迁”均已放弃；C2ME 式并行 worldgen 已移植但
  **默认关闭**（`-Dfarlands.worldgen.parallel=true` 可开）。
- 上述事实优先于本文件旧版本里的表述。
- Fork jar must be identity-patched (wide + continuity) and
  kept in sync with the mod's patch set. Mismatch = double conversion.
- Config sources: the global template `config/farlands-g1.properties`
  (auto-created at init) and the per-world `farlands.properties` (set on the
  create-world FarLands tabs, or edited outside the game), with
  `-Dfarlands.<key>=<value>` JVM overrides on top. Invalid or unreadable
  values abort the world load by design (`POLICY VIOLATION` ->
  `FarConfig.ConfigException`, normal crash report + shutdown sequence).
  A world config that still carries a retired epoch key is rejected the same
  way; old worlds are not migrated.
- **H1 / GeneratorLab（generatorlab 分支）**：桌面 `editor/`（Electron，三层 Tune/Template/Author）、
  纯 Java `generatorlab-api`/`generatorlab-core`、H1 世界键 `noise=generatorlab` +
  `generatorlab.generator=<id>`（冻结包在 `<world>/generatorlab/<id>/`，绑定 `bound.json`）、
  独立导出 `generatorlab-standalone`/`generatorlab-clean-rig`。设计见 `docs/GENERATORLAB.md`，
  状态与证据见 `docs/STATUS.md` GL.*；v1 只做 density/portable，paused 项（CWG 模板、黑盒节点、
  安装包、错误版本/重复模组试次）边界写在 STATUS。
- **H1 v2（2026-12-20，in progress）**：`noise=lab:<id>@<bundleHash>` 统一 provider；exact/portable
  并行精度（`ExactGradientNoise`/`ExactMath`，模板与节点图 exact）；版本库
  `<versionDir>/generatorlab/packages/<id>/<hash>/` + 世界快照；通用 `generatorlab_runtime`
  1.1.0 读取同一 neutral 包。定稿 `docs/GENERATORLAB-V2.md`，清单 `docs/TASK.md` GL2.*，证据
  `docs/STATUS.md` GL2.*。边界：H1 1e307 全方块状态非帧无关（其他世界生成阶段）；exact 4 八度
  probe 在原版 runtime 因慢被 watchdog 杀，未完成普通坐标域逐格验收。
- Push only when the user's proxy is on; the user controls it.
- Before any GPT/Codex call, verify TCP `127.0.0.1:17891` is reachable and use
  `tools/run-codex.ps1`; if the proxy is down, do not invoke Codex or any external GPT endpoint
  directly (the user's account-ban risk).
- Chinese files: use read/write/edit tools, never PowerShell
  Get-Content/Set-Content. Fork copies need UTF-8 BOM.

## References

- Player safety red lines R1-R6: `docs/USAGE.md` (zh) / `docs/USAGE.en.md` (en)
- Canonical home of R7-R12 and the five iron rules: this file
- Workstream ledger (single source of status): `docs/STATUS.md`
- Config reference + presets: `docs/CONFIG.md` / `docs/CONFIG.en.md`
- Roadmap and lessons: `temp/ROADMAP.md` (archived)
- Review: `temp/REVIEW.md` (archived)
