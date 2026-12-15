你在 `C:\Project-G1.1-moving-origin-int`（worktree，分支 `migration/moving-origin-int`，HEAD `00d4ca6`）工作。不 push、不启动游戏、不改其它工作区。

## 现状

- int 基座（SectionPos 28+28+8、`getX()I`），正常世界与 1.2e9 已实测无退化。
- `MovingOrigin` 窗口与 tick 提交已接入；原点以 **16 方块对齐的 section（= chunk）** 为单位。
- 存储侧：`FarSectionStore` + `PermanentChunkAddress(origin, localChunk)` 已可用并测试。

## 本轮任务：坐标框架 + 独立测试（不接游戏）

1. 新增 `com.farlands.g1.window.LocalFrame`：
   - 持有原点 `MovingOrigin.Address`（section 单位，BigInteger）；
   - 提供成对转换，全部用 `long`/`BigInteger`，**禁止静默截断**：
     - `long blockXFromLocal(int localBlock)` / `int localBlockX(long absoluteBlock)`（同理 Y/Z，Y 不参与水平偏移）
     - `long chunkFromLocal(int localChunk)` / `int localChunk(long absoluteChunk)`
     - `long sectionFromLocal(int localSection)` / `int localSection(long absoluteSection)`
   - 越界（结果超出 int 范围）必须抛带完整数值的异常；
   - 切换原点时提供 `LocalFrame withOrigin(Address newOrigin)`。
2. 新增 `tools/window/LocalFrameTest.java`（纯 JDK，可直接 `java` 跑）：
   - 往返：任意 `|absolute| ≤ 2^31−1` 的方块坐标，`local = abs - origin*16`，再转回必须逐位相等；
   - 正负原点、正负局部坐标、边界值（0、±1、2^31−1）；
   - 越界必须抛异常（例如原点在 10^12 时，localBlock 超出 int）；
   - 原点切换：`newFrame = oldFrame.withOrigin(new)`，同一绝对坐标在新旧框架下的 local 差 = `(oldOrigin - newOrigin)*16`。
3. **不要**修改任何游戏行为、不要写 Mixin、不要动 `MovingOriginTickMixin`。

## 约束

- 只用 int/long/BigInteger，不引入新依赖。
- 每次转换都要有明确语义（用注释写清“参数是局部还是绝对”）。
- 测试必须覆盖负坐标（Java 的 `/` 与 `>>` 对负数不同，禁止用除法代替 section 换算）。

## 交付

新增文件、测试输出、下一轮（把玩家位置接进 LocalFrame）的建议。不要提交 git。
