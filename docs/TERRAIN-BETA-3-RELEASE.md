# GeneratorLab Terrain Pack v1 公测 Beta 3

面向 Minecraft Java 26.3 + Fabric Loader 0.19.5 的公开预发布。

## 下载

- **NAS 主镜像**：
  https://dl.lqtlab1145.com/generatorlab-terrain/1.1.0-beta.3/GeneratorLab-Terrain-Beta-3-Windows-x64.zip
- GitHub 预发布页：
  https://github.com/3648657480/MinecraftGeneratorLab/releases/tag/v1.1.0-terrain-beta.3
- Windows x64 便携编辑器：`GeneratorLab-Terrain-Beta-3-Windows-x64.zip`
- 指南：`docs/BILIBILI-PUBLIC-BETA-GUIDE.md`
- SHA-256：`9a92d0f5c15b7fd49466dc3c1809c0692be3b8dcb40651549462f5ca00d353f0`

## Beta 3 新增：游戏内开关命令

H1 与 Runtime 都注册了 `/generatorlab terrain`：

```text
/generatorlab terrain status
/generatorlab terrain switch features on confirm
/generatorlab terrain switch features off
/generatorlab terrain switch features default
```

`structures`、`mobs` 同样用法；`on` 需要显式 `confirm`。覆盖保存在
`<world>/generatorlab-export/terrain/runtime-switches.properties`，不改 pack manifest/hash；
只影响之后新生成的区块。`default` 回到 manifest 默认值。

权限：命令需要作弊/OP 权限等级 2。

Beta 2 起 H1 创建世界页面已有独立 Terrain 选择器。

## 验证

- H1 dedicated RCON 实测：status / features on confirm / structures off / features default /
  mobs on confirm / 重启后 status 仍显示 mobs=true(override) / mobs default 清除；
- Runtime dedicated RCON 实测：status / features on confirm / status / features default；
- `:mod:terrainPickerCheck` PASS
- core：60 tests / 0 failures
- editor：29 / 29

## 已知边界

`carvers` 仍不提供；游戏内开关只影响新生成区块；旧世界不迁移；图形客户端 UI 仍需公测反馈。
