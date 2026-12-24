# GeneratorLab Terrain Pack v1 公测 Beta 4

H1 创建世界页面新增独立的 **Terrain 地形** 页。

## 下载

- NAS 主镜像：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.4/GeneratorLab-Terrain-Beta-4-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.4
- Beta 3 的游戏内 `/generatorlab terrain` 命令仍保留。
- SHA-256：`f3ebd7f651ecd5e5a12f086fb5b888220bb89f3b1664e81a50a3a08186d2eefb`

## Beta 4 新增

- 创建世界页面在 FarLands 旁新增 **Terrain 地形** tab；
- features / structures / mobs 三个页面内选择器：`默认（跟随包）` / `开` / `关`；
- 选择结果写入新世界 `generatorlab-export/terrain/runtime-switches.properties`；
- 不改地形包 manifest/hash，只作用于当前新世界；
- 已用 `terrainPickerCheck` 验证：draft 写入 → install → activate 后 runtimeSwitches 为所选值。

## 验证

- `:mod:terrainPickerCheck` PASS（含 create-world switch draft 与 activation 断言）
- `:mod:build` 成功（第一次 frameCoordinateCheck 因临时目录清理 flake 失败，重跑成功）
- core 60/0、editor 29/29
- 首次 `:mod:build` 的失败日志保留在 `build/generatorlab/v3/terrain/M3/m3-terrain-create-tab-build.log`
