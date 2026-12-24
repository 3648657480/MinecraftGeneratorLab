# GeneratorLab Terrain Pack v1 公测 Beta 6

修正安装到**原版 Minecraft Fabric**后的选择器缺失：独立 Runtime 现在也在创建世界页面
提供独立的 **噪声 Noise** 页。

## 下载

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.6/GeneratorLab-Terrain-Beta-6-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.6
- SHA-256：`2df0a6ebe58a6cf00d095fc62a1af37e4bd0563c0204ded9ffc3f6be6274bc40`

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

## Beta 6 内置修订（不新增 Beta 7）

- 修复创建世界页面文字超出边界：Independent Runtime 的 Noise 页和 H1 的
  Noise/Terrain 页提示文字缩短，避免 StringWidget 横向溢出。
- 明确边界：5 种内置噪声 `pre118 / post118 / mc263 / mc263_debug / cwg`
  是 H1 补丁客户端的噪声模式，独立原版 Fabric Runtime 无法直接选择它们；
  原版页面只列 `<versionDir>/generatorlab/packages` 中加入的 GeneratorLab
  生成器及其他用户分发/加入的生成器包。要同时选 5 种内置 + 用户生成器请用 H1 版。
- 未发现包时，原版 Noise 页会提示 `未发现生成器包（generatorlab/packages）`。
