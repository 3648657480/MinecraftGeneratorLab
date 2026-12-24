# GeneratorLab Terrain Pack v1 公测 Beta 6（最终修订）

版本号仍为 **Beta 6**；没有 Beta 7。

## 下载

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.6/GeneratorLab-Terrain-Beta-6-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.6
- SHA-256 以发布页 / 包内 `SHA256SUMS.txt` 为准。

## H1 / G1.1 创建世界页

- 只保留原来的 **FarLands** 标签页；之前多出来的重复 Noise / Terrain 标签页已删除。
- FarLands 里的 **噪声** 按钮现在打开一个真正的可滚动选择列表（原版
  `ObjectSelectionList`，带滚动条），不再用循环按钮，也不是分页。
- 列表内容包括：
  - 5 种内置噪声：`pre118 / post118 / mc263 / mc263_debug / cwg`
  - 已安装的 GeneratorLab `lab:<id>@<hash>` 生成器
  - 已安装的 Terrain pack：`[地形] <名字> @ <hash8>`
- 选中 Terrain pack 会写入 `terrain=<id>@<完整hash>` 和 `noise=mc263`；
  选择 `lab:` 生成器会写入 `noise=lab:...` 并清空 terrain。
- H1 生成器/地形库根目录现在直接从 Fabric Loader 的 `farlands-g1` 模组路径解析：
  `<versionDir>/mods/farlands-g1-mod-1.1.0.jar` → `<versionDir>/generatorlab`。
  不再依赖 gameDir 或版本隔离目录名。
- 单个坏地形包只跳过并写日志，不会导致整个选择列表为空。
- Terrain 的 features / structures / mobs 运行时开关仍可通过
  `/generatorlab terrain` 命令设置，不改变 pack hash。

## 独立 Runtime（安装到原版 Fabric）

- 创建世界页面保留一个简化的 **噪声** 页，只列
  `<versionDir>/generatorlab/packages/<id>/<hash>` 的 GeneratorLab 生成器。
- 写入 `config/generatorlab.properties` 的 `generator=<id>@<hash>`；
  清理 `terrain=`；不改已有世界。
- 原版 Fabric 独立 Runtime 不包含 H1 的 5 种内置噪声实现；要同时选
  5 种内置噪声 + 用户生成器/地形，请用 H1 版。

## 编辑器 H1 安装

- 已安装 H1 的版本现在可以直接更新 H1 mod jar，不需要重新打客户端补丁；
  会同步更新安装记录里的 `h1ModSha256`。

## 验证

- `:mod:terrainPickerCheck` PASS
- `:mod:build` 成功
- `:generatorlab-standalone:build` 成功
- editor 29/29（含 H1 mod 原地更新/修复测试）
- core 60/0
- 真图形界面截图确认：列表行显示在各自位置，滚动条工作，用户确认“可以了”。
