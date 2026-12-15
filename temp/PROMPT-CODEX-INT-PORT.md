你在 `C:\Project-G1.1-moving-origin-int`（新 worktree，分支 `migration/moving-origin-int`，基座 `2cd422f`）工作。不 push、不启动游戏、不改其它工作区。

## 背景（重要）

我们决定放弃“全局 long 化”，改为**滑动原点 + 局部坐标**：玩法层用小整数，绝对坐标只出现在存档与生成边界。
基座 `2cd422f` 是 int ABI，且已在 1.2e9 实测渲染/交互/光照/红石全通过。

源参考（**只读**）：`C:\Project-G1.1-moving-origin`（那是 long 化的旧分支，里面有可复用的独立组件）。

## 本轮任务：把三个独立组件移植到 int 基座，并接上 tick

1. **复制**（保持包名/行为，去掉对 long 的唯一依赖）：
   - `mod/src/main/java/com/farlands/g1/window/MovingOrigin.java`（纯 JDK，直接用）
   - `mod/src/main/java/com/farlands/g1/window/Section.java`
   - `mod/src/main/java/com/farlands/g1/window/MovingOriginColumnLoader.java`
   - `mod/src/main/java/com/farlands/g1/window/storage/*`（`RegionKey`、`FarSectionStore`、`PermanentChunkAddress`、`MovingOriginStorage`）
   - `tools/window/MovingOriginTest.java`、`tools/window/StoreRoundtripTest.java`
   - `mod/build.gradle` 的 scalarwide 依赖（`mavenLocal()` + `implementation` + Loom `include`）
2. **tick 接入**：新建 `MovingOriginTickMixin`，注入 `ServerLevel.tick(BooleanSupplier)` 的 HEAD；单人房主 level 每 tick 提交原点。
   - **只用 int**：`player.blockPosition()` 的 `getX()/getY()/getZ()` 直接是 int，不要再引入 `Vec3iLongAccessor`。
   - 跨段时打印 `[MovingOrigin] ... entered/left`，与旧分支同格式。
3. **列加载**：把 `MovingOriginColumnLoader` 接进同一次 tick 提交（同旧分支逻辑：按列去重、每 tick ≤8 列、600 tick 超时）。默认开启。
4. **存档**：`MovingOriginStorage` + `SerializableChunkData` 双写逻辑照搬，但 `PermanentChunkAddress` 用 `BigInteger(origin) + BigInteger(localChunk)`，不要再从 `ChunkPos` 读 long。

## 必须删除/不引入

- 不要引入 `Vec3iLongAccessor`、`getLongX`、`ChunkPos.xLong` 等 long 化依赖。
- 不要复制旧分支的 `FarHorizontalBoundsMixin`（int 基座不需要；如果 2^31−1 处边界确实拦，再单独处理）。
- 不要改 `widesrc-typed/`、不要动 patcher。

## 验证

- `.\gradlew.bat :mod:compileJava` 必须通过（本机跑，JDK 25；沙箱里跑不了 Gradle，别试）。
- `tools/window/MovingOriginTest.java` 与 `StoreRoundtripTest.java` 能用 JDK 直接跑通。
- 报告：新增/修改文件、你删掉了旧分支的哪些依赖、编译与测试输出、下一轮建议。不要提交 git。
