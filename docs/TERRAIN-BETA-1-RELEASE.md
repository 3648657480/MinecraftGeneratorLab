# GeneratorLab Terrain Pack v1 公测 Beta 1

面向 Minecraft Java 26.3 + Fabric Loader 0.19.5 的第一次公开预发布。

## 下载

- **NAS 主镜像**：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.1/GeneratorLab-Terrain-Beta-1-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.1
- **推荐：Windows x64 便携编辑器**
  `GeneratorLab-Terrain-Beta-1-Windows-x64.zip`
  约 185 MB。解压后双击 `GeneratorLab.exe`。
  内置编辑器运行所需 Java、core CLI、patcher、H1 mod、standalone runtime；
  不需要 Node.js / Gradle / git / 自己构建。
- 如需手动替换已有安装中的模组：
  - `farlands-g1-mod-1.1.0.jar`（H1；通常由编辑器安装流程处理和打补丁）
  - `generatorlab-standalone-1.1.0.jar`（Runtime 专用服务器模组）
- 用户指南：`docs/BILIBILI-PUBLIC-BETA-GUIDE.md`（压缩包内也有）
- 技术指南：`docs/TERRAIN-PACK-GUIDE.md`
- 截图：`editor-terrain-smoke.png`

## 这一版能做什么

- 在编辑器的「⑤ 地形 Terrain」页编辑 Java `TerrainGenerator`；
- 源码模板 Pattern / Flat / Void / Param Flat；
- 真实 `terrain-fill` 驱动的 XY / XZ / 俯视 2D 预览；
- 建议出生点 `spawn(TerrainWorld)` 元数据与红色画布 marker；
- 构建到 `<versionDir>/generatorlab/terrains/<id>/<hash>/`；
- ZIP 导出/导入、源码 JSON 保存/打开、版本库地形包浏览；
- Runtime dedicated 或 H1 新建世界选择地形包；
- `features` / `structures` / `mobs` 默认关闭、开启需确认；
- 可选安全出生点、binding/snapshot/managed datapack、安装锁与恢复；
- 合成 fixture 测试；不发行 Backrooms 产品内容。

## 已知边界

- 只替换主世界，不新建维度；旧世界不迁移。
- 普通坐标/零 frame；H1 非零或移动 frame 拒绝。
- `carvers` 独立开关不提供。
- 图形 integrated client 的 H1 创建世界页交互和原生 Electron 对话框
  仍属公测反馈重点；若某条 UI 路径异常，可先用指南里的
  `farlands.properties` / Runtime 配置路径。
- 其他未完成的 M6 硬化边界见仓库 `docs/STATUS.md`。

## 验证

- core：59 tests / 0 failures
- editor：29 / 29
- H1 `terrainPickerCheck`：PASS
- Electron smoke：`TERRAIN SMOKE OK`
- Runtime 1.0.25 smoke：通过
- 发布 ZIP 解压后的 `GeneratorLab.exe --smoke`：`TERRAIN SMOKE OK`
- 哈希：`SHA256SUMS.txt`

## 不要把 Minecraft 本体当附件分发

本发布不包含 Minecraft 游戏本体。用户需要自行合法拥有 Minecraft: Java Edition。
请同时阅读指南里的备份/新世界/公测风险说明。
