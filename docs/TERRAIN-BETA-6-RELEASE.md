# GeneratorLab Terrain Pack v1 公测 Beta 6

修正安装到**原版 Minecraft Fabric**后的选择器缺失：独立 Runtime 现在也在创建世界页面
提供独立的 **噪声 Noise** 页。

## 下载

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.6/GeneratorLab-Terrain-Beta-6-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.6
- SHA-256：`1d661772326765e7119a29ec9b36ae150847366e425e5d3984f980d620649e2a`

## 关键修正

- `StandaloneNoiseTab` 是 vanilla Fabric runtime 的创建世界页面：
  - 列出 `<versionDir>/generatorlab/packages/<id>/<hash>/`；
  - 选择后写入 `config/generatorlab.properties` 的 `generator=<id>@<hash>`；
  - `自动（按配置 / 唯一包）` 删除 `generator=`；
  - 写入 generator 时删除 `terrain=`，避免同时选两种运行时；
  - 已有世界不迁移，已有世界 binding/snapshot 不受影响。
- `StandaloneCreateWorldScreenMixin` 通过 Mixin 加到 vanilla 的 CreateWorldScreen。
- H1 原来的 Noise 页（内置噪声 + `lab:` 生成器）仍保留。

## 验证

- `:generatorlab-standalone:compileJava` 成功
- `:generatorlab-standalone:build` 成功
- jar 内存在 StandaloneNoiseTab / StandaloneCreateWorldScreenMixin
- core 60/0、editor 29/29
