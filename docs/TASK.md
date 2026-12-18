# CWG 高精度收尾（CWGX.01–06）

起点 `2eb3b11`，分支 `integration/2026-12-10`，工作树 `C:\Project-G1.1-merge`。
游戏目录 `26.3-A FarLands` 已装 `farlands-g1-mod-1.1.0-beta.1.jar`（`e4e1c6fe…`），版本 jar 为
wide + continuity identity fork（`116cad8d…`）。
种子 1729，默认主世界、新世界，`mode=vanilla`、`noise=cwg`，结构与并行生成沿用验收 harness
（`generate-structures=true`，`-Dfarlands.worldgen.parallel=false`），视距和模拟距离 4。
探针与临时世界位于忽略目录 `build/cwg-extreme`。本轮只补 CWG 精确路径（`exact_terrain`）的
上限验证与模组内计时；不改 CWG 参考密度公式（CWG.04b 仍 paused），不碰 pre118。

实验前写定的预期：
- X=10^308（超出有符号 1024 位范围）与 X≈Double.MAX_VALUE 的 cwg 区块在 `exact_terrain=true`
  下生成 FULL、无异常、出现 `[CwgExact] first exact sample`、非空气 >0；关闭 exact 时同一
  样本与开启不同（double 路径在 1e307 已退化）。2^1023 两侧同样 FULL、无异常。
- 同一绝对区块换帧（原点 +3 chunk）逐格 **0／98,304**；重复生成哈希相同；负侧 X=−10^308 同判据。
- 存读：flush 停服后复制世界重启，原区块 **0／98,304** 差异、原点持久化、`pathInterp=0`
  且不重新生成地形。
- 计时：记录单区块 TERRAIN 阶段耗时与标记；近域 exact 不进入精确路径（日志无 first exact sample）。

- [x] CWGX.01 上限生成：X=10^308、X≈MAX 的 on／off，加 2^1023 边界两侧；判据见上。
      结果：FULL、无异常；on 非空气 51,196／50,894／50,117／49,882，off 全空气；证据
      `build/cwg-extreme/extreme-results.json` 与各 `worlds/<name>/console.log`。
- [x] CWGX.02 换帧／确定性／负侧：X=10^308、≈MAX 换帧 0／98,304，复跑哈希相同，X=−10^308 判据
      同上。结果：全部 0／98,304；负侧 on 51,175 非空气，负 MAX 49,808。
- [x] CWGX.03 存读：X=10^308 与 ≈MAX 的 flush 停服重载 0／98,304，原点持久化，`pathInterp=0`；
      证据 `build/cwg-extreme/reload`。
- [x] CWGX.04 模组内计时：cwg near off 2,654.14 ms／on 2,703.26 ms（未触发精确路径）、far-on
      3,921.49 ms、1e307-on 4,394.57 ms、10^308-on 4,396.86 ms、MAX-on 5,168.40 ms；
      证据 `build/cwg-extreme/bench/results.json`。
- [x] CWGX.05 有符号 1024 位范围外语义：确认走 BigDecimal 任意精度、不拒绝、int32 饱和不变；
      未发现错误，无需改代码。`:mod:build :patcher-cli:build frameCoordinateCheck` 重跑通过
      （首轮为 ET.05 同类的 Windows 临时目录清理瞬断），构建件哈希仍 `e4e1c6fe…` 与安装件相同。
- [x] CWGX.06 台账与文档：`docs/STATUS.md` 记录 CWGX.01–06；USAGE(.en)、CONFIG(.en)、
      PRECISION-SAMPLING、README、README.zh-CN 的已知限制已同步。
