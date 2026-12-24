# GeneratorLab Terrain Pack v1 公测 Beta 5

修正：在 H1 创建世界页面新增独立的 **噪声 Noise** 页，选择用哪个噪声生成主世界。

## 下载

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.5/GeneratorLab-Terrain-Beta-5-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.5
- SHA-256：`b53d5298d6564fcea81427bd8619bad1f597ba763c2f98db4df0cb3a9451ca45`

## Beta 5 新增

- 创建世界页面 FarLands 旁新增独立 **噪声 Noise** tab；
- 下拉列出内置噪声 `pre118 / post118 / mc263 / mc263_debug / cwg`；
- 同时列出 `GeneratorLibrary.providerOptions()` 已安装的 GeneratorLab
  `lab:<id>@<hash>` 生成器并显示名称；
- 选择 `lab:` 生成器会调用 `WorldDraft.selectNoise` 写入主世界 noise 并清空 terrain；
- 选择 Terrain 包时 Noise 固定为 mc263；
- 之前 Beta 4 的 **Terrain 地形** 页和 Beta 3 的游戏内命令仍保留。

## 验证

- `:mod:terrainPickerCheck` PASS
- `:mod:build` 成功
- core 60/0、editor 29/29
