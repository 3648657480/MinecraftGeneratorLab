# pre118 独立探针

探针复现 Beta 1.7.3 主世界基础密度路径。低、高限制噪声各 16 个八度，选择噪声 8 个八度，另外保留 10 和 16 八度的地形尺度及深度场。使用 Java Random 初始化旧梯度采样器的置换表，保留旧批采样的 2D 特例及 Y 晶格缓存。温度和湿度固定为 0.8 与 0.4，便于隔离噪声行为。密度按 4×8×4 格点插值，正密度视为固体。输出是最高固体方块的 **Y 坐标**，-1 表示整列无固体。统计发生在表层替换、洞穴、结构和液体处理之前。

## 构建与扫描

在仓库根目录用 JDK 21 运行。将输出目录设为新的目录以便保留各轮证据。

```powershell
javac -Xlint:all -d build/pre118-spike/classes tools/pre118-spike/Pre118Spike.java
java -cp build/pre118-spike/classes Pre118Spike classic 1729 12550824 0
java -cp build/pre118-spike/classes Pre118Spike folded 1729 scan > build/pre118-spike/folded.csv
java -cp build/pre118-spike/classes Pre118Spike classic 1729 scan > build/pre118-spike/classic.csv
```

使用 Windows PowerShell 5.1 时，用 `| Out-File -Encoding ascii <路径>` 保存扫描，便于 Python 直接读取。点查接收带符号的 long 绝对 X/Z。地形晶格使用 Java double 与旧 int 窄化，墙位之外的极远 long 并非逐方块精确采样。

`classic` 保留旧 int 饱和与负侧的减一行为。`folded` 仅对传入旧梯度采样器前的 X/Z 应用 1.12 风格的有符号模 2²⁴，用作同模型对照。扫描覆盖 Z=0 的近域、两个离散窗口及 Z=0、16、64、256 的 ±64 逐块剖面。`solid_runs` 给出固体 Y 闭区间，`internal_air` 统计最底与最高固体之间的空格数。`highest_x_saturated` 表示当前方块左侧 X 格点的两组限制噪声中，至少一个最高频八度的晶格坐标越过 int 范围。

## 官方 jar 对照

对照脚本用 SHA-1 验证三个官方 client jar。把发布清单中对应的 Mojang 1.12.2 和 1.16.5 版本 JSON 放入同一目录，并提供本地 Launcher 的 `libraries` 目录。脚本会编译独立适配器，调用 jar 内的基础生成方法。两个正式版适配器在临时副本中移除 JAR 签名条目，以便跟同一无名包中的供测类共同加载。类字节保持原样。 [Mojang 版本清单](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)

```powershell
python tools/pre118-spike/reference/compare.py --beta <beta-jar> --release112 <1.12.2-jar> --release116 <1.16.5-jar> --libraries <libraries目录> --metadata <版本JSON目录> --scan build/pre118-spike/classic.csv --output build/pre118-spike/comparison
```

Beta 对照逐位检查旧八度数组，并在相同固定气候下逐格比较原始 `yf` 生成的固体。1.12.2 读取默认主世界 `ChunkPrimer` 的最高石头 Y，1.16.5 读取默认主世界 `OCEAN_FLOOR_WG` 基础高度减一。差值为探针减参考。对照只创建内存数据。 [实验结果](../../docs/STATUS.md#pre118-经典边境之地独立探针)
