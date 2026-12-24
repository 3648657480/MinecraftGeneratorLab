# GeneratorLab Terrain Pack v1 公测 Beta 6（vanilla Runtime 重写 + H1 清理）

本次重写**安装到原版 Fabric 的独立 Runtime** 的创建世界「噪声」页，
并清掉 H1 / G1.1 创建世界页里后来的重复 Noise / Terrain 栏目。

## 下载（Beta 6 原地替换，不再发 Beta 7）

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.6/GeneratorLab-Terrain-Beta-6-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.6
- SHA-256：`8fdf00b12f9a0defa7bafcf02732d6651d4580b75fe73cc4fe3b962273e042dc`

## 这一版改了什么

- 创建世界页只保留一个干净的 **噪声** 标签页：
  - 一个下拉选择器；
  - 不再重复「主世界噪声 / 主世界生成器 / 噪声 Noise」；
  - 不再有超出边界的说明文字。
- 下拉列出 `<versionDir>/generatorlab/packages/<id>/<hash>/` 中的
  GeneratorLab 生成器（含其他用户加入的包）。
- 如果只有一个生成器包且没有配置，默认直接显示该包（而不是“自动”）。
- 选择后写入 `config/generatorlab.properties` 的 `generator=<id>@<hash>`；
  选择 `自动（唯一包）` 会删除 `generator=`；写入时清理 `terrain=`。
- 没有发现任何包时只显示一行提示：`未发现 generatorlab/packages 生成器包。`
- 只影响之后新建的世界；已有世界使用自己的 binding/snapshot，不改写。

## 边界

- 原版 Fabric 独立 Runtime **没有** H1 补丁客户端的 5 种内置噪声
  `pre118 / post118 / mc263 / mc263_debug / cwg`；这五种只在 H1 版可选。
- 要同时选 5 种内置噪声和其他用户添加的生成器，请用 H1 的噪声页。
- **H1 / G1.1 清理**：`CreateWorldScreenMixin` 只保留原来的 `FarLandsWorldTab`；
  删除 `FarLandsNoiseTab` / `FarLandsTerrainTab`，H1 创建世界不再多出重复栏目。
  H1 的噪声和 Terrain pack 选择仍在原来的 FarLands 页内；
  features/structures/mobs 运行时开关仍可用 `/generatorlab terrain` 命令。

## 验证

- `:generatorlab-standalone:build` 成功
- `:mod:terrainPickerCheck` PASS（H1 文件已恢复到本次修订前）
- core 60/0、editor 29/29
