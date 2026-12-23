# GeneratorLab Terrain Pack v1 公测 Beta 2

面向 Minecraft Java 26.3 + Fabric Loader 0.19.5 的公开预发布。

## 下载

- **NAS 主镜像**：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.2/GeneratorLab-Terrain-Beta-2-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.2
- **Windows x64 便携编辑器**：`GeneratorLab-Terrain-Beta-2-Windows-x64.zip`（约 185 MB）
  解压后双击 `GeneratorLab.exe`；内置 Java、core、patcher、H1 mod、standalone runtime。
  SHA-256：`b5f1408dd18463bca28a6b8a9ae239c3ea9bcdaa98f7a0c3ceac7cd01a24abf1`
- 指南：`docs/BILIBILI-PUBLIC-BETA-GUIDE.md`、`docs/TERRAIN-PACK-GUIDE.md`

## Beta 2 修复

H1 创建世界页面新增**独立的 Terrain / 自定义地形选择器**：

- 不再只能去 Noise 下拉里找地形包；
- 选择 Terrain pack 时自动写 `terrain=<id>@<hash>` 和 `noise=mc263`；
- 选择 `Vanilla terrain (off)` 会清空 `terrain`；
- Noise 下拉仍保留原有噪声选项；
- 如果原版命名不合适，请反馈截图和日志。

## 验证

- `:mod:compileJava` 成功
- `:mod:terrainPickerCheck` PASS（包含 WorldDraft.selectTerrain 选中/关闭断言）
- editor 29/29；core 59/0
- 发布 ZIP 解压后 `GeneratorLab.exe --smoke`：`TERRAIN SMOKE OK`

## 已知边界

本发布沿用 Beta 1 的范围与边界：主世界替换、普通坐标、旧世界不迁移、
`carvers` 不提供、图形 integrated client UI 仍需公测反馈。细节见指南与 STATUS。
